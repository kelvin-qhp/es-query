package com.example.es.impl;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.json.JsonpMapper;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import com.example.es.config.EsClientFactory;
import com.example.es.config.EsProperties;
import com.example.es.core.dto.request.SearchBaseRequest;
import com.example.es.core.service.SearchBaseServiceImpl;
import com.example.es.dto.Agg;
import com.example.es.dto.Aggregation;
import com.example.es.dto.Collapse;
import com.example.es.dto.Condition;
import com.example.es.dto.SearchRequestDto;
import com.example.es.dto.SearchResponseDto;
import com.example.es.service.SearchService;
import com.example.es.util.JsonUtils;
import com.example.es.util.SearchRequestUtil;
import com.sun.net.httpserver.HttpServer;
import jakarta.json.stream.JsonGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 业务实现 + base 层请求 DSL 生成单测（不需要 ES 服务）。
 */
class SearchServiceImpTest {

    private static final JsonpMapper MAPPER = new JacksonJsonpMapper(JsonUtils.mapper());

    private static final String SEARCH_JSON = """
            {
              "took": 2,
              "timed_out": false,
              "_shards": {"total": 1, "successful": 1, "skipped": 0, "failed": 0},
              "hits": {
                "total": {"value": 2, "relation": "eq"},
                "max_score": 1.0,
                "hits": [
                  {"_index": "orders", "_id": "o-1", "_score": 1.0, "_source": {"order_no": "A1", "amount": 10}},
                  {"_index": "orders", "_id": "o-2", "_score": 1.0, "_source": {"order_no": "B2", "vip": true}}
                ]
              }
            }
            """;

    private static final String AGG_JSON = """
            {
              "took": 2,
              "timed_out": false,
              "_shards": {"total": 1, "successful": 1, "skipped": 0, "failed": 0},
              "hits": {
                "total": {"value": 5, "relation": "eq"},
                "max_score": null,
                "hits": []
              },
              "aggregations": {
                "sterms#by_amount": {
                  "doc_count_error_upper_bound": 0,
                  "sum_other_doc_count": 0,
                  "buckets": [
                    {
                      "key": "10",
                      "doc_count": 3,
                      "avg#avg_qty": {"value": 2.5},
                      "sterms#by_brand": {
                        "doc_count_error_upper_bound": 0,
                        "sum_other_doc_count": 0,
                        "buckets": [{"key": "huawei", "doc_count": 2}]
                      }
                    }
                  ]
                }
              }
            }
            """;

    private static String toJson(SearchRequestDto dto) {
        // 业务 DTO -> base 请求 -> 官方 SearchRequest，仅做 DSL 构建，不访问客户端
        SearchBaseRequest request = SearchRequestUtil.toBase(dto);
        SearchRequest req = new SearchBaseServiceImpl().toSearchRequest(request, request.aggs, request.size);
        StringWriter sw = new StringWriter();
        try (JsonGenerator gen = MAPPER.jsonProvider().createGenerator(sw)) {
            req.serialize(gen, MAPPER);
        }
        return sw.toString();
    }

    /** 用桩客户端组装业务服务：SearchServiceImp -> SearchBaseServiceImpl -> ElasticsearchClient */
    private static SearchService serviceWith(ElasticsearchClient client) {
        SearchBaseServiceImpl base = new SearchBaseServiceImpl();
        ReflectionTestUtils.setField(base, "client", client);
        SearchServiceImp service = new SearchServiceImp();
        ReflectionTestUtils.setField(service, "searchBaseService", base);
        return service;
    }

