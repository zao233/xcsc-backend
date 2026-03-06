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
    private Integer id;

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

    // 权限修改-新增字段
    private String folderName;       // 文件夹名称（展示）
    private Integer folderLevel;     // 层级（1=板块，2=分类）
    // todo 暂时不明确名字/ID，后面可以数据库增加company table
    private Long companyId;          // 所属公司（仅一级必填）
    private Integer isPermissionRoot; // 是否权限根（一级目录）0/1
    private Integer isShared;        // 是否共享 0/1
    private Integer inheritPerm;     // 是否继承权限 0/1

}
