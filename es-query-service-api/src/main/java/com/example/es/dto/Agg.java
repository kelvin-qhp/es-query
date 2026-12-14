package com.example.es.dto;

import java.io.Serializable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 聚合规格（fluent，业务端可用，不依赖 Elasticsearch 客户端类型）。
 * <p>
 * 真正转换为官方 {@code Aggregation} 的工作由 es-query-service 的聚合构建器完成。
 *
 * <pre>
 * Agg terms = Agg.terms("by_brand", "brand").size(20).orderCountDesc()
 *         .sub(Agg.avg("avg_price", "price"), Agg.topHits("samples", 3));
 * Agg trend = Agg.dateHistogram("trend", "create_time", "day", "yyyy-MM-dd")
 *         .sub(Agg.cardinality("uv", "user_id"));
 * </pre>
 */
public class Agg implements Serializable {

    private static final long serialVersionUID = 1L;

    public enum AggType {
        TERMS, FILTER, RANGE, DATE_RANGE, DATE_HISTOGRAM, HISTOGRAM, NESTED, COMP,
        AVG, SUM, MIN, MAX, VALUE_COUNT, CARDINALITY, STATS, EXTENDED_STATS, PERCENTILES, TOP_HITS
    }

    public final String name;
    public final AggType type;
    public String field;
    public Integer size;
    /** 日期直方图间隔：日历单位如 "day"/"1d"，或固定间隔如 "30m"（见 {@link #fixedInterval}） */
    public String interval;
    /** true 表示 interval 是 fixed_interval（如 "30m"、"2h"），false 表示 calendar_interval */
    public boolean fixedInterval;
    public String format;
    public boolean countDesc;
    /** filter 桶的过滤条件 */
    public Condition filterCondition;
    public String path;
    public final List<Agg> subs = new ArrayList<>();
    public final List<RangeSpec> ranges = new ArrayList<>();
    public final List<DateRangeSpec> dateRanges = new ArrayList<>();
    public final List<Map<String, CompositeSource>> compSources = new ArrayList<>();
    public Map<String, ?> after;
    /** 原生聚合 JSON 兜底 */
    public String rawJson;

    public Agg(String name, AggType type) {
        this.name = name;
        this.type = type;
    }

    // ---------- 静态工厂 ----------

    public static Agg terms(String name, String field) {
        return new Agg(name, AggType.TERMS).field(field);
    }

    public static Agg avg(String name, String field) {
        return new Agg(name, AggType.AVG).field(field);
    }

    public static Agg sum(String name, String field) {
        return new Agg(name, AggType.SUM).field(field);
    }

    public static Agg min(String name, String field) {
        return new Agg(name, AggType.MIN).field(field);
    }

    public static Agg max(String name, String field) {
        return new Agg(name, AggType.MAX).field(field);
    }

    public static Agg valueCount(String name, String field) {
        return new Agg(name, AggType.VALUE_COUNT).field(field);
    }

    /** 近似去重计数 */
    public static Agg cardinality(String name, String field) {
        return new Agg(name, AggType.CARDINALITY).field(field);
    }

    public static Agg stats(String name, String field) {
        return new Agg(name, AggType.STATS).field(field);
    }

    public static Agg extendedStats(String name, String field) {
        return new Agg(name, AggType.EXTENDED_STATS).field(field);
    }

    public static Agg percentiles(String name, String field) {
        return new Agg(name, AggType.PERCENTILES).field(field);
    }

    /** 数值直方图 */
    public static Agg histogram(String name, String field, double interval) {
        Agg a = new Agg(name, AggType.HISTOGRAM).field(field);
        a.interval = String.valueOf(interval);
        return a;
    }

    /** 日历日期直方图，calendarInterval 如 "day"、"1d"、"month" */
    public static Agg dateHistogram(String name, String field, String calendarInterval, String format) {
        Agg a = new Agg(name, AggType.DATE_HISTOGRAM).field(field);
        a.interval = calendarInterval;
        a.format = format;
        return a;
    }

    /** 固定间隔日期直方图，interval 如 "30m"、"2h" */
    public static Agg dateHistogramFixed(String name, String field, String interval, String format) {
        Agg a = new Agg(name, AggType.DATE_HISTOGRAM).field(field);
        a.interval = interval;
        a.fixedInterval = true;
        a.format = format;
        return a;
    }

    /** 数值区间聚合：按升序切分点生成 [e0,e1) ... [last,+) */
    public static Agg range(String name, String field, double... ascendingEdges) {
        Agg a = new Agg(name, AggType.RANGE).field(field);
        for (int i = 0; i < ascendingEdges.length - 1; i++) {
            a.ranges.add(RangeSpec.contains(ascendingEdges[i], ascendingEdges[i + 1]));
        }
        a.ranges.add(RangeSpec.gte(ascendingEdges[ascendingEdges.length - 1]));
        return a;
    }

