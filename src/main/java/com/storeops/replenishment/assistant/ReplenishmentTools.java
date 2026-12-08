package com.storeops.replenishment.assistant;

import com.storeops.replenishment.stock.StockRecords.DailySale;
import com.storeops.replenishment.stock.StockRecords.Inbound;
import com.storeops.replenishment.stock.StockRecords.Suggestion;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.ai.tool.annotation.Tool;

public class ReplenishmentTools {

    private final Suggestion stockData;
    private final Set<String> invoked = new LinkedHashSet<>();

    ReplenishmentTools(Suggestion stockData) {
        this.stockData = stockData;
    }

    @Tool(description = "查询当前商品过去十四天的销量与缺货时间，解释早售罄和低销量")
    public List<DailySale> getSalesHistory() {
        invoked.add("getSalesHistory");
        return stockData.sales();
    }

    @Tool(description = "查询当前商品的现货、安全库存、各批在途数量和预计到货日期")
    public InventoryEvidence getInventoryAndInbound() {
        invoked.add("getInventoryAndInbound");
        return new InventoryEvidence(stockData.asOf(), stockData.horizonDays(), stockData.sku().availableQuantity(),
                stockData.sku().safetyStock(), stockData.inbound());
    }

    @Tool(description = "获取 Java 计算的补货建议与逐日库存预测，回答补多少、何时可能缺货以及计算依据")
    public Suggestion calculateReplenishment() {
        invoked.add("calculateReplenishment");
        return stockData;
    }

    List<String> invokedTools() {
        return List.copyOf(invoked);
    }

    Suggestion reportedSuggestion() {
        return invoked.contains("calculateReplenishment") ? stockData : null;
    }

    public record InventoryEvidence(LocalDate asOf, int horizonDays, int availableQuantity,
                                    int safetyStock, List<Inbound> inbound) { }
}
