package com.ruoyi.bonded.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Service;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.tenant.TenantContextHolder;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.SysPlatformOperLog;
import com.ruoyi.system.domain.SysTenant;
import com.ruoyi.system.mapper.SysTenantMapper;

/**
 * 租户库 schema 版本管理与批量升级服务
 *
 * 版本约定：
 * - 基线 1.0：业务库 = 一键开通 BIZ_INIT_SCRIPTS 全量脚本；镜像库 = br_mirror_schema.sql
 * - 增量脚本放 classpath:sql/upgrade/biz 或 classpath:sql/upgrade/mirror，
 *   命名 V&lt;版本&gt;__&lt;说明&gt;.sql（如 V1.1__add_br_xxx_table.sql），按版本号升序执行
 * - 每个租户业务库/镜像库各有一张 schema_version 表记录已执行版本（MD5 校验，失败可重试）
 * - 存量库首次接入本机制时按"已处于当前基线"打基线标记；若有未执行的存量升级脚本需先人工补齐
 * - 脚本要求可重入（CREATE TABLE IF NOT EXISTS / WHERE NOT EXISTS / 先 DELETE 后 INSERT），
 *   中途失败重跑不产生脏数据；失败版本记录 success=0，下次升级自动重试
 * - 触发时机：应用启动自动检查（br.schema.auto-upgrade 可关闭）+ 平台后台手动批量/单租户触发
 */
@Service
public class TenantSchemaUpgradeService
{
    private static final Logger log = LoggerFactory.getLogger(TenantSchemaUpgradeService.class);

    /** 基线版本号（对应现行全量初始化脚本） */
    public static final String BASELINE_VERSION = "1.0";

    /** 增量脚本文件名格式：V1.1__说明.sql */
    private static final Pattern SCRIPT_PATTERN = Pattern.compile("^V(\\d+(?:\\.\\d+)*)__(.+)\\.sql$");

    /** schema_version 表结构（每个租户业务库/镜像库各一张，随库迁移） */
    private static final String VERSION_TABLE_DDL =
            "CREATE TABLE IF NOT EXISTS schema_version ("
          + "version VARCHAR(32) NOT NULL COMMENT '版本号(1.0=基线,之后为增量)',"
          + "script_name VARCHAR(128) NOT NULL COMMENT '脚本文件名或BASELINE标记',"
          + "checksum VARCHAR(64) DEFAULT NULL COMMENT '脚本内容MD5',"
          + "success CHAR(1) NOT NULL DEFAULT '1' COMMENT '1成功 0失败(可重试)',"
          + "error_msg VARCHAR(1000) DEFAULT NULL COMMENT '失败原因',"
          + "applied_by VARCHAR(64) DEFAULT '' COMMENT '执行人',"
          + "applied_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '执行时间',"
          + "PRIMARY KEY (version)"
          + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='租户库结构版本记录'";

    /** 批量升级分布式锁（防止与启动自动升级/手动触发并发执行） */
    private static final String LOCK_KEY = "br:platform:task_lock:schema_upgrade";
    private static final long LOCK_SECONDS = 900;

    @Autowired
    @Qualifier("masterDataSource")
    private DataSource masterDataSource;

    @Autowired
    private SysTenantMapper sysTenantMapper;

    @Autowired
    private RedisTemplate<Object, Object> redisTemplate;

    /** 增量脚本引用（target: biz=租户业务库 / mirror=海关镜像库） */
    private record ScriptRef(String target, String version, String fileName, String checksum, EncodedResource resource)
    {
    }

