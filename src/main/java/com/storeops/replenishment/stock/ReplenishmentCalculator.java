package com.storeops.replenishment.stock;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.storeops.replenishment.stock.StockRecords.*;

final class ReplenishmentCalculator {

    private static final int MIN_SALES_DAYS = 3;

    Suggestion calculate(Sku sku, LocalDate asOf, int days, List<DailySale> sales, List<Inbound> inbound) {
        List<DailySale> validSales = sales.stream().filter(day -> day.stockoutAt() == null).toList();
        Map<LocalDate, Long> arrivals = new HashMap<>();
        LocalDate lastDay = asOf.plusDays(days - 1L);
        for (Inbound shipment : inbound) {
            if (!shipment.expectedDate().isBefore(asOf) && !shipment.expectedDate().isAfter(lastDay)) {
                arrivals.merge(shipment.expectedDate(), (long) shipment.quantity(), Long::sum);
            }
        }
        long inboundTotal = arrivals.values().stream().mapToLong(Long::longValue).sum();
        if (validSales.size() < MIN_SALES_DAYS) {
            return new Suggestion(sku, asOf, days, Status.INSUFFICIENT_SALES, validSales.size(), null,
                    inboundTotal, null, null, sales, inbound, List.of());
        }

        long totalSales = validSales.stream().mapToLong(DailySale::unitsSold).sum();
        long stock = sku.availableQuantity();
        long unitsForecastSoFar = 0;
        LocalDate firstStockout = null;
        List<Projection> projection = new ArrayList<>();
        for (int day = 1; day <= days; day++) {
            LocalDate date = asOf.plusDays(day - 1L);
            long cumulativeDemand = Math.ceilDiv(totalSales * day, validSales.size());
            long demandToday = cumulativeDemand - unitsForecastSoFar;
            long arrivingToday = arrivals.getOrDefault(date, 0L);
            stock += arrivingToday - demandToday;
            if (stock < 0 && firstStockout == null) {
                firstStockout = date;
            }
            projection.add(new Projection(date, demandToday, arrivingToday, stock));
            unitsForecastSoFar = cumulativeDemand;
        }

        long suggested = Math.max(0, unitsForecastSoFar + sku.safetyStock() - sku.availableQuantity() - inboundTotal);
        return new Suggestion(sku, asOf, days, Status.READY, validSales.size(), unitsForecastSoFar,
                inboundTotal, suggested, firstStockout, sales, inbound, List.copyOf(projection));
    }
}
