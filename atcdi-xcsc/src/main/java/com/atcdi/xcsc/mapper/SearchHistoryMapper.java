package com.atcdi.xcsc.mapper;

import com.atcdi.xcsc.domain.SearchHistory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 搜索记录Mapper接口
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Mapper
public interface SearchHistoryMapper {
    /**
     * 查询搜索记录
     *
     * @param id 搜索记录主键
     * @return 搜索记录
     */
    public SearchHistory selectSearchHistoryById(Long id);

    /**
     * 查询搜索记录列表
     *
     * @param SearchHistory 搜索记录
     * @return 搜索记录集合
     */
    public List<SearchHistory> selectSearchHistoryList(SearchHistory SearchHistory);


    /**
     * 新增搜索记录
     *
     * @param SearchHistory 搜索记录
     * @return 结果
     */
    public int insertSearchHistory(SearchHistory SearchHistory);

    /**
     * 修改搜索记录
     *
     * @param SearchHistory 搜索记录
     * @return 结果
     */
    public int updateSearchHistory(SearchHistory SearchHistory);

    /**
     * 删除搜索记录
     *
     * @param id
     * @return 结果
     */
    public int deleteSearchHistory(Long id);



    /**
     * 批量删除搜索记录
     *
     * @param ids 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteSearchHistoryByIds(Long[] ids);

    /**
     * 删除当前用户的搜索记录
     *
     * @param userId  用户id
     * @return 结果
     */
    public int clearSearchHistoryByUserId(Long userId);

    /**
     * 根据当前查询字段查询搜索记录
     *
     * @param  query 查询字段
     * @return 结果
     */
    public SearchHistory selectByQuery(String query);
}
