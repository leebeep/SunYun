package com.ruoyi.common.tenant;

import java.util.regex.Pattern;

/**
 * 基于 ThreadLocal 的 SaaS 租户上下文持有器
 */
public final class TenantContextHolder
{
    private static final ThreadLocal<TenantContext> HOLDER = new ThreadLocal<>();

    /** 合法租户简码：3~16 位小写字母或数字，字母开头 */
    public static final Pattern TENANT_CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9]{2,15}$");

    /** 合法业务库名白名单 */
    public static final Pattern BIZ_DB_PATTERN = Pattern.compile("^sy_tenant_[a-z][a-z0-9]{2,15}$");

    /** 合法镜像库名白名单 */
    public static final Pattern MIRROR_DB_PATTERN = Pattern.compile("^sy_mirror_[a-z][a-z0-9]{2,15}$");

    private TenantContextHolder()
    {
    }

    public static void set(TenantContext context)
    {
        if (context == null)
        {
            HOLDER.remove();
            return;
        }
        if (!context.isPlatform())
        {
            validateBizDb(context.getBizDbName());
            if (context.getMirrorDbName() != null)
            {
                validateMirrorDb(context.getMirrorDbName());
            }
        }
        HOLDER.set(context);
    }

    public static TenantContext get()
    {
        return HOLDER.get();
    }

    public static String getTenantCode()
    {
        TenantContext ctx = HOLDER.get();
        return ctx == null ? TenantContext.PLATFORM_CODE : ctx.getTenantCode();
    }

    public static String getBizDbName()
    {
        TenantContext ctx = HOLDER.get();
        return ctx == null ? null : ctx.getBizDbName();
    }

    public static String getMirrorDbName()
    {
        TenantContext ctx = HOLDER.get();
        if (ctx == null || ctx.isPlatform() || ctx.getMirrorDbName() == null)
        {
            throw new IllegalStateException("当前上下文未绑定有效的海关镜像库");
        }
        validateMirrorDb(ctx.getMirrorDbName());
        return ctx.getMirrorDbName();
    }

    public static boolean isPlatform()
    {
        TenantContext ctx = HOLDER.get();
        return ctx == null || ctx.isPlatform();
    }

    public static void clear()
    {
        HOLDER.remove();
    }

    public static void validateTenantCode(String code)
    {
        if (code == null || !TENANT_CODE_PATTERN.matcher(code).matches())
        {
            throw new IllegalArgumentException("非法租户简码（需3~16位小写字母数字且字母开头）: " + code);
        }
    }

    public static void validateBizDb(String dbName)
    {
        if (dbName == null || !BIZ_DB_PATTERN.matcher(dbName).matches())
        {
            throw new IllegalArgumentException("非法业务库名: " + dbName);
        }
    }

    public static void validateMirrorDb(String dbName)
    {
        if (dbName == null || !MIRROR_DB_PATTERN.matcher(dbName).matches())
        {
            throw new IllegalArgumentException("非法海关镜像库名: " + dbName);
        }
    }
}
