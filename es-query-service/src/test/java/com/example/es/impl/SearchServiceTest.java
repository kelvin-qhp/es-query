package com.example.es.impl;

import com.example.es.dto.Agg;
import com.example.es.dto.SearchRequestDto;
import com.example.es.dto.SearchResponseDto;
import com.example.es.service.SearchService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 业务 API 真实集群冒烟测试（依赖 application.yml / Nacos 中的 es 配置）。
 */
@SpringBootTest
public class SearchServiceTest {

    @Autowired
    SearchService searchService;

    @Test
    void searchTest() {
        SearchRequestDto searchRequest = new SearchRequestDto("child_example")
                .keyword("transfer", "title")
                .size(2);
        SearchResponseDto searchResp = searchService.search(searchRequest);
        Assertions.assertNotNull(searchResp);
        Assertions.assertTrue(searchResp.total > 0);
        System.out.println("search size:" + searchResp.total);
    }

    @Test
    void searchAggTest() {
        SearchRequestDto searchRequest = new SearchRequestDto("child_example")
                .aggs(Agg.terms("tags", "tags.keyword"))
                .size(2);
        SearchResponseDto searchResp = searchService.search(searchRequest);
        Assertions.assertNotNull(searchResp);
        Assertions.assertTrue(searchResp.hasAggregations(), String.valueOf(searchResp));
        System.out.println("agg buckets:" + searchResp.aggregations.get("tags").buckets.size());
    }
}
