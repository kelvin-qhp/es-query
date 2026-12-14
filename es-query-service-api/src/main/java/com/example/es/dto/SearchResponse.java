package com.example.es.dto;

import java.io.Serializable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@code search()} 的精简返回对象（不依赖 Elasticsearch 客户端类型）：
 * <ul>
 *   <li>普通查询：填充 {@link #hits}（_source 列表）与 {@link #total}</li>
 *   <li>带聚合：只填充 {@link #aggregations}，此时 hits/total 为空</li>
 * </ul>
 */
public class SearchResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 命中总数；聚合查询时固定为 0 */
    public int total;

    /** 普通查询的文档 _source 列表 */
    public List<Map<String, Object>> hits = new ArrayList<>();

    /** 聚合结果：聚合名 -> 桶 key 及数据；无聚合时为 null */
    public Map<String, Aggregation> aggregations;

    public boolean hasAggregations() {
        return aggregations != null && !aggregations.isEmpty();
    }

    public boolean isEmpty() {
        return hits.isEmpty() && !hasAggregations();
    }

    @Override
    public String toString() {
        return "SearchResponse{total=" + total + ", hits=" + hits.size()
                + ", aggregations=" + (aggregations == null ? 0 : aggregations.size()) + '}';
    }
}