    /**
     * 各租户业务库/镜像库当前结构版本与待升级脚本数（只读，不修改任何库）
     */
    public Map<String, Object> status()
    {
        List<ScriptRef> scripts = scanScripts();
        List<SysTenant> tenants = sysTenantMapper.selectTenantList(new SysTenant());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (SysTenant tenant : tenants)
        {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("tenantId", tenant.getTenantId());
            row.put("tenantCode", tenant.getTenantCode());
            row.put("tenantName", tenant.getTenantName());
            row.put("status", tenant.getStatus());
            try (Connection conn = masterDataSource.getConnection())
            {
                conn.setCatalog(tenant.getBizDbName());
                fillDbStatus(conn, tenant.getBizDbName(), "sys_user", scripts, "biz", row);
                conn.setCatalog(tenant.getMirrorDbName());
                fillDbStatus(conn, tenant.getMirrorDbName(), "epd101_data", scripts, "mirror", row);
                row.put("ok", true);
            }
            catch (Exception e)
            {
                row.put("ok", false);
                row.put("error", describe(e));
            }
            rows.add(row);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("scripts", scripts.stream().map(s -> s.target() + "/" + s.fileName()).toList());
        result.put("rows", rows);
        return result;
    }

    /**
     * 全部启用租户批量执行增量升级（Redis 锁防并发，逐租户异常隔离）
     *
     * @return {locked, results:[{tenantCode,tenantName,ok,applied,error}], failed}
     */
    public Map<String, Object> upgradeAll(String operator)
    {
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(LOCK_KEY, "1", LOCK_SECONDS, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(locked))
        {
            log.warn("[SchemaUpgrade] 已有升级任务在执行，本次触发跳过: operator={}", operator);
            return Map.of("locked", true, "results", List.of());
        }
        try
        {
            List<ScriptRef> scripts = scanScripts();
            List<SysTenant> tenants = sysTenantMapper.selectActiveTenants();
            List<Map<String, Object>> results = new ArrayList<>();
            int failed = 0;
            try (Connection conn = masterDataSource.getConnection())
            {
                for (SysTenant tenant : tenants)
                {
                    Map<String, Object> r = new LinkedHashMap<>();
                    r.put("tenantCode", tenant.getTenantCode());
                    r.put("tenantName", tenant.getTenantName());
                    try
                    {
                        r.put("ok", true);
                        r.put("applied", doBootstrapAndUpgrade(conn, tenant.getBizDbName(), tenant.getMirrorDbName(), operator, scripts));
                    }
                    catch (Exception e)
                    {
                        failed++;
                        r.put("ok", false);
                        r.put("error", describe(e));
                        log.error("[SchemaUpgrade] 租户[{}]升级失败", tenant.getTenantCode(), e);
                    }
                    results.add(r);
                }
            }
            catch (SQLException e)
            {
                throw new ServiceException("租户库结构升级失败（数据库连接异常）: " + describe(e));
            }
            recordAudit(operator, results.size(), failed, results);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("locked", false);
            result.put("results", results);
            result.put("failed", failed);
            return result;
        }
        finally
        {
            redisTemplate.delete(LOCK_KEY);
        }
    }

    /**
     * 单租户执行增量升级（失败重试 / 存量库补打基线标记）
     *
     * @return {locked, tenantCode, applied}
     */
    public Map<String, Object> upgradeTenant(String tenantCode, String operator)
    {
        SysTenant tenant = sysTenantMapper.selectByCode(tenantCode);
        if (tenant == null)
        {
            throw new ServiceException("租户不存在: " + tenantCode);
        }
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(LOCK_KEY, "1", LOCK_SECONDS, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(locked))
        {
            log.warn("[SchemaUpgrade] 已有升级任务在执行，本次触发跳过: tenant={}", tenantCode);
            return Map.of("locked", true, "tenantCode", tenantCode, "applied", List.of());
        }
        try (Connection conn = masterDataSource.getConnection())
        {
            List<String> applied = bootstrapAndUpgrade(conn, tenant.getBizDbName(), tenant.getMirrorDbName(), operator);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("locked", false);
            result.put("tenantCode", tenantCode);
            result.put("applied", applied);
            return result;
        }
        catch (SQLException e)
        {
            throw new ServiceException("租户库升级失败: " + describe(e));
        }
        finally
        {
            redisTemplate.delete(LOCK_KEY);
        }
    }

    /**
     * 租户开通完成后调用：校验双库可升级（基线表存在）→ 打基线标记 → 执行全部待升级脚本
     * 复用开通流程已打开的 master 连接（setCatalog 切库，与 provisionTenant 同一模式）
     *
     * @return 实际应用的脚本清单（含基线标记）
     */
    public List<String> bootstrapAndUpgrade(Connection conn, String bizDb, String mirrorDb, String operator) throws SQLException
    {
        return doBootstrapAndUpgrade(conn, bizDb, mirrorDb, operator, scanScripts());
    }

    private List<String> doBootstrapAndUpgrade(Connection conn, String bizDb, String mirrorDb, String operator,
            List<ScriptRef> scripts) throws SQLException
    {
        TenantContextHolder.validateBizDb(bizDb);
        if (StringUtils.isEmpty(mirrorDb))
        {
            throw new ServiceException("租户镜像库名为空，无法执行结构升级");
        }
        TenantContextHolder.validateMirrorDb(mirrorDb);
        List<String> applied = new ArrayList<>();

        // 1. 业务库：校验已初始化 → 打基线 → 执行增量
        conn.setCatalog(bizDb);
        ensureVersionTable(conn);
        if (!tableExists(conn, bizDb, "sys_user"))
        {
            throw new ServiceException("业务库 " + bizDb + " 未初始化（缺少 sys_user），请先完成租户开通");
        }
        stampBaselineIfNeeded(conn, applied, "biz", "BASELINE(br_biz_schema+ry+init)");
        applyPending(conn, scripts, "biz", applied, operator);

        // 2. 镜像库：同上
        conn.setCatalog(mirrorDb);
        ensureVersionTable(conn);
        if (!tableExists(conn, mirrorDb, "epd101_data"))
        {
            throw new ServiceException("镜像库 " + mirrorDb + " 未初始化（缺少 epd101_data），请先完成租户开通");
        }
        stampBaselineIfNeeded(conn, applied, "mirror", "BASELINE(br_mirror_schema)");
        applyPending(conn, scripts, "mirror", applied, operator);
        return applied;
    }

    /** 扫描 classpath:sql/upgrade/{biz,mirror}/V*.sql，按目标库与版本号升序排列 */
    private List<ScriptRef> scanScripts()
    {
        List<ScriptRef> scripts = new ArrayList<>();
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        for (String target : Arrays.asList("biz", "mirror"))
        {
            try
            {
                for (Resource resource : resolver.getResources("classpath*:sql/upgrade/" + target + "/V*.sql"))
                {
                    String fileName = resource.getFilename();
                    if (StringUtils.isEmpty(fileName))
                    {
                        continue;
                    }
                    Matcher m = SCRIPT_PATTERN.matcher(fileName);
                    if (!m.matches())
                    {
                        log.warn("[SchemaUpgrade] 增量脚本命名不符合 V<版本>__<说明>.sql 规范，已忽略: {}", fileName);
                        continue;
                    }
                    byte[] bytes = resource.getInputStream().readAllBytes();
                    scripts.add(new ScriptRef(target, m.group(1), fileName, md5Hex(bytes),
                            new EncodedResource(resource, StandardCharsets.UTF_8)));
                }
            }
            catch (IOException e)
            {
                throw new ServiceException("扫描增量升级脚本失败: " + describe(e));
            }
        }
        scripts.sort(Comparator.comparing(ScriptRef::target).thenComparing(ScriptRef::version,
                (a, b) -> versionCompare(a, b)));
        return scripts;
    }

    /** 顺序执行某目标库（当前 catalog）所有未成功应用的增量脚本 */
    private void applyPending(Connection conn, List<ScriptRef> scripts, String target, List<String> appliedOut,
            String operator) throws SQLException
    {
        Set<String> applied = appliedVersions(conn);
        for (ScriptRef script : scripts)
        {
            if (!script.target().equals(target) || applied.contains(script.version()))
            {
                continue;
            }
            log.info("[SchemaUpgrade] {} 执行增量脚本 {} -> {}", target, script.version(), script.fileName());
            try
            {
                ScriptUtils.executeSqlScript(conn, script.resource());
            }
            catch (Exception e)
            {
                String msg = describe(e);
                recordVersion(conn, script.version(), script.fileName(), script.checksum(), false, msg, operator);
                throw new ServiceException("脚本 " + script.fileName() + " 执行失败: " + msg);
            }
            recordVersion(conn, script.version(), script.fileName(), script.checksum(), true, null, operator);
            appliedOut.add(target + "/" + script.fileName());
        }
    }

    /** 若业务库/镜像库尚无基线记录（存量库首次接入），按"已处于当前基线"补打标记 */
    private void stampBaselineIfNeeded(Connection conn, List<String> appliedOut, String target, String marker)
            throws SQLException
    {
        if (appliedVersions(conn).contains(BASELINE_VERSION))
        {
            return;
        }
        recordVersion(conn, BASELINE_VERSION, marker, null, true, null, "bootstrap");
        log.info("[SchemaUpgrade] {} 存量库补打基线标记 {}", target, BASELINE_VERSION);
        appliedOut.add(target + "/" + BASELINE_VERSION + "(基线)");
    }

    private void fillDbStatus(Connection conn, String schema, String markerTable, List<ScriptRef> scripts,
            String target, Map<String, Object> row) throws SQLException
    {
        int totalScripts = (int) scripts.stream().filter(s -> s.target().equals(target)).count();
        if (!tableExists(conn, schema, "schema_version"))
        {
            // 版本表尚未创建：视为"未登记"，待升级数按实际待执行增量脚本计
            row.put(target + "Version", null);
            row.put("pending" + capitalize(target), totalScripts);
            return;
        }
        Set<String> applied = appliedVersions(conn);
        row.put(target + "Version", maxVersion(applied));
        int pending = (int) scripts.stream()
                .filter(s -> s.target().equals(target) && !applied.contains(s.version())).count();
        row.put("pending" + capitalize(target), pending);
    }

    private void ensureVersionTable(Connection conn) throws SQLException
    {
        try (Statement st = conn.createStatement())
        {
            st.execute(VERSION_TABLE_DDL);
        }
    }

    private boolean tableExists(Connection conn, String schema, String table) throws SQLException
    {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = ? AND table_name = ?"))
        {
            ps.setString(1, schema);
            ps.setString(2, table);
            try (ResultSet rs = ps.executeQuery())
            {
                return rs.next() && rs.getLong(1) > 0;
            }
        }
    }

    private Set<String> appliedVersions(Connection conn) throws SQLException
    {
        Set<String> versions = new HashSet<>();
        try (Statement st = conn.createStatement();
                ResultSet rs = st.executeQuery("SELECT version FROM schema_version WHERE success = '1'"))
        {
            while (rs.next())
            {
                versions.add(rs.getString(1));
            }
        }
        return versions;
    }

    /** 记录版本（先删后插，覆盖同版本的失败/旧记录） */
    private void recordVersion(Connection conn, String version, String scriptName, String checksum,
            boolean success, String error, String operator) throws SQLException
    {
        try (PreparedStatement del = conn.prepareStatement("DELETE FROM schema_version WHERE version = ?"))
        {
            del.setString(1, version);
            del.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO schema_version (version, script_name, checksum, success, error_msg, applied_by, applied_time) "
              + "VALUES (?, ?, ?, ?, ?, ?, NOW())"))
        {
            ps.setString(1, version);
            ps.setString(2, scriptName);
            ps.setString(3, checksum);
            ps.setString(4, success ? "1" : "0");
            ps.setString(5, error);
            ps.setString(6, operator);
            ps.executeUpdate();
        }
    }

