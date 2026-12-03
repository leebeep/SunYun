package com.ruoyi.framework.web.service;

import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import com.ruoyi.common.constant.CacheConstants;
import com.ruoyi.common.constant.Constants;
import com.ruoyi.common.constant.UserConstants;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.exception.user.BlackListException;
import com.ruoyi.common.exception.user.CaptchaException;
import com.ruoyi.common.exception.user.CaptchaExpireException;
import com.ruoyi.common.exception.user.UserNotExistsException;
import com.ruoyi.common.exception.user.UserPasswordNotMatchException;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.MessageUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.ip.IpUtils;
import com.ruoyi.framework.manager.AsyncManager;
import com.ruoyi.framework.manager.factory.AsyncFactory;
import com.ruoyi.framework.security.context.AuthenticationContextHolder;
import com.ruoyi.system.service.ISysConfigService;
import com.ruoyi.system.service.ISysUserService;

/**
 * 登录校验方法
 * 
 * @author ruoyi
 */
@Component
public class SysLoginService
{
    @Autowired
    private TokenService tokenService;

    @Resource
    private AuthenticationManager authenticationManager;

    @Autowired
    private RedisCache redisCache;
    
    @Autowired
    private ISysUserService userService;

    @Autowired
    private ISysConfigService configService;

    @Autowired
    private com.ruoyi.system.mapper.SysTenantMapper sysTenantMapper;

    /**
     * SaaS 登录验证（支持租户简码、18位统一社会信用代码，以及 platform 平台管理员登录）
     */
    public String login(String tenantCode, String username, String password, String code, String uuid)
    {
        if (StringUtils.isEmpty(tenantCode))
        {
            throw new ServiceException("请输入企业编码或统一社会信用代码");
        }
        String codeTrim = tenantCode.trim();
        if (com.ruoyi.common.tenant.TenantContext.PLATFORM_CODE.equalsIgnoreCase(codeTrim))
        {
            return loginPlatform(username, password, code, uuid);
        }
        com.ruoyi.system.domain.SysTenant tenant = sysTenantMapper.selectByCodeOrCredit(codeTrim);
        if (tenant == null)
        {
            throw new ServiceException("企业编码或统一社会信用代码不存在");
        }
        if (!"0".equals(tenant.getStatus()))
        {
            throw new ServiceException("该企业账号已停用，请联系平台管理员");
        }
        if (tenant.isExpired())
        {
            throw new ServiceException("该企业服务已到期，请联系平台管理员续费");
        }
        try
        {
            com.ruoyi.common.tenant.TenantContextHolder.set(com.ruoyi.common.tenant.TenantContext.ofTenant(
                    tenant.getTenantId(), tenant.getTenantCode(), tenant.getBizDbName(), tenant.getMirrorDbName()));
            // 验证码校验
            validateCaptcha(username, code, uuid);
            // 登录前置校验
            loginPreCheck(username, password);
            // 用户验证
            Authentication authentication = null;
            try
            {
                UsernamePasswordAuthenticationToken authenticationToken = new UsernamePasswordAuthenticationToken(username, password);
                AuthenticationContextHolder.setContext(authenticationToken);
                authentication = authenticationManager.authenticate(authenticationToken);
            }
            catch (Exception e)
            {
                if (e instanceof BadCredentialsException)
                {
                    AsyncManager.me().execute(AsyncFactory.recordLogininfor(username, Constants.LOGIN_FAIL, MessageUtils.message("user.password.not.match")));
                    throw new UserPasswordNotMatchException();
                }
                else
                {
                    AsyncManager.me().execute(AsyncFactory.recordLogininfor(username, Constants.LOGIN_FAIL, e.getMessage()));
                    throw new ServiceException(e.getMessage());
                }
            }
            finally
            {
                AuthenticationContextHolder.clearContext();
            }
            AsyncManager.me().execute(AsyncFactory.recordLogininfor(username, Constants.LOGIN_SUCCESS, MessageUtils.message("user.login.success")));
            LoginUser loginUser = (LoginUser) authentication.getPrincipal();
            loginUser.setTenantId(tenant.getTenantId());
            loginUser.setTenantCode(tenant.getTenantCode());
            loginUser.setBizDbName(tenant.getBizDbName());
            loginUser.setMirrorDbName(tenant.getMirrorDbName());
            loginUser.setPlatform(false);
            recordLoginInfo(loginUser.getUserId());
            return tokenService.createToken(loginUser);
        }
        finally
        {
            com.ruoyi.common.tenant.TenantContextHolder.clear();
        }
    }

