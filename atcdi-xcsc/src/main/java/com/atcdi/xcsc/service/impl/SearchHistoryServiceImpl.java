package com.atcdi.xcsc.service.impl;

import com.atcdi.common.utils.DateUtils;
import com.atcdi.xcsc.domain.SearchHistory;
import com.atcdi.xcsc.mapper.SearchHistoryMapper;
import com.atcdi.xcsc.service.ISearchHistoryService;
import com.atcdi.xcsc.util.AnnotationFileComponent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

import static com.atcdi.common.utils.SecurityUtils.getUsername;

/**
 * 搜索记录Service业务层处理
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Service
public class SearchHistoryServiceImpl implements ISearchHistoryService {
    @Autowired
    private SearchHistoryMapper searchHistoryMapper;
    @Autowired
    private AnnotationFileComponent annotationFileComponent;

    @Override
    public List<SearchHistory> selectSearchHistoryList(SearchHistory searchHistory) {
        return searchHistoryMapper.selectSearchHistoryList(searchHistory);
    }

    @Override
    public SearchHistory selectSearchHistoryById(Long id) {
        return searchHistoryMapper.selectSearchHistoryById(id);
    }

    @Override
    public SearchHistory selectByQuery(String query) {
        return searchHistoryMapper.selectByQuery(query);
    }

    @Override
    public int insertSearchHistory(SearchHistory searchHistory) {
        //todo 调用ai接口 写入url列表
        String result = annotationFileComponent.requestAiSearch(searchHistory);
        searchHistory.setSearchResult(result);
        searchHistory.setCreateTime(DateUtils.getNowDate());
        searchHistory.setCreateBy(getUsername());

        // -------------------------
        // 判断是否已存在
        // -------------------------
        SearchHistory exist = this.selectByQuery(searchHistory.getQuery());
        if (exist != null) {
            // 已存在，不插入
            return 1;
        }

        return searchHistoryMapper.insertSearchHistory(searchHistory);
    }

    @Override
    public int updateSearchHistory(SearchHistory searchHistory) {
        return searchHistoryMapper.updateSearchHistory(searchHistory);
    }

    @Override
    public int deleteSearchHistory(Long id) {
        return searchHistoryMapper.deleteSearchHistory(id);
    }

    @Override
    public int clearSearchHistoryByUserId(Long userId) {
        return searchHistoryMapper.clearSearchHistoryByUserId(userId);
    }

    @Override
    public int deleteSearchHistoryByIds(Long[] ids) {
        return searchHistoryMapper.deleteSearchHistoryByIds(ids);
    }
}
