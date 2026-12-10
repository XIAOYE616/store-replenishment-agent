package com.storeops.replenishment.order;

import com.storeops.replenishment.stock.StockRecords.Suggestion;
import java.time.LocalDateTime;

final class OrderRecords {

    private OrderRecords() { }

    enum Status {
        DRAFT, CONFIRMED
    }

    record Row(String id, long skuId, int horizonDays, Status status, String snapshot,
               String snapshotHash, Long confirmedQuantity, String confirmedBy,
               LocalDateTime createdAt, LocalDateTime confirmedAt) { }

    record View(String id, Status status, Suggestion suggestion, Long confirmedQuantity,
                String confirmedBy, LocalDateTime createdAt, LocalDateTime confirmedAt) { }

    record Summary(String id, long skuId, String skuName, Status status, Long confirmedQuantity,
                   String confirmedBy, LocalDateTime createdAt) { }

    enum DispatchStatus {
        NOT_REQUESTED, PENDING, READY
    }

    record WarehouseStatus(DispatchStatus status, DispatchMapper.Task task) { }
}
