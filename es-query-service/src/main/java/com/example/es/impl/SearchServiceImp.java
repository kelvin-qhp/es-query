package com.example.es.impl;

import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;
import com.example.es.core.dto.respond.AggResult;
import com.example.es.core.dto.respond.SearchBaseResponse;
import com.example.es.core.service.SearchBaseService;
import com.example.es.dto.Aggregation;
import com.example.es.dto.SearchRequestDto;
import com.example.es.dto.SearchResponseDto;
import com.example.es.service.SearchService;
import com.example.es.util.SearchBaseRequestMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 面向业务端的 SearchService 实现：只做业务 DTO <-> base 请求/响应的转换与委托，
 * 实际 ES 交互全部交给 {@link SearchBaseService}。
 */
@Service
public class SearchServiceImp implements SearchService {

    @Autowired
    private SearchBaseService searchBaseService;

    @Override
    public <T> List<T> search(SearchRequestDto dto, Class<T> clazz) {
        return searchBaseService.search(SearchBaseRequestMapper.toBase(dto), clazz).documents;
    }

    @Override
    public SearchResponseDto search(SearchRequestDto dto) {
        SearchBaseResponse<Map<String, Object>> response =
                searchBaseService.search(SearchBaseRequestMapper.toBase(dto));
        SearchResponseDto result = new SearchResponseDto();
        AggResult aggResult = response.aggregations;
        if (aggResult != null && !aggResult.raw().isEmpty()) {
            result.aggregations = toAggregations(aggResult.raw());
            return result;
        }
        result.total = (int) response.total;
        result.hits.addAll(response.documents);
        return result;
    }

    // ==================== 聚合结果转换（base -> 业务 DTO） ====================

    /** Aggregate 树 -> 与客户端解耦的聚合结果（只保留桶 key 及数据，支持多级） */
    private Map<String, Aggregation> toAggregations(Map<String, Aggregate> raw) {
        Map<String, Aggregation> result = new LinkedHashMap<>();
        AggResult parsed = new AggResult(raw);
        raw.forEach((name, aggregate) -> {
            Aggregation aggregation = new Aggregation();
            aggregation.name = name;
            if (isBucket(aggregate)) {
                for (AggResult.Bucket b : parsed.buckets(name)) {
                    aggregation.buckets.add(toBucket(b));
                }
            } else {
                // 指标类聚合没有桶：整体作为一个 key=聚合名的数据项
                Aggregation.Bucket bucket = new Aggregation.Bucket();
                bucket.key = name;
                bucket.data.put("value", toBusinessValue(AggResult.read(aggregate)));
                aggregation.buckets.add(bucket);
            }
            result.put(name, aggregation);
        });
        return result;
    }

    /** 递归转换桶：标量子聚合进 data，桶子聚合进 subAggs */
    private Aggregation.Bucket toBucket(AggResult.Bucket src) {
        Aggregation.Bucket bucket = new Aggregation.Bucket();
        bucket.key = src.key;
        bucket.docCount = src.docCount;
        src.subAggs.forEach((name, value) -> {
            List<AggResult.Bucket> nested = asBucketList(value);
            if (nested == null) {
                bucket.data.put(name, toBusinessValue(value));
            } else {
                List<Aggregation.Bucket> sub = new ArrayList<>(nested.size());
                nested.forEach(nb -> sub.add(toBucket(nb)));
                bucket.subAggs.put(name, sub);
            }
        });
        return bucket;
    }

    /** 子聚合值为桶列表时返回之；指标值或非桶列表返回 null */
    @SuppressWarnings("unchecked")
    private static List<AggResult.Bucket> asBucketList(Object value) {
        if (!(value instanceof List<?> list)) {
            return null;
        }
        if (!list.isEmpty() && !(list.get(0) instanceof AggResult.Bucket)) {
            return null;
        }
        return (List<AggResult.Bucket>) list;
    }

    /** base 层标量指标 -> 业务层纯 Java 值（避免业务侧拿到 base 层类型） */
    private static Object toBusinessValue(Object value) {
        if (value instanceof AggResult.Stats s) {
            Map<String, Object> stats = new LinkedHashMap<>();
            stats.put("count", s.count);
            stats.put("min", s.min);
            stats.put("max", s.max);
            stats.put("avg", s.avg);
            stats.put("sum", s.sum);
            return stats;
        }
        return value;
    }

    private static boolean isBucket(Aggregate agg) {
        return agg.isSterms() || agg.isLterms() || agg.isDterms()
                || agg.isDateHistogram() || agg.isHistogram()
                || agg.isRange() || agg.isDateRange()
                || agg.isComposite() || agg.isFilter()
                || agg.isNested() || agg.isGlobal() || agg.isReverseNested();
    }
}
