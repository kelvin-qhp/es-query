package com.example.es.service;

import com.example.es.dto.Aggregation;
import com.example.es.dto.SearchRequestDto;
import com.example.es.dto.SearchResponseDto;

import java.util.List;
import java.util.Map;

/**
 * 面向业务端的查询服务。
 * <p>
 * 接口与依赖的 DTO 均不依赖 Elasticsearch 客户端；与 ES 的实际交互由实现类委托给
 * {@code com.example.es.core.service.SearchBaseService} 完成。
 */
public interface SearchService {

    /** 执行 DTO 查询，返回业务文档列表 */
    <T> List<T> search(SearchRequestDto dto, Class<T> clazz);

    /** 执行 DTO 查询：普通查询返回 hits+total；dto.aggs 非空时只返回 aggregations */
    SearchResponseDto search(SearchRequestDto dto);

    /** 纯聚合查询（size=0，使用 dto.aggs）：返回聚合名 -> 聚合结果 */
    Map<String, Aggregation> agg(SearchRequestDto dto);
}
