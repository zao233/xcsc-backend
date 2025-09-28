package com.atcdi.xcsc.domain;

import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import com.atcdi.common.annotation.Excel;
import com.atcdi.common.core.domain.BaseEntity;

/**
 * 素材对象 xcsc_material
 * 
 * @author atcdi
 * @date 2025-09-26
 */
public class Material extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /** 素材唯一标识 */
    private Long materialId;

    /** 文件名称 */
    @Excel(name = "文件名称")
    private String materialName;

    /** 服务器存储路径 */
    @Excel(name = "服务器存储路径")
    private String path;

    /** HTTP访问地址 */
    @Excel(name = "HTTP访问地址")
    private String url;

    /** 类型（图片/视频/文档） */
    @Excel(name = "类型", readConverterExp = "图=片/视频/文档")
    private String type;

    /** 状态（0=待标注，1=已标注） */
    @Excel(name = "状态", readConverterExp = "0==待标注，1=已标注")
    private Long status;

    /** 上传用户ID（外键） */
    @Excel(name = "上传用户ID", readConverterExp = "外=键")
    private Long uploadUser;

    /** 上传时间 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    @Excel(name = "上传时间", width = 30, dateFormat = "yyyy-MM-dd")
    private Date uploadTime;

    /** 文件大小（字节） */
    @Excel(name = "文件大小", readConverterExp = "字=节")
    private Long size;

    /** 扩展名 */
    @Excel(name = "扩展名")
    private String extension;

    /** 分辨率（1920×1080） */
    @Excel(name = "分辨率", readConverterExp = "1=920×1080")
    private String resolution;

    /** 时长（秒，仅视频） */
    @Excel(name = "时长", readConverterExp = "秒=，仅视频")
    private Long duration;

    /** 可见性（0=自己，1=管理员，2=工作室） */
    @Excel(name = "可见性", readConverterExp = "0==自己，1=管理员，2=工作室")
    private Long visibility;

    /** 素材描述 */
    @Excel(name = "素材描述")
    private String description;

    /** 所属目录ID（外键） */
    @Excel(name = "所属目录ID", readConverterExp = "外=键")
    private Long dirId;

    public void setMaterialId(Long materialId) 
    {
        this.materialId = materialId;
    }

    public Long getMaterialId() 
    {
        return materialId;
    }
    public void setMaterialName(String materialName) 
    {
        this.materialName = materialName;
    }

    public String getMaterialName() 
    {
        return materialName;
    }
    public void setPath(String path) 
    {
        this.path = path;
    }

    public String getPath() 
    {
        return path;
    }
    public void setUrl(String url) 
    {
        this.url = url;
    }

    public String getUrl() 
    {
        return url;
    }
    public void setType(String type) 
    {
        this.type = type;
    }

    public String getType() 
    {
        return type;
    }
    public void setStatus(Long status) 
    {
        this.status = status;
    }

    public Long getStatus() 
    {
        return status;
    }
    public void setUploadUser(Long uploadUser) 
    {
        this.uploadUser = uploadUser;
    }

    public Long getUploadUser() 
    {
        return uploadUser;
    }
    public void setUploadTime(Date uploadTime) 
    {
        this.uploadTime = uploadTime;
    }

    public Date getUploadTime() 
    {
        return uploadTime;
    }
    public void setSize(Long size) 
    {
        this.size = size;
    }

    public Long getSize() 
    {
        return size;
    }
    public void setExtension(String extension) 
    {
        this.extension = extension;
    }

    public String getExtension() 
    {
        return extension;
    }
    public void setResolution(String resolution) 
    {
        this.resolution = resolution;
    }

    public String getResolution() 
    {
        return resolution;
    }
    public void setDuration(Long duration) 
    {
        this.duration = duration;
    }

    public Long getDuration() 
    {
        return duration;
    }
    public void setVisibility(Long visibility) 
    {
        this.visibility = visibility;
    }

    public Long getVisibility() 
    {
        return visibility;
    }
    public void setDescription(String description) 
    {
        this.description = description;
    }

    public String getDescription() 
    {
        return description;
    }
    public void setDirId(Long dirId) 
    {
        this.dirId = dirId;
    }

    public Long getDirId() 
    {
        return dirId;
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this,ToStringStyle.MULTI_LINE_STYLE)
            .append("materialId", getMaterialId())
            .append("materialName", getMaterialName())
            .append("path", getPath())
            .append("url", getUrl())
            .append("type", getType())
            .append("status", getStatus())
            .append("uploadUser", getUploadUser())
            .append("uploadTime", getUploadTime())
            .append("updateTime", getUpdateTime())
            .append("size", getSize())
            .append("extension", getExtension())
            .append("resolution", getResolution())
            .append("duration", getDuration())
            .append("createTime", getCreateTime())
            .append("visibility", getVisibility())
            .append("description", getDescription())
            .append("dirId", getDirId())
            .toString();
    }
}
