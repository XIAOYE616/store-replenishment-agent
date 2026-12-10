package com.storeops.replenishment.order;

import com.storeops.replenishment.stock.StockRecords.Suggestion;
import com.storeops.replenishment.stock.StockService;
import java.time.Duration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
@Profile("!stock")
class OrderStock {

    private final StockService local;
    private final RestClient remote;

    OrderStock(ObjectProvider<StockService> localStock, RestClient.Builder builder,
               @Value("${app.stock.service-url:http://127.0.0.1:8087}") String serviceUrl) {
        local = localStock.getIfAvailable();
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        remote = builder.baseUrl(serviceUrl).requestFactory(factory).build();
    }

    Suggestion freshSuggestion(long skuId, int days) {
        if (local != null) {
            return local.suggestion(skuId, days);
        }
        try {
            var suggestion = remote.get().uri("/internal/stock/{id}/suggestion?days={days}", skuId, days)
                    .retrieve().body(Suggestion.class);
            if (suggestion != null) {
                return suggestion;
            }
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "商品规格不存在");
            }
            if (exception.getStatusCode().value() == 409) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "商品尚无库存记录");
            }
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "库存服务暂时不可用，请稍后重试");
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "库存服务暂时不可用，请稍后重试");
    }
}
