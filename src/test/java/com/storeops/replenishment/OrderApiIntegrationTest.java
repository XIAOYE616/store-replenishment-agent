package com.storeops.replenishment;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("demo")
@Import(FixedStoreClock.class)
@EnabledIfEnvironmentVariable(named = "RUN_MYSQL_TESTS", matches = "true")
class OrderApiIntegrationTest {

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private JdbcTemplate db;

    @Test
    void usesDemoStockAndValidatesRequests() {
        long skuId = demoSkuId();
        var response = http.getForEntity("/api/skus/" + skuId + "/replenishment-suggestion?days=2", JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().path("suggestedQuantity").asLong()).isEqualTo(11);
        assertThat(response.getBody().path("projection").get(0).path("projectedClosingStock").asLong())
                .isEqualTo(-3);

        assertThat(http.getForEntity("/api/skus/" + skuId + "/replenishment-suggestion?days=0",
                JsonNode.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(http.postForEntity("/api/assistant/chat", Map.of("skuId", skuId, "question", "为什么缺货"),
                JsonNode.class).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(http.getForObject("/api/assistant/status", JsonNode.class).path("enabled").asBoolean()).isFalse();
    }

    @Test
    void concurrentConfirmationReturnsTheSameOrderAndFirstQuantity() throws Exception {
        String draft = createDraft(demoSkuId());

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> confirm(draft, 12));
            var second = executor.submit(() -> confirm(draft, 15));
            var firstResult = first.get(15, TimeUnit.SECONDS);
            var secondResult = second.get(15, TimeUnit.SECONDS);

            assertThat(firstResult.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(secondResult.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(firstResult.getBody().path("confirmedQuantity").asLong()).isIn(12L, 15L);
            assertThat(secondResult.getBody()).isEqualTo(firstResult.getBody());
            assertThat(firstResult.getBody().path("id").asText()).isEqualTo(draft);
        }
        assertThat(db.queryForObject("SELECT COUNT(*) FROM replenishment_order WHERE id = ?",
                Integer.class, draft)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM replenishment_outbox WHERE order_id = ?",
                Integer.class, draft)).isEqualTo(1);
        assertThat(http.getForObject("/api/replenishments/" + draft + "/warehouse-task", JsonNode.class)
                .path("status").asText()).isEqualTo("PENDING");
        JsonNode orders = http.getForObject("/api/replenishments", JsonNode.class);
        assertThat(orders).anySatisfy(order -> {
            assertThat(order.path("id").asText()).isEqualTo(draft);
            assertThat(order.path("skuName").asText()).isEqualTo("草莓 250 克");
            assertThat(order.path("status").asText()).isEqualTo("CONFIRMED");
        });
    }

    @Test
    void changedStockRejectsAnOutdatedDraft() {
        long skuId = demoSkuId();
        String draft = createDraft(skuId);
        db.update("UPDATE inventory SET available_quantity = 15 WHERE sku_id = ?", skuId);

        try {
            var response = confirm(draft, 12);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(response.getBody().path("currentSuggestion").path("suggestedQuantity").asLong())
                    .isEqualTo(5);
            assertThat(db.queryForObject("SELECT status FROM replenishment_order WHERE id = ?",
                    String.class, draft)).isEqualTo("DRAFT");
        } finally {
            db.update("UPDATE inventory SET available_quantity = 9 WHERE sku_id = ?", skuId);
        }
    }

    private long demoSkuId() {
        return db.queryForObject("SELECT id FROM sku WHERE code = 'STRAWBERRY-250G'", Long.class);
    }

    private String createDraft(long skuId) {
        var response = http.postForEntity("/api/replenishments/drafts", Map.of("skuId", skuId), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody().path("id").asText();
    }

    private ResponseEntity<JsonNode> confirm(String draft, long quantity) {
        return http.postForEntity("/api/replenishments/" + draft + "/confirm",
                Map.of("quantity", quantity, "confirmedBy", "店长"), JsonNode.class);
    }
}
