package com.example.es.util;

import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;
import com.example.es.core.dto.respond.AggResult;
import com.example.es.dto.Aggregation;
import com.example.es.dto.SearchResponse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * base 层响应 -> 业务响应 DTO 的转换工具。
 * <p>
 * 业务实现类只依赖本工具产出的纯 Java 结构，不直接接触 ES/base 层类型。
 */
public final class SearchRespondUtil {

    private SearchRespondUtil() {
    }

    /** Aggregate 树 -> 与客户端解耦的聚合结果（只保留桶 key 及数据，支持多级） */
    public static Map<String, Aggregation> toAggregations(Map<String, Aggregate> raw) {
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

    /** base 层聚合结果 -> 业务响应对象（只填充 aggregations，hits/total 为空） */
    public static SearchResponse toAggResponse(AggResult aggResult) {
        SearchResponse result = new SearchResponse();
        if (aggResult != null && !aggResult.getAggregations().isEmpty()) {
            result.aggregations = toAggregations(aggResult.getAggregations());
        }
        return result;
    }

    /** 递归转换桶：标量子聚合进 data，桶子聚合进 subAggs */
    private static Aggregation.Bucket toBucket(AggResult.Bucket src) {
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
