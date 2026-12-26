package vn.taphoa.pos;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=${TEST_DB_URL}", "payment.webhook-secret=test-secret", "payment.vietqr.bank-id=MB", "payment.vietqr.account-no=123456", "payment.vietqr.account-name=TEST STORE"})
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".+")
class PortalIntegrationTest {
    @Autowired
    TestRestTemplate http;
    @Autowired
    JdbcTemplate db;
    String admin, pos, user;
    long product;

    ResponseEntity<Map> call(String method, String path, Object body, String token) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) h.setBearerAuth(token);
        return http.exchange(path, HttpMethod.valueOf(method), new HttpEntity<>(body, h), Map.class);
    }

    Map ok(String method, String path, Object body, String token) {
        var r = call(method, path, body, token);
        assertTrue(r.getStatusCode().is2xxSuccessful(), r.toString());
        return r.getBody();
    }

    @BeforeEach
    void setup() {
        admin = (String) ok("POST", "/api/v1/admin/auth/login", Map.of("email", "admin@store.local", "password", "Admin@123"), null).get("token");
        user = "TEST" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        ok("POST", "/api/v1/admin/staff", Map.of("employeeCode", user, "fullName", "Integration cashier", "pin", "112233"), admin);
        pos = (String) ok("POST", "/api/v1/pos/auth/login", Map.of("employeeCode", user, "pin", "112233"), null).get("token");
        var p = ok("POST", "/api/v1/admin/products", Map.of("sku", user, "name", "Test product", "category", "Test", "unit", "piece", "price", 7000, "stockQuantity", 1000, "lowStockThreshold", 5, "active", true), admin);
        product = ((Number) p.get("id")).longValue();
    }

    Map open() {
        return ok("POST", "/api/v1/pos/shift/open", Map.of("openingCash", 100000), pos);
    }

    Map sale(String method, int qty) {
        return ok("POST", "/api/v1/pos/sales", Map.of("items", List.of(Map.of("productId", product, "quantity", qty)), "paymentMethod", method, "discount", 0), pos);
    }

    Map request(Map sale, int amount) {
        return ok("POST", "/api/v1/pos/refunds", Map.of("saleId", sale.get("id"), "amount", amount, "reason", "Test refund"), pos);
    }

    @Test
    void jwtScopesAndLegacyEndpointsAreIsolated() {
        assertEquals(403, call("GET", "/api/v1/admin/dashboard", null, pos).getStatusCode().value());
        assertEquals(403, call("GET", "/api/v1/pos/shift", null, admin).getStatusCode().value());
        assertEquals(403, call("GET", "/api/sales", null, pos).getStatusCode().value());
        assertEquals(401, call("GET", "/api/v1/admin/dashboard", null, null).getStatusCode().value());
    }

    @Test
    void cashShiftRequiresOpeningAndFlagsDiscrepancy() {
        assertEquals(400, call("POST", "/api/v1/pos/sales", Map.of("items", List.of(Map.of("productId", product, "quantity", 1)), "paymentMethod", "CASH"), pos).getStatusCode().value());
        var shift = open();
        var s = sale("CASH", 1);
        var closed = ok("POST", "/api/v1/pos/shift/close", Map.of("actualCash", 100000), pos);
        assertEquals("FLAGGED", closed.get("status"));
        assertEquals(0, new BigDecimal(closed.get("expected_cash").toString()).compareTo(new BigDecimal(s.get("total").toString()).add(new BigDecimal("100000"))));
        assertEquals(1, db.queryForObject("select count(*) from risk_alerts where shift_id=? and rule_code='CASH_DISCREPANCY'", Integer.class, shift.get("id")));
        assertThrows(Exception.class, () -> db.update("update payment_transactions set amount=1 where sale_id=?", s.get("id")));
    }

    @Test
    void fiveFailuresPersistAndInvalidateExistingToken() {
        for (int i = 0; i < 5; i++)
            assertEquals(401, call("POST", "/api/v1/pos/auth/login", Map.of("employeeCode", user, "pin", "000000"), null).getStatusCode().value());
        assertTrue(db.queryForObject("select is_locked from store_users where username=?", Boolean.class, user));
        assertEquals(423, call("POST", "/api/v1/pos/auth/login", Map.of("employeeCode", user, "pin", "112233"), null).getStatusCode().value());
        assertEquals(403, call("GET", "/api/v1/pos/shift", null, pos).getStatusCode().value());
    }

    @Test
    void partialRefundAutoApprovesThenRepeatIsCritical() {
        open();
        var s = sale("CASH", 10);
        assertEquals("AUTO_APPROVED", request(s, 1000).get("status"));
        assertEquals("AUTO_APPROVED", request(s, 1000).get("status"));
        var third = request(s, 1000);
        assertEquals("PENDING_APPROVAL", third.get("status"));
        assertTrue(third.get("rules").toString().contains("REFUND_REPEAT"));
        assertEquals(1, db.queryForObject("select count(*) from risk_alerts where refund_id=? and severity='CRITICAL'", Integer.class, third.get("id")));
        var closed = ok("POST", "/api/v1/pos/shift/close", Map.of("actualCash", 168000), pos);
        assertEquals("CLOSED", closed.get("status"));
        assertEquals(1, ((Number) closed.get("pending_refunds")).intValue());
        ok("POST", "/api/v1/admin/refund-approvals/" + third.get("id") + "/decision", Map.of("approve", false, "reason", "Duplicate request"), admin);
        assertEquals(2, db.queryForObject("select count(*) from payment_transactions where sale_id=? and tx_type='REFUND_OUT'", Integer.class, s.get("id")));
    }

    @Test
    void qrWebhookIsAuthenticatedIdempotentAndRiskyRefundRequiresApproval() {
        open();
        var s = sale("VIETQR", 1);
        assertEquals("PENDING_PAYMENT", s.get("status"));
        assertTrue(s.get("paymentReference").toString().startsWith("ORD"));
        var body = Map.of("paymentReference", s.get("paymentReference"), "providerTransactionId", "BANK" + UUID.randomUUID(), "amount", s.get("total"));
        assertEquals(401, call("POST", "/api/v1/webhooks/vietqr", body, null).getStatusCode().value());
        HttpHeaders h = new HttpHeaders();
        h.set("X-Webhook-Secret", "test-secret");
        for (int i = 0; i < 2; i++)
            assertTrue(http.postForEntity("/api/v1/webhooks/vietqr", new HttpEntity<>(body, h), Map.class).getStatusCode().is2xxSuccessful());
        assertEquals(1, db.queryForObject("select count(*) from payment_transactions where sale_id=?", Integer.class, s.get("id")));
        var r = request(s, new BigDecimal(s.get("total").toString()).intValue());
        assertEquals("PENDING_APPROVAL", r.get("status"));
        assertTrue(r.get("rules").toString().contains("TRANSFER_THEN_REFUND"));
        ok("POST", "/api/v1/admin/refund-approvals/" + r.get("id") + "/decision", Map.of("approve", true), admin);
        assertEquals("REFUNDED", db.queryForObject("select status from sales where id=?", String.class, s.get("id")));
        assertEquals(400, call("POST", "/api/v1/admin/refund-approvals/" + r.get("id") + "/decision", Map.of("approve", true), admin).getStatusCode().value());
    }

    @Test
    void refundCannotOverbookAndOtherCashierCannotReadOrder() {
        open();
        var s = sale("CASH", 1);
        int total = new BigDecimal(s.get("total").toString()).intValue();
        request(s, total);
        assertEquals(400, call("POST", "/api/v1/pos/refunds", Map.of("saleId", s.get("id"), "amount", 1, "reason", "Extra refund"), pos).getStatusCode().value());
        String other = (String) ok("POST", "/api/v1/pos/auth/login", Map.of("employeeCode", "NV002", "pin", "654321"), null).get("token");
        assertEquals(400, call("GET", "/api/v1/pos/orders/" + s.get("id"), null, other).getStatusCode().value());
    }

    @Test
    void closeShiftSubtractsOnlyApprovedCashRefunds() {
        open();
        var s = sale("CASH", 10);
        var r = request(s, 1000);
        assertEquals("AUTO_APPROVED", r.get("status"));
        var closed = ok("POST", "/api/v1/pos/shift/close", Map.of("actualCash", 169000), pos);
        assertEquals("CLOSED", closed.get("status"));
        assertEquals(0, new BigDecimal(closed.get("expected_cash").toString()).compareTo(new BigDecimal("169000")));
    }

    @Test
    void adminApprovesAfterCloseWithoutDebitingOldOrNewDrawer() {
        var original = open();
        var sale = sale("CASH", 10);
        var refund = request(sale, 50000);
        assertEquals("PENDING_APPROVAL", refund.get("status"));
        var closed = ok("POST", "/api/v1/pos/shift/close", Map.of("actualCash", 170000), pos);
        assertEquals("CLOSED", closed.get("status"));
        var next = open();
        var approved = ok("POST", "/api/v1/admin/refund-approvals/" + refund.get("id") + "/decision", Map.of("approve", true), admin);
        assertEquals("APPROVED", approved.get("status"));
        var tx = db.queryForMap("select * from payment_transactions where refund_id=?", refund.get("id"));
        assertNull(tx.get("shift_id"));
        assertEquals(0, new BigDecimal("-50000").compareTo((BigDecimal) tx.get("amount")));
        var frozen = db.queryForMap("select * from shifts where id=?", original.get("id"));
        assertEquals(0, new BigDecimal(closed.get("expected_cash").toString()).compareTo((BigDecimal) frozen.get("expected_cash")));
        assertEquals(0, new BigDecimal(closed.get("actual_cash").toString()).compareTo((BigDecimal) frozen.get("actual_cash")));
        assertEquals("CLOSED", frozen.get("status"));
        assertEquals(0, db.queryForObject("select count(*) from payment_transactions where shift_id=?", Integer.class, next.get("id")));
        assertEquals(1, db.queryForObject("select count(*) from audit_logs where action='REFUND_SETTLEMENT' and actor='admin@store.local' and entity_id=?", Integer.class, refund.get("id")));
    }

    @Test
    void adminCanApproveWhileCashierHasNoOpenShift() {
        var original = open();
        var sale = sale("CASH", 1);
        var refund = request(sale, 7000);
        var closed = ok("POST", "/api/v1/pos/shift/close", Map.of("actualCash", 100000), pos);
        assertEquals("FLAGGED", closed.get("status"));
        ok("POST", "/api/v1/admin/refund-approvals/" + refund.get("id") + "/decision", Map.of("approve", true), admin);
        assertEquals("REFUNDED", db.queryForObject("select status from sales where id=?", String.class, sale.get("id")));
        assertNull(db.queryForMap("select shift_id from payment_transactions where refund_id=?", refund.get("id")).get("shift_id"));
        assertEquals("FLAGGED", db.queryForObject("select status from shifts where id=?", String.class, original.get("id")));
        assertEquals(1, db.queryForObject("select count(*) from risk_alerts where shift_id=? and rule_code='CASH_DISCREPANCY'", Integer.class, original.get("id")));
    }

    @Test
    void pendingQrCanSettleAfterCloseAndKeepsCashSnapshot() {
        var original = open();
        var sale = sale("VIETQR", 1);
        var closed = ok("POST", "/api/v1/pos/shift/close", Map.of("actualCash", 100000), pos);
        assertEquals("CLOSED", closed.get("status"));
        assertEquals(1, ((Number) closed.get("pending_qr")).intValue());
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Webhook-Secret", "test-secret");
        var payload = Map.of("paymentReference", sale.get("paymentReference"), "providerTransactionId", "LATE" + UUID.randomUUID(), "amount", sale.get("total"));
        for (int i = 0; i < 2; i++)
            assertTrue(http.postForEntity("/api/v1/webhooks/vietqr", new HttpEntity<>(payload, headers), Map.class).getStatusCode().is2xxSuccessful());
        assertEquals("PAID", db.queryForObject("select status from sales where id=?", String.class, sale.get("id")));
        var frozen = db.queryForMap("select * from shifts where id=?", original.get("id"));
        assertEquals(new BigDecimal("100000.00"), frozen.get("expected_cash"));
        assertEquals(new BigDecimal("100000.00"), frozen.get("actual_cash"));
        assertEquals("CLOSED", frozen.get("status"));
        assertEquals(1, db.queryForObject("select count(*) from payment_transactions where sale_id=?", Integer.class, sale.get("id")));
    }

    @Test
    void limitAndDailyRatioIndependentlyRequireApproval() {
        open();
        var large = sale("CASH", 100);
        var atLimit = request(large, 50000);
        assertEquals("PENDING_APPROVAL", atLimit.get("status"));
        assertEquals("", atLimit.get("rules"));
        assertEquals(400, call("POST", "/api/v1/admin/refund-approvals/" + atLimit.get("id") + "/decision", Map.of("approve", false, "reason", " "), admin).getStatusCode().value());
        ok("POST", "/api/v1/admin/refund-approvals/" + atLimit.get("id") + "/decision", Map.of("approve", false, "reason", "Rejected for test"), admin);
        var ratio = request(large, 110000);
        assertTrue(ratio.get("rules").toString().contains("DAILY_REFUND_RATIO"));
    }

    @Test
    void simultaneousRefundsCannotExceedOriginalPayment() throws Exception {
        open();
        var s = sale("CASH", 1);
        var body = Map.of("saleId", s.get("id"), "amount", 6000, "reason", "Concurrent request");
        try (var executor = Executors.newFixedThreadPool(2)) {
            CountDownLatch start = new CountDownLatch(1);
            Callable<Integer> task = () -> {
                start.await();
                return call("POST", "/api/v1/pos/refunds", body, pos).getStatusCode().value();
            };
            var a = executor.submit(task);
            var b = executor.submit(task);
            start.countDown();
            var statuses = List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
            assertTrue(statuses.contains(200));
            assertTrue(statuses.contains(400));
        }
        assertEquals(1, db.queryForObject("select count(*) from refunds where sale_id=?", Integer.class, s.get("id")));
    }

    @Test
    void resetPinRevokesTokenAndAcceptsOnlySixDigits() {
        Long id = db.queryForObject("select id from store_users where username=?", Long.class, user);
        assertEquals(400, call("PATCH", "/api/v1/admin/staff/" + id, Map.of("pin", "123"), admin).getStatusCode().value());
        ok("PATCH", "/api/v1/admin/staff/" + id, Map.of("pin", "998877"), admin);
        assertEquals(403, call("GET", "/api/v1/pos/shift", null, pos).getStatusCode().value());
        ok("POST", "/api/v1/pos/auth/login", Map.of("employeeCode", user, "pin", "998877"), null);
    }

    @Test
    void queryEndpointsHandleEmptyFilters() {
        for (String path : List.of("/dashboard", "/alerts", "/alerts?severity=HIGH&rule=REFUND_REPEAT&status=OPEN", "/refund-approvals", "/shifts", "/staff", "/audit")) {
            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(admin);
            var response = http.exchange("/api/v1/admin" + path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
            assertTrue(response.getStatusCode().is2xxSuccessful(), path + " " + response);
        }
    }
}
