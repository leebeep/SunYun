package com.ruoyi.bonded.service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.SysTenant;
import com.ruoyi.system.mapper.SysTenantMapper;

/**
 * 平台「企业数据查询」服务：平台管理员跨租户只读查看企业申报数据（方案C：概览 + 下钻）
 *
 * 只读保障（三层）：
 * 1. 本服务全部为 SELECT（直接走 masterDataSource 连接 + 库名限定表名，不经 DynamicDataSource
 *    路由、不切换 TenantContextHolder，与 PlatformDashboardService 同一模式）；
 * 2. 控制器仅暴露 GET 映射，非查询请求由 Spring 直接 405 拒绝；
 * 3. 库名一律取自平台库租户注册表（sy_tenant_ / sy_mirror_ 白名单校验过），关键字走 PreparedStatement
 *    参数，无注入面；每次明细访问写入平台审计日志（VIEW_TENANT_DATA）。
 *
 * 口径说明：
 * - 单据状态 doc_status：01草稿 03审核通过 05申报通过 06退单 07已作废；
 *   物料备案 declare_status：0未申报 1已申报 2通过 3退单；
 *   海关状态 customs_status / 镜像回执 result_status 同码表（00/10/20/21/2Y/2N/22/23/24/90/29）。
 * - 镜像表无创建时间，"回执滞留"口径为 result_time 为空（客户端尚未回执）的条数。
 */
@Service
public class PlatformTenantDataService
{
    private static final Logger log = LoggerFactory.getLogger(PlatformTenantDataService.class);

    private static final int MAX_PAGE_SIZE = 100;

    /** 镜像回执 UNION 各表的业务单号列（MSO2 取 收料单号/工单号 拼接） */
    private static final String RECEIPT_UNION_SELECT =
            "SELECT 'EPD101' AS biz_type, int_product_no AS biz_no, uuid, execute_type, result_status, msg, result_time "
          + "FROM `%s`.epd101_data "
          + "UNION ALL SELECT 'PTO2', take_order_cd, uuid, execute_type, result_status, msg, result_time FROM `%s`.pto2_data "
          + "UNION ALL SELECT 'RRD2', work_no, uuid, execute_type, result_status, msg, result_time FROM `%s`.rrd2_data "
          + "UNION ALL SELECT 'MSO2', CONCAT_WS(' / ', NULLIF(return_material_no, ''), NULLIF(work_no, '')), uuid, execute_type, result_status, msg, result_time FROM `%s`.mso2_data "
          + "UNION ALL SELECT 'SDO2', releaseno, uuid, execute_type, result_status, msg, result_time FROM `%s`.sdo2_data";

    @Autowired
    private SysTenantMapper sysTenantMapper;

    @Autowired
    @Qualifier("masterDataSource")
    private DataSource masterDataSource;

