package com.ruoyi.framework.interceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import com.ruoyi.common.tenant.TenantContextHolder;

/**
 * 平台专属接口拦截器：SaaS 下把平台/开发向板块与租户身份隔离
 *
 * 拦截路径（注册见 ResourcesConfig）：
 * - /monitor/server/**  服务监控：暴露平台主机 CPU/内存/JVM 内部信息
 * - /monitor/job/**     定时任务：全局内存调度器（SysJobServiceImpl.init 已禁用租户任务加载），
 *                       租户启停/执行会影响全局且执行线程无租户上下文，各租户库 job_id 还会 JobKey 冲突
 * - /tool/gen/**        代码生成：开发工具
 * - /monitor/cache      缓存监控首页：redis 全局服务信息；其子接口对租户按 sy:{租户码}: 前缀隔离（见 CacheController）
 *
 * 命中路径但非平台身份 → 403。菜单裁剪（sql/upgrade/biz/V1.1__trim_tenant_admin_menus.sql）
 * 只是界面收口，admin 拥有 *:*:* 通配权限，此拦截器才是服务端边界。
 */
@Component
public class PlatformOnlyPathInterceptor implements HandlerInterceptor
{
    @Override
    public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
            @NonNull Object handler) throws Exception
    {
        if (TenantContextHolder.isPlatform())
        {
            return true;
        }
        response.setStatus(403);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"msg\":\"该板块仅平台管理员可用\",\"code\":403}");
        return false;
    }
}
