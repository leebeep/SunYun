package com.ruoyi.web.controller.system;

import java.util.Date;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.constant.Constants;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.entity.SysMenu;
import com.ruoyi.common.core.domain.entity.SysUser;
import com.ruoyi.common.core.domain.model.LoginBody;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.core.text.Convert;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.framework.web.service.SysLoginService;
import com.ruoyi.framework.web.service.SysPermissionService;
import com.ruoyi.framework.web.service.TokenService;
import com.ruoyi.system.service.ISysConfigService;
import com.ruoyi.system.service.ISysMenuService;

/**
 * 登录验证
 * 
 * @author ruoyi
 */
@RestController
public class SysLoginController
{
    @Autowired
    private SysLoginService loginService;

    @Autowired
    private ISysMenuService menuService;

    @Autowired
    private SysPermissionService permissionService;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private ISysConfigService configService;

    /**
     * 登录方法
     * 
     * @param loginBody 登录信息
     * @return 结果
     */
    @PostMapping("/login")
    public AjaxResult login(@RequestBody LoginBody loginBody)
    {
        AjaxResult ajax = AjaxResult.success();
        // 生成令牌
        String token = loginService.login(loginBody.getTenantCode(), loginBody.getUsername(), loginBody.getPassword(), loginBody.getCode(),
                loginBody.getUuid());
        ajax.put(Constants.TOKEN, token);
        return ajax;
    }

    /**
     * 获取用户信息
     * 
     * @return 用户信息
     */
    @GetMapping("getInfo")
    public AjaxResult getInfo()
    {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        SysUser user = loginUser.getUser();
        if (loginUser.isPlatform())
        {
            AjaxResult ajax = AjaxResult.success();
            ajax.put("user", user);
            ajax.put("roles", java.util.Collections.singleton("platform_admin"));
            ajax.put("permissions", loginUser.getPermissions());
            ajax.put("isPlatform", true);
            ajax.put("tenantCode", loginUser.getTenantCode());
            ajax.put("isDefaultModifyPwd", false);
            ajax.put("isPasswordExpired", false);
            return ajax;
        }
        // 角色集合
        Set<String> roles = permissionService.getRolePermission(user);
        // 权限集合
        Set<String> permissions = permissionService.getMenuPermission(user);
        if (!loginUser.getPermissions().equals(permissions))
        {
            loginUser.setPermissions(permissions);
            tokenService.refreshToken(loginUser);
        }
        AjaxResult ajax = AjaxResult.success();
        ajax.put("user", user);
        ajax.put("roles", roles);
        ajax.put("permissions", permissions);
        ajax.put("isPlatform", false);
        ajax.put("tenantCode", loginUser.getTenantCode());
        ajax.put("pwdChrtype", getSysAccountChrtype());
        ajax.put("isDefaultModifyPwd", initPasswordIsModify(user.getPwdUpdateDate()));
        ajax.put("isPasswordExpired", passwordIsExpiration(user.getPwdUpdateDate()));
        return ajax;
    }

    /**
     * 获取路由信息
     * 
     * @return 路由信息
     */
    @GetMapping("getRouters")
    public AjaxResult getRouters()
    {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser != null && loginUser.isPlatform())
        {
            return AjaxResult.success(buildPlatformRouters());
        }
        Long userId = SecurityUtils.getUserId();
        List<SysMenu> menus = menuService.selectMenuTreeByUserId(userId);
        return AjaxResult.success(menuService.buildMenus(menus));
    }

    private List<com.ruoyi.system.domain.vo.RouterVo> buildPlatformRouters()
    {
        com.ruoyi.system.domain.vo.RouterVo root = new com.ruoyi.system.domain.vo.RouterVo();
        root.setName("Platform");
        root.setPath("/platform");
        root.setHidden(false);
        root.setRedirect("noRedirect");
        root.setComponent("Layout");
        root.setAlwaysShow(true);
        root.setMeta(new com.ruoyi.system.domain.vo.MetaVo("平台运营", "system", false, null));

        java.util.List<com.ruoyi.system.domain.vo.RouterVo> children = new java.util.ArrayList<>();

        com.ruoyi.system.domain.vo.RouterVo tenantMenu = new com.ruoyi.system.domain.vo.RouterVo();
        tenantMenu.setName("PlatformTenant");
        tenantMenu.setPath("tenant");
        tenantMenu.setHidden(false);
        tenantMenu.setComponent("platform/tenant/index");
        tenantMenu.setMeta(new com.ruoyi.system.domain.vo.MetaVo("企业租户管理", "peoples", false, null));
        children.add(tenantMenu);

        com.ruoyi.system.domain.vo.RouterVo clientMenu = new com.ruoyi.system.domain.vo.RouterVo();
        clientMenu.setName("PlatformClient");
        clientMenu.setPath("client");
        clientMenu.setHidden(false);
        clientMenu.setComponent("platform/client/index");
        clientMenu.setMeta(new com.ruoyi.system.domain.vo.MetaVo("海关客户端管理", "server", false, null));
        children.add(clientMenu);

        // 企业数据查询（方案C：概览 + 下钻，平台跨租户只读查看企业申报数据）
        com.ruoyi.system.domain.vo.RouterVo entDataMenu = new com.ruoyi.system.domain.vo.RouterVo();
        entDataMenu.setName("PlatformEntData");
        entDataMenu.setPath("entdata");
        entDataMenu.setHidden(false);
        entDataMenu.setComponent("platform/entdata/index");
        entDataMenu.setMeta(new com.ruoyi.system.domain.vo.MetaVo("企业数据查询", "eye-open", false, null));
        children.add(entDataMenu);

        root.setChildren(children);
        return java.util.Collections.singletonList(root);
    }

    // 获取用户密码自定义配置规则
    public String getSysAccountChrtype()
    {
        return Convert.toStr(configService.selectConfigByKey("sys.account.chrtype"), "0");
    }

    // 检查初始密码是否提醒修改
    public boolean initPasswordIsModify(Date pwdUpdateDate)
    {
        Integer initPasswordModify = Convert.toInt(configService.selectConfigByKey("sys.account.initPasswordModify"));
        return initPasswordModify != null && initPasswordModify == 1 && pwdUpdateDate == null;
    }

    // 检查密码是否过期
    public boolean passwordIsExpiration(Date pwdUpdateDate)
    {
        Integer passwordValidateDays = Convert.toInt(configService.selectConfigByKey("sys.account.passwordValidateDays"));
        if (passwordValidateDays != null && passwordValidateDays > 0)
        {
            if (StringUtils.isNull(pwdUpdateDate))
            {
                // 如果从未修改过初始密码，直接提醒过期
                return true;
            }
            Date nowDate = DateUtils.getNowDate();
            return DateUtils.differentDaysByMillisecond(nowDate, pwdUpdateDate) > passwordValidateDays;
        }
        return false;
    }
}
