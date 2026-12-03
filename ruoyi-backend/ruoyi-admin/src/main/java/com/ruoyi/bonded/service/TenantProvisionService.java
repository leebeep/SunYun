package com.ruoyi.bonded.service;

import java.sql.Connection;
import java.sql.Statement;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Service;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.tenant.TenantAesUtil;
import com.ruoyi.common.tenant.TenantContextHolder;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.ip.IpUtils;
import com.ruoyi.framework.datasource.DynamicDataSource;
import com.ruoyi.framework.web.service.TokenService;
import com.ruoyi.system.domain.SysPlatformOperLog;
import com.ruoyi.system.domain.SysTenant;
import com.ruoyi.system.domain.SysTenantCustomsClient;
import com.ruoyi.system.mapper.SysTenantMapper;

/**
 * SaaS 租户一键开通与海关客户端管理服务
 */
@Service
public class TenantProvisionService
{
    private static final Logger log = LoggerFactory.getLogger(TenantProvisionService.class);

    private static final String[] BIZ_INIT_SCRIPTS = {
        "sql/ry_20261117.sql",
        "sql/br_biz_schema.sql",
        "sql/br_init_config.sql",
        "sql/br_init_org.sql",
        "sql/br_m1_menu.sql",
        "sql/br_m2_menu.sql",
        "sql/br_m3_menu.sql",
        "sql/br_m4_workorder.sql",
        "sql/br_m5_import_menu.sql",
        "sql/br_m6_export_menu.sql",
        "sql/br_upgrade_ent_admin_role.sql"
    };

    private static final String MIRROR_INIT_SCRIPT = "sql/sy_mirror_schema.sql";

    @Autowired
    private SysTenantMapper sysTenantMapper;

    @Autowired
    @Qualifier("masterDataSource")
    private DataSource masterDataSource;

    @Autowired
    private DynamicDataSource dynamicDataSource;

    @Autowired
    private TokenService tokenService;

    public List<SysTenant> listTenants(SysTenant query)
    {
        return sysTenantMapper.selectTenantList(query);
    }

    public SysTenant getTenant(Long tenantId)
    {
        return sysTenantMapper.selectById(tenantId);
    }

