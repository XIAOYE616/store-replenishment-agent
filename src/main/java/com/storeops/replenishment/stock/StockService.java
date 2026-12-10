package com.storeops.replenishment.stock;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.storeops.replenishment.stock.StockRecords.*;

@Service
@Profile("!order")
public class StockService {

    private final StockMapper mapper;
    private final Clock clock;
    private final ReplenishmentCalculator calculator = new ReplenishmentCalculator();

    StockService(StockMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Sku> listSkus() {
        return mapper.findSkus();
    }

    @Transactional(readOnly = true)
    public Suggestion suggestion(long skuId, int days) {
        Sku sku = mapper.findSku(skuId);
        if (sku == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "商品规格不存在");
        }
        if (sku.availableQuantity() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "商品尚无库存记录");
        }
        LocalDate today = LocalDate.now(clock);
        return calculator.calculate(sku, today, days,
                mapper.findSales(skuId, today.minusDays(14), today), mapper.findInbound(skuId));
    }
}
