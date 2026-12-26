package vn.taphoa.pos;

import org.junit.jupiter.api.Test;
import vn.taphoa.pos.service.RiskEvaluationService;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class RiskEvaluationServiceTest {
    @Test
    void transferWindowIncludesFiveMinutesButNotLater() {
        Instant paid = Instant.parse("2026-01-01T00:00:00Z");
        BigDecimal total = new BigDecimal("100000");
        assertTrue(RiskEvaluationService.rapidTransfer("VIETQR", total, total, paid, paid.plusSeconds(300)));
        assertFalse(RiskEvaluationService.rapidTransfer("VIETQR", total, total, paid, paid.plusSeconds(301)));
        assertFalse(RiskEvaluationService.rapidTransfer("CASH", total, total, paid, paid));
        assertFalse(RiskEvaluationService.rapidTransfer("VIETQR", new BigDecimal("50000"), total, paid, paid));
        assertFalse(RiskEvaluationService.rapidTransfer("VIETQR", total, total, paid, paid.minusSeconds(1)));
    }

    @Test
    void ratioMustBeStrictlyAboveFifteenPercent() {
        assertFalse(RiskEvaluationService.excessiveRatio(new BigDecimal("15000"), new BigDecimal("100000")));
        assertTrue(RiskEvaluationService.excessiveRatio(new BigDecimal("15001"), new BigDecimal("100000")));
    }

    @Test
    void cashSeverityUsesAbsoluteValueAndStrictThreshold() {
        assertEquals("MEDIUM", RiskEvaluationService.cashSeverity(new BigDecimal("-50000")));
        assertEquals("HIGH", RiskEvaluationService.cashSeverity(new BigDecimal("-50001")));
        assertEquals("HIGH", RiskEvaluationService.cashSeverity(new BigDecimal("50001")));
    }
}
