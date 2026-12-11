package com.example.es.dto;

import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@code search()} 的精简返回对象：
 * <ul>
 *   <li>普通查询：填充 {@link #hits}（_source 列表）与 {@link #total}</li>
 *   <li>带聚合：只填充 {@link #aggregations}，此时 hits/total 为空</li>
 * </ul>
 */
public class SearchResponseDto {

    /** 命中总数；聚合查询时固定为 0 */
    public int total;

    /** 普通查询的文档 _source 列表 */
    public List<Map<String, Object>> hits = new ArrayList<>();

    /** 聚合结果；无聚合时为 null */
    public Map<String, Aggregate> aggregations;

    public boolean hasAggregations() {
        return aggregations != null && !aggregations.isEmpty();
    }

    public boolean isEmpty() {
        return hits.isEmpty() && !hasAggregations();
    }

    @Override
    public String toString() {
        return "SearchResponseDto{total=" + total + ", hits=" + hits.size()
                + ", aggregations=" + (aggregations == null ? 0 : aggregations.size()) + '}';
    }
}
