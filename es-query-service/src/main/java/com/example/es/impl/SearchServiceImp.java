package com.example.es.impl;

import com.example.es.core.dto.respond.AggResult;
import com.example.es.core.dto.respond.SearchBaseResponse;
import com.example.es.core.service.SearchBaseService;
import com.example.es.dto.Aggregation;
import com.example.es.dto.SearchRequest;
import com.example.es.dto.SearchResponse;
import com.example.es.service.SearchService;
import com.example.es.util.SearchRequestUtil;
import com.example.es.util.SearchRespondUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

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
    public <T> List<T> search(SearchRequest dto, Class<T> clazz) {
        return searchBaseService.search(SearchRequestUtil.toBase(dto), clazz).documents;
    }

    @Override
    public SearchResponse search(SearchRequest dto) {
        SearchBaseResponse<Map<String, Object>> response =
                searchBaseService.search(SearchRequestUtil.toBase(dto));
        AggResult aggResult = response.aggregations;
        if (aggResult != null && !aggResult.getAggregations().isEmpty()) {
            return SearchRespondUtil.toAggResponse(aggResult);
        }
        SearchResponse result = new SearchResponse();
        result.total = (int) response.total;
        result.hits.addAll(response.documents);
        return result;
    }

    @Override
    public Map<String, Aggregation> agg(SearchRequest dto) {
        return SearchRespondUtil.toAggregations(searchBaseService.agg(SearchRequestUtil.toBase(dto)).getAggregations());
    }
}
