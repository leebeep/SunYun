package com.ruoyi.bonded.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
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

    private static final String MIRROR_INIT_SCRIPT = "sql/br_mirror_schema.sql";

    /** 平台参数键：隧道网关平台默认地址（sys_platform_config，后台台账页可配） */
    private static final String CONFIG_TUNNEL_HOST = "platform.tunnel.host";

    @Autowired
    private SysTenantMapper sysTenantMapper;

    @Autowired
    @Qualifier("masterDataSource")
    private DataSource masterDataSource;

    @Autowired
    private DynamicDataSource dynamicDataSource;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private TenantSchemaUpgradeService schemaUpgradeService;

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

            // 3.1 登记结构基线版本并执行待升级增量脚本（schema 版本管理，见 TenantSchemaUpgradeService）
            schemaUpgradeService.bootstrapAndUpgrade(conn, bizDb, mirrorDb, operator);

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

    /** 平台默认隧道网关地址：平台参数表（后台可改）→ 环境变量 SYYN_TUNNEL_HOST */
    public String getPlatformTunnelHost()
    {
        String v = sysTenantMapper.selectPlatformConfigValue(CONFIG_TUNNEL_HOST);
        if (StringUtils.isEmpty(v))
        {
            v = System.getenv("SYYN_TUNNEL_HOST");
        }
        return StringUtils.trimToEmpty(v);
    }

    /** 后台配置平台默认隧道网关地址（一次配置全平台生效；清空则回退环境变量） */
    public void savePlatformTunnelHost(String host)
    {
        String v = StringUtils.trimToEmpty(host);
        if (StringUtils.isNotEmpty(v) && !v.matches("^[A-Za-z0-9.\\-]+(:\\d{1,5})?$"))
        {
            throw new ServiceException("网关地址格式不正确：域名或IP，可带端口，如 saas.sunyunerp.com");
        }
        sysTenantMapper.upsertPlatformConfig(CONFIG_TUNNEL_HOST, v, SecurityUtils.getUsername());
        recordLog(SecurityUtils.getUsername(), "*", "SET_TUNNEL_HOST",
                "平台默认网关地址=" + (StringUtils.isEmpty(v) ? "（清空）" : v), "0", "");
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

    /**
     * 生成企业海关客户端隧道接入包（deploy/tunnel/make-package.sh 的页面化版本）：
     * 每次生成新 ed25519 密钥对，按模板填充 config 打成 zip（含私钥，一次性交付），
     * 公钥指纹入库登记并置隧道状态为已启用。
     * 注意顺序：先拿返回的公钥在网关机上跑 add-tunnel-user.sh 建服务端账号，再把 zip 交给企业安装。
     *
     * @param server 隧道网关地址（空则取台账已配置的 tunnelHost）
     * @param sport  网关 SSH 端口（空则取台账 tunnelPort，默认 22）
     * @param rport  网关侧 MySQL 端口（生产 127.0.0.1:3307，默认 3307）
     * @param lport  企业本地回环端口（默认 3307）
     */
    public Map<String, Object> makeTunnelPackage(Long tenantId, String server, Integer sport, Integer rport, Integer lport)
    {
        SysTenantCustomsClient client = sysTenantMapper.selectClientByTenantId(tenantId);
        if (client == null)
        {
            throw new ServiceException("未找到该租户的海关客户端配置");
        }
        SysTenant tenant = sysTenantMapper.selectById(tenantId);
        String ent = client.getTenantCode();
        // 网关地址兜底顺序：请求参数 → 租户台账 → 平台参数（后台配置，见 getPlatformTunnelHost）
        String host = StringUtils.isNotEmpty(server) ? server.trim() : StringUtils.trimToEmpty(client.getTunnelHost());
        if (StringUtils.isEmpty(host))
        {
            host = getPlatformTunnelHost();
        }
        if (StringUtils.isEmpty(host))
        {
            throw new ServiceException("隧道网关地址未配置：请在台账页【平台默认网关】配置一次，或在租户台账单独填写");
        }
        int sportV = sport != null ? sport : (client.getTunnelPort() != null ? client.getTunnelPort() : 22);
        int rportV = rport != null ? rport : 3307;
        int lportV = lport != null ? lport : 3307;
        String stamp = new java.text.SimpleDateFormat("yyyyMMdd").format(new Date());
        String pkgName = "br-tunnel-" + ent + "-" + stamp;

        // 模板目录：优先环境变量 SYYN_TUNNEL_TEMPLATE_DIR，其次仓库相对路径（后端工作目录为 ruoyi-backend）
        Path tplDir = resolveTemplateDir();
        String configTxt, installPs1, tunnelPs1, readmeTxt;
        try
        {
            configTxt = readFile(tplDir.resolve("config.txt.tmpl"))
                    .replace("__BR_SERVER__", host).replace("__BR_ENT__", ent)
                    .replace("__BR_SPORT__", String.valueOf(sportV))
                    .replace("__BR_RPORT__", String.valueOf(rportV))
                    .replace("__BR_LPORT__", String.valueOf(lportV));
            installPs1 = readFile(tplDir.resolve("install.ps1")).replace("__BR_ENT__", ent);
            tunnelPs1 = readFile(tplDir.resolve("tunnel.ps1"));
            readmeTxt = readFile(tplDir.resolve("README.txt"));
        }
        catch (IOException e)
        {
            throw new ServiceException("隧道模板缺失（" + tplDir + "）：" + e.getMessage());
        }

        // 每企业一把新钥匙；ed25519 短、快，Windows OpenSSH 客户端原生支持
        Path workDir = null;
        Map<String, Object> res;
        try
        {
            workDir = Files.createTempDirectory("sy-tunnel-" + ent + "-");
            Path keyFile = workDir.resolve("id_br_tunnel");
            runCommand("ssh-keygen", "-t", "ed25519", "-N", "", "-C", pkgName, "-f", keyFile.toString(), "-q");
            String publicKey = Files.readString(keyFile.resolveSibling("id_br_tunnel.pub"), StandardCharsets.UTF_8).trim();
            String fingerprint = sshKeyFingerprint(keyFile.resolveSibling("id_br_tunnel.pub"));

            byte[] zip = buildZip(Map.of("id_br_tunnel", keyFile), Map.of(
                    "config.txt", configTxt,
                    "install.ps1", installPs1,
                    "tunnel.ps1", tunnelPs1,
                    "README.txt", readmeTxt));

            SysTenantCustomsClient upd = new SysTenantCustomsClient();
            upd.setTenantId(tenantId);
            upd.setSshKeyFingerprint(fingerprint);
            upd.setTunnelStatus("1");
            upd.setLastIssuedTime(new Date());
            sysTenantMapper.updateClient(upd);
            recordLog(SecurityUtils.getUsername(), ent, "MAKE_TUNNEL_PACKAGE",
                    "生成隧道接入包 " + pkgName + ".zip，指纹=" + fingerprint, "0", "");

            res = new HashMap<>();
            res.put("fileName", pkgName + ".zip");
            res.put("zipBase64", Base64.getEncoder().encodeToString(zip));
            res.put("fingerprint", fingerprint);
            res.put("publicKey", publicKey);
            res.put("pubFileName", pkgName + ".pub");
            res.put("hint", "先在网关机执行 add-tunnel-user.sh " + ent + " " + pkgName + ".pub " + rportV
                    + " 建服务端账号，再把 zip 交给企业安装（顺序不能反）");
        }
        catch (IOException | InterruptedException e)
        {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new ServiceException("生成隧道接入包失败：" + e.getMessage());
        }
        finally
        {
            if (workDir != null)
            {
                deleteQuietly(workDir);
            }
        }
        return res;
    }

    /** 模板目录定位：环境变量 → ../deploy/tunnel/client（jar 以 ruoyi-backend 为工作目录时）→ deploy/tunnel/client */
    private Path resolveTemplateDir()
    {
        String env = System.getenv("SYYN_TUNNEL_TEMPLATE_DIR");
        if (StringUtils.isNotEmpty(env))
        {
            return Path.of(env);
        }
        Path[] candidates = { Path.of("../deploy/tunnel/client"), Path.of("deploy/tunnel/client") };
        for (Path p : candidates)
        {
            if (Files.exists(p.resolve("config.txt.tmpl")))
            {
                return p;
            }
        }
        return candidates[0];
    }

    private String readFile(Path p) throws IOException
    {
        return Files.readString(p, StandardCharsets.UTF_8);
    }

    private void runCommand(String... cmd) throws IOException, InterruptedException
    {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (var is = p.getInputStream())
        {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0)
            {
                out.write(buf, 0, n);
            }
        }
        if (!p.waitFor(30, TimeUnit.SECONDS) || p.exitValue() != 0)
        {
            throw new ServiceException("命令 " + cmd[0] + " 执行失败：" + out.toString(StandardCharsets.UTF_8).trim());
        }
    }

    /** ssh-keygen -lf 输出形如 "256 SHA256:xxxx comment (ED25519)"，取第 2 列指纹 */
    private String sshKeyFingerprint(Path pubFile) throws IOException, InterruptedException
    {
        Process p = new ProcessBuilder("ssh-keygen", "-lf", pubFile.toString()).redirectErrorStream(true).start();
        String line;
        try (var is = p.getInputStream(); var reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(is, StandardCharsets.UTF_8)))
        {
            line = reader.readLine();
        }
        p.waitFor(30, TimeUnit.SECONDS);
        if (line == null || !line.contains("SHA256:"))
        {
            throw new ServiceException("读取公钥指纹失败：" + StringUtils.nvl(line, "无输出"));
        }
        return line.split("\\s+")[1];
    }

    private byte[] buildZip(Map<String, Path> rawFiles, Map<String, String> textFiles) throws IOException
    {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bos))
        {
            for (Map.Entry<String, String> e : textFiles.entrySet())
            {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            for (Map.Entry<String, Path> e : rawFiles.entrySet())
            {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(Files.readAllBytes(e.getValue()));
                zip.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    private void deleteQuietly(Path dir)
    {
        try (var walk = Files.walk(dir))
        {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try { Files.delete(p); } catch (IOException ignored) { }
            });
        }
        catch (IOException ignored)
        {
        }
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
