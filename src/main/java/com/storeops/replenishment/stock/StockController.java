package com.storeops.replenishment.stock;

import org.springframework.context.annotation.Profile;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.storeops.replenishment.stock.StockRecords.*;

@RestController
@Profile("!order")
@RequestMapping("/api/skus")
class StockController {

    private final StockService stock;
    private final StockSuggestionCache cache;

    StockController(StockService stock, StockSuggestionCache cache) {
        this.stock = stock;
        this.cache = cache;
    }

    @GetMapping
    List<Sku> listSkus() {
        return stock.listSkus();
    }

    @GetMapping("/{skuId}/replenishment-suggestion")
    Suggestion suggestion(@PathVariable @Positive long skuId,
                          @RequestParam(defaultValue = "2") @Min(1) @Max(30) int days) {
        return cache.suggestion(skuId, days);
    }
}
