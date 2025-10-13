package com.atcdi.xcsc.domain;

import com.atcdi.common.annotation.Excel;
import com.atcdi.common.core.domain.BaseEntity;
import lombok.Data;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;

import java.util.Date;

/**
 * 板块对象 xcsc_section
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Data
public class FolderPath extends BaseEntity {
    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    private Long id;

    /**
     * 业务id
     */
    @Excel(name = "业务id")
    private String bizId;

    /**
     * 父级
     */
    @Excel(name = "父级")
    private String pid;

    /**
     * 文件路径
     */
    @Excel(name = "文件路径")
    private String filePath;
    /**
     * 创建人
     */
    @Excel(name = "创建者")
    private String createBy;
    /**
     * 创建时间
     */
    @Excel(name = "创建时间")
    private Date createTime;

}
