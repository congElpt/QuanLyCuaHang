CREATE TABLE store_users
(
    id            BIGSERIAL PRIMARY KEY,
    username      VARCHAR(80)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    full_name     VARCHAR(160) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
CREATE TABLE products
(
    id                  BIGSERIAL PRIMARY KEY,
    sku                 VARCHAR(50)    NOT NULL UNIQUE,
    barcode             VARCHAR(80) UNIQUE,
    name                VARCHAR(180)   NOT NULL,
    category            VARCHAR(100)   NOT NULL,
    unit                VARCHAR(30)    NOT NULL,
    price               NUMERIC(14, 2) NOT NULL CHECK (price >= 0),
    stock_quantity      NUMERIC(12, 3) NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    low_stock_threshold NUMERIC(12, 3) NOT NULL DEFAULT 5 CHECK (low_stock_threshold >= 0),
    active              BOOLEAN        NOT NULL DEFAULT TRUE,
    updated_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_products_name ON products (name);
CREATE TABLE sales
(
    id                      BIGSERIAL PRIMARY KEY,
    code                    VARCHAR(50)    NOT NULL UNIQUE,
    staff_username          VARCHAR(80)    NOT NULL REFERENCES store_users (username),
    subtotal                NUMERIC(14, 2) NOT NULL,
    discount                NUMERIC(14, 2) NOT NULL DEFAULT 0,
    total                   NUMERIC(14, 2) NOT NULL,
    payment_method          VARCHAR(20)    NOT NULL,
    status                  VARCHAR(20)    NOT NULL,
    payment_reference       VARCHAR(80) UNIQUE,
    provider_transaction_id VARCHAR(100) UNIQUE,
    created_at              TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    paid_at                 TIMESTAMPTZ
);
CREATE INDEX idx_sales_created_at ON sales (created_at DESC);
CREATE INDEX idx_sales_status ON sales (status);
CREATE TABLE sale_items
(
    id           BIGSERIAL PRIMARY KEY,
    sale_id      BIGINT         NOT NULL REFERENCES sales (id),
    product_id   BIGINT         NOT NULL REFERENCES products (id),
    product_name VARCHAR(180)   NOT NULL,
    unit         VARCHAR(30)    NOT NULL,
    quantity     NUMERIC(12, 3) NOT NULL CHECK (quantity > 0),
    unit_price   NUMERIC(14, 2) NOT NULL,
    line_total   NUMERIC(14, 2) NOT NULL
);
CREATE TABLE cash_movements
(
    id             BIGSERIAL PRIMARY KEY,
    reference      VARCHAR(80)    NOT NULL UNIQUE,
    direction      VARCHAR(10)    NOT NULL,
    movement_type  VARCHAR(30)    NOT NULL,
    amount         NUMERIC(14, 2) NOT NULL CHECK (amount > 0),
    description    VARCHAR(500)   NOT NULL,
    staff_username VARCHAR(80)    NOT NULL REFERENCES store_users (username),
    sale_id        BIGINT REFERENCES sales (id),
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_cash_movements_created_at ON cash_movements (created_at DESC);
