package com.example.es;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.example.es.core.service.SearchBaseService;
import com.example.es.dto.Agg;
import com.example.es.dto.Aggregation;
import com.example.es.dto.Condition;
import com.example.es.dto.SearchRequestDto;
import com.example.es.dto.SearchResponseDto;
import com.example.es.service.SearchService;
import com.example.es.util.SearchBaseRequestMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 端到端示例：本地起 ES 9.x（如 docker run -p 9200:9200 -e discovery.type=single-node -e xpack.security.enabled=false docker.elastic.co/elasticsearch/elasticsearch:9.0.3）
 * 运行；业务 SearchService 与 ES base 层 SearchBaseService 均由 Spring 容器注入。
 */
@SpringBootTest(properties = "es.nodes=192.168.117.26:9200")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SearchServiceIntegrationTest {

    private static final String INDEX = "it_products";

    @Autowired
    ElasticsearchClient client;
    @Autowired
    SearchService service;
    @Autowired
    SearchBaseService baseService;

    @BeforeAll
    void setUp() throws Exception {
        // 聚合依赖字段类型，必须显式建 mapping；先删除避免上次残留的旧 mapping 冲突
        if (client.indices().exists(e -> e.index(INDEX)).value()) {
            client.indices().delete(d -> d.index(INDEX));
        }
        client.indices().create(c -> c.index(INDEX).mappings(m -> m
                .properties("title", p -> p.text(t -> t))
                .properties("brand", p -> p.keyword(k -> k))
                .properties("price", p -> p.long_(l -> l))
                .properties("status", p -> p.integer(i -> i))
                .properties("create_time", p -> p.date(d -> d.format("yyyy-MM-dd")))));
        for (int i = 0; i < 30; i++) {
            ObjectNode doc = JsonUtilsNode.object();
            doc.put("title", "商品 " + i);
            doc.put("brand", i % 2 == 0 ? "huawei" : "xiaomi");
            doc.put("price", i * 10);
            doc.put("status", 1);
            doc.put("create_time", "2026-10-" + String.format("%02d", i % 28 + 1));
            String id = String.valueOf(i);
            client.index(ir -> ir.index(INDEX).id(id).document(doc));
        }
        client.indices().refresh(r -> r.index(INDEX));
    }

    @AfterAll
    void tearDown() throws Exception {
        if (client.indices().exists(e -> e.index(INDEX)).value()) {
            client.indices().delete(d -> d.index(INDEX));
        }
        // ElasticsearchClient 由 Spring 容器负责关闭
    }

    @Test
    void fullFlow() {
        // 1. 业务端 search(dto, Class)：条件查询 + 高亮 + 排序 + 分页
        SearchRequestDto dto = new SearchRequestDto(INDEX)
                .keyword("商品", "title")
                .filter(Condition.term("status", 1), Condition.range("price", 0, 200))
                .mustNot(Condition.term("brand", "xiaomi"))
                .sortAsc("price")
                .highlight("title")
                .page(1, 5);
        List<ObjectNode> docs = service.search(dto, ObjectNode.class);
        assertEquals(5, docs.size());
        System.out.println("docs=" + docs.size());

        // 2. 业务端 search(dto)：返回 hits + total（不依赖 ES 客户端类型）
        SearchResponseDto page = service.search(dto);
        assertEquals(11, page.total);
        assertEquals(5, page.hits.size());
        System.out.println("total=" + page.total + ", hits=" + page.hits.size());

        // 3. 业务端 search(dto) + 聚合：terms + 子聚合 + 日期趋势 + stats
        SearchRequestDto aggDto = new SearchRequestDto(INDEX).aggs(
                Agg.terms("by_brand", "brand").size(10).orderCountDesc()
                        .sub(Agg.avg("avg_price", "price")),
                Agg.dateHistogram("trend", "create_time", "day", "yyyy-MM-dd")
                        .sub(Agg.cardinality("uv", "brand")),
                Agg.stats("price_stats", "price"));
        SearchResponseDto aggResp = service.search(aggDto);
        assertTrue(aggResp.hasAggregations(), String.valueOf(aggResp));

        Aggregation byBrand = aggResp.aggregations.get("by_brand");
        assertNotNull(byBrand);
        assertEquals(2, byBrand.buckets.size());
        assertTrue(byBrand.buckets.get(0).data.containsKey("avg_price"));
        System.out.println("by_brand -> " + byBrand.buckets);

        Aggregation trend = aggResp.aggregations.get("trend");
        assertNotNull(trend);
        assertFalse(trend.buckets.isEmpty());
        System.out.println("trend buckets=" + trend.buckets.size());

        Aggregation priceStats = aggResp.aggregations.get("price_stats");
        assertNotNull(priceStats);
        Map<?, ?> stats = (Map<?, ?>) priceStats.buckets.get(0).data.get("value");
        assertEquals(30L, ((Number) stats.get("count")).longValue());
        System.out.println("price_stats=" + stats);

        // 4. base 层 count
        long total = baseService.count(SearchBaseRequestMapper.toBase(new SearchRequestDto(INDEX)));
        assertEquals(30, total);

        // 5. base 层 search_after 全量遍历
        long scrolled = baseService.searchAll(
                SearchBaseRequestMapper.toBase(new SearchRequestDto(INDEX).sortAsc("price")),
                10, ObjectNode.class, batch -> {
                });
        assertEquals(30, scrolled);
        System.out.println("scrolled=" + scrolled);
    }

    /** 测试辅助：JSON 文档构造 */
    static class JsonUtilsNode {
        static ObjectNode object() {
            return com.example.es.util.JsonUtils.mapper().createObjectNode();
        }
    }
}
