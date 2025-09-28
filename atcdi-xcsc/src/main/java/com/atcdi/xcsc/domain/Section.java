package com.atcdi.xcsc.domain;

import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import com.atcdi.common.annotation.Excel;
import com.atcdi.common.core.domain.BaseEntity;

/**
 * 板块对象 xcsc_section
 * 
 * @author atcdi
 * @date 2025-09-26
 */
public class Section extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 板块ID */
    private Long id;

    /** 板块名称 */
    @Excel(name = "板块名称")
    private String name;

    /** 板块描述 */
    @Excel(name = "板块描述")
    private String description;

    /** 排序序号 */
    @Excel(name = "排序序号")
    private Long sortOrder;

    public void setId(Long id) 
    {
        this.id = id;
    }

    public Long getId() 
    {
        return id;
    }
    public void setName(String name) 
    {
        this.name = name;
    }

    public String getName() 
    {
        return name;
    }
    public void setDescription(String description) 
    {
        this.description = description;
    }

    public String getDescription() 
    {
        return description;
    }
    public void setSortOrder(Long sortOrder) 
    {
        this.sortOrder = sortOrder;
    }

    public Long getSortOrder() 
    {
        return sortOrder;
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this,ToStringStyle.MULTI_LINE_STYLE)
            .append("id", getId())
            .append("name", getName())
            .append("description", getDescription())
            .append("sortOrder", getSortOrder())
            .append("createTime", getCreateTime())
            .append("updateTime", getUpdateTime())
            .toString();
    }
}
