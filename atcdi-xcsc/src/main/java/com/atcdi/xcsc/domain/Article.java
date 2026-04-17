package com.atcdi.xcsc.domain;

import com.alibaba.druid.util.DaemonThreadFactory;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import com.atcdi.common.annotation.Excel;
import com.atcdi.common.core.domain.BaseEntity;

import java.util.Date;
import java.util.List;

/**
 * 稿件对象 article
 *
 * @author atcdi
 * @date 2025-12-31
 */
@Data
public class Article extends BaseEntity
{
    private static final long serialVersionUID = 1L;

    /**  */
    private Long id;

    /** 文章标题 */
    @Excel(name = "文章标题")
    private String title;

    /** 文章内容 */
    @Excel(name = "文章内容")
    private String content;

    /** 审核状态 0待审核 1已审核 */
    @Excel(name = "审核状态 0待审核 1已审核")
    private Long approvalStatus;

    /** 作者姓名 */
    @Excel(name = "作者姓名")
    private String authorName;

    /** 栏花 */
    @Excel(name = "栏花")
    private String columnOrnamentUrl;

    /** 初审人 */
    @Excel(name = "初审人")
    private String reviewer;

    /** 终审人 */
    @Excel(name = "终审人")
    private String finalReviewer;

    /** 审核凭证地址 */
    @Excel(name = "审核凭证地址")
    private String auditVoucherUrl;
 
    /** 审批人 */
    @Excel(name = "审批人")
    private String approver;

    /** 审批时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @Excel(name = "审批时间")
    private Date approvalTime;

    /** 审批意见 */
    @Excel(name = "审批意见")
    private String approvalComments;

    /**
     * 开始时间
     */
    @Excel(name = "开始时间")
    private String startTime;

    /**
     * 结束时间
     */
    @Excel(name = "结束时间")
    private String endTime;

    /**
     * 创建人
     */
    @Excel(name = "创建人")
    private String createBy;

    /**
     * 创建人列表（用于 IN 查询）
     */
    private List<String> createByList;

    /**
     * 附件地址
     */
    @Excel(name = "附件地址")
    private String attachmentUrl;

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getId()
    {
        return id;
    }
    public void setTitle(String title)
    {
        this.title = title;
    }

    public String getTitle()
    {
        return title;
    }
    public void setContent(String content)
    {
        this.content = content;
    }

    public String getContent()
    {
        return content;
    }
    public void setApprovalStatus(Long approvalStatus)
    {
        this.approvalStatus = approvalStatus;
    }

    public Long getApprovalStatus()
    {
        return approvalStatus;
    }
    public void setAuthorName(String authorName)
    {
        this.authorName = authorName;
    }

    public String getAuthorName()
    {
        return authorName;
    }
    public void setColumnOrnamentUrl(String columnOrnamentUrl)
    {
        this.columnOrnamentUrl = columnOrnamentUrl;
    }

    public String getColumnOrnamentUrl()
    {
        return columnOrnamentUrl;
    }
    public void setApprover(String approver)
    {
        this.approver = approver;
    }

    public String getApprover()
    {
        return approver;
    }
    public void setApprovalTime(Date approvalTime)
    {
        this.approvalTime = approvalTime;
    }

    public Date getApprovalTime()
    {
        return approvalTime;
    }
    public void setApprovalComments(String approvalComments)
    {
        this.approvalComments = approvalComments;
    }

    public String getApprovalComments()
    {
        return approvalComments;
    }

    public List<String> getCreateByList() {
        return createByList;
    }

    public void setCreateByList(List<String> createByList) {
        this.createByList = createByList;
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this,ToStringStyle.MULTI_LINE_STYLE)
                .append("id", getId())
                .append("title", getTitle())
                .append("content", getContent())
                .append("approvalStatus", getApprovalStatus())
                .append("authorName", getAuthorName())
                .append("createTime", getCreateTime())
                .append("createBy", getCreateBy())
                .append("columnOrnamentUrl", getColumnOrnamentUrl())
                .append("reviewer", getReviewer())
                .append("finalReviewer", getFinalReviewer())
                .append("auditVoucherUrl", getAuditVoucherUrl())
                .append("approver", getApprover())
                .append("approvalTime", getApprovalTime())
                .append("approvalComments", getApprovalComments())
                .toString();
    }
}