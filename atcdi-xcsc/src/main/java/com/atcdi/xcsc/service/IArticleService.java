package com.atcdi.xcsc.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import com.atcdi.xcsc.domain.Article;

/**
 * 稿件 Service 接口
 * 
 * @author atcdi
 * @date 2025-12-30
 */
public interface IArticleService 
{
    /**
     * 查询稿件
     * 
     * @param id 稿件主键
     * @return 稿件
     */
    public Article selectArticleById(Long id);

    /**
     * 查询稿件列表
     * 
     * @param article 稿件
     * @return 稿件集合
     */
    public List<Article> selectArticleList(Article article);

    /**
     * 新增稿件
     * 
     * @param article 稿件
     * @return 结果
     */
    public int insertArticle(Article article);

    /**
     * 修改稿件
     * 
     * @param article 稿件
     * @return 结果
     */
    public int updateArticle(Article article);

    /**
     * 批量删除稿件
     * 
     * @param ids 需要删除的稿件主键集合
     * @return 结果
     */
    public int deleteArticleByIds(Long[] ids);

    /**
     * 删除稿件信息
     * 
     * @param id 稿件主键
     * @return 结果
     */
    public int deleteArticleById(Long id);

    /**
     * 统计稿件总数
     * 
     * @param article 稿件筛选条件
     * @return 稿件总数
     */
    public long countArticle(Article article);

    /**
     * 统计本月新增稿件数量
     * 
     * @return 本月新增稿件总数
     */
    public long countArticleIncreaseCurrentMonth();

    /**
     * 统计近 30 天每日新增稿件数量
     * 
     * @param startDate 开始日期
     * @param endDate 结束日期
     * @return 日期 - 数量映射
     */
    public Map<LocalDate, Long> countDailyIncreaseRecent30Days(LocalDate startDate, LocalDate endDate);

    /**
     * 统计本月稿件上传量前十名（按创建人分组）
     * 
     * @return 创建人 - 数量映射列表（按数量降序，最多 10 条）
     */
    List<Map<String, Object>> countTop10ArticleUploadsByUser();

    /**
     * 统计部门稿件总数
     * 
     * @param deptId 部门 ID
     * @return 稿件总数
     */
    long countArticleByDeptId(Long deptId);

    /**
     * 统计各部门稿件通过/不通过数量
     * 
     * @return 部门 - 通过数 - 不通过数列表
     */
    List<Map<String, Object>> countArticleStatusByDept();

    /**
     * 审批稿件（只更新审批相关字段）
     * 
     * @param article 稿件审批信息（必须包含：id、approvalStatus，可选：approvalComments）
     * @return 结果
     */
    int approvalArticle(Article article);
}
