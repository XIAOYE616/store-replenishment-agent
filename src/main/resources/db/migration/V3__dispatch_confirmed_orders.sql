CREATE TABLE replenishment_outbox (
    event_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id CHAR(36) NOT NULL UNIQUE,
    sku_id BIGINT NOT NULL,
    quantity BIGINT NOT NULL CHECK (quantity > 0),
    sent_at DATETIME(6),
    INDEX idx_outbox_pending (sent_at, event_id)
);

CREATE TABLE warehouse_task (
    order_id CHAR(36) PRIMARY KEY,
    sku_id BIGINT NOT NULL,
    quantity BIGINT NOT NULL CHECK (quantity > 0),
    created_at DATETIME(6) NOT NULL
);
