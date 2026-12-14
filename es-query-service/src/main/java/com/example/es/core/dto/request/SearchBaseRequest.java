package com.example.es.core.dto.request;

import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOptions;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregation;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.search.FieldCollapse;
import co.elastic.clients.elasticsearch.core.search.HighlightField;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 面向 Elasticsearch 客户端的查询请求（base 层内部 DTO）。
 * <p>
 * 字段均为官方客户端类型或其直接映射，不对外暴露给业务端；
 * 业务请求 {@code SearchRequestDto} 由 {@code SearchBaseRequestMapper} 转换为本对象。
 */
public class SearchBaseRequest {

    /** 索引名，支持别名与通配符 */
    public String index;

    /** 已构建好的官方 Query；null 表示 match_all */
    public Query query;

    public Integer from;
    public Integer size;

    /** 排序（官方 SortOptions，已含字段与方向） */
    public final List<SortOptions> sorts = new ArrayList<>();

    /** search_after 游标 */
    public List<FieldValue> searchAfter;

    public String timeout;
    public boolean trackTotalHits = true;
    public String preference;
    public String routing;
    public List<String> includes;
    public List<String> excludes;
    public Map<String, HighlightField> highlight;
    public FieldCollapse collapse;

    /** 聚合：聚合名 -> 官方 Aggregation */
    public Map<String, Aggregation> aggs;

    public SearchBaseRequest() {
    }

    public SearchBaseRequest(String index) {
        this.index = index;
    }

    public SearchBaseRequest index(String index) {
        this.index = index;
        return this;
    }

    public SearchBaseRequest query(Query query) {
        this.query = query;
        return this;
    }

    public SearchBaseRequest from(Integer from) {
        this.from = from;
        return this;
    }

    public SearchBaseRequest size(Integer size) {
        this.size = size;
        return this;
    }

    public SearchBaseRequest page(int pageNo, int pageSize) {
        this.from = Math.max(0, (pageNo - 1) * pageSize);
        this.size = pageSize;
        return this;
    }

    public SearchBaseRequest sortAsc(String field) {
        return sort(field, SortOrder.Asc);
    }

    public SearchBaseRequest sortDesc(String field) {
        return sort(field, SortOrder.Desc);
    }

    private SearchBaseRequest sort(String field, SortOrder order) {
        sorts.add(SortOptions.of(so -> so.field(f -> f.field(field).order(order))));
        return this;
    }
}
