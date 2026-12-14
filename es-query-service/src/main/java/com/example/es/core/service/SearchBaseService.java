package com.example.es.core.service;

import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.search.Hit;
import com.example.es.core.dto.request.SearchBaseRequest;
import com.example.es.core.dto.respond.AggResult;
import com.example.es.core.dto.respond.SearchBaseResponse;
import com.example.es.dto.Agg;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 面向 Elasticsearch 客户端的查询/聚合基础服务。
 * <p>
 * 只负责把 {@link SearchBaseRequest} 转成官方请求并执行、解析响应；不关心业务语义。
 * 业务端通过 {@code SearchService} 间接使用。
 */
public interface SearchBaseService {

    // ==================== 查询 ====================

    /** 执行查询，返回完整 base 结果（含 total/游标/highlight/聚合） */
    <T> SearchBaseResponse<T> search(SearchBaseRequest request, Class<T> clazz);

    /** 执行查询（文档为 Map），供业务层 search(dto) 使用 */
    SearchBaseResponse<Map<String, Object>> search(SearchBaseRequest request);

    /** 只取总数（trackTotalHits 由请求控制） */
    long count(SearchBaseRequest request);

    /**
     * 遍历全部命中（search_after 模式），每批交给 consumer，避免一次性载入内存。
     * 需要请求中存在确定性排序（实现会自动补 _shard_doc）。
     */
    <T> long searchAll(SearchBaseRequest request, int batch, Class<T> clazz, Consumer<List<T>> consumer);

    // ==================== 聚合 ====================

    /** 纯聚合查询（size=0），返回解析后的聚合结果 */
    AggResult aggregate(SearchBaseRequest request);

    /** composite 聚合游标遍历：每轮把桶交给 handler，afterKey 自动续传，直到取空 */
    void compositeEach(SearchBaseRequest request, Agg compositeAgg, Consumer<AggResult.Bucket> handler);

    /** 原生 SearchRequest 逃生舱 */
    <T> List<Hit<T>> raw(SearchRequest request, Class<T> clazz);
}
