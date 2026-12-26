package vn.taphoa.pos.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;

@Service
public class ShiftLedgerService {
    private final JdbcTemplate db;

    public ShiftLedgerService(JdbcTemplate db) {
        this.db = db;
    }

    public void audit(String actor, String action, String entity, Long id, String detail) {
        db.update("insert into audit_logs(actor,action,entity_type,entity_id,detail) values(?,?,?,?,?)", actor, action, entity, id, detail);
    }

    public void lockStaff(String username) {
        db.queryForList("select id from store_users where username=? for update", username);
    }

    public Map<String, Object> requireOpen(String username) {
        lockStaff(username);
        var rows = db.queryForList("select * from shifts where staff_username=? and status='OPEN' for update", username);
        if (rows.isEmpty()) throw new IllegalArgumentException("Phải mở ca trước khi bán hàng hoặc hoàn tiền.");
        return rows.getFirst();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> current(String username) {
        var rows = db.queryForList("select * from shifts where staff_username=? and status='OPEN'", username);
        return rows.isEmpty() ? Map.of() : withPending(rows.getFirst());
    }

    @Transactional
    public Map<String, Object> open(String username, BigDecimal amount) {
        lockStaff(username);
        if (!current(username).isEmpty()) throw new IllegalArgumentException("Bạn đã có ca đang mở.");
        Long id = db.queryForObject("insert into shifts(staff_username,opening_cash) values(?,?) returning id", Long.class, username, amount);
        audit(username, "SHIFT_OPEN", "SHIFT", id, "Opening cash: " + amount);
        return current(username);
    }

    @Transactional
    public Map<String, Object> close(String username, BigDecimal actual) {
        var shift = requireOpen(username);
        long id = ((Number) shift.get("id")).longValue();
        BigDecimal net = db.queryForObject("select coalesce(sum(amount),0) from payment_transactions where shift_id=? and payment_method='CASH'", BigDecimal.class, id);
        BigDecimal expected = ((BigDecimal) shift.get("opening_cash")).add(net), delta = actual.subtract(expected);
        String status = delta.signum() == 0 ? "CLOSED" : "FLAGGED";
        db.update("update shifts set expected_cash=?,actual_cash=?,discrepancy=?,status=?,closed_at=now() where id=?", expected, actual, delta, status, id);
        if (delta.signum() != 0)
            db.update("insert into risk_alerts(rule_code,severity,staff_username,shift_id,amount,detail) values('CASH_DISCREPANCY',?,?,?,?,?)", RiskEvaluationService.cashSeverity(delta), username, id, delta, "Expected: " + expected + "; actual: " + actual);
        audit(username, "SHIFT_CLOSE", "SHIFT", id, "Expected=" + expected + ", actual=" + actual + ", difference=" + delta);
        return withPending(db.queryForMap("select * from shifts where id=?", id));
    }

    private Map<String, Object> withPending(Map<String, Object> shift) {
        shift.put("pending_qr", db.queryForObject("select count(*) from sales where shift_id=? and status='PENDING_PAYMENT'", Long.class, shift.get("id")));
        shift.put("pending_refunds", db.queryForObject("select count(*) from refunds where shift_id=? and status='PENDING_APPROVAL'", Long.class, shift.get("id")));
        return shift;
    }

    public void income(Long saleId, String username) {
        db.update("insert into payment_transactions(sale_id,shift_id,tx_type,payment_method,amount,staff_username) select id,shift_id,'SALE_IN',payment_method,total,staff_username from sales where id=? on conflict do nothing", saleId);
        audit(username, "PAYMENT_CONFIRMED", "SALE", saleId, "Income recorded");
    }
}
