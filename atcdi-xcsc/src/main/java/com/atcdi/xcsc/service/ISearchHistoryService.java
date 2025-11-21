package com.atcdi.xcsc.service;

import com.atcdi.xcsc.domain.SearchHistory;

import java.util.List;

/**
 * 搜索记录Service接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
public interface ISearchHistoryService {
    /**
     * 查询搜索记录列表
     *
     * @param searchHistory 搜索记录
     * @return 搜索记录集合
     */
    List<SearchHistory> selectSearchHistoryList(SearchHistory searchHistory);
    /**
     * 查询搜索记录
     *
     * @param id 搜索记录主键
     * @return 搜索记录
     */
    SearchHistory selectSearchHistoryById(Long id);


    SearchHistory selectByQuery(String query);


    /**
     * 新增搜索记录
     *
     * @param searchHistory 搜索记录
     * @return 结果
     */
    int insertSearchHistory(SearchHistory searchHistory);
    /**
     * 修改搜索记录
     *
     * @param searchHistory 搜索记录
     * @return 结果
     */
    int updateSearchHistory(SearchHistory searchHistory);

    /**
     * 批量删除搜索记录
     *
     * @param ids 需要删除的搜索记录主键集合
     * @return 结果
     */
    int deleteSearchHistoryByIds(Long[] ids);
    /**
     * 删除搜索记录
     *
     * @param id
     * @return 结果
     */
    int deleteSearchHistory(Long id);

    /**
     * 删除全部搜索记录（当前用户）
     *
     * @param userId
     * @return 结果
     */
    int clearSearchHistoryByUserId(Long userId);
}
