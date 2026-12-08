CREATE TABLE sku (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    safety_stock INT NOT NULL CHECK (safety_stock >= 0)
);

CREATE TABLE inventory (
    sku_id BIGINT NOT NULL PRIMARY KEY,
    available_quantity INT NOT NULL CHECK (available_quantity >= 0),
    FOREIGN KEY (sku_id) REFERENCES sku(id)
);

CREATE TABLE sales_daily (
    sku_id BIGINT NOT NULL,
    sales_date DATE NOT NULL,
    units_sold INT NOT NULL CHECK (units_sold >= 0),
    stockout_at TIME,
    PRIMARY KEY (sku_id, sales_date),
    FOREIGN KEY (sku_id) REFERENCES sku(id)
);

CREATE TABLE inbound_shipment (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    sku_id BIGINT NOT NULL,
    reference VARCHAR(40) NOT NULL UNIQUE,
    expected_date DATE NOT NULL,
    quantity INT NOT NULL CHECK (quantity > 0),
    status VARCHAR(16) NOT NULL CHECK (status IN ('IN_TRANSIT', 'RECEIVED', 'CANCELLED')),
    FOREIGN KEY (sku_id) REFERENCES sku(id),
    INDEX idx_inbound_sku_status_date (sku_id, status, expected_date)
);
