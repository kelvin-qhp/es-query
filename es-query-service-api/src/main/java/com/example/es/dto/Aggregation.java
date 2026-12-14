package com.example.es.dto;

import java.io.Serializable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 单个聚合结果（不依赖 Elasticsearch 客户端类型）：
 * 只保留桶的 key 与对应数据，供上层直接消费。
 */
public class Aggregation implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 聚合名 */
    public String name;

    /** 桶列表：每个桶为 key + 数据；指标类聚合无桶时为空 */
    public List<Bucket> buckets = new ArrayList<>();

    /** 单个桶：key 及对应数据 */
    public static class Bucket implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 桶 key（terms / 日期 / 区间等；composite 多维 key 转字符串） */
        public String key;

        /** 该桶文档数 */
        public long docCount;

        /** 指标（标量）子聚合：名称 -> 值（avg/sum/stats 等） */
        public Map<String, Object> data = new LinkedHashMap<>();

        /** 多级桶子聚合：名称 -> 下层桶列表 */
        public Map<String, List<Bucket>> subAggs = new LinkedHashMap<>();

        @Override
        public String toString() {
            return "Bucket{key=" + key + ", docCount=" + docCount
                    + ", data=" + data + ", subAggs=" + subAggs + '}';
        }
    }

    @Override
    public String toString() {
        return "Aggregation{name=" + name + ", buckets=" + buckets + '}';
    }
}
