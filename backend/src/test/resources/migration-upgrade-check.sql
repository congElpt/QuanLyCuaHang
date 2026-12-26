-- Run only against a test database: psql -v ON_ERROR_STOP=1 -f this-file.sql
-- All temporary schema/data changes roll back at the end.
BEGIN;
CREATE SCHEMA migration_upgrade_test;
SET LOCAL search_path TO migration_upgrade_test;
\ir ../../main/resources/db/migration/V1__pos_schema.sql
INSERT INTO store_users(username,password_hash,full_name,role) VALUES('legacy','test-only','Legacy staff','STAFF');
INSERT INTO sales(code,staff_username,subtotal,discount,total,payment_method,status,paid_at)
 VALUES('LEGACY-PAID','legacy',7000,0,7000,'CASH','PAID',now()),
       ('LEGACY-REFUNDED','legacy',2000,0,2000,'CASH','REFUNDED',now());
\ir ../../main/resources/db/migration/V2__shifts_risk_and_ledger.sql
DO $$ BEGIN
 IF (SELECT count(*) FROM sales) <> 2 THEN RAISE EXCEPTION 'Historical orders lost'; END IF;
 IF (SELECT count(*) FROM sales WHERE shift_id IS NOT NULL) <> 2 THEN RAISE EXCEPTION 'Historical shifts missing'; END IF;
 IF (SELECT count(*) FROM payment_transactions) <> 3 THEN RAISE EXCEPTION 'Historical ledger rows missing'; END IF;
 IF (SELECT sum(amount) FROM payment_transactions) <> 7000 THEN RAISE EXCEPTION 'Historical ledger totals incorrect'; END IF;
 IF (SELECT count(*) FROM refunds WHERE status='APPROVED') <> 1 THEN RAISE EXCEPTION 'Historical refund missing'; END IF;
 IF (SELECT expected_cash FROM shifts LIMIT 1) <> 7000 THEN RAISE EXCEPTION 'Historical expected cash incorrect'; END IF;
 IF (SELECT count(*) FROM shifts WHERE actual_cash IS NOT NULL) <> 0 THEN RAISE EXCEPTION 'Historical counted cash invented'; END IF;
END $$;
ROLLBACK;