    /** 升级结果写入平台审计日志（一次批量一条汇总，失败租户列入明细） */
    private void recordAudit(String operator, int total, int failed, List<Map<String, Object>> results)
    {
        try
        {
            StringBuilder detail = new StringBuilder("租户库结构升级: 共").append(total).append("家");
            if (failed > 0)
            {
                List<String> failedCodes = results.stream().filter(r -> !Boolean.TRUE.equals(r.get("ok")))
                        .map(r -> String.valueOf(r.get("tenantCode"))).toList();
                detail.append("，失败").append(failed).append("家: ").append(String.join(",", failedCodes));
            }
            else
            {
                detail.append("，全部成功");
            }
            SysPlatformOperLog logRow = new SysPlatformOperLog();
            logRow.setOperator(operator);
            logRow.setTenantCode("platform");
            logRow.setAction("SCHEMA_UPGRADE");
            logRow.setDetail(detail.toString());
            logRow.setIpaddr("");
            logRow.setStatus(failed > 0 ? "1" : "0");
            sysTenantMapper.insertPlatformOperLog(logRow);
        }
        catch (Exception ex)
        {
            log.warn("[SchemaUpgrade] 写入平台审计日志失败", ex);
        }
    }

    private static String maxVersion(Set<String> versions)
    {
        return versions.stream().max((a, b) -> versionCompare(a, b)).orElse(null);
    }

