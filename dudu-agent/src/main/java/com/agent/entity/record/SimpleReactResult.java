package com.agent.entity.record;

import lombok.Builder;

import java.util.List;

/**
 * SimpleReactAgent 执行结果
 * 包含最终答案和搜索结果列表
 */
@Builder
public record SimpleReactResult(String answer, List<SearchResult> searchResults) {

}
