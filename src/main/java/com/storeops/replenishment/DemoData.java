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
@Profile("demo & !order")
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
        LocalDate today = LocalDate.now(clock);
        seedSku(today, "STRAWBERRY-250G", "草莓 250 克", 6, 9, 12, 4, LocalTime.of(14, 0), 10, 20);
        seedSku(today, "BLUEBERRY-125G", "蓝莓 125 克", 5, 7, 7, 7, null, 4, 0);
        seedSku(today, "MILK-950ML", "鲜牛奶 950 毫升", 8, 32, 8, 8, null, 0, 0);
        seedSku(today, "YOGURT-4PK", "原味酸奶 4 杯装", 5, 14, 6, 6, null, 0, 0);
    }

    private void seedSku(LocalDate today, String code, String name, int safety, int available, int normalSales,
                         int yesterdaySales, LocalTime stockoutAt, int nextDayArrival, int nextWeekArrival) {
        int inserted = jdbc.update("""
                INSERT IGNORE INTO sku (code, name, safety_stock) VALUES (?, ?, ?)
                """, code, name, safety);
        if (inserted == 0) {
            return;
        }

        long skuId = jdbc.queryForObject("SELECT id FROM sku WHERE code = ?", Long.class, code);
        jdbc.update("INSERT INTO inventory (sku_id, available_quantity) VALUES (?, ?)", skuId, available);

        jdbc.update("""
                INSERT INTO sales_daily (sku_id, sales_date, units_sold, stockout_at) VALUES (?, ?, ?, ?)
                """, skuId, today.minusDays(1), yesterdaySales, stockoutAt);
        for (int daysAgo = 2; daysAgo <= 6; daysAgo++) {
            jdbc.update("""
                    INSERT INTO sales_daily (sku_id, sales_date, units_sold) VALUES (?, ?, ?)
                    """, skuId, today.minusDays(daysAgo), normalSales);
        }

        if (nextDayArrival > 0) {
            seedArrival(skuId, code + "-D1", today.plusDays(1), nextDayArrival);
        }
        if (nextWeekArrival > 0) {
            seedArrival(skuId, code + "-D7", today.plusDays(7), nextWeekArrival);
        }
    }

    private void seedArrival(long skuId, String reference, LocalDate expectedDate, int quantity) {
        jdbc.update("""
                INSERT INTO inbound_shipment (sku_id, reference, expected_date, quantity, status)
                VALUES (?, ?, ?, ?, 'IN_TRANSIT')
                """, skuId, reference, expectedDate, quantity);
    }
}
