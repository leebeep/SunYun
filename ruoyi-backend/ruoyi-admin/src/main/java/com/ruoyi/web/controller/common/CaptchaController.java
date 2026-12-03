package com.ruoyi.web.controller.common;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import jakarta.annotation.Resource;
import javax.imageio.ImageIO;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.FastByteArrayOutputStream;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.google.code.kaptcha.Producer;
import com.ruoyi.common.config.RuoYiConfig;
import com.ruoyi.common.constant.CacheConstants;
import com.ruoyi.common.constant.Constants;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.utils.sign.Base64;
import com.ruoyi.common.utils.uuid.IdUtils;
import com.ruoyi.system.service.ISysConfigService;

/**
 * 验证码操作处理
 * 
 * @author ruoyi
 */
@RestController
public class CaptchaController
{
    @Resource(name = "captchaProducer")
    private Producer captchaProducer;

    @Resource(name = "captchaProducerMath")
    private Producer captchaProducerMath;

    @Autowired
    private RedisCache redisCache;
    
    @Autowired
    private ISysConfigService configService;

    @Autowired
    private com.ruoyi.system.mapper.SysTenantMapper sysTenantMapper;

    /**
     * 生成验证码（SaaS：未登录时按 tenant 参数解析租户，读取该企业的验证码开关）
     */
    @GetMapping("/captchaImage")
    public AjaxResult getCode(HttpServletResponse response,
            @org.springframework.web.bind.annotation.RequestParam(value = "tenant", required = false) String tenant) throws IOException
    {
        try
        {
            AjaxResult ajax = AjaxResult.success();
            boolean captchaEnabled = resolveCaptchaEnabled(tenant);
            ajax.put("captchaEnabled", captchaEnabled);
            if (!captchaEnabled)
            {
                return ajax;
            }

            // 保存验证码信息（Key 带租户命名空间；匿名/平台上下文固定为 platform）
            String uuid = IdUtils.simpleUUID();
            String verifyKey = "sy:" + com.ruoyi.common.tenant.TenantContextHolder.getTenantCode() + ":"
                    + CacheConstants.CAPTCHA_CODE_KEY + uuid;

            String capStr = null, code = null;
            BufferedImage image = null;

            // 生成验证码
            String captchaType = RuoYiConfig.getCaptchaType();
            if ("math".equals(captchaType))
            {
                String capText = captchaProducerMath.createText();
                capStr = capText.substring(0, capText.lastIndexOf("@"));
                code = capText.substring(capText.lastIndexOf("@") + 1);
                image = captchaProducerMath.createImage(capStr);
            }
            else if ("char".equals(captchaType))
            {
                capStr = code = captchaProducer.createText();
                image = captchaProducer.createImage(capStr);
            }

            redisCache.setCacheObject(verifyKey, code, Constants.CAPTCHA_EXPIRATION, TimeUnit.MINUTES);
            // 转换流信息写出
            FastByteArrayOutputStream os = new FastByteArrayOutputStream();
            try
            {
                ImageIO.write(image, "jpg", os);
            }
            catch (IOException e)
            {
                return AjaxResult.error(e.getMessage());
            }

            ajax.put("uuid", uuid);
            ajax.put("img", Base64.encode(os.toByteArray()));
            return ajax;
        }
        finally
        {
            com.ruoyi.common.tenant.TenantContextHolder.clear();
        }
    }

    /**
     * 解析验证码开关并把租户上下文保持在当前线程（由调用方 finally 统一清理）：
     * 带 tenant 参数且能定位到有效租户时读该租户 sys_config，
     * 否则（平台登录/匿名）默认开启验证码，避免查询平台库不存在的配置表
     */
    private boolean resolveCaptchaEnabled(String tenant)
    {
        if (com.ruoyi.common.utils.StringUtils.isEmpty(tenant)
                || com.ruoyi.common.tenant.TenantContext.PLATFORM_CODE.equalsIgnoreCase(tenant.trim()))
        {
            return true;
        }
        try
        {
            com.ruoyi.system.domain.SysTenant t = sysTenantMapper.selectByCodeOrCredit(tenant.trim());
            if (t == null || !t.isActive())
            {
                return true;
            }
            com.ruoyi.common.tenant.TenantContextHolder.set(com.ruoyi.common.tenant.TenantContext.ofTenant(
                    t.getTenantId(), t.getTenantCode(), t.getBizDbName(), t.getMirrorDbName()));
            return configService.selectCaptchaEnabled();
        }
        catch (Exception e)
        {
            return true;
        }
    }
}