    /**
     * 申报概览（方案C 第一层）：每企业一行 —— 物料备案状态分布、收料/发料单量、单据总量、
     * 待回执数、最近回执时间。逐库聚合，单库失败跳过并记 warn。
     */
    public Map<String, Object> overview()
    {
        List<SysTenant> tenants = sysTenantMapper.selectTenantList(new SysTenant());
        List<Map<String, Object>> rows = new ArrayList<>();
        long matPending = 0, matDoing = 0, matPassed = 0, matRejected = 0, docsTotal = 0, receiptsPending = 0;
        for (SysTenant t : tenants)
        {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("tenantCode", t.getTenantCode());
            row.put("tenantName", t.getTenantName());
            row.put("tenantStatus", t.getStatus());
            row.put("bizDbName", t.getBizDbName());
            row.put("ok", true);
            try (Connection conn = masterDataSource.getConnection())
            {
                // 物料备案状态分布（1 条聚合 SQL 出 4 个桶）
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT sum(CASE WHEN declare_status = '0' THEN 1 ELSE 0 END), "
                      + "sum(CASE WHEN declare_status = '1' THEN 1 ELSE 0 END), "
                      + "sum(CASE WHEN declare_status = '2' THEN 1 ELSE 0 END), "
                      + "sum(CASE WHEN declare_status = '3' THEN 1 ELSE 0 END), count(*) "
                      + "FROM `" + t.getBizDbName() + "`.br_material WHERE del_flag = '0'");
                        ResultSet rs = ps.executeQuery())
                {
                    if (rs.next())
                    {
                        long p = rs.getLong(1), d = rs.getLong(2), ok = rs.getLong(3), rej = rs.getLong(4);
                        row.put("matPending", p);
                        row.put("matDoing", d);
                        row.put("matPassed", ok);
                        row.put("matRejected", rej);
                        matPending += p; matDoing += d; matPassed += ok; matRejected += rej;
                    }
                }
                // 单据量：收料/发料单 + 四类单证总量（1 条 SQL 多子查询）
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT (SELECT count(*) FROM `" + t.getBizDbName() + "`.br_receive WHERE del_flag = '0'), "
                      + "(SELECT count(*) FROM `" + t.getBizDbName() + "`.br_issue WHERE del_flag = '0'), "
                      + "(SELECT count(*) FROM `" + t.getBizDbName() + "`.br_inbound WHERE del_flag = '0'), "
                      + "(SELECT count(*) FROM `" + t.getBizDbName() + "`.br_outbound WHERE del_flag = '0')");
                        ResultSet rs = ps.executeQuery())
                {
                    if (rs.next())
                    {
                        long recv = rs.getLong(1), issue = rs.getLong(2);
                        long docs = recv + issue + rs.getLong(3) + rs.getLong(4);
                        row.put("recvCount", recv);
                        row.put("issueCount", issue);
                        row.put("docsTotal", docs);
                        docsTotal += docs;
                    }
                }
                // 镜像回执：待回执数 + 最近回执时间
                String union = String.format(RECEIPT_UNION_SELECT, mirror(t), mirror(t), mirror(t), mirror(t), mirror(t));
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT count(*) FROM (" + union + ") u WHERE result_time IS NULL");
                        ResultSet rs = ps.executeQuery())
                {
                    long pending = rs.next() ? rs.getLong(1) : 0L;
                    row.put("receiptsPending", pending);
                    receiptsPending += pending;
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT max(result_time) FROM (" + union + ") u");
                        ResultSet rs = ps.executeQuery())
                {
                    row.put("lastReceiptTime", rs.next() ? rs.getTimestamp(1) : null);
                }
            }
            catch (Exception e)
            {
                row.put("ok", false);
                row.put("error", e.getMessage());
                log.warn("企业数据概览跳过租户 {}（{}）：{}", t.getTenantCode(), t.getBizDbName(), e.getMessage());
            }
            rows.add(row);
        }

        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("tenants", rows.size());
        totals.put("docsTotal", docsTotal);
        totals.put("matPending", matPending);
        totals.put("matDoing", matDoing);
        totals.put("matPassed", matPassed);
        totals.put("matRejected", matRejected);
        totals.put("receiptsPending", receiptsPending);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totals", totals);
        data.put("rows", rows);
        return data;
    }

    /** 物料备案（只读） */
    public TableDataInfo listMaterials(String tenantCode, String keyword, Integer pageNum, Integer pageSize)
    {
        SysTenant t = requireTenant(tenantCode);
        String where = " WHERE del_flag = '0'";
        String[] cols = { "material_cd", "material_name", "code_ts" };
        String base = " FROM `" + t.getBizDbName() + "`.br_material";
        String list = "SELECT id, material_cd, version, material_name, mark_type, g_type, is_bonded, code_ts, calc_unit, "
                + "declare_status, customs_status" + base;
        return queryPage(t, "material", keyword, pageNum, pageSize, where, cols, list, base, " ORDER BY id DESC ");
    }

    /** 业务单证（只读）：type = inbound 入库 / receive 收料 / issue 发料 / outbound 出库 */
    public TableDataInfo listDocs(String tenantCode, String type, String keyword, Integer pageNum, Integer pageSize)
    {
        SysTenant t = requireTenant(tenantCode);
        DocsMeta meta = docsMeta(type);
        String join = meta.workJoin ? workJoin(t) : "";
        String where = " WHERE d.del_flag = '0'";
        String base = " FROM `" + t.getBizDbName() + "`.`" + meta.table + "` d" + join;
        String list = "SELECT d.id, d." + meta.noCol + " AS doc_no, " + meta.entCol + " AS rela_ent_nm, "
                + (meta.workJoin ? "w.work_no" : "NULL") + " AS work_no, " + meta.busiCol + " AS busi_type, d."
                + meta.timeCol + " AS doc_time, d.doc_status, d.customs_status, d.last_uuid" + base;
        String[] cols = meta.workJoin
                ? new String[] { "d." + meta.noCol, "d.last_uuid", "w.work_no" }
                : new String[] { "d." + meta.noCol, "d.rela_ent_nm", "d.last_uuid" };
        return queryPage(t, "docs:" + type, keyword, pageNum, pageSize, where, cols, list, base, " ORDER BY d.id DESC ");
    }

    /** 业务单证详情（只读）：主表全字段 + 物料明细行（明细联 br_material 带出编号/名称/单位等展示列） */
    public Map<String, Object> docDetail(String tenantCode, String type, Long id)
    {
        SysTenant t = requireTenant(tenantCode);
        if (id == null)
        {
            throw new ServiceException("单据 id 不能为空");
        }
        DocsMeta meta = docsMeta(type);
        String db = t.getBizDbName();
        String join = meta.workJoin ? workJoin(t) : "";
        Map<String, Object> doc = new LinkedHashMap<>();
        List<Map<String, Object>> items = new ArrayList<>();
        try (Connection conn = masterDataSource.getConnection())
        {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT d.*, d." + meta.noCol + " AS doc_no, d." + meta.timeCol + " AS doc_time, "
                            + (meta.workJoin ? "w.work_no" : "NULL") + " AS work_no FROM `" + db + "`.`" + meta.table
                            + "` d" + join + " WHERE d.id = ? AND d.del_flag = '0'"))
            {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery())
                {
                    if (!rs.next())
                    {
                        throw new ServiceException("单据不存在或已删除: " + meta.table + "#id=" + id);
                    }
                    doc = rowToMap(rs);
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT i.*, m.material_cd, m.material_name, m.version, m.g_model, m.is_bonded, m.calc_unit"
                    + " FROM `" + db + "`.`" + meta.itemTable + "` i"
                    + " LEFT JOIN `" + db + "`.br_material m ON m.id = i.material_id"
                    + " WHERE i." + meta.itemFk + " = ? ORDER BY i.id"))
            {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery())
                {
                    while (rs.next())
                    {
                        items.add(rowToMap(rs));
                    }
                }
            }
        }
        catch (SQLException e)
        {
            throw new ServiceException("查询企业单证详情失败: " + e.getMessage());
        }
        doc.put("items", items);
        audit("docs:" + type + ":detail", t, String.valueOf(id), 1, items.size(), items.size());
        return doc;
    }

    /** 库存结存（只读）：每物料一行，海关口径与企业端同源（05/22 出入库单明细汇总） */
    public TableDataInfo listStocks(String tenantCode, String keyword, Integer pageNum, Integer pageSize)
    {
        SysTenant t = requireTenant(tenantCode);
        String where = "";
        String[] cols = { "m.material_cd", "m.material_name", "m.code_ts", "m.g_model" };
        String base = " FROM `" + t.getBizDbName() + "`.br_material_stock s" + stockSummaryJoin(t);
        String list = "SELECT s.material_id, s.mark_type, s.qty, s.last_biz_time, s.update_time, "
                + "(ifnull(inb.approved_in, 0) - ifnull(outb.approved_out, 0)) AS customs_qty, "
                + "m.material_cd, m.version, m.material_name, m.g_model, m.code_ts, m.calc_unit, m.is_bonded" + base;
        return queryPage(t, "stock", keyword, pageNum, pageSize, where, cols, list, base,
                " ORDER BY s.qty DESC, m.material_cd ASC ");
    }

    /** 库存台账流水（只读下钻）：某物料的每一笔变动（来源单据 / 数量 / 结存） */
    public TableDataInfo listStockLedger(String tenantCode, Long materialId, Integer pageNum, Integer pageSize)
    {
        SysTenant t = requireTenant(tenantCode);
        if (materialId == null)
        {
            throw new ServiceException("materialId 不能为空");
        }
        String where = " WHERE l.material_id = " + materialId;
        String[] cols = {};
        String base = " FROM `" + t.getBizDbName() + "`.br_stock_ledger l"
                + " LEFT JOIN `" + t.getBizDbName() + "`.br_material m ON m.id = l.material_id";
        String list = "SELECT l.id, l.material_id, l.mark_type, l.biz_type, l.biz_table, l.biz_no, "
                + "l.goods_source_type, l.goods_source_no, l.work_no, l.batch_no, l.qty, l.balance, l.create_time, "
                + "m.material_cd, m.material_name, m.calc_unit" + base;
        return queryPage(t, "stock:ledger", null, pageNum, pageSize, where, cols, list, base, " ORDER BY l.id DESC ");
    }

    /** 维修工单（只读） */
    public TableDataInfo listWorkOrders(String tenantCode, String keyword, Integer pageNum, Integer pageSize)
    {
        SysTenant t = requireTenant(tenantCode);
        String where = " WHERE del_flag = '0'";
        String[] cols = { "work_no", "batch_no", "verify_cycle" };
        String base = " FROM `" + t.getBizDbName() + "`.br_work_order";
        String list = "SELECT id, work_no, batch_no, order_status, service_fee, currency, verify_cycle, finish_date" + base;
        return queryPage(t, "workorder", keyword, pageNum, pageSize, where, cols, list, base, " ORDER BY id DESC ");
    }

    /** 海关镜像回执（只读，5 张镜像表 UNION，未回执在前、按回执时间倒序） */
    public TableDataInfo listReceipts(String tenantCode, String keyword, Integer pageNum, Integer pageSize)
    {
        SysTenant t = requireTenant(tenantCode);
        String union = String.format(RECEIPT_UNION_SELECT, mirror(t), mirror(t), mirror(t), mirror(t), mirror(t));
        String where = "";
        String[] cols = { "biz_no", "uuid", "msg" };
        String base = " FROM (" + union + ") u";
        String list = "SELECT biz_type, biz_no, uuid, execute_type, result_status, msg, result_time" + base;
        return queryPage(t, "receipt", keyword, pageNum, pageSize, where, cols, list, base,
                " ORDER BY result_time IS NULL DESC, result_time DESC ");
    }

    /** 物料备案详情（只读，完整申报字段） */
    public Map<String, Object> materialDetail(String tenantCode, Long id)
    {
        SysTenant t = requireTenant(tenantCode);
        if (id == null)
        {
            throw new ServiceException("物料 id 不能为空");
        }
        Map<String, Object> row = queryOne(
                "SELECT * FROM `" + t.getBizDbName() + "`.br_material WHERE id = ? AND del_flag = '0'", id);
        if (row == null)
        {
            throw new ServiceException("物料不存在或已删除: br_material#id=" + id);
        }
        audit("material:detail", t, String.valueOf(id), 1, 1, 1);
        return row;
    }

    /** 镜像回执行详情（只读）：bizType 白名单选表，按预录入编号取最新一条 */
    public Map<String, Object> receiptDetail(String tenantCode, String bizType, String uuid)
    {
        SysTenant t = requireTenant(tenantCode);
        if (StringUtils.isEmpty(uuid))
        {
            throw new ServiceException("预录入编号不能为空");
        }
        String table = mirrorTable(bizType);
        Map<String, Object> row = queryOne(
                "SELECT * FROM `" + t.getMirrorDbName() + "`.`" + table + "` WHERE uuid = ? ORDER BY id DESC LIMIT 1",
                uuid.trim());
        if (row == null)
        {
            throw new ServiceException("未找到镜像回执行: " + bizType + " / uuid=" + uuid);
        }
        audit("receipt:detail", t, bizType + "/" + uuid, 1, 1, 1);
        return row;
    }

    // ------------------------------------------------------------------ 内部

    /** 四类单证的表名/单号列/时间列/明细表/明细外键映射（列表与详情共用，白名单防注入） */
    private static final class DocsMeta
    {
        final String table;
        final String noCol;
        final String timeCol;
        final String entCol;
        final String busiCol;
        final String itemTable;
        final String itemFk;
        /** 收料/发料单需要 LEFT JOIN br_work_order 带出工单号 */
        final boolean workJoin;

        DocsMeta(String table, String noCol, String timeCol, String entCol, String busiCol,
                String itemTable, String itemFk, boolean workJoin)
        {
            this.table = table;
            this.noCol = noCol;
            this.timeCol = timeCol;
            this.entCol = entCol;
            this.busiCol = busiCol;
            this.itemTable = itemTable;
            this.itemFk = itemFk;
            this.workJoin = workJoin;
        }
    }

    private DocsMeta docsMeta(String type)
    {
        switch (StringUtils.defaultString(type))
        {
            case "inbound":
                return new DocsMeta("br_inbound", "inbound_no", "in_out_time", "d.rela_ent_nm", "d.busi_type",
                        "br_inbound_item", "inbound_id", false);
            case "outbound":
                return new DocsMeta("br_outbound", "outbound_no", "in_out_time", "d.rela_ent_nm", "d.busi_type",
                        "br_outbound_item", "outbound_id", false);
            case "receive":
                return new DocsMeta("br_receive", "receive_no", "receive_time", "NULL", "NULL",
                        "br_receive_item", "receive_id", true);
            case "issue":
                return new DocsMeta("br_issue", "issue_no", "issue_time", "NULL", "NULL",
                        "br_issue_item", "issue_id", true);
            default:
                throw new ServiceException("未知单证类型: " + type + "（支持 inbound/receive/issue/outbound）");
        }
    }

    private String workJoin(SysTenant t)
    {
        return " LEFT JOIN `" + t.getBizDbName() + "`.br_work_order w ON w.id = d.work_order_id";
    }

    /** 库存海关口径子查询：05申报通过且22海关通过的出入库明细汇总（与企业端 selectStockSummary 同口径） */
    private String stockSummaryJoin(SysTenant t)
    {
        String db = t.getBizDbName();
        return " JOIN `" + db + "`.br_material m ON m.id = s.material_id AND m.del_flag = '0'"
              + " LEFT JOIN (SELECT ii.material_id, sum(ii.storage_cnt) AS approved_in"
              + " FROM `" + db + "`.br_inbound_item ii JOIN `" + db + "`.br_inbound ih ON ih.id = ii.inbound_id"
              + " WHERE ih.doc_status = '05' AND ih.customs_status = '22' AND ih.del_flag = '0'"
              + " GROUP BY ii.material_id) inb ON inb.material_id = s.material_id"
              + " LEFT JOIN (SELECT oi.material_id, sum(oi.delivery_cnt) AS approved_out"
              + " FROM `" + db + "`.br_outbound_item oi JOIN `" + db + "`.br_outbound oh ON oh.id = oi.outbound_id"
              + " WHERE oh.doc_status = '05' AND oh.customs_status = '22' AND oh.del_flag = '0'"
              + " GROUP BY oi.material_id) outb ON outb.material_id = s.material_id";
    }

    /** 镜像表类型白名单 → 镜像库表名 */
    private String mirrorTable(String bizType)
    {
        switch (StringUtils.defaultString(bizType))
        {
            case "EPD101": return "epd101_data";
            case "PTO2": return "pto2_data";
            case "RRD2": return "rrd2_data";
            case "MSO2": return "mso2_data";
            case "SDO2": return "sdo2_data";
            default: throw new ServiceException("未知镜像表类型: " + bizType);
        }
    }

    /** 校验租户存在并返回注册信息（库名只取自平台库注册表，不信任入参拼接） */
    private SysTenant requireTenant(String tenantCode)
    {
        if (StringUtils.isEmpty(tenantCode))
        {
            throw new ServiceException("租户简码不能为空");
        }
        SysTenant t = sysTenantMapper.selectByCode(tenantCode.trim().toLowerCase());
        if (t == null)
        {
            throw new ServiceException("租户不存在: " + tenantCode);
        }
        return t;
    }

    private String mirror(SysTenant t)
    {
        return t.getMirrorDbName();
    }

    /**
     * 通用分页查询：count + 列表两条 PreparedStatement，关键字按 cols 拼接 OR LIKE，
     * 全部走参数绑定；同时写入平台审计日志。
     */
    private TableDataInfo queryPage(SysTenant t, String scope, String keyword, Integer pageNum, Integer pageSize,
            String where, String[] cols, String listSql, String baseSql, String orderSql)
    {
        int size = pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, MAX_PAGE_SIZE);
        int num = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int offset = (num - 1) * size;

        List<String> kwParams = new ArrayList<>();
        // where 为空（如镜像 UNION 查询）时关键字子句必须以 WHERE 开头，否则拼出非法 SQL
        String kwPrefix = StringUtils.isEmpty(where) ? " WHERE " : " AND ";
        String kwClause = "";
        if (StringUtils.isNotEmpty(keyword))
        {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < cols.length; i++)
            {
                sb.append(i > 0 ? " OR " : "").append(cols[i]).append(" LIKE ?");
                kwParams.add("%" + keyword.trim() + "%");
            }
            kwClause = kwPrefix + "(" + sb + ")";
        }
        long total;
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection conn = masterDataSource.getConnection())
        {
            try (PreparedStatement ps = conn.prepareStatement("SELECT count(*)" + baseSql + where + kwClause))
            {
                bindKeyword(ps, kwParams);
                try (ResultSet rs = ps.executeQuery())
                {
                    total = rs.next() ? rs.getLong(1) : 0L;
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(listSql + where + kwClause + orderSql + " LIMIT ?, ?"))
            {
                bindKeyword(ps, kwParams);
                ps.setInt(kwParams.size() + 1, offset);
                ps.setInt(kwParams.size() + 2, size);
                try (ResultSet rs = ps.executeQuery())
                {
                    while (rs.next())
                    {
                        rows.add(rowToMap(rs));
                    }
                }
            }
        }
        catch (SQLException e)
        {
            throw new ServiceException("查询企业数据失败: " + e.getMessage());
        }
        audit(scope, t, keyword, num, size, total);

        TableDataInfo info = new TableDataInfo();
        info.setTotal(total);
        info.setRows(rows);
        return info;
    }

    private void bindKeyword(PreparedStatement ps, List<String> kwParams) throws SQLException
    {
        for (int i = 0; i < kwParams.size(); i++)
        {
            ps.setString(i + 1, kwParams.get(i));
        }
    }

    /** 单行查询：首行转 Map，无结果返回 null（参数全绑定，用于详情类接口） */
    private Map<String, Object> queryOne(String sql, Object... params)
    {
        try (Connection conn = masterDataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql))
        {
            for (int i = 0; i < params.length; i++)
            {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery())
            {
                return rs.next() ? rowToMap(rs) : null;
            }
        }
        catch (SQLException e)
        {
            throw new ServiceException("查询企业数据失败: " + e.getMessage());
        }
    }

    /** 按列名取出为 Map（保持查询列顺序由 LinkedHashMap 承载） */
    private Map<String, Object> rowToMap(ResultSet rs) throws SQLException
    {
        int n = rs.getMetaData().getColumnCount();
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 1; i <= n; i++)
        {
            row.put(rs.getMetaData().getColumnLabel(i).toLowerCase(), rs.getObject(i));
        }
        return row;
    }

    /** 平台查看行为审计：谁在何时查看了哪家企业的哪类数据 */
    private void audit(String scope, SysTenant t, String keyword, int pageNum, int pageSize, long total)
    {
        try
        {
            com.ruoyi.system.domain.SysPlatformOperLog logRow = new com.ruoyi.system.domain.SysPlatformOperLog();
            logRow.setOperator(com.ruoyi.common.utils.SecurityUtils.getUsername());
            logRow.setTenantCode(t.getTenantCode());
            logRow.setAction("VIEW_TENANT_DATA");
            logRow.setDetail("查看企业数据: scope=" + scope + ", keyword=" + StringUtils.defaultString(keyword)
                    + ", page=" + pageNum + "/" + pageSize + ", total=" + total);
            logRow.setIpaddr(com.ruoyi.common.utils.ip.IpUtils.getIpAddr());
            logRow.setStatus("0");
            sysTenantMapper.insertPlatformOperLog(logRow);
        }
        catch (Exception ex)
        {
            log.warn("写入企业数据查看审计日志失败", ex);
        }
    }
}
