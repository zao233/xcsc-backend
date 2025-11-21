package com.atcdi.xcsc.controller;

import com.atcdi.common.annotation.Log;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.enums.BusinessType;
import com.atcdi.xcsc.domain.SearchHistory;
import com.atcdi.xcsc.service.ISearchHistoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 搜索记录Controller
 *
 * @author atcdi
 * @date 2025-09-26
 */
@RestController
@RequestMapping("/search")
public class SearchHistoryController extends BaseController
{
    @Autowired
    private ISearchHistoryService searchHistoryService;

    /**
     * 查询搜索记录列表
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:searchHistory:list')")
    @GetMapping("/list")
    public AjaxResult list(SearchHistory searchHistory)
    {
//        startPage();
        List<SearchHistory> list = searchHistoryService.selectSearchHistoryList(searchHistory);
        return success(list);
    }


    /**
     * 获取搜索记录详细信息
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:searchHistory:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        return success(searchHistoryService.selectSearchHistoryById(id));
    }

    /**
     * 新增搜索记录
     */
    @Log(title = "新增搜索记录", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody SearchHistory searchHistory)
    {
        return toAjax(searchHistoryService.insertSearchHistory(searchHistory));
    }

    /**
     * 修改搜索记录
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:searchHistory:edit')")
    @Log(title = "修改搜索记录", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody SearchHistory searchHistory)
    {
        return toAjax(searchHistoryService.updateSearchHistory(searchHistory));
    }

    /**
     * 删除搜索记录
     */
//    @PreAuthorize("@ss.hasPermi('xcsc:searchHistory:remove')")
    @Log(title = "删除搜索记录", businessType = BusinessType.DELETE)
	@DeleteMapping("/del")
    public AjaxResult remove(@RequestParam Long id)
    {
        return toAjax(searchHistoryService.deleteSearchHistory(id));
    }

    /**
     *  删除全部搜索记录(当前用户)
     */
    @Log(title = "删除当前用户全部搜索记录", businessType = BusinessType.DELETE)
    @DeleteMapping("/del-all")
    public AjaxResult removeAll(@RequestParam Long userId)
    {
        return toAjax(searchHistoryService.clearSearchHistoryByUserId(userId));
    }
}
