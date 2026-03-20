package com.atcdi.xcsc.mapper;

import java.util.Date;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;
import com.atcdi.xcsc.domain.Article;

/**
 * 稿件 Mapper 接口
 * 
 * @author atcdi
 * @date 2025-12-30
 */
public interface ArticleMapper 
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
     * 删除稿件
     * 
     * @param id 稿件主键
     * @return 结果
     */
    public int deleteArticleById(Long id);

    /**
     * 批量删除稿件
     * 
     * @param ids 需要删除的数据主键集合
     * @return 结果
     */
    public int deleteArticleByIds(Long[] ids);

    /**
     * 统计稿件总数
     * 
     * @param article 稿件筛选条件
     * @return 稿件总数
     */
    public long countArticle(Article article);

    /**
     * 统计本月新增稿件数量
     * @param startDate 本月开始日期
     * @param endDate 本月结束日期
     * @return 本月新增稿件总数
     */
    public long countArticleIncreaseCurrentMonth(@Param("startDate") Date startDate, @Param("endDate") Date endDate);

    /**
     * 统计指定日期范围内的每日新增稿件数量
     * @param startDate 开始日期
     * @param endDate 结束日期
     * @return 每日新增数量
     */
    long countDailyIncrease(@Param("startDate") Date startDate, @Param("endDate") Date endDate);

    /**
     * 统计本月稿件上传量前十名（按创建人分组）
     * @param startDate 本月开始日期
     * @param endDate 本月结束日期
     * @return 创建人 - 数量映射列表（按数量降序）
     */
    List<Map<String, Object>> countTop10ArticleUploadsByUser(@Param("startDate") Date startDate, @Param("endDate") Date endDate);

    /**
     * 统计各部门稿件通过/不通过数量
     * @return 部门 - 通过数 - 不通过数列表
     */
    List<Map<String, Object>> countArticleStatusByDept();
}
