package com.ruoyi.web.controller.platform;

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
import com.ruoyi.bonded.service.TenantProvisionService;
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

    private void requirePlatformAdmin()
    {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null || !loginUser.isPlatform())
        {
            throw new ServiceException("无权访问平台运营后台", 403);
        }
    }

    @GetMapping("/tenant/list")
    public AjaxResult listTenants(SysTenant query)
    {
        requirePlatformAdmin();
        return AjaxResult.success(provisionService.listTenants(query));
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
