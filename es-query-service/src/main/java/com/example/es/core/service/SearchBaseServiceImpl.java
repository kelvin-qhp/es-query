package com.example.es.core.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregation;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.CountRequest;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.elasticsearch.core.search.TotalHitsRelation;
import com.example.es.core.dto.request.SearchBaseRequest;
import com.example.es.core.dto.respond.AggResult;
import com.example.es.core.dto.respond.HitWrapper;
import com.example.es.core.dto.respond.SearchBaseResponse;
import com.example.es.dto.Agg;
import com.example.es.exception.EsException;
import com.example.es.util.AggregationBuilder;
import com.example.es.util.FieldValues;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * SearchBaseService 默认实现：直接与 ElasticsearchClient 交互，负责请求拼装与响应解析。
 */
@Service
public class SearchBaseServiceImpl implements SearchBaseService {

    private static final Logger log = LoggerFactory.getLogger(SearchBaseServiceImpl.class);

    @Autowired
    private ElasticsearchClient client;

    // ==================== 查询 ====================

    @Override
    public <T> SearchBaseResponse<T> search(SearchBaseRequest request, Class<T> clazz) {
        long start = System.currentTimeMillis();
        try {
            SearchResponse<T> resp = client.search(toSearchRequest(request, request.aggs, request.size), clazz);
            return toResponse(resp, request, System.currentTimeMillis() - start);
        } catch (IOException e) {
            throw new EsException("查询失败 index=" + request.index, e);
        }
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public SearchBaseResponse<Map<String, Object>> search(SearchBaseRequest request) {
        long start = System.currentTimeMillis();
        try {
            SearchResponse<Map> resp = client.search(toSearchRequest(request, request.aggs, request.size), Map.class);
            return (SearchBaseResponse) toResponse(resp, request, System.currentTimeMillis() - start);
        } catch (IOException e) {
            throw new EsException("查询失败 index=" + request.index, e);
        }
    }

    @Override
    public long count(SearchBaseRequest request) {
        try {
            Query query = request.query == null ? Query.of(q -> q.matchAll(m -> m)) : request.query;
            CountRequest req = CountRequest.of(c -> c.index(request.index).query(query));
            return client.count(req).count();
        } catch (IOException e) {
            throw new EsException("count 失败 index=" + request.index, e);
        }
    }

    @Override
    public <T> long searchAll(SearchBaseRequest request, int batch, Class<T> clazz, Consumer<List<T>> consumer) {
        if (request.sorts.isEmpty()) {
            // search_after 必须有确定性排序，补 _shard_doc 保证稳定且高效
            request.sortAsc("_shard_doc");
        }
        long total = 0;
        request.from = null;
        request.size = batch;
        request.trackTotalHits = false;
        while (true) {
            SearchBaseResponse<T> page = search(request, clazz);
            if (page.hits.isEmpty()) {
                break;
            }
            consumer.accept(page.documents);
            total += page.documents.size();
            if (page.hits.size() < batch || page.searchAfterCursor == null) {
                break;
            }
            request.searchAfter = FieldValues.toFieldValues(page.searchAfterCursor);
        }
        return total;
    }

    // ==================== 聚合 ====================

    @Override
    public AggResult aggregate(SearchBaseRequest request) {
        long start = System.currentTimeMillis();
        try {
            SearchRequest req = toSearchRequest(request, request.aggs, 0);
            SearchResponse<Void> resp = client.search(req, Void.class);
            log.debug("聚合查询完成 index={} took={}ms", request.index, System.currentTimeMillis() - start);
            return new AggResult(resp.aggregations());
        } catch (IOException e) {
            throw new EsException("聚合失败 index=" + request.index, e);
        }
    }

    @Override
    public void compositeEach(SearchBaseRequest request, Agg compositeAgg, Consumer<AggResult.Bucket> handler) {
        Map<String, Object> after = null;
        while (true) {
            Agg round = compositeAgg.withAfter(after);
            request.aggs = AggregationBuilder.buildMap(List.of(round));
            AggResult result = aggregate(request);
            List<AggResult.Bucket> buckets = result.buckets(compositeAgg.name);
            if (buckets.isEmpty()) {
                return;
            }
            buckets.forEach(handler);
            after = result.afterKey(compositeAgg.name);
        }
    }

    @Override
    public <T> List<Hit<T>> raw(SearchRequest request, Class<T> clazz) {
        try {
            return client.search(request, clazz).hits().hits();
        } catch (IOException e) {
            throw new EsException("原生查询失败", e);
        }
    }

    // ==================== 内部 ====================

    /** SearchBaseRequest -> 官方 SearchRequest（size 可覆盖，聚合场景传 0） */
    public SearchRequest toSearchRequest(SearchBaseRequest request, Map<String, Aggregation> aggs, Integer size) {
        Query query = request.query == null ? Query.of(q -> q.matchAll(m -> m)) : request.query;
        return SearchRequest.of(s -> {
            s.index(request.index);
            s.query(query);
            if (size != null) {
                s.size(size);
            }
            if (request.from != null) {
                s.from(request.from);
            }
            if (request.timeout != null) {
                s.timeout(request.timeout);
            }
            s.trackTotalHits(t -> t.enabled(request.trackTotalHits));
            if (!request.sorts.isEmpty()) {
                s.sort(request.sorts);
            }
            if (request.searchAfter != null && !request.searchAfter.isEmpty()) {
                s.searchAfter(request.searchAfter);
            }
            if (request.includes != null || request.excludes != null) {
                s.source(src -> src.filter(f -> {
                    if (request.includes != null) {
                        f.includes(request.includes);
                    }
                    if (request.excludes != null) {
                        f.excludes(request.excludes);
                    }
                    return f;
                }));
            }
            if (request.highlight != null && !request.highlight.isEmpty()) {
                s.highlight(h -> h.fields(request.highlight));
            }
            if (request.collapse != null) {
                s.collapse(request.collapse);
            }
            if (request.preference != null) {
                s.preference(request.preference);
            }
            if (request.routing != null && !request.routing.isBlank()) {
                s.routing(request.routing);
            }
            if (aggs != null && !aggs.isEmpty()) {
                s.aggregations(aggs);
            }
            return s;
        });
    }

    private <T> SearchBaseResponse<T> toResponse(SearchResponse<T> resp, SearchBaseRequest request, long took) {
        SearchBaseResponse<T> result = new SearchBaseResponse<>();
        result.tookMillis = took;
        var hits = resp.hits();
        result.total = hits.total() == null ? 0 : hits.total().value();
        result.totalRelationGreaterThanOrEqual = hits.total() != null
                && hits.total().relation() == TotalHitsRelation.Gte;
        int size = request.size == null ? 10 : request.size;
        int from = request.from == null ? 0 : request.from;
        result.size = size;
        result.from = from;
        result.page = size == 0 ? 1 : from / size + 1;
        result.pages = size == 0 ? 0 : (int) Math.ceil((double) result.total / size);
        for (Hit<T> hit : hits.hits()) {
            HitWrapper<T> w = HitWrapper.from(hit);
            result.hits.add(w);
            if (w.source() != null) {
                result.documents.add(w.source());
            }
        }
        result.hasNext = result.totalRelationGreaterThanOrEqual
                || (long) from + result.hits.size() < result.total;
        result.hasPrev = from > 0;
        if (!result.hits.isEmpty()) {
            result.searchAfterCursor = result.hits.get(result.hits.size() - 1).sort();
        }
        Map<String, Aggregate> aggregations = resp.aggregations();
        if (aggregations != null && !aggregations.isEmpty()) {
            result.aggregations = new AggResult(aggregations);
        }
        return result;
    }
}