    /**
     * 一键开通租户：建双库 + 执行初始化SQL + 建最小权限镜像账号 + 入库注册
     */
    public Map<String, Object> provisionTenant(SysTenant req, String initAdminPassword)
    {
        String tenantCode = req.getTenantCode() == null ? "" : req.getTenantCode().trim().toLowerCase();
        TenantContextHolder.validateTenantCode(tenantCode);
        if (StringUtils.isEmpty(req.getCreditCode()))
        {
            throw new ServiceException("统一社会信用代码不能为空");
        }
        if (StringUtils.isEmpty(req.getTenantName()))
        {
            throw new ServiceException("企业名称不能为空");
        }
        if (sysTenantMapper.selectByCode(tenantCode) != null)
        {
            throw new ServiceException("租户简码已存在: " + tenantCode);
        }
        if (sysTenantMapper.selectByCodeOrCredit(req.getCreditCode().trim()) != null)
        {
            throw new ServiceException("统一社会信用代码已开户: " + req.getCreditCode());
        }

        String bizDb = "sy_tenant_" + tenantCode;
        String mirrorDb = "sy_mirror_" + tenantCode;
        String mirrorUser = "ct_" + tenantCode;
        String mirrorPlainPwd = TenantAesUtil.generateStrongPassword(20);
        String adminPwd = StringUtils.isNotEmpty(initAdminPassword) ? initAdminPassword : TenantAesUtil.generateStrongPassword(12);
        String operator = SecurityUtils.getUsername();

        try (Connection conn = masterDataSource.getConnection())
        {
            // 1. 创建业务库与镜像库
            try (Statement st = conn.createStatement())
            {
                st.execute("CREATE DATABASE IF NOT EXISTS `" + bizDb + "` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
                st.execute("CREATE DATABASE IF NOT EXISTS `" + mirrorDb + "` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
            }

            // 2. 初始化业务库
            conn.setCatalog(bizDb);
            for (String script : BIZ_INIT_SCRIPTS)
            {
                ScriptUtils.executeSqlScript(conn, new ClassPathResource(script));
            }
            // 更新企业基础配置与初始管理员密码
            try (Statement st = conn.createStatement())
            {
                if (StringUtils.isNotEmpty(req.getEnterpCd()))
                {
                    st.execute("UPDATE sys_config SET config_value = '" + escapeSql(req.getEnterpCd().trim()) + "' WHERE config_key = 'br.enterpCd'");
                }
                st.execute("UPDATE sys_config SET config_value = '" + escapeSql(req.getTenantName().trim()) + "' WHERE config_key = 'br.enterpNm'");
                st.execute("UPDATE sys_dept SET dept_name = '" + escapeSql(req.getTenantName().trim()) + "' WHERE dept_id = 100");
                String encodedPwd = SecurityUtils.encryptPassword(adminPwd);
                st.execute("UPDATE sys_user SET password = '" + encodedPwd + "' WHERE user_name = 'admin'");
            }

            // 3. 初始化镜像库（仅 5 张海关镜像表）
            conn.setCatalog(mirrorDb);
            ScriptUtils.executeSqlScript(conn, new ClassPathResource(MIRROR_INIT_SCRIPT));

            // 4. 创建最小权限 MySQL 账号（仅授予 sy_mirror_<code>.* 的 SELECT, INSERT, UPDATE）
            conn.setCatalog("sy_platform");
            try (Statement st = conn.createStatement())
            {
                String pwdEsc = escapeSql(mirrorPlainPwd);
                st.execute("CREATE USER IF NOT EXISTS '" + mirrorUser + "'@'%' IDENTIFIED BY '" + pwdEsc + "'");
                st.execute("ALTER USER '" + mirrorUser + "'@'%' IDENTIFIED BY '" + pwdEsc + "'");
                st.execute("REVOKE ALL PRIVILEGES, GRANT OPTION FROM '" + mirrorUser + "'@'%'");
                st.execute("GRANT SELECT, INSERT, UPDATE ON `" + mirrorDb + "`.* TO '" + mirrorUser + "'@'%'");
                st.execute("FLUSH PRIVILEGES");
            }
        }
        catch (Exception e)
        {
            recordLog(operator, tenantCode, "CREATE_TENANT", "开通失败", "1", e.getMessage());
            throw new ServiceException("租户双库初始化失败: " + e.getMessage());
        }

        // 5. 注册租户与海关客户端配置记录
        req.setTenantCode(tenantCode);
        req.setCreditCode(req.getCreditCode().trim());
        req.setBizDbName(bizDb);
        req.setMirrorDbName(mirrorDb);
        req.setStatus("0");
        if (req.getMaxUsers() == null)
        {
            req.setMaxUsers(0);
        }
        req.setCreateBy(operator);
        sysTenantMapper.insertTenant(req);

        SysTenantCustomsClient client = new SysTenantCustomsClient();
        client.setTenantId(req.getTenantId());
        client.setTenantCode(tenantCode);
        client.setMirrorDbName(mirrorDb);
        client.setMirrorDbUser(mirrorUser);
        client.setMirrorDbPasswordEnc(TenantAesUtil.encrypt(mirrorPlainPwd));
        client.setTunnelUser(mirrorUser);
        client.setTunnelPort(22);
        client.setTunnelStatus("0");
        sysTenantMapper.insertClient(client);

        recordLog(operator, tenantCode, "CREATE_TENANT",
                "开通成功: bizDb=" + bizDb + ", mirrorDb=" + mirrorDb, "0", "");

        Map<String, Object> result = new HashMap<>();
        result.put("tenant", req);
        result.put("initAdminUser", "admin");
        result.put("initAdminPassword", adminPwd);
        result.put("mirrorDbName", mirrorDb);
        result.put("mirrorDbUser", mirrorUser);
        result.put("mirrorDbPassword", mirrorPlainPwd);
        result.put("loginPath", "/login?tenant=" + tenantCode);
        return result;
    }

    public void updateTenant(SysTenant req)
    {
        SysTenant existing = sysTenantMapper.selectById(req.getTenantId());
        if (existing == null)
        {
            throw new ServiceException("租户不存在");
        }
        req.setUpdateBy(SecurityUtils.getUsername());
        sysTenantMapper.updateTenant(req);
        if ("1".equals(req.getStatus()))
        {
            tokenService.evictTenantTokens(existing.getTenantCode());
            dynamicDataSource.evictTenantDataSource(existing.getBizDbName());
        }
        recordLog(SecurityUtils.getUsername(), existing.getTenantCode(), "UPDATE_TENANT",
                "更新状态=" + req.getStatus() + ", maxUsers=" + req.getMaxUsers(), "0", "");
    }

    public List<SysTenantCustomsClient> listClients(String tenantCode)
    {
        return sysTenantMapper.selectClientList(tenantCode);
    }

    public void updateClient(SysTenantCustomsClient client)
    {
        if ("1".equals(client.getTunnelStatus()) && client.getLastIssuedTime() == null)
        {
            client.setLastIssuedTime(new Date());
        }
        sysTenantMapper.updateClient(client);
        recordLog(SecurityUtils.getUsername(), client.getTenantCode(), "UPDATE_CLIENT",
                "更新隧道状态=" + client.getTunnelStatus(), "0", "");
    }

    /**
     * 一键重置海关镜像库账号密码（同步 MySQL ALTER USER + AES-256 密文更新）
     */
    public Map<String, Object> resetMirrorPassword(Long tenantId)
    {
        SysTenantCustomsClient client = sysTenantMapper.selectClientByTenantId(tenantId);
        if (client == null)
        {
            throw new ServiceException("未找到该租户的海关客户端配置");
        }
        String newPwd = TenantAesUtil.generateStrongPassword(20);
        try (Connection conn = masterDataSource.getConnection(); Statement st = conn.createStatement())
        {
            st.execute("ALTER USER '" + client.getMirrorDbUser() + "'@'%' IDENTIFIED BY '" + escapeSql(newPwd) + "'");
            st.execute("FLUSH PRIVILEGES");
        }
        catch (Exception e)
        {
            recordLog(SecurityUtils.getUsername(), client.getTenantCode(), "RESET_MIRROR_PWD", "重置失败", "1", e.getMessage());
            throw new ServiceException("重置镜像库密码失败: " + e.getMessage());
        }
        SysTenantCustomsClient upd = new SysTenantCustomsClient();
        upd.setTenantId(tenantId);
        upd.setMirrorDbPasswordEnc(TenantAesUtil.encrypt(newPwd));
        sysTenantMapper.updateClient(upd);
        recordLog(SecurityUtils.getUsername(), client.getTenantCode(), "RESET_MIRROR_PWD", "已重置镜像库密码", "0", "");

        Map<String, Object> res = new HashMap<>();
        res.put("mirrorDbName", client.getMirrorDbName());
        res.put("mirrorDbUser", client.getMirrorDbUser());
        res.put("mirrorDbPassword", newPwd);
        return res;
    }

    public List<SysPlatformOperLog> listOperLogs(String tenantCode)
    {
        return sysTenantMapper.selectPlatformOperLogList(tenantCode);
    }

    private void recordLog(String operator, String tenantCode, String action, String detail, String status, String err)
    {
        try
        {
            SysPlatformOperLog logRow = new SysPlatformOperLog();
            logRow.setOperator(operator);
            logRow.setTenantCode(tenantCode);
            logRow.setAction(action);
            logRow.setDetail(detail);
            logRow.setIpaddr(IpUtils.getIpAddr());
            logRow.setStatus(status);
            logRow.setErrorMsg(err);
            sysTenantMapper.insertPlatformOperLog(logRow);
        }
        catch (Exception ex)
        {
            log.warn("写入平台审计日志失败", ex);
        }
    }

    private String escapeSql(String s)
    {
        return s.replace("\\", "\\\\").replace("'", "\\'");
    }
}
