package com.atcdi.xcsc.domain;

import com.atcdi.common.annotation.Excel;
import com.atcdi.common.core.domain.BaseEntity;
import lombok.Data;

import java.util.Date;
import java.util.List;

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
    private long id;

    /**
     * 关联
     */
    @Excel(name = "文件夹")
    private String folderId;

    /**
     * 文件夹范围列表（仅用于查询，非数据库字段）
     */
    private List<String> folderIds;

    /**
     * 完整路径
     */
    @Excel(name = "完整路径")
    private String minioPath;

    /**
     * 本地地址
     */
    @Excel(name = "本地地址")
    private String localPath;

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

    /**
     * 事件时间
     */
    @Excel(name = "事件时间")
    private String timeInfo;

    /**
     * 开始时间
     */
    @Excel(name = "开始时间")
    private String createStartTime;

    /**
     * 结束时间
     */
    @Excel(name = "结束时间")
    private String createEndTime;

    /**
     * 位置信息
     */
    @Excel(name = "位置信息")
    private String locationInfo;

    /**
     * 建筑名称
     */
    @Excel(name = "建筑名称")
    private String buildingNames;

    /**
     * 人物姓名
     */
    @Excel(name = "人物姓名")
    private String personNames;

    /**
     * 相关主题
     */
    @Excel(name = "相关主题")
    private String relatedThemes;

    /**
     * 事件信息
     */
    @Excel(name = "事件信息")
    private String eventInfo;

    /**
     * 补充标签
     */
    @Excel(name = "补充标签")
    private String supplementAnnotation;

    /**
     * 文件尺寸
     */
    @Excel(name = "文件尺寸")
    private String fileSize;

    /**
     * 类型
     */
    @Excel(name = "文件类型")
    private String fileType;

    /**
     * 类型传参
     */
    @Excel(name = "文件类型传参")
    private List<String> fileTypeList;

    /**
     * 文件分辨率
     */
    @Excel(name = "文件分辨率")
    private String fileResolution;

    /**
     * 关键词
     */
    @Excel(name = "关键词")
    private String keyWords;

    /**
     * 标签关键词列表（仅用于多关键词检索，非数据库字段）
     */
    @Excel(name = "素材标签关键词列表")
    private List<String> keyWordsList;
    /**
     * 标签关键词列表（仅用于多关键词检索，非数据库字段）
     */
    @Excel(name = "文件名关键词列表")
    private List<String> fileNamekeyWordsList;

    /**
     *  是否在向量数据库中
     */
    @Excel(name = "是否在向量数据库中")
    private Integer milvusStatus;
    /**
     * 封面路径
     */
    @Excel(name = "封面路径")
    private String coverPath;

    /**
     * 所属稿件id
     */
    @Excel(name = "所属稿件id")
    private Long articleId;

    /**
     * 是否在我的稿件文件夹中显示
     */
    @Excel(name = "是否在我的稿件文件夹中显示")
    private Integer articleStatus;

    // 新增：用户权限文件夹BizId列表（仅用于权限过滤，非数据库字段）
    private List<String> authFolderBizIds;


}
