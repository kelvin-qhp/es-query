package com.example.es.util;

import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregation;
import co.elastic.clients.elasticsearch._types.aggregations.AggregationRange;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregation.Builder;
import co.elastic.clients.elasticsearch._types.aggregations.CalendarInterval;
import co.elastic.clients.elasticsearch._types.aggregations.CompositeAggregationSource;
import co.elastic.clients.elasticsearch._types.aggregations.DateRangeExpression;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.util.NamedValue;
import com.example.es.dto.Agg;
import com.example.es.exception.EsException;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 业务层聚合规格 {@link Agg} -> 官方 {@code Aggregation}（ES java client 9.x）。
 * 只被 core/base 与业务实现类使用。
 */
public final class AggregationBuilder {

    private AggregationBuilder() {
    }

    /** name -> Aggregation，便于放入 SearchRequest.aggregations */
    public static Map<String, Aggregation> buildMap(List<Agg> aggs) {
        Map<String, Aggregation> aggMap = new LinkedHashMap<>();
        aggs.forEach(a -> aggMap.put(a.name, toAggregation(a)));
        return aggMap;
    }

    public static Aggregation toAggregation(Agg agg) {
        if (agg.rawJson != null) {
            return Aggregation.of(a -> a.withJson(new StringReader(agg.rawJson)));
        }
        Map<String, Aggregation> subMap = new LinkedHashMap<>();
        agg.subs.forEach(s -> subMap.put(s.name, toAggregation(s)));
        return Aggregation.of(a -> {
            apply(a, agg);
            if (!subMap.isEmpty()) {
                a.aggregations(subMap);
            }
            return a;
        });
    }

    private static void apply(Builder a, Agg agg) {
        switch (agg.type) {
            case TERMS -> a.terms(t -> {
                t.field(agg.field);
                if (agg.size != null) {
                    t.size(agg.size);
                }
                if (agg.countDesc) {
                    t.order(NamedValue.of("_count", SortOrder.Desc));
                }
                return t;
            });
            case AVG -> a.avg(m -> m.field(agg.field));
            case SUM -> a.sum(m -> m.field(agg.field));
            case MIN -> a.min(m -> m.field(agg.field));
            case MAX -> a.max(m -> m.field(agg.field));
            case VALUE_COUNT -> a.valueCount(m -> m.field(agg.field));
            case CARDINALITY -> a.cardinality(m -> m.field(agg.field));
            case STATS -> a.stats(m -> m.field(agg.field));
            case EXTENDED_STATS -> a.extendedStats(m -> m.field(agg.field));
            case PERCENTILES -> a.percentiles(m -> m.field(agg.field));
            case HISTOGRAM -> a.histogram(h -> {
                h.field(agg.field);
                if (agg.interval != null) {
                    h.interval(Double.parseDouble(agg.interval));
                }
                return h;
            });
            case DATE_HISTOGRAM -> a.dateHistogram(dh -> {
                dh.field(agg.field);
                if (agg.interval != null) {
                    if (agg.fixedInterval) {
                        dh.fixedInterval(f -> f.time(agg.interval));
                    } else {
                        dh.calendarInterval(calendarInterval(agg.interval));
                    }
                }
                if (agg.format != null) {
                    dh.format(agg.format);
                }
                return dh;
            });
            case RANGE -> {
                List<AggregationRange> ranges = agg.ranges.stream()
                        .map(spec -> AggregationRange.of(b -> {
                            if (spec.key != null) {
                                b.key(spec.key);
                            }
                            if (spec.from != null) {
                                b.from(spec.from);
                            }
                            if (spec.to != null) {
                                b.to(spec.to);
                            }
                            return b;
                        }))
                        .toList();
                a.range(r -> r.field(agg.field).ranges(ranges));
            }
            case DATE_RANGE -> {
                List<DateRangeExpression> dateRanges = agg.dateRanges.stream()
                        .map(spec -> DateRangeExpression.of(b -> {
                            if (spec.key != null) {
                                b.key(spec.key);
                            }
                            if (spec.from != null) {
                                b.from(f -> f.expr(spec.from));
                            }
                            if (spec.to != null) {
                                b.to(f -> f.expr(spec.to));
                            }
                            return b;
                        }))
                        .toList();
                a.dateRange(dr -> {
                    dr.field(agg.field).ranges(dateRanges);
                    if (agg.format != null) {
                        dr.format(agg.format);
                    }
                    return dr;
                });
            }
            case FILTER -> a.filter(QueryBuilderUtil.build(agg.filterCondition));
            case NESTED -> a.nested(n -> n.path(agg.path));
            case TOP_HITS -> a.topHits(th -> th.size(agg.size == null ? 3 : agg.size));
            case COMP -> a.composite(c -> {
                c.sources(compositeSources(agg));
                if (agg.after != null) {
                    Map<String, FieldValue> fv = new LinkedHashMap<>();
                    agg.after.forEach((k, v) -> fv.put(k, FieldValues.toFieldValue(v)));
                    c.after(fv);
                }
                return c;
            });
        }
    }

    private static List<Map<String, CompositeAggregationSource>> compositeSources(Agg agg) {
        List<Map<String, CompositeAggregationSource>> sources = new ArrayList<>(agg.compSources.size());
        agg.compSources.forEach(sourceMap -> {
            Map<String, CompositeAggregationSource> converted = new LinkedHashMap<>();
            sourceMap.forEach((name, src) -> converted.put(name,
                    src.kind == Agg.CompositeSource.Kind.TERMS
                            ? CompositeAggregationSource.of(c -> c.terms(t -> t.field(src.field)))
                            : CompositeAggregationSource.of(c -> c.histogram(h -> h.field(src.field).interval(src.interval)))));
            sources.add(converted);
        });
        return sources;
    }

    /** "day"/"1d"/"month" 等 -> 官方 CalendarInterval（兼容枚举名与别名） */
    private static CalendarInterval calendarInterval(String interval) {
        for (CalendarInterval ci : CalendarInterval.values()) {
            if (ci.jsonValue().equalsIgnoreCase(interval) || ci.name().equalsIgnoreCase(interval)) {
                return ci;
            }
        }
        for (CalendarInterval ci : CalendarInterval.values()) {
            for (String alias : ci.aliases()) {
                if (alias.equalsIgnoreCase(interval)) {
                    return ci;
                }
            }
        }
        throw new EsException("非法 calendar_interval: " + interval + "，可选 day/1d/month/1M 等");
    }
}