    /** 自定义数值区间：key -> [from, to)（to 缺省表示 +∞） */
    public static Agg range(String name, String field, Map<String, double[]> rangesByKey) {
        Agg a = new Agg(name, AggType.RANGE).field(field);
        rangesByKey.forEach((k, v) -> a.ranges.add(v.length >= 2
                ? RangeSpec.keyed(k, v[0], v[1])
                : RangeSpec.keyed(k, v[0], null)));
        return a;
    }

    /** 日期区间：key -> [from, to)（表达式如 "now-7d"、"2026-01-01"） */
    public static Agg dateRange(String name, String field, String format, Map<String, String[]> rangesByKey) {
        Agg a = new Agg(name, AggType.DATE_RANGE).field(field);
        a.format = format;
        rangesByKey.forEach((k, v) -> a.dateRanges.add(new DateRangeSpec(
                k,
                v.length > 0 ? v[0] : null,
                v.length > 1 ? v[1] : null)));
        return a;
    }

    /** filter 桶：只统计命中该条件的文档 */
    public static Agg filter(String name, Condition condition, Agg... subs) {
        Agg a = new Agg(name, AggType.FILTER);
        a.filterCondition = condition;
        a.sub(subs);
        return a;
    }

    /** nested 聚合，path 为 nested 字段路径 */
    public static Agg nested(String name, String path) {
        Agg a = new Agg(name, AggType.NESTED);
        a.path = path;
        return a;
    }

    /** 命中样本 */
    public static Agg topHits(String name, int size) {
        return new Agg(name, AggType.TOP_HITS).size(size);
    }

    /** composite 游标分页聚合；after 传上一页末桶的 afterKey */
    public static Agg composite(String name, Map<String, CompositeSource> sources, Map<String, ?> after) {
        Agg a = new Agg(name, AggType.COMP);
        a.compSources.add(new LinkedHashMap<>(sources));
        a.after = after;
        return a;
    }

    public static Map<String, CompositeSource> sources(String name, CompositeSource source) {
        Map<String, CompositeSource> m = new LinkedHashMap<>();
        m.put(name, source);
        return m;
    }

    public static CompositeSource termsSource(String field) {
        return CompositeSource.terms(field);
    }

    public static CompositeSource histSource(String field, double interval) {
        return CompositeSource.histogram(field, interval);
    }

    /** 原生聚合 JSON 兜底 */
    public static Agg raw(String name, String aggJson) {
        Agg a = new Agg(name, AggType.TERMS);
        a.rawJson = aggJson;
        return a;
    }

    // ---------- 链式参数 ----------

    public Agg field(String field) {
        this.field = field;
        return this;
    }

    public Agg size(Integer size) {
        this.size = size;
        return this;
    }

    public Agg orderCountDesc() {
        this.countDesc = true;
        return this;
    }

    public Agg sub(Agg... subAggs) {
        this.subs.addAll(Arrays.asList(subAggs));
        return this;
    }

    /** composite 续传游标（返回副本，不修改原对象） */
    public Agg withAfter(Map<String, ?> afterKey) {
        Agg copy = new Agg(name, type);
        copy.field = field;
        copy.size = size;
        copy.interval = interval;
        copy.fixedInterval = fixedInterval;
        copy.format = format;
        copy.countDesc = countDesc;
        copy.filterCondition = filterCondition;
        copy.path = path;
        copy.subs.addAll(subs);
        copy.ranges.addAll(ranges);
        copy.dateRanges.addAll(dateRanges);
        copy.compSources.addAll(compSources);
        copy.rawJson = rawJson;
        copy.after = afterKey;
        return copy;
    }

    // ---------- 纯数据规格 ----------

    /** 数值区间边界（from 含，to 不含） */
    public static class RangeSpec implements Serializable {

        private static final long serialVersionUID = 1L;
        public final String key;
        public final Double from;
        public final Double to;

        public RangeSpec(String key, Double from, Double to) {
            this.key = key;
            this.from = from;
            this.to = to;
        }

        static RangeSpec contains(double from, double to) {
            return new RangeSpec(null, from, to);
        }

        static RangeSpec gte(double from) {
            return new RangeSpec(null, from, null);
        }

        static RangeSpec keyed(String key, double from, Double to) {
            return new RangeSpec(key, from, to);
        }
    }

    /** 日期区间边界（from 含，to 不含；表达式如 "now-7d"） */
    public static class DateRangeSpec implements Serializable {

        private static final long serialVersionUID = 1L;
        public final String key;
        public final String from;
        public final String to;

        public DateRangeSpec(String key, String from, String to) {
            this.key = key;
            this.from = from;
            this.to = to;
        }
    }

    /** composite 聚合的单个维度来源 */
    public static class CompositeSource implements Serializable {

        private static final long serialVersionUID = 1L;
        public enum Kind {
            TERMS, HISTOGRAM
        }

        public final Kind kind;
        public final String field;
        public final Double interval;

        private CompositeSource(Kind kind, String field, Double interval) {
            this.kind = kind;
            this.field = field;
            this.interval = interval;
        }

        public static CompositeSource terms(String field) {
            return new CompositeSource(Kind.TERMS, field, null);
        }

        public static CompositeSource histogram(String field, double interval) {
            return new CompositeSource(Kind.HISTOGRAM, field, interval);
        }
    }
}
