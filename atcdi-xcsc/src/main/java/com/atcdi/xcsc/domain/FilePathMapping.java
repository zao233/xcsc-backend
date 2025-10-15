package com.atcdi.xcsc.domain;

import com.atcdi.common.annotation.Excel;
import com.atcdi.common.core.domain.BaseEntity;
import lombok.Data;

import java.util.Date;

/**
 * 板块对象 xcsc_section
 *
 * @author atcdi
 * @date 2025-09-26
 */
@Data
public class FilePathMapping extends BaseEntity {
    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    private Long id;

    /**
     * 关联
     */
    @Excel(name = "文件夹")
    private String folderId;

    /**
     * 完整路径
     */
    @Excel(name = "完整路径")
    private String minioPath;

    /**
     * 标注状态
     */
    @Excel(name = "标注状态")
    private String annotationStatus;

    /**
     * 标注内容
     */
    @Excel(name = "标注内容")
    private String annotationContent;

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

    /**
     * 更新者
     */
    @Excel(name = "更新者")
    private String updateBy;
    /**
     * 更新时间
     */
    @Excel(name = "更新时间")
    private Date updateTime;

    /**
     * 文件名
     */
    @Excel(name = "文件名")
    private String fileName;

}
