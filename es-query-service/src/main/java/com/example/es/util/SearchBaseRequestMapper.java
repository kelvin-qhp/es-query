package com.example.es.util;

import co.elastic.clients.elasticsearch._types.SortOptions;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch.core.search.FieldCollapse;
import co.elastic.clients.elasticsearch.core.search.HighlightField;
import com.example.es.core.dto.request.SearchBaseRequest;
import com.example.es.dto.SearchRequestDto;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 业务请求 {@link SearchRequestDto} -> base 层 {@link SearchBaseRequest} 的转换。
 * <p>
 * 这里集中处理官方客户端 DSL，业务实现类本身不直接接触 Query/Sort 等类型。
 */
public final class SearchBaseRequestMapper {

    private SearchBaseRequestMapper() {
    }

    public static SearchBaseRequest toBase(SearchRequestDto dto) {
        SearchBaseRequest request = new SearchBaseRequest(dto.index);
        request.query = QueryBuilderUtil.buildDto(dto);
        request.from = dto.from;
        request.size = dto.size;
        request.timeout = dto.timeout;
        request.trackTotalHits = dto.trackTotalHits;
        request.preference = dto.preference;
        request.routing = dto.routing == null || dto.routing.isEmpty() ? null : String.join(",", dto.routing);
        request.includes = dto.includes;
        request.excludes = dto.excludes;

        dto.sorts.forEach(item -> request.sorts.add(SortOptions.of(so -> so
                .field(f -> f.field(item.field)
                        .order(item.desc ? SortOrder.Desc : SortOrder.Asc)))));

        if (dto.searchAfter != null && !dto.searchAfter.isEmpty()) {
            request.searchAfter = FieldValues.toFieldValues(dto.searchAfter);
        }

        if (!dto.highlightFields.isEmpty()) {
            Map<String, HighlightField> highlight = new LinkedHashMap<>();
            dto.highlightFields.forEach(f -> highlight.put(f, HighlightField.of(h -> {
                if (dto.highlightPrefix != null) {
                    h.preTags(dto.highlightPrefix).postTags(dto.highlightSuffix);
                }
                return h;
            })));
            request.highlight = highlight;
        }

        if (dto.collapse != null) {
            request.collapse = FieldCollapse.of(c -> {
                c.field(dto.collapse.field);
                if (dto.collapse.innerHitsSize != null) {
                    c.innerHits(h -> {
                        h.name(dto.collapse.innerHitsName == null
                                        ? "collapse_inner" : dto.collapse.innerHitsName)
                                .size(dto.collapse.innerHitsSize);
                        if (dto.collapse.innerHitsIncludes != null) {
                            h.source(src -> src.filter(f -> {
                                f.includes(dto.collapse.innerHitsIncludes);
                                return f;
                            }));
                        }
                        return h;
                    });
                }
                return c;
            });
        }

        if (dto.aggs != null && !dto.aggs.isEmpty()) {
            request.aggs = AggregationBuilder.buildMap(dto.aggs);
        }
        return request;
    }
}
