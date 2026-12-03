package com.ruoyi.bonded.task;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import com.ruoyi.common.tenant.TenantContext;
import com.ruoyi.common.tenant.TenantContextHolder;
import com.ruoyi.system.domain.SysTenant;
import com.ruoyi.system.mapper.SysTenantMapper;

/**
 * SaaS 多租户定时任务执行器：带 Redis 分布式锁 + 逐租户上下文切换 + 异常隔离
 */
@Component
public class TenantTaskRunner
{
    private static final Logger log = LoggerFactory.getLogger(TenantTaskRunner.class);

    @Autowired
    private SysTenantMapper sysTenantMapper;

    @Autowired
    private RedisTemplate<Object, Object> redisTemplate;

    public void runForAllActiveTenants(String taskName, long lockSeconds, Consumer<SysTenant> action)
    {
        String lockKey = "br:platform:task_lock:" + taskName;
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", lockSeconds, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(locked))
        {
            return;
        }
        try
        {
            List<SysTenant> tenants = sysTenantMapper.selectActiveTenants();
            if (tenants == null || tenants.isEmpty())
            {
                return;
            }
            for (SysTenant tenant : tenants)
            {
                try
                {
                    TenantContextHolder.set(TenantContext.ofTenant(
                            tenant.getTenantId(),
                            tenant.getTenantCode(),
                            tenant.getBizDbName(),
                            tenant.getMirrorDbName()));
                    action.accept(tenant);
                }
                catch (Exception e)
                {
                    log.error("[SaaS Task:{}] 租户[{}]执行异常", taskName, tenant.getTenantCode(), e);
                }
                finally
                {
                    TenantContextHolder.clear();
                }
            }
        }
        finally
        {
            redisTemplate.delete(lockKey);
        }
    }
}
