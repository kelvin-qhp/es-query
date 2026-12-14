package com.example.es.util;

import co.elastic.clients.elasticsearch._types.FieldValue;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Java 值 -> Elasticsearch FieldValue 的转换工具（ES base 层专用）。
 */
public final class FieldValues {

    private FieldValues() {
    }

    /** 按类型路由：bool/整型/浮点/字符串；已是 FieldValue 则原样返回 */
    public static FieldValue toFieldValue(Object v) {
        if (v instanceof FieldValue fv) {
            return fv;
        }
        if (v == null) {
            return FieldValue.of((String) null);
        }
        if (v instanceof Boolean b) {
            return FieldValue.of(b);
        }
        if (v instanceof Integer || v instanceof Long || v instanceof Short || v instanceof Byte) {
            return FieldValue.of(((Number) v).longValue());
        }
        if (v instanceof Number n) {
            return FieldValue.of(n.doubleValue());
        }
        return FieldValue.of(v.toString());
    }

    public static List<FieldValue> toFieldValues(Collection<?> values) {
        return values.stream().map(FieldValues::toFieldValue).collect(Collectors.toList());
    }
}
