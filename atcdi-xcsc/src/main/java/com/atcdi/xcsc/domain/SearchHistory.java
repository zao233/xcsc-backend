package com.atcdi.xcsc.domain;

import com.atcdi.common.annotation.Excel;
import com.atcdi.common.core.domain.BaseEntity;
import lombok.Data;

import java.util.Date;

/**
 * 收藏对象
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Data
public class SearchHistory extends BaseEntity {
    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    private Long id;

    /**
     * 用户id
     */
    @Excel(name = "用户id")
    private Long userId;

    /**
     * 问题
     */
    @Excel(name = "问题")
    private String query;

    /**
     * 搜索结果
     */
    @Excel(name = "搜索结果")
    private String searchResult;

    /**
     * 创建时间
     */
    @Excel(name = "创建时间")
    private Date createTime;

    /**
     * 创建者
     */
    @Excel(name = "创建时间")
    private String createBy;
}
