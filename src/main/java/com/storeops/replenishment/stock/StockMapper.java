package com.storeops.replenishment.stock;

import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import static com.storeops.replenishment.stock.StockRecords.*;

@Mapper
interface StockMapper {

    @Select("""
            SELECT s.id, s.code, s.name, s.safety_stock, i.available_quantity
            FROM sku s LEFT JOIN inventory i ON i.sku_id = s.id
            ORDER BY s.id
            """)
    List<Sku> findSkus();

    @Select("""
            SELECT s.id, s.code, s.name, s.safety_stock, i.available_quantity
            FROM sku s LEFT JOIN inventory i ON i.sku_id = s.id
            WHERE s.id = #{skuId}
            """)
    Sku findSku(long skuId);

    @Select("""
            SELECT sales_date, units_sold, stockout_at
            FROM sales_daily
            WHERE sku_id = #{skuId} AND sales_date >= #{fromDate} AND sales_date < #{toDate}
            ORDER BY sales_date
            """)
    List<DailySale> findSales(long skuId, LocalDate fromDate, LocalDate toDate);

    @Select("""
            SELECT reference, expected_date, quantity
            FROM inbound_shipment
            WHERE sku_id = #{skuId} AND status = 'IN_TRANSIT'
            ORDER BY expected_date, id
            """)
    List<Inbound> findInbound(long skuId);
}
