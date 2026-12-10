package com.storeops.replenishment.stock;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.storeops.replenishment.stock.StockRecords.Suggestion;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile("!order")
class StockSuggestionCache {

    private static final Duration TTL = Duration.ofSeconds(30);
    private static final Logger LOGGER = LoggerFactory.getLogger(StockSuggestionCache.class);

    private final boolean enabled;
    private final StringRedisTemplate redis;
    private final StockService stock;
    private final ObjectMapper json;
    private final Clock clock;

    StockSuggestionCache(@Value("${app.stock.cache-enabled:false}") boolean enabled, StringRedisTemplate redis,
                         StockService stock, ObjectMapper json, Clock clock) {
        this.enabled = enabled;
        this.redis = redis;
        this.stock = stock;
        this.json = json;
        this.clock = clock;
    }

    Suggestion suggestion(long skuId, int days) {
        if (!enabled) {
            return stock.suggestion(skuId, days);
        }

        String key = "replenishment:suggestion:v1:" + LocalDate.now(clock) + ":" + skuId + ":" + days;
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                return json.readValue(cached, Suggestion.class);
            }
        } catch (DataAccessException | JsonProcessingException exception) {
            LOGGER.debug("Unable to read suggestion cache", exception);
        }

        Suggestion fresh = stock.suggestion(skuId, days);
        try {
            redis.opsForValue().set(key, json.writeValueAsString(fresh), TTL);
        } catch (DataAccessException | JsonProcessingException exception) {
            LOGGER.debug("Unable to write suggestion cache", exception);
        }
        return fresh;
    }
}
