package vn.taphoa.pos.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;

@Service
public class RefundService {
    private final JdbcTemplate db;
    private final ShiftLedgerService ledger;
    private final RiskEvaluationService risk;
    private final BigDecimal limit;

    public RefundService(JdbcTemplate db, ShiftLedgerService ledger, RiskEvaluationService risk, @Value("${risk.auto-refund-limit:50000}") BigDecimal limit) {
        this.db = db;
        this.ledger = ledger;
        this.risk = risk;
        this.limit = limit;
    }

    @Transactional
    public Map<String, Object> request(String username, long saleId, BigDecimal amount, String reason) {
        var shift = ledger.requireOpen(username);
        long shiftId = ((Number) shift.get("id")).longValue();
        var rows = db.queryForList("select * from sales where id=? and shift_id=? and staff_username=? for update", saleId, shiftId, username);
        if (rows.isEmpty()) throw new IllegalArgumentException("Chỉ được hoàn đơn trong ca hiện tại của mình.");
        var sale = rows.getFirst();
        if (!"PAID".equals(sale.get("status")))
            throw new IllegalArgumentException("Chỉ được hoàn hóa đơn đã thanh toán.");
        BigDecimal reserved = db.queryForObject("select coalesce(sum(amount),0) from refunds where sale_id=? and status<>'REJECTED'", BigDecimal.class, saleId);
        if (amount.add(reserved).compareTo((BigDecimal) sale.get("total")) > 0)
            throw new IllegalArgumentException("Số tiền hoàn vượt phần còn lại của đơn (kể cả yêu cầu đang chờ).");
        Long id = db.queryForObject("insert into refunds(sale_id,shift_id,staff_username,amount,reason,status) values(?,?,?,?,?,'PENDING_APPROVAL') returning id", Long.class, saleId, shiftId, username, amount, reason);
        var hits = risk.evaluate(username, shiftId, saleId, amount);
        String rules = String.join(",", hits.stream().map(RiskEvaluationService.Hit::code).toList());
        db.update("update refunds set rules=? where id=?", rules, id);
        for (var hit : hits)
            db.update("insert into risk_alerts(rule_code,severity,staff_username,sale_id,shift_id,refund_id,amount,detail) values(?,?,?,?,?,?,?,?)", hit.code(), hit.severity(), username, saleId, shiftId, id, amount, reason);
        if (hits.isEmpty() && amount.compareTo(limit) < 0) approveLocked(id, "SYSTEM", "AUTO_APPROVED");
        ledger.audit(username, "REFUND_REQUEST", "REFUND", id, "Amount=" + amount + "; rules=" + rules);
        return db.queryForMap("select * from refunds where id=?", id);
    }

    @Transactional
    public Map<String, Object> decide(long id, boolean approve, String reason, String admin) {
        var first = db.queryForList("select staff_username,shift_id from refunds where id=?", id);
        if (first.isEmpty()) throw new IllegalArgumentException("Không tìm thấy yêu cầu.");
        // Serialize against closing the original shift, even if a newer shift is open.
        ledger.lockStaff((String) first.getFirst().get("staff_username"));
        db.queryForMap("select id from shifts where id=? for update", first.getFirst().get("shift_id"));
        var r = db.queryForMap("select * from refunds where id=? for update", id);
        if (!"PENDING_APPROVAL".equals(r.get("status"))) throw new IllegalArgumentException("Yêu cầu đã được xử lý.");
        if (approve) approveLocked(id, admin, "APPROVED");
        else {
            if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Phải nhập lý do từ chối.");
            db.update("update refunds set status='REJECTED',decision_reason=?,decided_by=?,decided_at=now() where id=?", reason, admin, id);
        }
        ledger.audit(admin, approve ? "REFUND_APPROVED" : "REFUND_REJECTED", "REFUND", id, approve ? "Approved" : reason);
        return db.queryForMap("select * from refunds where id=?", id);
    }

    private void approveLocked(long id, String actor, String status) {
        var r = db.queryForMap("select * from refunds where id=?", id);
        long saleId = ((Number) r.get("sale_id")).longValue();
        var sale = db.queryForMap("select * from sales where id=? for update", saleId);
        var originShift = db.queryForMap("select status from shifts where id=? for update", r.get("shift_id"));
        // A closed drawer is already handed over. Admin settles outside that drawer;
        // keep the original shift on the request, but do not debit it or a later shift.
        Object settlementShift = "OPEN".equals(originShift.get("status")) ? r.get("shift_id") : null;
        ledger.audit(actor, "REFUND_SETTLEMENT", "REFUND", id, "Amount=" + r.get("amount") + "; origin shift=" + r.get("shift_id") + "; drawer=" + (settlementShift == null ? "ADMIN_OUTSIDE_SHIFT" : settlementShift));
        db.update("insert into payment_transactions(sale_id,shift_id,refund_id,tx_type,payment_method,amount,staff_username) values(?,?,?,'REFUND_OUT',?,?,?)", saleId, settlementShift, id, sale.get("payment_method"), ((BigDecimal) r.get("amount")).negate(), r.get("staff_username"));
        db.update("update refunds set status=?,decided_by=?,decided_at=now() where id=?", status, actor, id);
        BigDecimal refunded = db.queryForObject("select -coalesce(sum(amount),0) from payment_transactions where sale_id=? and tx_type='REFUND_OUT'", BigDecimal.class, saleId);
        if (refunded.compareTo((BigDecimal) sale.get("total")) == 0)
            db.update("update sales set status='REFUNDED' where id=?", saleId);
    }
}
