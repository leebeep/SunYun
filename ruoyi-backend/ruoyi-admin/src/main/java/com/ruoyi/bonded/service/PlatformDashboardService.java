package com.ruoyi.bonded.service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.tenant.TenantContextHolder;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.system.domain.SysTenant;
import com.ruoyi.system.domain.SysTenantCustomsClient;
import com.ruoyi.system.mapper.SysTenantMapper;

/**
 * 平台运营看板：跨租户聚合统计（租户数 / 企业用户数 / 业务单量 / 海关客户端状态）。
 *
 * 全部查询直接走 masterDataSource 连接 + 库名限定表（如 `sy_tenant_xxx`.br_inbound），
 * 不经 DynamicDataSource 路由，避免临时切换 TenantContextHolder 污染请求上下文；
 * 单库失败只跳过该租户并记 warn，不影响整体看板。
 */
@Service
public class PlatformDashboardService
{
    private static final Logger log = LoggerFactory.getLogger(PlatformDashboardService.class);

    /** 单量口径：五类业务单证（与租户首页 flow 卡片一致） */
    private static final String[] DOC_TABLES = { "br_inbound", "br_outbound", "br_issue", "br_receive", "br_work_order" };

    /** 海关客户端心跳视为在线的窗口 */
    private static final long HEARTBEAT_ONLINE_MS = 24 * 60 * 60 * 1000L;

    @Autowired
    private SysTenantMapper sysTenantMapper;

    @Autowired
    @Qualifier("masterDataSource")
    private DataSource masterDataSource;

    /**
     * 平台运营看板统计：租户/用户/单量/客户端 KPI + 近 7 日全平台出入库趋势 + 分租户概览
     */
    public Map<String, Object> stats()
    {
        List<SysTenant> tenants = sysTenantMapper.selectTenantList(new SysTenant());
        Map<String, SysTenantCustomsClient> clientByCode = new HashMap<>();
        for (SysTenantCustomsClient c : sysTenantMapper.selectClientList(null))
        {
            clientByCode.put(c.getTenantCode(), c);
        }

        long userTotal = 0, docTotal = 0, docToday = 0;
        int active = 0, expiring = 0;
        List<Map<String, Object>> tenantRows = new ArrayList<>();
        // 近 7 日趋势按日期聚合（全平台求和），缺失日期由前端/收尾补 0
        Map<String, Map<String, Object>> trendByDate = new HashMap<>();

        Date now = new Date();
        for (SysTenant t : tenants)
        {
            if ("0".equals(t.getStatus()))
            {
                active++;
            }
            if (t.getExpireTime() != null && t.getExpireTime().getTime() - now.getTime() < 30L * 24 * 60 * 60 * 1000)
            {
                expiring++;
            }

            long users = 0, docs = 0, today = 0;
            try (Connection conn = masterDataSource.getConnection())
            {
                users = queryLong(conn, "SELECT COUNT(*) FROM `" + t.getBizDbName()
                        + "`.sys_user WHERE del_flag = '0' AND status = '0'");
                for (String table : DOC_TABLES)
                {
                    docs += queryLong(conn, "SELECT COUNT(*) FROM `" + t.getBizDbName() + "`.`" + table
                            + "` WHERE del_flag = '0'");
                    today += queryLong(conn, "SELECT COUNT(*) FROM `" + t.getBizDbName() + "`.`" + table
                            + "` WHERE del_flag = '0' AND date(create_time) = curdate()");
                }
                collectTrend(conn, t.getBizDbName(), trendByDate);
            }
            catch (Exception e)
            {
                log.warn("平台看板统计跳过租户 {}（{}）：{}", t.getTenantCode(), t.getBizDbName(), e.getMessage());
            }
            userTotal += users;
            docTotal += docs;
            docToday += today;

            SysTenantCustomsClient c = clientByCode.get(t.getTenantCode());
            Map<String, Object> row = new HashMap<>();
            row.put("tenantCode", t.getTenantCode());
            row.put("tenantName", t.getTenantName());
            row.put("status", t.getStatus());
            row.put("expireTime", t.getExpireTime());
            row.put("userCount", users);
            row.put("docTotal", docs);
            row.put("docToday", today);
            row.put("tunnelStatus", c == null ? null : c.getTunnelStatus());
            row.put("lastHeartbeatTime", c == null ? null : c.getLastHeartbeatTime());
            tenantRows.add(row);
        }

        // 海关客户端状态计数
        Map<String, Object> clients = new HashMap<>();
        int cEnabled = 0, cRevoked = 0, cOnline = 0;
        for (SysTenantCustomsClient c : clientByCode.values())
        {
            if ("1".equals(c.getTunnelStatus())) cEnabled++;
            if ("2".equals(c.getTunnelStatus())) cRevoked++;
            if (c.getLastHeartbeatTime() != null
                    && now.getTime() - c.getLastHeartbeatTime().getTime() < HEARTBEAT_ONLINE_MS)
            {
                cOnline++;
            }
        }
        clients.put("total", clientByCode.size());
        clients.put("enabled", cEnabled);
        clients.put("revoked", cRevoked);
        clients.put("online", cOnline);

        Map<String, Object> data = new HashMap<>();
        Map<String, Object> tenantStat = new HashMap<>();
        tenantStat.put("total", tenants.size());
        tenantStat.put("active", active);
        tenantStat.put("expiring", expiring);
        data.put("tenants", tenantStat);
        data.put("users", userTotal);
        Map<String, Object> docs = new HashMap<>();
        docs.put("total", docTotal);
        docs.put("today", docToday);
        data.put("docs", docs);
        data.put("clients", clients);
        data.put("trend", fillTrend7(trendByDate));
        data.put("tenantRows", tenantRows);
        data.put("recentLogs", sysTenantMapper.selectPlatformOperLogList(null));
        return data;
    }

