package com.storeops.replenishment.order;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.storeops.replenishment.stock.StockRecords.Suggestion;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.server.ResponseStatusException;

import static com.storeops.replenishment.order.OrderRecords.*;

@Service
@Profile("!stock")
class OrderService {

    private final OrderMapper mapper;
    private final DispatchMapper dispatch;
    private final OrderStock stock;
    private final ObjectMapper json;
    private final Clock clock;

    OrderService(OrderMapper mapper, DispatchMapper dispatch, OrderStock stock, ObjectMapper json, Clock clock) {
        this.mapper = mapper;
        this.dispatch = dispatch;
        this.stock = stock;
        this.json = json;
        this.clock = clock;
    }

    @Transactional
    public View createDraft(long skuId, int days) {
        Suggestion suggestion = stock.freshSuggestion(skuId, days);
        if (suggestion.suggestedQuantity() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "有效销量不足，请先补齐销量记录");
        }

        String id = UUID.randomUUID().toString();
        String snapshot = serialize(suggestion);
        mapper.insertDraft(id, skuId, days, snapshot, fingerprint(snapshot), LocalDateTime.now(clock));
        return view(mapper.find(id));
    }

    @Transactional(readOnly = true)
    public View find(UUID id) {
        return view(requireOrder(mapper.find(id.toString())));
    }

    @Transactional(readOnly = true)
    public List<Summary> recent() {
        return mapper.recent();
    }

    @Transactional
    public View confirm(UUID id, long quantity, String confirmedBy) {
        Row row = requireOrder(mapper.lock(id.toString()));
        if (row.status() == Status.CONFIRMED) {
            return view(row);
        }

        Suggestion current = stock.freshSuggestion(row.skuId(), row.horizonDays());
        if (!row.snapshotHash().equals(fingerprint(serialize(current)))) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                    "补货依据已变化，请复核最新建议后创建新草稿");
            problem.setProperty("currentSuggestion", current);
            throw new ErrorResponseException(HttpStatus.CONFLICT, problem, null);
        }

        mapper.confirm(row.id(), quantity, confirmedBy.strip(), LocalDateTime.now(clock));
        dispatch.stage(row.id(), row.skuId(), quantity);
        return view(mapper.find(row.id()));
    }

    @Transactional(readOnly = true)
    public WarehouseStatus warehouseTask(UUID id) {
        Row row = requireOrder(mapper.find(id.toString()));
        var task = dispatch.task(row.id());
        if (task != null) {
            return new WarehouseStatus(DispatchStatus.READY, task);
        }
        var status = dispatch.wasStaged(row.id()) ? DispatchStatus.PENDING : DispatchStatus.NOT_REQUESTED;
        return new WarehouseStatus(status, null);
    }

    private Row requireOrder(Row row) {
        if (row == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "补货单不存在");
        }
        return row;
    }

    private View view(Row row) {
        try {
            return new View(row.id(), row.status(), json.readValue(row.snapshot(), Suggestion.class),
                    row.confirmedQuantity(), row.confirmedBy(), row.createdAt(), row.confirmedAt());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("无法读取补货依据", exception);
        }
    }

    private String serialize(Suggestion suggestion) {
        try {
            return json.writeValueAsString(suggestion);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("无法保存补货依据", exception);
        }
    }

    private String fingerprint(String snapshot) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(snapshot.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("运行环境缺少 SHA-256", exception);
        }
    }
}