    /** 启动固定返回指定 JSON 的 ES 桩服务 */
    private static HttpServer startStub(String responseJson) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = responseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.getResponseHeaders().add("X-Elastic-Product", "Elasticsearch");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        return server;
    }

    @Test
    void collapseWithInnerHitsAndSort() {
        SearchRequestDto dto = new SearchRequestDto("orders")
                .filter(Condition.term("status", 1))
                .collapse(Collapse.on("user_id").innerHits("others", 3)
                        .innerHitsFields("order_no", "amount"))
                .sortDesc("amount");
        String json = toJson(dto);
        assertTrue(json.contains("\"collapse\":{\"field\":\"user_id\""), json);
        // 9.x 客户端把 inner_hits 序列化为数组（服务端 9.x 起支持多个 inner_hits）
        assertTrue(json.contains("\"inner_hits\":[{\"name\":\"others\",\"size\":3"), json);
        assertTrue(json.contains("\"includes\":[\"order_no\",\"amount\"]"), json);
        assertTrue(json.contains("\"amount\":{\"order\":\"desc\"}"), json);
    }

    @Test
    void defaultInnerHitsName() {
        String json = toJson(new SearchRequestDto("orders")
                .collapse(Collapse.on("user_id").innerHits(2)));
        assertTrue(json.contains("\"name\":\"collapse_inner\""), json);
        assertTrue(json.contains("\"size\":2"), json);
    }

    @Test
    void collapseWithoutInnerHits() {
        String json = toJson(new SearchRequestDto("orders").collapse("user_id"));
        assertTrue(json.contains("\"collapse\":{\"field\":\"user_id\"}"), json);
        assertFalse(json.contains("inner_hits"), json);
    }

    @Test
    void noCollapseKeepsRequestClean() {
        String json = toJson(new SearchRequestDto("orders").filter(Condition.term("status", 1)));
        assertFalse(json.contains("collapse"), json);
    }

    @Test
    void searchWithoutClassReturnsSearchResponse() throws Exception {
        HttpServer server = startStub(SEARCH_JSON);
        ElasticsearchClient client = EsClientFactory.create2(
                new EsProperties().node("127.0.0.1", server.getAddress().getPort()));
        try {
            SearchService service = serviceWith(client);

            SearchResponseDto response = service.search(new SearchRequestDto("orders"));

            assertEquals(2, response.total);
            Map<String, Object> first = response.hits.get(0);
            assertEquals("A1", first.get("order_no"));
            assertEquals(10, first.get("amount"));
            assertEquals(true, response.hits.get(1).get("vip"));
        } finally {
            client.close();
            server.stop(0);
        }
    }

    @Test
    void searchWithAggsReturnsAggregationsOnly() throws Exception {
        HttpServer server = startStub(AGG_JSON);
        ElasticsearchClient client = EsClientFactory.create2(
                new EsProperties().node("127.0.0.1", server.getAddress().getPort()));
        try {
            SearchService service = serviceWith(client);

            SearchResponseDto response = service.search(new SearchRequestDto("orders")
                    .aggs(Agg.terms("by_amount", "amount")));

            assertAggByAmount(response);
            assertEquals(0, response.total);
            assertTrue(response.hits.isEmpty(), String.valueOf(response));
        } finally {
            client.close();
            server.stop(0);
        }
    }

    @Test
    void aggReturnsAggregationsOnly() throws Exception {
        HttpServer server = startStub(AGG_JSON);
        ElasticsearchClient client = EsClientFactory.create2(
                new EsProperties().node("127.0.0.1", server.getAddress().getPort()));
        try {
            SearchService service = serviceWith(client);

            SearchResponseDto response = service.agg(new SearchRequestDto("orders")
                    .aggs(Agg.terms("by_amount", "amount")));

            assertAggByAmount(response);
            assertEquals(0, response.total);
            assertTrue(response.hits.isEmpty(), String.valueOf(response));
        } finally {
            client.close();
            server.stop(0);
        }
    }

    private static void assertAggByAmount(SearchResponseDto response) {
        assertTrue(response.hasAggregations(), String.valueOf(response));
        Aggregation byAmount = response.aggregations.get("by_amount");
        assertTrue(byAmount != null, String.valueOf(response));
        assertEquals(1, byAmount.buckets.size());
        Aggregation.Bucket bucket = byAmount.buckets.get(0);
        assertEquals("10", bucket.key);
        assertEquals(3, bucket.docCount);
        assertEquals(2.5, ((Number) bucket.data.get("avg_qty")).doubleValue(), 1e-9);

        List<Aggregation.Bucket> brands = bucket.subAggs.get("by_brand");
        assertEquals(1, brands.size());
        assertEquals("huawei", brands.get(0).key);
        assertEquals(2, brands.get(0).docCount);
    }
}