    private String loginPlatform(String username, String password, String code, String uuid)
    {
        try
        {
            com.ruoyi.common.tenant.TenantContextHolder.set(com.ruoyi.common.tenant.TenantContext.platform());
            String verifyKey = "sy:" + com.ruoyi.common.tenant.TenantContext.PLATFORM_CODE + ":"
                    + CacheConstants.CAPTCHA_CODE_KEY + StringUtils.nvl(uuid, "");
            String captcha = redisCache.getCacheObject(verifyKey);
            if (StringUtils.isNotEmpty(code))
            {
                if (captcha == null)
                {
                    throw new CaptchaExpireException();
                }
                redisCache.deleteObject(verifyKey);
                if (!code.equalsIgnoreCase(captcha))
                {
                    throw new CaptchaException();
                }
            }
            com.ruoyi.system.domain.SysPlatformUser pUser = sysTenantMapper.selectPlatformUserByName(username);
            if (pUser == null || !"0".equals(pUser.getStatus()))
            {
                throw new ServiceException("平台管理员账号不存在或已停用");
            }
            if (!com.ruoyi.common.utils.SecurityUtils.matchesPassword(password, pUser.getPassword()))
            {
                throw new UserPasswordNotMatchException();
            }
            com.ruoyi.common.core.domain.entity.SysUser sysUser = new com.ruoyi.common.core.domain.entity.SysUser();
            sysUser.setUserId(pUser.getUserId());
            sysUser.setUserName(pUser.getUserName());
            sysUser.setNickName(pUser.getNickName());
            sysUser.setStatus("0");
            java.util.Set<String> perms = new java.util.HashSet<>();
            perms.add("*:*:*");
            LoginUser loginUser = new LoginUser(pUser.getUserId(), 0L, sysUser, perms);
            loginUser.setTenantId(0L);
            loginUser.setTenantCode(com.ruoyi.common.tenant.TenantContext.PLATFORM_CODE);
            loginUser.setPlatform(true);
            return tokenService.createToken(loginUser);
        }
        finally
        {
            com.ruoyi.common.tenant.TenantContextHolder.clear();
        }
    }

    /**
     * 兼容旧签名
     */
    public String login(String username, String password, String code, String uuid)
    {
        return login(com.ruoyi.common.tenant.TenantContext.PLATFORM_CODE, username, password, code, uuid);
    }

    /**
     * 校验验证码
     * 
     * @param username 用户名
     * @param code 验证码
     * @param uuid 唯一标识
     * @return 结果
     */
    public void validateCaptcha(String username, String code, String uuid)
    {
        boolean captchaEnabled = configService.selectCaptchaEnabled();
        if (captchaEnabled)
        {
            String verifyKey = "sy:" + com.ruoyi.common.tenant.TenantContextHolder.getTenantCode() + ":"
                    + CacheConstants.CAPTCHA_CODE_KEY + StringUtils.nvl(uuid, "");
            String captcha = redisCache.getCacheObject(verifyKey);
            if (captcha == null)
            {
                AsyncManager.me().execute(AsyncFactory.recordLogininfor(username, Constants.LOGIN_FAIL, MessageUtils.message("user.jcaptcha.expire")));
                throw new CaptchaExpireException();
            }
            redisCache.deleteObject(verifyKey);
            if (!code.equalsIgnoreCase(captcha))
            {
                AsyncManager.me().execute(AsyncFactory.recordLogininfor(username, Constants.LOGIN_FAIL, MessageUtils.message("user.jcaptcha.error")));
                throw new CaptchaException();
            }
        }
    }

    /**
     * 登录前置校验
     * @param username 用户名
     * @param password 用户密码
     */
    public void loginPreCheck(String username, String password)
    {
        // 用户名或密码为空 错误
        if (StringUtils.isEmpty(username) || StringUtils.isEmpty(password))
        {
            AsyncManager.me().execute(AsyncFactory.recordLogininfor(username, Constants.LOGIN_FAIL, MessageUtils.message("not.null")));
            throw new UserNotExistsException();
        }
        // 密码如果不在指定范围内 错误
        if (password.length() < UserConstants.PASSWORD_MIN_LENGTH
                || password.length() > UserConstants.PASSWORD_MAX_LENGTH)
        {
            AsyncManager.me().execute(AsyncFactory.recordLogininfor(username, Constants.LOGIN_FAIL, MessageUtils.message("user.password.not.match")));
            throw new UserPasswordNotMatchException();
        }
        // 用户名不在指定范围内 错误
        if (username.length() < UserConstants.USERNAME_MIN_LENGTH
                || username.length() > UserConstants.USERNAME_MAX_LENGTH)
        {
            AsyncManager.me().execute(AsyncFactory.recordLogininfor(username, Constants.LOGIN_FAIL, MessageUtils.message("user.password.not.match")));
            throw new UserPasswordNotMatchException();
        }
        // IP黑名单校验
        String blackStr = configService.selectConfigByKey("sys.login.blackIPList");
        if (IpUtils.isMatchedIp(blackStr, IpUtils.getIpAddr()))
        {
            AsyncManager.me().execute(AsyncFactory.recordLogininfor(username, Constants.LOGIN_FAIL, MessageUtils.message("login.blocked")));
            throw new BlackListException();
        }
    }

    /**
     * 记录登录信息
     *
     * @param userId 用户ID
     */
    public void recordLoginInfo(Long userId)
    {
        userService.updateLoginInfo(userId, IpUtils.getIpAddr(), DateUtils.getNowDate());
    }
}