    /**
     * 当前登录企业（租户侧首页企业信息核实卡）：平台库取开户资料，业务库取在册用户数。
     * 平台管理员调用返回空（首页不展示该卡片）。
     */
    public Map<String, Object> currentTenantInfo()
    {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null || loginUser.isPlatform())
        {
            return new HashMap<>();
        }
        String tenantCode = TenantContextHolder.getTenantCode();
        SysTenant t = sysTenantMapper.selectByCode(tenantCode);
        if (t == null)
        {
            throw new ServiceException("未找到当前企业开户信息，请联系平台管理员");
        }
        String bizDb = TenantContextHolder.getBizDbName();
        long userCount = 0;
        try (Connection conn = masterDataSource.getConnection())
        {
            userCount = queryLong(conn, "SELECT COUNT(*) FROM `" + bizDb
                    + "`.sys_user WHERE del_flag = '0' AND status = '0'");
        }
        catch (Exception e)
        {
            log.warn("平台看板统计用户数失败（{}）：{}", bizDb, e.getMessage());
        }

        Map<String, Object> info = new HashMap<>();
        info.put("tenantCode", t.getTenantCode());
        info.put("tenantName", t.getTenantName());
        info.put("creditCode", t.getCreditCode());
        info.put("enterpCd", t.getEnterpCd());
        info.put("expireTime", t.getExpireTime());
        info.put("maxUsers", t.getMaxUsers());
        info.put("contactName", t.getContactName());
        info.put("contactPhone", t.getContactPhone());
        info.put("status", t.getStatus());
        info.put("createTime", t.getCreateTime());
        info.put("updateTime", t.getUpdateTime());
        info.put("remark", t.getRemark());
        info.put("userCount", userCount);
        return info;
    }

    /** 读取单库近 7 日出入库数量趋势（与租户端 BrDashboardMapper.selectTrend7 同口径），累加进 trendByDate */
    private void collectTrend(Connection conn, String bizDb, Map<String, Map<String, Object>> trendByDate)
            throws Exception
    {
        String sql = "SELECT date_format(create_time, '%Y-%m-%d') d, "
                + "sum(CASE WHEN biz_type = 'IN' THEN qty ELSE 0 END) inQty, "
                + "sum(CASE WHEN biz_type = 'OUT' THEN abs(qty) ELSE 0 END) outQty "
                + "FROM `" + bizDb + "`.br_stock_ledger "
                + "WHERE create_time >= date_sub(curdate(), interval 6 day) "
                + "GROUP BY date_format(create_time, '%Y-%m-%d')";
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery())
        {
            while (rs.next())
            {
                String d = rs.getString("d");
                Map<String, Object> agg = trendByDate.computeIfAbsent(d, k -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("inQty", BigDecimal.ZERO);
                    m.put("outQty", BigDecimal.ZERO);
                    return m;
                });
                agg.put("inQty", nzb(agg.get("inQty")).add(nzb(rs.getBigDecimal("inQty"))));
                agg.put("outQty", nzb(agg.get("outQty")).add(nzb(rs.getBigDecimal("outQty"))));
            }
        }
    }

    /** 缺失日期补 0，输出最近 7 天完整序列（与租户首页一致） */
    private List<Map<String, Object>> fillTrend7(Map<String, Map<String, Object>> byDate)
    {
        List<Map<String, Object>> trend = new ArrayList<>();
        DateTimeFormatter keyFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        DateTimeFormatter showFmt = DateTimeFormatter.ofPattern("MM-dd");
        LocalDate today = LocalDate.now();
        for (int i = 6; i >= 0; i--)
        {
            LocalDate d = today.minusDays(i);
            Map<String, Object> row = byDate.get(d.format(keyFmt));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", d.format(showFmt));
            item.put("inQty", row == null ? BigDecimal.ZERO : nzb(row.get("inQty")));
            item.put("outQty", row == null ? BigDecimal.ZERO : nzb(row.get("outQty")));
            trend.add(item);
        }
        return trend;
    }

    private long queryLong(Connection conn, String sql) throws Exception
    {
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery())
        {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }

    private BigDecimal nzb(Object v)
    {
        return v == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(v));
    }
}
