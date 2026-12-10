package com.storeops.replenishment.assistant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("!order")
@RequestMapping("/api/assistant")
class AssistantController {

    private final ObjectProvider<AssistantService> assistants;

    AssistantController(ObjectProvider<AssistantService> assistants) {
        this.assistants = assistants;
    }

    @GetMapping("/status")
    Status status() {
        return new Status(assistants.getIfAvailable() != null);
    }

    @PostMapping("/chat")
    AssistantService.Reply chat(@Valid @RequestBody ChatRequest request) {
        AssistantService assistant = assistants.getIfAvailable();
        if (assistant == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Agent 未启用，请通过补货建议接口查询");
        }
        int days = request.days() == null ? 2 : request.days();
        return assistant.answer(request.skuId(), days, request.question());
    }

    record ChatRequest(@NotNull @Positive Long skuId, @Min(1) @Max(30) Integer days,
                       @NotBlank @Size(max = 500) String question) { }

    record Status(boolean enabled) { }
}
