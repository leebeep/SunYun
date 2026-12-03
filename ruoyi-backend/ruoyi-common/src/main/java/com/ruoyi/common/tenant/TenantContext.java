package com.ruoyi.common.tenant;

import java.io.Serializable;

/**
 * 当前请求的 SaaS 租户上下文
 */
public class TenantContext implements Serializable
{
    private static final long serialVersionUID = 1L;

    public static final String PLATFORM_CODE = "platform";

    private final Long tenantId;
    private final String tenantCode;
    private final String bizDbName;
    private final String mirrorDbName;
    private final boolean platform;

    public TenantContext(Long tenantId, String tenantCode, String bizDbName, String mirrorDbName, boolean platform)
    {
        this.tenantId = tenantId;
        this.tenantCode = tenantCode;
        this.bizDbName = bizDbName;
        this.mirrorDbName = mirrorDbName;
        this.platform = platform;
    }

    public static TenantContext platform()
    {
        return new TenantContext(0L, PLATFORM_CODE, "sy_platform", null, true);
    }

    public static TenantContext ofTenant(Long tenantId, String tenantCode, String bizDbName, String mirrorDbName)
    {
        return new TenantContext(tenantId, tenantCode, bizDbName, mirrorDbName, false);
    }

    public Long getTenantId()
    {
        return tenantId;
    }

    public String getTenantCode()
    {
        return tenantCode;
    }

    public String getBizDbName()
    {
        return bizDbName;
    }

    public String getMirrorDbName()
    {
        return mirrorDbName;
    }

    public boolean isPlatform()
    {
        return platform;
    }
}
