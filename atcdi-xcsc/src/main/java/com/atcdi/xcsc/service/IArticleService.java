package com.atcdi.xcsc.service;

import java.util.List;
import com.atcdi.xcsc.domain.Article;

/**
 * 稿件Service接口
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
}
