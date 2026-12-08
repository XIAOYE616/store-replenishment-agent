package com.storeops.replenishment.stock;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class StockRecords {

    private StockRecords() { }

    public record Sku(long id, String code, String name, int safetyStock, Integer availableQuantity) { }

    public record DailySale(LocalDate salesDate, int unitsSold, LocalTime stockoutAt) { }

    public record Inbound(String reference, LocalDate expectedDate, int quantity) { }

    public record Projection(LocalDate date, long expectedDemand, long expectedInbound,
                             long projectedClosingStock) { }

    public enum Status {
        READY, INSUFFICIENT_SALES
    }

    public record Suggestion(Sku sku, LocalDate asOf, int horizonDays, Status status,
                             int validSalesDays, Long expectedDemand, long inboundWithinHorizon,
                             Long suggestedQuantity, LocalDate firstStockoutDate,
                             List<DailySale> sales, List<Inbound> inbound, List<Projection> projection) { }
}
