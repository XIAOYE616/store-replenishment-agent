package com.storeops.replenishment;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("demo")
class DemoData implements ApplicationRunner {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    DemoData(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        int inserted = jdbc.update("""
                INSERT INTO sku (code, name, safety_stock) VALUES ('STRAWBERRY-250G', '草莓 250 克', 6)
                ON DUPLICATE KEY UPDATE id = LAST_INSERT_ID(id)
                """);
        if (inserted == 0 || jdbc.queryForObject("""
                SELECT COUNT(*) FROM inventory i JOIN sku s ON s.id = i.sku_id WHERE s.code = 'STRAWBERRY-250G'
                """, Integer.class) > 0) {
            return;
        }

        long skuId = jdbc.queryForObject("SELECT id FROM sku WHERE code = 'STRAWBERRY-250G'", Long.class);
        LocalDate today = LocalDate.now(clock);
        jdbc.update("INSERT INTO inventory (sku_id, available_quantity) VALUES (?, 9)", skuId);

        jdbc.update("""
                INSERT INTO sales_daily (sku_id, sales_date, units_sold, stockout_at) VALUES (?, ?, 4, ?)
                """, skuId, today.minusDays(1), LocalTime.of(14, 0));
        for (int daysAgo = 2; daysAgo <= 6; daysAgo++) {
            jdbc.update("""
                    INSERT INTO sales_daily (sku_id, sales_date, units_sold) VALUES (?, ?, 12)
                    """, skuId, today.minusDays(daysAgo));
        }

        jdbc.update("""
                INSERT INTO inbound_shipment (sku_id, reference, expected_date, quantity, status)
                VALUES (?, 'DEMO-IN-01', ?, 10, 'IN_TRANSIT'),
                       (?, 'DEMO-IN-02', ?, 20, 'IN_TRANSIT')
                """, skuId, today.plusDays(1), skuId, today.plusDays(7));
    }
}
