package com.storeops.replenishment.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import static com.storeops.replenishment.order.OrderRecords.View;
import static com.storeops.replenishment.order.OrderRecords.Summary;
import static com.storeops.replenishment.order.OrderRecords.WarehouseStatus;

@RestController
@Profile("!stock")
@RequestMapping("/api/replenishments")
class OrderController {

    private final OrderService orders;

    OrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    List<Summary> recent() {
        return orders.recent();
    }

    @PostMapping("/drafts")
    @ResponseStatus(HttpStatus.CREATED)
    View createDraft(@Valid @RequestBody DraftRequest request) {
        int days = request.days() == null ? 2 : request.days();
        return orders.createDraft(request.skuId(), days);
    }

    @GetMapping("/{id}")
    View find(@PathVariable UUID id) {
        return orders.find(id);
    }

    @GetMapping("/{id}/warehouse-task")
    WarehouseStatus warehouseTask(@PathVariable UUID id) {
        return orders.warehouseTask(id);
    }

    @PostMapping("/{id}/confirm")
    View confirm(@PathVariable UUID id, @Valid @RequestBody ConfirmRequest request) {
        return orders.confirm(id, request.quantity(), request.confirmedBy());
    }

    record DraftRequest(@NotNull @Positive Long skuId, @Min(1) @Max(30) Integer days) { }

    record ConfirmRequest(@NotNull @Positive Long quantity, @NotBlank @Size(max = 80) String confirmedBy) { }

}
