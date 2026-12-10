package com.storeops.replenishment.assistant;

import com.storeops.replenishment.stock.StockRecords.Suggestion;
import com.storeops.replenishment.stock.StockService;
import java.util.List;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("agent & !order")
class AssistantService {

    private static final int MAX_TOOL_ROUNDS = 4;
    private static final String INSTRUCTIONS = """
            你是门店补货助手，用中文回答店长。当问题涉及销量、库存、到货或补货量时，先调用对应工具。
            数字、日期和单号以工具结果为准。不要自行推算补货量或承诺已经建单。
            当记录显示停售缺货时，说明当天销量可能低估需求。预计到货日不能替代实际收货记录。
            有效销量不足时建议店长补齐数据。回答只涉及本次请求明确选择的商品和规划天数。
            """;

    private final ChatModel model;
    private final ToolCallingManager toolCalling;
    private final StockService stock;

    AssistantService(ChatModel model, ToolCallingManager toolCalling, StockService stock) {
        this.model = model;
        this.toolCalling = toolCalling;
        this.stock = stock;
    }

    Reply answer(long skuId, int days, String question) {
        ReplenishmentTools tools = new ReplenishmentTools(stock.suggestion(skuId, days));
        String answer;
        try {
            answer = askModel(question, tools);
        } catch (TransientAiException | NonTransientAiException | RestClientException | ToolExecutionException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "模型暂时不可用，请通过补货建议接口查询");
        }

        List<String> calledTools = tools.invokedTools();
        if (calledTools.isEmpty() || answer == null || answer.isBlank()) {
            answer = "当前没有生成带业务依据的回答，请明确要查询的销量、到货时间或补货量。";
        }
        return new Reply(answer, calledTools, tools.reportedSuggestion());
    }

    private String askModel(String question, ReplenishmentTools tools) {
        var options = ToolCallingChatOptions.builder()
                .toolCallbacks(ToolCallbacks.from(tools))
                .internalToolExecutionEnabled(false)
                .build();
        Prompt prompt = new Prompt(List.of(new SystemMessage(INSTRUCTIONS), new UserMessage(question)), options);
        ChatResponse response = model.call(prompt);
        for (int round = 0; round < MAX_TOOL_ROUNDS && response.hasToolCalls(); round++) {
            var toolResult = toolCalling.executeToolCalls(prompt, response);
            prompt = new Prompt(toolResult.conversationHistory(), options);
            response = model.call(prompt);
        }
        if (response.hasToolCalls() || response.getResult() == null) {
            return null;
        }
        return response.getResult().getOutput().getText();
    }

    record Reply(String answer, List<String> calledTools, Suggestion suggestion) { }
}
