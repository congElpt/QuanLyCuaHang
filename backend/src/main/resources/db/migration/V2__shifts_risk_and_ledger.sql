ALTER TABLE store_users
    ADD COLUMN is_locked BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE store_users
    ADD COLUMN failed_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE store_users
    ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;
CREATE UNIQUE INDEX idx_users_username_lower ON store_users (lower(username));
CREATE TABLE shifts
(
    id             BIGSERIAL PRIMARY KEY,
    staff_username VARCHAR(80)    NOT NULL REFERENCES store_users (username),
    opening_cash   NUMERIC(14, 2) NOT NULL CHECK (opening_cash >= 0),
    expected_cash  NUMERIC(14, 2),
    actual_cash    NUMERIC(14, 2),
    discrepancy    NUMERIC(14, 2),
    status         VARCHAR(20)    NOT NULL DEFAULT 'OPEN',
    opened_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    closed_at      TIMESTAMPTZ
);
CREATE UNIQUE INDEX one_open_shift_per_staff ON shifts (staff_username) WHERE status='OPEN';
ALTER TABLE sales
    ADD COLUMN shift_id BIGINT REFERENCES shifts (id);
CREATE INDEX idx_sales_shift ON sales (shift_id);
-- Existing orders belong to archived historical shifts; actual counted cash is unknown.
INSERT INTO shifts(staff_username, opening_cash, status, opened_at, closed_at)
SELECT staff_username, 0, 'CLOSED', min(created_at), max(created_at)
FROM sales
GROUP BY staff_username;
UPDATE sales s
SET shift_id=(SELECT sh.id FROM shifts sh WHERE sh.staff_username = s.staff_username LIMIT 1)
WHERE shift_id IS NULL;
CREATE TABLE refunds
(
    id              BIGSERIAL PRIMARY KEY,
    sale_id         BIGINT         NOT NULL REFERENCES sales (id),
    shift_id        BIGINT         NOT NULL REFERENCES shifts (id),
    staff_username  VARCHAR(80)    NOT NULL REFERENCES store_users (username),
    amount          NUMERIC(14, 2) NOT NULL CHECK (amount > 0),
    reason          VARCHAR(500)   NOT NULL,
    status          VARCHAR(30)    NOT NULL,
    rules           VARCHAR(500)   NOT NULL DEFAULT '',
    decision_reason VARCHAR(500),
    decided_by      VARCHAR(80),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    decided_at      TIMESTAMPTZ
);
CREATE INDEX idx_refunds_staff_time ON refunds (staff_username, created_at);
CREATE TABLE payment_transactions
(
    id             BIGSERIAL PRIMARY KEY,
    sale_id        BIGINT         NOT NULL REFERENCES sales (id),
    shift_id       BIGINT REFERENCES shifts (id),
    refund_id      BIGINT UNIQUE REFERENCES refunds (id),
    tx_type        VARCHAR(30)    NOT NULL,
    payment_method VARCHAR(20)    NOT NULL,
    amount         NUMERIC(14, 2) NOT NULL,
    staff_username VARCHAR(80)    NOT NULL REFERENCES store_users (username),
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CHECK ((tx_type = 'SALE_IN' AND amount > 0 AND refund_id IS NULL) OR
           (tx_type = 'REFUND_OUT' AND amount < 0 AND refund_id IS NOT NULL))
);
CREATE UNIQUE INDEX one_sale_income ON payment_transactions (sale_id) WHERE tx_type='SALE_IN';
CREATE INDEX idx_transactions_shift ON payment_transactions (shift_id);
-- Preserve existing receipts without modifying their original records.
INSERT INTO payment_transactions(sale_id, shift_id, tx_type, payment_method, amount, staff_username, created_at)
SELECT id, shift_id, 'SALE_IN', payment_method, total, staff_username, COALESCE(paid_at, created_at)
FROM sales
WHERE status IN ('PAID', 'REFUNDED');
INSERT INTO refunds(sale_id, shift_id, staff_username, amount, reason, status, decided_by, created_at, decided_at)
SELECT id,
       shift_id,
       staff_username,
       total,
       'Historical refund before V2',
       'APPROVED',
       'MIGRATION',
       created_at,
       created_at
FROM sales
WHERE status = 'REFUNDED';
INSERT INTO payment_transactions(sale_id, shift_id, refund_id, tx_type, payment_method, amount, staff_username,
                                 created_at)
SELECT r.sale_id,
       r.shift_id,
       r.id,
       'REFUND_OUT',
       s.payment_method,
       -r.amount,
       r.staff_username,
       r.created_at
FROM refunds r
         JOIN sales s ON s.id = r.sale_id;
UPDATE shifts sh
SET expected_cash=(SELECT coalesce(sum(amount), 0)
                   FROM payment_transactions p
                   WHERE p.shift_id = sh.id AND p.payment_method = 'CASH');
CREATE TABLE risk_alerts
(
    id             BIGSERIAL PRIMARY KEY,
    rule_code      VARCHAR(50)   NOT NULL,
    severity       VARCHAR(20)   NOT NULL,
    status         VARCHAR(20)   NOT NULL DEFAULT 'OPEN',
    staff_username VARCHAR(80)   NOT NULL REFERENCES store_users (username),
    sale_id        BIGINT REFERENCES sales (id),
    shift_id       BIGINT REFERENCES shifts (id),
    refund_id      BIGINT REFERENCES refunds (id),
    amount         NUMERIC(14, 2),
    detail         VARCHAR(1000) NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    resolved_at    TIMESTAMPTZ,
    resolved_by    VARCHAR(80)
);
CREATE INDEX idx_alerts_status ON risk_alerts (status);
CREATE TABLE audit_logs
(
    id          BIGSERIAL PRIMARY KEY,
    actor       VARCHAR(80)   NOT NULL,
    action      VARCHAR(80)   NOT NULL,
    entity_type VARCHAR(50)   NOT NULL,
    entity_id   BIGINT,
    detail      VARCHAR(1000) NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);
CREATE FUNCTION reject_immutable_change() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN RAISE
EXCEPTION 'Append-only records cannot be updated or deleted';
END; $$;
CREATE TRIGGER payment_transactions_immutable
    BEFORE UPDATE OR
DELETE
OR TRUNCATE ON payment_transactions
 FOR EACH STATEMENT EXECUTE FUNCTION reject_immutable_change();
CREATE TRIGGER audit_logs_immutable
    BEFORE UPDATE OR
DELETE
OR TRUNCATE ON audit_logs
 FOR EACH STATEMENT EXECUTE FUNCTION reject_immutable_change();
