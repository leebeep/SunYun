package com.ruoyi.system.domain;

import java.io.Serializable;
import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * SaaS 租户主表 sys_tenant（存于 sy_platform）
 */
public class SysTenant implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long tenantId;
    private String tenantCode;
    private String creditCode;
    private String tenantName;
    private String enterpCd;
    private String bizDbName;
    private String mirrorDbName;
    /** 状态（0正常 1停用） */
    private String status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date expireTime;
    /** 最大用户数配额（0不限制） */
    private Integer maxUsers;
    private String contactName;
    private String contactPhone;
    private String createBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
    private String updateBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;
    private String remark;

    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public String getTenantCode() { return tenantCode; }
    public void setTenantCode(String tenantCode) { this.tenantCode = tenantCode; }
    public String getCreditCode() { return creditCode; }
    public void setCreditCode(String creditCode) { this.creditCode = creditCode; }
    public String getTenantName() { return tenantName; }
    public void setTenantName(String tenantName) { this.tenantName = tenantName; }
    public String getEnterpCd() { return enterpCd; }
    public void setEnterpCd(String enterpCd) { this.enterpCd = enterpCd; }
    public String getBizDbName() { return bizDbName; }
    public void setBizDbName(String bizDbName) { this.bizDbName = bizDbName; }
    public String getMirrorDbName() { return mirrorDbName; }
    public void setMirrorDbName(String mirrorDbName) { this.mirrorDbName = mirrorDbName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Date getExpireTime() { return expireTime; }
    public void setExpireTime(Date expireTime) { this.expireTime = expireTime; }
    public Integer getMaxUsers() { return maxUsers; }
    public void setMaxUsers(Integer maxUsers) { this.maxUsers = maxUsers; }
    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }
    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
    public String getCreateBy() { return createBy; }
    public void setCreateBy(String createBy) { this.createBy = createBy; }
    public Date getCreateTime() { return createTime; }
    public void setCreateTime(Date createTime) { this.createTime = createTime; }
    public String getUpdateBy() { return updateBy; }
    public void setUpdateBy(String updateBy) { this.updateBy = updateBy; }
    public Date getUpdateTime() { return updateTime; }
    public void setUpdateTime(Date updateTime) { this.updateTime = updateTime; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }

    public boolean isExpired()
    {
        return expireTime != null && expireTime.before(new Date());
    }

    public boolean isActive()
    {
        return "0".equals(status) && !isExpired();
    }
}
