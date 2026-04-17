package com.atcdi.xcsc.service.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.atcdi.common.utils.DateUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.atcdi.xcsc.mapper.ArticleMapper;
import com.atcdi.xcsc.domain.Article;
import com.atcdi.xcsc.service.IArticleService;
import com.atcdi.system.service.ISysUserService;
import com.atcdi.common.core.domain.entity.SysUser;

import static com.atcdi.common.utils.SecurityUtils.getUsername;

/**
 * 稿件 Service 业务层处理
 * 
 * @author atcdi
 * @date 2025-12-30
 */
@Service
public class ArticleServiceImpl implements IArticleService 
{
    @Autowired
    private ArticleMapper articleMapper;

    @Autowired
    private ISysUserService sysUserService;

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

    /**
     * 统计稿件总数
     * 
     * @param article 稿件筛选条件
     * @return 稿件总数
     */
    @Override
    public long countArticle(Article article)
    {
        return articleMapper.countArticle(article);
    }

    /**
     * 统计本月新增稿件数量
     * 
     * @return 本月新增稿件总数
     */
    @Override
    public long countArticleIncreaseCurrentMonth()
    {
        // 获取本月开始日期（当月 1 号 00:00:00）
        LocalDate startOfMonth = LocalDate.now().withDayOfMonth(1).atStartOfDay().toLocalDate();
        // 获取本月结束日期（当前日期）
        LocalDate endOfMonth = LocalDate.now();
        
        Date start = Date.from(startOfMonth.atStartOfDay().atZone(ZoneId.systemDefault()).toInstant());
        Date end = Date.from(endOfMonth.plusDays(1).atStartOfDay().atZone(ZoneId.systemDefault()).toInstant());
        
        return articleMapper.countArticleIncreaseCurrentMonth(start, end);
    }

    /**
     * 统计近 30 天每日新增稿件数量
     * @param startDate 开始日期
     * @param endDate 结束日期
     * @return 日期 - 数量映射
     */
    @Override
    public Map<LocalDate, Long> countDailyIncreaseRecent30Days(LocalDate startDate, LocalDate endDate) {
        Map<LocalDate, Long> dailyIncreaseMap = new LinkedHashMap<>();
        
        // 遍历每一天，查询当天的新增数量
        LocalDate currentDate = startDate;
        while (!currentDate.isAfter(endDate)) {
            LocalDateTime startDateTime = currentDate.atStartOfDay();
            LocalDateTime endDateTime = currentDate.plusDays(1).atStartOfDay();
            
            Date start = Date.from(startDateTime.atZone(ZoneId.systemDefault()).toInstant());
            Date end = Date.from(endDateTime.atZone(ZoneId.systemDefault()).toInstant());
            
            long count = articleMapper.countDailyIncrease(start, end);
            dailyIncreaseMap.put(currentDate, count);
            
            currentDate = currentDate.plusDays(1);
        }
        
        return dailyIncreaseMap;
    }

    /**
     * 统计本月稿件上传量前十名（按创建人分组）
     * 
     * @return 创建人 - 数量映射列表（按数量降序，最多 10 条）
     */
    @Override
    public List<Map<String, Object>> countTop10ArticleUploadsByUser() {
        // 获取本月开始日期（当月 1 号 00:00:00）
        LocalDate startOfMonth = LocalDate.now().withDayOfMonth(1).atStartOfDay().toLocalDate();
        // 获取本月结束日期（当前日期）
        LocalDate endOfMonth = LocalDate.now();
        
        Date start = Date.from(startOfMonth.atStartOfDay().atZone(ZoneId.systemDefault()).toInstant());
        Date end = Date.from(endOfMonth.plusDays(1).atStartOfDay().atZone(ZoneId.systemDefault()).toInstant());
        
        return articleMapper.countTop10ArticleUploadsByUser(start, end);
    }

    /**
     * 统计部门稿件总数
     * 
     * @param deptId 部门 ID
     * @return 稿件总数
     */
    @Override
    public long countArticleByDeptId(Long deptId) {
        // 根据部门 ID 查询该部门下的所有用户
        SysUser userQuery = new SysUser();
        userQuery.setDeptId(deptId);
        List<SysUser> userList = sysUserService.selectUserList(userQuery);
        
        // 如果该部门没有用户，直接返回 0
        if (userList == null || userList.isEmpty()) {
            return 0;
        }
        
        // 提取所有用户的用户名（createBy 字段）
        List<String> createByList = new ArrayList<>();
        for (SysUser user : userList) {
            createByList.add(user.getUserName());
        }
        
        // 使用 IN 查询匹配这些创建人
        Article article = new Article();
        article.setCreateByList(createByList);
        
        return articleMapper.countArticle(article);
    }

    /**
     * 统计各部门稿件通过/不通过数量
     * 
     * @return 部门 - 通过数 - 不通过数列表
     */
    @Override
    public List<Map<String, Object>> countArticleStatusByDept() {
        return articleMapper.countArticleStatusByDept();
    }

    /**
     * 审批稿件（只更新审批相关字段）
     * 
     * @param article 稿件审批信息
     * @return 结果
     */
    @Override
    public int approvalArticle(Article article) {
        // 校验稿件是否存在
        Article existArticle = articleMapper.selectArticleById(article.getId());
        if (existArticle == null) {
            throw new RuntimeException("稿件不存在");
        }
        
        // 创建新的Article对象，只设置审批相关字段
        Article approvalArticle = new Article();
        approvalArticle.setId(article.getId());
        approvalArticle.setApprovalStatus(article.getApprovalStatus());
        approvalArticle.setApprover(article.getApprover());
        approvalArticle.setApprovalTime(article.getApprovalTime());
        approvalArticle.setApprovalComments(article.getApprovalComments());
        
        return articleMapper.updateArticle(approvalArticle);
    }
}
