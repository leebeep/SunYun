package com.ruoyi.bonded.config;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import com.ruoyi.bonded.service.TenantSchemaUpgradeService;

/**
 * 应用启动后自动检查租户库结构版本并执行增量升级脚本（sql/upgrade/**）
 *
 * - 部署新版本后重启即完成全部启用租户的增量升级，无需逐库手工执行
 * - 无待升级脚本时仅为每租户两次轻量 SELECT，重复执行无副作用
 * - 执行失败不影响应用启动，可在平台运营后台查看状态并手动重试
 * - br.schema.auto-upgrade 设为 false 可关闭
 */
@Component
public class SchemaUpgradeStartupRunner implements ApplicationRunner
{
    private static final Logger log = LoggerFactory.getLogger(SchemaUpgradeStartupRunner.class);

    @Autowired
    private TenantSchemaUpgradeService schemaUpgradeService;

    @Value("${br.schema.auto-upgrade:true}")
    private boolean autoUpgrade;

    @Override
    public void run(ApplicationArguments args)
    {
        if (!autoUpgrade)
        {
            return;
        }
        try
        {
            Map<String, Object> result = schemaUpgradeService.upgradeAll("system-startup");
            if (Boolean.TRUE.equals(result.get("locked")))
            {
                log.info("[SchemaUpgrade] 启动检查：已有升级任务在执行，跳过");
                return;
            }
            log.info("[SchemaUpgrade] 启动检查完成: 租户数={}, 失败={}", result.get("results") == null ? 0
                    : ((java.util.List<?>) result.get("results")).size(), result.get("failed"));
        }
        catch (Exception e)
        {
            log.error("[SchemaUpgrade] 启动自动升级执行失败（不影响应用启动，可在平台后台重试）", e);
        }
    }
}
