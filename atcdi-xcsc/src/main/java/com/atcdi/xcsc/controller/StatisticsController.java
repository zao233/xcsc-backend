package com.atcdi.xcsc.controller;

import com.atcdi.common.annotation.Log;
import com.atcdi.common.core.controller.BaseController;
import com.atcdi.common.core.domain.AjaxResult;
import com.atcdi.common.enums.BusinessType;
import com.atcdi.xcsc.domain.Article;
import com.atcdi.xcsc.service.IFilePathMappingService;
import com.atcdi.xcsc.service.IArticleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 统计 Controller
 *
 * @author atcdi
 * @date 2026-03-19
 */
@RestController
@RequestMapping("/statistics")
public class StatisticsController extends BaseController
{
    @Autowired
    private IFilePathMappingService filePathMappingService;

    @Autowired
    private IArticleService articleService;

    /**
     * 统计近 30 天每日新增素材数量
     */
    @GetMapping("/material/increase/recent30days")
    public AjaxResult getMaterialIncreaseRecent30Days()
    {
        Map<String, Object> result = new HashMap<>();
        
        // 获取近 30 天的日期列表
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(29);
        
        // 查询每日新增数量
        Map<LocalDate, Long> dailyIncreaseMap = filePathMappingService.countDailyIncreaseRecent30Days(startDate, endDate);
        
        result.put("dailyIncrease", dailyIncreaseMap);
        result.put("startDate", startDate.toString());
        result.put("endDate", endDate.toString());
        
        return success(result);
    }

    /**
     * 统计素材总数（按部门）
     */
    @GetMapping("/material/total/byDept")
    public AjaxResult getMaterialTotalByDept(@RequestParam Long deptId)
    {
        long total = filePathMappingService.countFilePathMappingByDeptId(deptId);
        Map<String, Object> result = new HashMap<>();
        result.put("deptId", deptId);
        result.put("total", total);
        
        return success(result);
    }

    /**
     * 统计素材总数（全局）
     */
    @GetMapping("/material/total")
    public AjaxResult getMaterialTotal()
    {
        Map<String, Object> params = new HashMap<>();
        long total = filePathMappingService.countFilePathMapping(null);
        
        return success(total);
    }

    /**
     * 统计各类型素材数量
     */
    @GetMapping("/material/byType")
    public AjaxResult getMaterialCountByType()
    {
        Map<String, Long> typeCountMap = filePathMappingService.countMaterialByType();
        return success(typeCountMap);
    }

    /**
     * 统计 AI 标注状态分布
     */
    @GetMapping("/material/annotation/status")
    public AjaxResult getMaterialAnnotationStatus()
    {
        Map<String, Long> statusCountMap = filePathMappingService.countMaterialByAnnotationStatus();
        return success(statusCountMap);
    }

    /**
     * 统计稿件总量
     */
    @GetMapping("/article/total")
    public AjaxResult getArticleTotal(Article article)
    {
        long total = articleService.countArticle(article);
        return success(total);
    }

    /**
     * 统计稿件总数（按部门）
     */
    @GetMapping("/article/total/byDept")
    public AjaxResult getArticleTotalByDept(@RequestParam Long deptId)
    {
        long total = articleService.countArticleByDeptId(deptId);
        Map<String, Object> result = new HashMap<>();
        result.put("deptId", deptId);
        result.put("total", total);
        
        return success(result);
    }

    /**
     * 统计本月新增素材量
     */
    @GetMapping("/material/increase/currentMonth")
    public AjaxResult getMaterialIncreaseCurrentMonth()
    {
        long count = filePathMappingService.countMaterialIncreaseCurrentMonth();
        Map<String, Object> result = new HashMap<>();
        result.put("count", count);
        
        // 获取本月起始日期
        LocalDate startOfMonth = LocalDate.now().withDayOfMonth(1);
        result.put("startDate", startOfMonth.toString());
        result.put("endDate", LocalDate.now().toString());
        
        return success(result);
    }

    /**
     * 统计本月新增稿件量
     */
    @GetMapping("/article/increase/currentMonth")
    public AjaxResult getArticleIncreaseCurrentMonth()
    {
        long count = articleService.countArticleIncreaseCurrentMonth();
        Map<String, Object> result = new HashMap<>();
        result.put("count", count);
        
        // 获取本月起始日期
        LocalDate startOfMonth = LocalDate.now().withDayOfMonth(1);
        result.put("startDate", startOfMonth.toString());
        result.put("endDate", LocalDate.now().toString());
        
        return success(result);
    }

    /**
     * 统计近 30 天每日新增稿件数量
     */
    @GetMapping("/article/increase/recent30days")
    public AjaxResult getArticleIncreaseRecent30Days()
    {
        Map<String, Object> result = new HashMap<>();
        
        // 获取近 30 天的日期列表
        LocalDate endDate = LocalDate.now();
        LocalDate startDate = endDate.minusDays(29);
        
        // 查询每日新增数量
        Map<LocalDate, Long> dailyIncreaseMap = articleService.countDailyIncreaseRecent30Days(startDate, endDate);
        
        result.put("dailyIncrease", dailyIncreaseMap);
        result.put("startDate", startDate.toString());
        result.put("endDate", endDate.toString());
        
        return success(result);
    }

    /**
     * 统计本月素材上传量前十名（按创建人）
     */
    @GetMapping("/material/top10/byUser")
    public AjaxResult getMaterialTop10ByUser()
    {
        List<Map<String, Object>> top10List = filePathMappingService.countTop10MaterialUploadsByUser();
        Map<String, Object> result = new HashMap<>();
        result.put("top10List", top10List);
        
        // 获取本月起始日期
        LocalDate startOfMonth = LocalDate.now().withDayOfMonth(1);
        result.put("startDate", startOfMonth.toString());
        result.put("endDate", LocalDate.now().toString());
        
        return success(result);
    }

    /**
     * 统计本月稿件上传量前十名（按创建人）
     */
    @GetMapping("/article/top10/byUser")
    public AjaxResult getArticleTop10ByUser()
    {
        List<Map<String, Object>> top10List = articleService.countTop10ArticleUploadsByUser();
        Map<String, Object> result = new HashMap<>();
        result.put("top10List", top10List);
        
        // 获取本月起始日期
        LocalDate startOfMonth = LocalDate.now().withDayOfMonth(1);
        result.put("startDate", startOfMonth.toString());
        result.put("endDate", LocalDate.now().toString());
        
        return success(result);
    }

    /**
     * 统计各部门稿件通过/不通过数量
     */
    @GetMapping("/article/status/byDept")
    public AjaxResult getArticleStatusByDept()
    {
        List<Map<String, Object>> statusList = articleService.countArticleStatusByDept();
        return success(statusList);
    }
}
