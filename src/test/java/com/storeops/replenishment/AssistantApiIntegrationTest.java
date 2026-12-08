package com.storeops.replenishment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"demo", "agent"})
@Import(FixedStoreClock.class)
@EnabledIfEnvironmentVariable(named = "RUN_MYSQL_TESTS", matches = "true")
class AssistantApiIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AtomicBoolean TOOL_REGISTERED = new AtomicBoolean();
    private static final AtomicBoolean EVIDENCE_RECEIVED = new AtomicBoolean();
    private static final AtomicInteger LOOP_REQUESTS = new AtomicInteger();
    private static HttpServer model;

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private JdbcTemplate db;

    @DynamicPropertySource
    static void modelProperties(DynamicPropertyRegistry properties) throws IOException {
        model = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        model.createContext("/compatible-mode/v1/chat/completions", AssistantApiIntegrationTest::serveModel);
        model.start();
        properties.add("spring.ai.openai.base-url", () ->
                "http://127.0.0.1:" + model.getAddress().getPort() + "/compatible-mode/v1");
        properties.add("spring.ai.openai.api-key", () -> "local-test-key");
    }

    @AfterAll
    static void stopModel() {
        if (model != null) {
            model.stop(0);
        }
    }

    @Test
    void executesAJavaToolAndSendsMySqlEvidenceBackToTheModel() {
        long skuId = db.queryForObject("SELECT id FROM sku WHERE code = 'STRAWBERRY-250G'", Long.class);
        var response = http.postForEntity("/api/assistant/chat",
                Map.of("skuId", skuId, "days", 2, "question", "草莓为什么建议补货？"), JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().path("calledTools").get(0).asText()).isEqualTo("calculateReplenishment");
        assertThat(response.getBody().path("suggestion").path("suggestedQuantity").asLong()).isEqualTo(11);
        assertThat(TOOL_REGISTERED.get()).isTrue();
        assertThat(EVIDENCE_RECEIVED.get()).isTrue();
    }

    @Test
    void stopsWhenTheModelKeepsRequestingTools() {
        long skuId = db.queryForObject("SELECT id FROM sku WHERE code = 'STRAWBERRY-250G'", Long.class);
        var response = http.postForEntity("/api/assistant/chat",
                Map.of("skuId", skuId, "question", "检查工具调用上限"), JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().path("suggestion").path("suggestedQuantity").asLong()).isEqualTo(11);
        assertThat(response.getBody().path("answer").asText()).contains("没有生成");
        assertThat(LOOP_REQUESTS.get()).isEqualTo(5);
    }

    private static void serveModel(HttpExchange exchange) {
        try (exchange) {
            JsonNode request = JSON.readTree(exchange.getRequestBody());
            JsonNode toolResult = null;
            boolean keepCalling = false;
            for (JsonNode message : request.path("messages")) {
                if (message.path("role").asText().equals("user")) {
                    keepCalling = message.path("content").asText().contains("检查工具调用上限");
                }
                if (message.path("role").asText().equals("tool")) {
                    toolResult = JSON.readTree(message.path("content").asText());
                    break;
                }
            }

            var message = JSON.createObjectNode().put("role", "assistant");
            String reason;
            if (keepCalling) {
                LOOP_REQUESTS.incrementAndGet();
            }
            if (toolResult == null || keepCalling) {
                for (JsonNode tool : request.path("tools")) {
                    if (tool.path("function").path("name").asText().equals("calculateReplenishment")) {
                        TOOL_REGISTERED.set(true);
                    }
                }
                message.putNull("content");
                var tool = message.putArray("tool_calls").addObject();
                tool.put("id", "replenishment-tool-" + LOOP_REQUESTS.get()).put("type", "function");
                tool.putObject("function").put("name", "calculateReplenishment").put("arguments", "{}");
                reason = "tool_calls";
            } else {
                EVIDENCE_RECEIVED.set(toolResult.path("suggestedQuantity").asLong() == 11);
                message.put("content", "根据库存和两天内的到货量，建议补货 11 盒。");
                reason = "stop";
            }

            var body = JSON.createObjectNode().put("id", "model-test").put("object", "chat.completion")
                    .put("created", 1).put("model", "qwen-plus");
            var choice = body.putArray("choices").addObject().put("index", 0).put("finish_reason", reason);
            choice.set("message", message);
            body.putObject("usage").put("prompt_tokens", 10).put("completion_tokens", 10).put("total_tokens", 20);
            byte[] bytes = JSON.writeValueAsBytes(body);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
