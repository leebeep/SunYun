package com.ruoyi.web.controller.platform;

import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.bonded.service.PlatformDashboardService;
import com.ruoyi.bonded.service.TenantProvisionService;
import com.ruoyi.bonded.service.TenantSchemaUpgradeService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.system.domain.SysTenant;
import com.ruoyi.system.domain.SysTenantCustomsClient;

/**
 * SaaS 平台运营后台接口（仅限平台超级管理员访问）
 */
@RestController
@RequestMapping("/platform")
public class PlatformTenantController
{
    @Autowired
    private TenantProvisionService provisionService;

    @Autowired
    private PlatformDashboardService dashboardService;

    @Autowired
    private TenantSchemaUpgradeService schemaUpgradeService;

    private void requirePlatformAdmin()
    {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null || !loginUser.isPlatform())
        {
            throw new ServiceException("无权访问平台运营后台", 403);
        }
    }

    /** 平台运营看板（首页）：租户/用户/单量/客户端跨租户聚合统计 */
    @GetMapping("/dashboard/stats")
    public AjaxResult dashboardStats()
    {
        requirePlatformAdmin();
        return AjaxResult.success(dashboardService.stats());
    }

    @GetMapping("/tenant/list")
    public AjaxResult listTenants(SysTenant query)
    {
        requirePlatformAdmin();
        return AjaxResult.success(provisionService.listTenants(query));
    }

    /** 各租户业务库/镜像库当前结构版本与待升级脚本数（只读） */
    @GetMapping("/schema/status")
    public AjaxResult schemaStatus()
    {
        requirePlatformAdmin();
        return AjaxResult.success(schemaUpgradeService.status());
    }

    /** 全部启用租户批量执行结构增量升级（Redis 锁防并发，逐租户异常隔离） */
    @PostMapping("/schema/upgrade")
    public AjaxResult upgradeAllSchema()
    {
        requirePlatformAdmin();
        return AjaxResult.success(schemaUpgradeService.upgradeAll(SecurityUtils.getUsername()));
    }

    /** 单租户执行结构增量升级（失败重试 / 存量库补打基线标记） */
    @PostMapping("/schema/upgrade/{tenantCode}")
    public AjaxResult upgradeTenantSchema(@PathVariable String tenantCode)
    {
        requirePlatformAdmin();
        return AjaxResult.success(schemaUpgradeService.upgradeTenant(tenantCode, SecurityUtils.getUsername()));
    }

    @GetMapping("/tenant/{tenantId}")
    public AjaxResult getTenant(@PathVariable Long tenantId)
    {
        requirePlatformAdmin();
        return AjaxResult.success(provisionService.getTenant(tenantId));
    }

    @PostMapping("/tenant")
    public AjaxResult createTenant(@RequestBody TenantCreateReq req)
    {
        requirePlatformAdmin();
        Map<String, Object> result = provisionService.provisionTenant(req, req.getInitAdminPassword());
        return AjaxResult.success(result);
    }

    @PutMapping("/tenant")
    public AjaxResult updateTenant(@RequestBody SysTenant tenant)
    {
        requirePlatformAdmin();
        provisionService.updateTenant(tenant);
        return AjaxResult.success();
    }

    @GetMapping("/client/list")
    public AjaxResult listClients(@RequestParam(required = false) String tenantCode)
    {
        requirePlatformAdmin();
        return AjaxResult.success(provisionService.listClients(tenantCode));
    }

    @PutMapping("/client")
    public AjaxResult updateClient(@RequestBody SysTenantCustomsClient client)
    {
        requirePlatformAdmin();
        provisionService.updateClient(client);
        return AjaxResult.success();
    }

    @PostMapping("/client/{tenantId}/reset-password")
    public AjaxResult resetMirrorPassword(@PathVariable Long tenantId)
    {
        requirePlatformAdmin();
        return AjaxResult.success(provisionService.resetMirrorPassword(tenantId));
    }

    /** 生成企业海关客户端隧道接入包（新密钥对 + 填充配置的 zip，Base64 随 JSON 返回） */
    @PostMapping("/client/{tenantId}/tunnel-package")
    public AjaxResult makeTunnelPackage(@PathVariable Long tenantId,
                                        @RequestBody(required = false) TunnelPackageReq req)
    {
        requirePlatformAdmin();
        TunnelPackageReq body = req != null ? req : new TunnelPackageReq();
        return AjaxResult.success(provisionService.makeTunnelPackage(
                tenantId, body.getServer(), body.getSport(), body.getRport(), body.getLport()));
    }

    /** 隧道网关平台默认地址（后台配置一次全平台生效；未配置时回退环境变量 SYYN_TUNNEL_HOST） */
    @GetMapping("/tunnel/default")
    public AjaxResult tunnelDefault()
    {
        requirePlatformAdmin();
        Map<String, Object> def = new HashMap<>();
        def.put("server", provisionService.getPlatformTunnelHost());
        return AjaxResult.success(def);
    }

    /** 配置隧道网关平台默认地址 */
    @PutMapping("/tunnel/default")
    public AjaxResult saveTunnelDefault(@RequestBody Map<String, String> body)
    {
        requirePlatformAdmin();
        provisionService.savePlatformTunnelHost(body != null ? body.get("server") : null);
        return AjaxResult.success();
    }

    public static class TunnelPackageReq
    {
        private String server;
        private Integer sport;
        private Integer rport;
        private Integer lport;

        public String getServer() { return server; }
        public void setServer(String server) { this.server = server; }
        public Integer getSport() { return sport; }
        public void setSport(Integer sport) { this.sport = sport; }
        public Integer getRport() { return rport; }
        public void setRport(Integer rport) { this.rport = rport; }
        public Integer getLport() { return lport; }
        public void setLport(Integer lport) { this.lport = lport; }
    }

    @GetMapping("/log/list")
    public AjaxResult listLogs(@RequestParam(required = false) String tenantCode)
    {
        requirePlatformAdmin();
        return AjaxResult.success(provisionService.listOperLogs(tenantCode));
    }

    public static class TenantCreateReq extends SysTenant
    {
        private static final long serialVersionUID = 1L;
        private String initAdminPassword;

        public String getInitAdminPassword() { return initAdminPassword; }
        public void setInitAdminPassword(String initAdminPassword) { this.initAdminPassword = initAdminPassword; }
    }
}
