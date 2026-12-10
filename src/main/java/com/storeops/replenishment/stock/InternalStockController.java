package com.storeops.replenishment.stock;

import com.storeops.replenishment.stock.StockRecords.Suggestion;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("stock")
class InternalStockController {

    private final StockService stock;

    InternalStockController(StockService stock) {
        this.stock = stock;
    }

    @GetMapping("/internal/stock/{skuId}/suggestion")
    Suggestion freshSuggestion(@PathVariable @Positive long skuId, @RequestParam @Min(1) @Max(30) int days) {
        return stock.suggestion(skuId, days);
    }
}
