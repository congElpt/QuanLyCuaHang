package vn.taphoa.pos.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class RiskEvaluationService {
    public record Hit(String code, String severity) {
    }

    private final JdbcTemplate db;

    public RiskEvaluationService(JdbcTemplate db) {
        this.db = db;
    }

    public static boolean rapidTransfer(String method, BigDecimal amount, BigDecimal total, Instant paidAt, Instant now) {
        return "VIETQR".equals(method) && amount.compareTo(total) == 0 && paidAt != null && !now.isBefore(paidAt) && !now.isAfter(paidAt.plusSeconds(300));
    }

    public static boolean excessiveRatio(BigDecimal refunds, BigDecimal revenue) {
        return refunds.compareTo(revenue.multiply(new BigDecimal("0.15"))) > 0;
    }

    public static String cashSeverity(BigDecimal delta) {
        return delta.abs().compareTo(new BigDecimal("50000")) > 0 ? "HIGH" : "MEDIUM";
    }

    public List<Hit> evaluate(String username, long shiftId, long saleId, BigDecimal amount) {
        List<Hit> hits = new ArrayList<>();
        var s = db.queryForMap("select * from sales where id=?", saleId);
        Instant paid = s.get("paid_at") == null ? null : ((java.sql.Timestamp) s.get("paid_at")).toInstant();
        if (rapidTransfer((String) s.get("payment_method"), amount, (BigDecimal) s.get("total"), paid, Instant.now()))
            hits.add(new Hit("TRANSFER_THEN_REFUND", "HIGH"));
        int count = db.queryForObject("select count(*) from refunds where staff_username=? and created_at>=now()-interval '15 minutes'", Integer.class, username);
        if (count >= 3) hits.add(new Hit("REFUND_REPEAT", "CRITICAL"));
        BigDecimal revenue = db.queryForObject("select coalesce(sum(amount),0) from payment_transactions where shift_id=? and tx_type='SALE_IN'", BigDecimal.class, shiftId);
        BigDecimal refunded = db.queryForObject("select coalesce(sum(amount),0) from refunds where shift_id=? and status<>'REJECTED'", BigDecimal.class, shiftId);
        if (excessiveRatio(refunded, revenue)) hits.add(new Hit("DAILY_REFUND_RATIO", "HIGH"));
        return hits;
    }
}
