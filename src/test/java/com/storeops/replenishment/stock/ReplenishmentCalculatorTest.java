package com.storeops.replenishment.stock;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.storeops.replenishment.stock.StockRecords.*;
import static org.assertj.core.api.Assertions.assertThat;

class ReplenishmentCalculatorTest {

    private final LocalDate today = LocalDate.of(2026, 12, 8);
    private final Sku sku = new Sku(1, "STRAWBERRY-250G", "草莓 250 克", 6, 9);
    private final ReplenishmentCalculator calculator = new ReplenishmentCalculator();

    @Test
    void excludesSoldOutDaysAndCountsOnlyArrivalsInHorizon() {
        List<DailySale> sales = List.of(normalSale(4, 12), normalSale(3, 12), normalSale(2, 12),
                new DailySale(today.minusDays(1), 4, LocalTime.of(14, 0)));
        List<Inbound> inbound = List.of(new Inbound("OVERDUE", today.minusDays(1), 100),
                new Inbound("TOMORROW", today.plusDays(1), 10), new Inbound("LATE", today.plusDays(2), 20));

        Suggestion suggestion = calculator.calculate(sku, today, 2, sales, inbound);

        assertThat(suggestion.validSalesDays()).isEqualTo(3);
        assertThat(suggestion.expectedDemand()).isEqualTo(24);
        assertThat(suggestion.inboundWithinHorizon()).isEqualTo(10);
        assertThat(suggestion.suggestedQuantity()).isEqualTo(11);
        assertThat(suggestion.firstStockoutDate()).isEqualTo(today);
    }

    @Test
    void waitsForEvidenceWhenFewerThanThreeValidDaysExist() {
        Suggestion suggestion = calculator.calculate(sku, today, 2,
                List.of(normalSale(1, 12), normalSale(2, 12)), List.of());

        assertThat(suggestion.status()).isEqualTo(Status.INSUFFICIENT_SALES);
        assertThat(suggestion.suggestedQuantity()).isNull();
        assertThat(suggestion.projection()).isEmpty();
    }

    @Test
    void roundsCumulativeDemandAndKeepsSuggestionNonnegative() {
        Suggestion suggestion = calculator.calculate(sku, today, 2,
                List.of(normalSale(1, 0), normalSale(2, 1), normalSale(3, 1)), List.of());

        assertThat(suggestion.expectedDemand()).isEqualTo(2);
        assertThat(suggestion.suggestedQuantity()).isZero();
        assertThat(suggestion.firstStockoutDate()).isNull();
    }

    private DailySale normalSale(int daysAgo, int quantity) {
        return new DailySale(today.minusDays(daysAgo), quantity, null);
    }
}
