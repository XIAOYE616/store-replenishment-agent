package com.storeops.replenishment.order;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
interface DispatchMapper {

    @Insert("""
            INSERT INTO replenishment_outbox (order_id, sku_id, quantity)
            VALUES (#{orderId}, #{skuId}, #{quantity})
            """)
    void stage(String orderId, long skuId, long quantity);

    @Select("""
            SELECT event_id, order_id, sku_id, quantity
            FROM replenishment_outbox
            WHERE sent_at IS NULL
            ORDER BY event_id
            LIMIT 20
            """)
    List<Event> pending();

    @Update("""
            UPDATE replenishment_outbox SET sent_at = #{sentAt}
            WHERE event_id = #{eventId} AND sent_at IS NULL
            """)
    void markSent(long eventId, LocalDateTime sentAt);

    @Select("SELECT EXISTS(SELECT 1 FROM replenishment_outbox WHERE order_id = #{orderId})")
    boolean wasStaged(String orderId);

    @Insert("""
            INSERT INTO warehouse_task (order_id, sku_id, quantity, created_at)
            VALUES (#{orderId}, #{skuId}, #{quantity}, #{createdAt})
            ON DUPLICATE KEY UPDATE order_id = VALUES(order_id)
            """)
    void recordTask(String orderId, long skuId, long quantity, LocalDateTime createdAt);

    @Select("""
            SELECT order_id, sku_id, quantity, created_at FROM warehouse_task WHERE order_id = #{orderId}
            """)
    Task task(String orderId);

    record Event(long eventId, String orderId, long skuId, long quantity) { }

    record Task(String orderId, long skuId, long quantity, LocalDateTime createdAt) { }
}
