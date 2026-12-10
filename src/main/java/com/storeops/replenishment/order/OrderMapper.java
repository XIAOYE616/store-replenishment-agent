package com.storeops.replenishment.order;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import static com.storeops.replenishment.order.OrderRecords.Row;
import static com.storeops.replenishment.order.OrderRecords.Summary;

@Mapper
interface OrderMapper {

    String ORDER_COLUMNS = """
            SELECT id, sku_id, horizon_days, status, snapshot, snapshot_hash, confirmed_quantity,
                   confirmed_by, created_at, confirmed_at
            FROM replenishment_order WHERE id = #{id}
            """;

    @Select(ORDER_COLUMNS)
    Row find(String id);

    @Select("""
            SELECT o.id, o.sku_id, JSON_UNQUOTE(JSON_EXTRACT(o.snapshot, '$.sku.name')) AS sku_name,
                   o.status, o.confirmed_quantity, o.confirmed_by, o.created_at
            FROM replenishment_order o
            ORDER BY o.created_at DESC, o.id DESC
            LIMIT 100
            """)
    List<Summary> recent();

    @Select(ORDER_COLUMNS + " FOR UPDATE")
    Row lock(String id);

    @Insert("""
            INSERT INTO replenishment_order (id, sku_id, horizon_days, status, snapshot, snapshot_hash, created_at)
            VALUES (#{id}, #{skuId}, #{horizonDays}, 'DRAFT', #{snapshot}, #{snapshotHash}, #{createdAt})
            """)
    void insertDraft(String id, long skuId, int horizonDays, String snapshot,
                     String snapshotHash, LocalDateTime createdAt);

    @Update("""
            UPDATE replenishment_order
            SET status = 'CONFIRMED', confirmed_quantity = #{quantity},
                confirmed_by = #{confirmedBy}, confirmed_at = #{confirmedAt}
            WHERE id = #{id}
            """)
    void confirm(String id, long quantity, String confirmedBy, LocalDateTime confirmedAt);
}
