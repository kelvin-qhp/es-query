package com.example.es.impl;

import com.example.es.core.Agg;
import com.example.es.dto.SearchRequestDto;
import com.example.es.dto.SearchResponseDto;
import com.example.es.dto.SearchResultDto;
import com.example.es.service.SearchService;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
public class SearchServiceTest {

    @Autowired
    SearchService searchService;

    @Test
    void searchTest(){
        SearchRequestDto searchRequest = new SearchRequestDto("child_example")
                .keyword("transfer","title")
                .size(2);
        SearchResponseDto searchResp = searchService.search(searchRequest);
        Assertions.assertNotNull(searchResp);
        Assertions.assertTrue(searchResp.total>0);
        System.out.println("search size:"+searchResp.total);
    }

    @Test
    void searchAggTest(){

        SearchRequestDto searchRequest = new SearchRequestDto("child_example")
                .aggs(Agg.terms("tags","tags.keyword"))
                .size(2);
        SearchResponseDto searchResp = searchService.search(searchRequest);
        Assertions.assertNotNull(searchResp);
        Assertions.assertTrue(searchResp.total>0);
        System.out.println("agg size:"+searchResp.total);
    }

    @Test
    void searchAfterTest(){
        SearchRequestDto searchRequest = new SearchRequestDto("child_example")
                .keyword("transfer","title")
                .size(1);
        SearchResultDto<ObjectNode> searchResult = searchService.searchAfter(searchRequest,ObjectNode.class);
        Assertions.assertNotNull(searchResult);
        System.out.println("search1 size:"+searchResult.size);

        searchRequest.searchAfter = searchResult.searchAfterCursor;

        SearchResultDto<ObjectNode> searchResult2 = searchService.searchAfter(searchRequest, ObjectNode.class);
        Assertions.assertNotNull(searchResult2);
        Assertions.assertTrue(searchResult2.total>0);
        System.out.println("search2 size:"+searchResult2.size);
    }

}
