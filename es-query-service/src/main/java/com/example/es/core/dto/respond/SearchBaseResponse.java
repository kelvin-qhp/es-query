package com.example.es.core.dto.respond;

import java.util.ArrayList;
import java.util.List;

/**
 * 面向 Elasticsearch 客户端的查询结果（base 层内部 DTO）。
 * 业务层只取 {@link #documents} / {@link #aggregations} 等，再转换为业务响应 DTO。
 */
public class SearchBaseResponse<T> {

    public long total;
    /** 当 trackTotalHits 关闭或超过 10000 时，total 可能不精确（ES 返回 gte） */
    public boolean totalRelationGreaterThanOrEqual;

    public int from;
    public int size;
    public int page;
    public int pages;
    public boolean hasNext;
    public boolean hasPrev;

    /** 原始命中（含 id/score/highlight/collapse inner_hits 等元数据） */
    public List<HitWrapper<T>> hits = new ArrayList<>();
    /** 命中文档 _source */
    public List<T> documents = new ArrayList<>();

    /** search_after 游标（最后一条 hit 的 sort 值），传给下一次查询 */
    public List<Object> searchAfterCursor;

    public long tookMillis;

    /** 聚合结果；无聚合时为 null */
    public AggResult aggregations;

    public List<T> results() {
        return documents;
    }

    public boolean isEmpty() {
        return hits.isEmpty();
    }

    @Override
    public String toString() {
        return "SearchBaseResponse{total=" + total + ", page=" + page + ", size=" + size
                + ", hits=" + hits.size() + ", hasNext=" + hasNext + '}';
    }
}
