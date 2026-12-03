package com.ruoyi.system.domain;

import java.io.Serializable;
import java.util.Date;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * 租户海关客户端接入配置表 sys_tenant_customs_client（存于 sy_platform）
 */
public class SysTenantCustomsClient implements Serializable
{
    private static final long serialVersionUID = 1L;

    private Long id;
    private Long tenantId;
    private String tenantCode;
    private String mirrorDbName;
    private String mirrorDbUser;
    @JsonIgnore
    private String mirrorDbPasswordEnc;
    private String tunnelUser;
    private String tunnelHost;
    private Integer tunnelPort;
    private String sshKeyFingerprint;
    /** 隧道状态（0未签发 1已启用 2已吊销） */
    private String tunnelStatus;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date lastIssuedTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date lastHeartbeatTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;
    private String remark;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public String getTenantCode() { return tenantCode; }
    public void setTenantCode(String tenantCode) { this.tenantCode = tenantCode; }
    public String getMirrorDbName() { return mirrorDbName; }
    public void setMirrorDbName(String mirrorDbName) { this.mirrorDbName = mirrorDbName; }
    public String getMirrorDbUser() { return mirrorDbUser; }
    public void setMirrorDbUser(String mirrorDbUser) { this.mirrorDbUser = mirrorDbUser; }
    public String getMirrorDbPasswordEnc() { return mirrorDbPasswordEnc; }
    public void setMirrorDbPasswordEnc(String mirrorDbPasswordEnc) { this.mirrorDbPasswordEnc = mirrorDbPasswordEnc; }
    public String getTunnelUser() { return tunnelUser; }
    public void setTunnelUser(String tunnelUser) { this.tunnelUser = tunnelUser; }
    public String getTunnelHost() { return tunnelHost; }
    public void setTunnelHost(String tunnelHost) { this.tunnelHost = tunnelHost; }
    public Integer getTunnelPort() { return tunnelPort; }
    public void setTunnelPort(Integer tunnelPort) { this.tunnelPort = tunnelPort; }
    public String getSshKeyFingerprint() { return sshKeyFingerprint; }
    public void setSshKeyFingerprint(String sshKeyFingerprint) { this.sshKeyFingerprint = sshKeyFingerprint; }
    public String getTunnelStatus() { return tunnelStatus; }
    public void setTunnelStatus(String tunnelStatus) { this.tunnelStatus = tunnelStatus; }
    public Date getLastIssuedTime() { return lastIssuedTime; }
    public void setLastIssuedTime(Date lastIssuedTime) { this.lastIssuedTime = lastIssuedTime; }
    public Date getLastHeartbeatTime() { return lastHeartbeatTime; }
    public void setLastHeartbeatTime(Date lastHeartbeatTime) { this.lastHeartbeatTime = lastHeartbeatTime; }
    public Date getCreateTime() { return createTime; }
    public void setCreateTime(Date createTime) { this.createTime = createTime; }
    public Date getUpdateTime() { return updateTime; }
    public void setUpdateTime(Date updateTime) { this.updateTime = updateTime; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
}