    /** 版本号按数字段比较：1.2 < 1.10 < 2.0 */
    private static int versionCompare(String a, String b)
    {
        String[] as = a.split("\\.");
        String[] bs = b.split("\\.");
        int n = Math.max(as.length, bs.length);
        for (int i = 0; i < n; i++)
        {
            int av = i < as.length ? Integer.parseInt(as[i]) : 0;
            int bv = i < bs.length ? Integer.parseInt(bs[i]) : 0;
            if (av != bv)
            {
                return Integer.compare(av, bv);
            }
        }
        return 0;
    }

    private static String md5Hex(byte[] data)
    {
        try
        {
            return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(data));
        }
        catch (Exception e)
        {
            throw new IllegalStateException("MD5 摘要不可用", e);
        }
    }

    private static String capitalize(String s)
    {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** 取最可读的异常描述：优先外层消息（含脚本位置），退化为根因消息 */
    private static String describe(Throwable e)
    {
        String msg = e.getMessage();
        if (StringUtils.isEmpty(msg))
        {
            Throwable t = e;
            while (t.getCause() != null && t.getCause() != t)
            {
                t = t.getCause();
            }
            msg = t.getMessage();
        }
        return StringUtils.isEmpty(msg) ? e.getClass().getSimpleName() : msg;
    }
}
