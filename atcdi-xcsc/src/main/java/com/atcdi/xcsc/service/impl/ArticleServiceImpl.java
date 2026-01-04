package com.atcdi.xcsc.service.impl;

import java.util.List;
import com.atcdi.common.utils.DateUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.atcdi.xcsc.mapper.ArticleMapper;
import com.atcdi.xcsc.domain.Article;
import com.atcdi.xcsc.service.IArticleService;

import static com.atcdi.common.utils.SecurityUtils.getUsername;

/**
 * 稿件Service业务层处理
 * 
 * @author atcdi
 * @date 2025-12-30
 */
@Service
public class ArticleServiceImpl implements IArticleService 
{
    @Autowired
    private ArticleMapper articleMapper;

    /**
     * 查询稿件
     * 
     * @param id 稿件主键
     * @return 稿件
     */
    @Override
    public Article selectArticleById(Long id)
    {
        return articleMapper.selectArticleById(id);
    }

    /**
     * 查询稿件列表
     * 
     * @param article 稿件
     * @return 稿件
     */
    @Override
    public List<Article> selectArticleList(Article article)
    {
        return articleMapper.selectArticleList(article);
    }

    /**
     * 新增稿件
     * 
     * @param article 稿件
     * @return 结果
     */
    @Override
    public int insertArticle(Article article)
    {
        article.setCreateBy(getUsername());
        article.setCreateTime(DateUtils.getNowDate());
        return articleMapper.insertArticle(article);
    }

    /**
     * 修改稿件
     * 
     * @param article 稿件
     * @return 结果
     */
    @Override
    public int updateArticle(Article article)
    {
        return articleMapper.updateArticle(article);
    }

    /**
     * 批量删除稿件
     * 
     * @param ids 需要删除的稿件主键
     * @return 结果
     */
    @Override
    public int deleteArticleByIds(Long[] ids)
    {
        return articleMapper.deleteArticleByIds(ids);
    }

    /**
     * 删除稿件信息
     * 
     * @param id 稿件主键
     * @return 结果
     */
    @Override
    public int deleteArticleById(Long id)
    {
        return articleMapper.deleteArticleById(id);
    }
}
