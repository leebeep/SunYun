package com.ruoyi.bonded.service;

import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletResponse;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import org.springframework.web.multipart.MultipartFile;

import com.ruoyi.bonded.domain.BrInbound;
import com.ruoyi.bonded.domain.BrInboundItem;
import com.ruoyi.bonded.domain.BrIssue;
import com.ruoyi.bonded.domain.BrIssueItem;
import com.ruoyi.bonded.domain.BrMaterial;
import com.ruoyi.bonded.domain.BrOutbound;
import com.ruoyi.bonded.domain.BrOutboundItem;
import com.ruoyi.bonded.domain.BrReceive;
import com.ruoyi.bonded.domain.BrReceiveItem;
import com.ruoyi.bonded.mapper.BrMaterialMapper;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;

/**
 * 业务单证批量导入引擎（方案：docs/design/业务单证批量导入方案-20261129.md）。
 *
 * 两阶段全批原子：阶段一只读预检（文件/行级解析 + 各 service validateForImport），
 * 收集全文件所有错误，任一不合格整批不落库；阶段二单事务逐单 insert()。
 * 业务校验规则全部复用现有 service，导入层不重复实现。
 */
@Service
public class BrImportService
{
    /** 单次导入上限：50 张单据 / 500 行明细（物料 500 行） */
    public static final int MAX_DOCS = 50;
    public static final int MAX_ITEMS = 500;
    /** 错误清单最多展示条数 */
    private static final int MAX_ERR_SHOWN = 50;

    @Autowired private BrMaterialMapper materialMapper;
    @Autowired private IBrInboundService inboundService;
    @Autowired private IBrOutboundService outboundService;
    @Autowired private IBrIssueService issueService;
    @Autowired private IBrReceiveService receiveService;
    @Autowired private IBrMaterialService materialService;
    @Autowired private BrWorkOrderService workOrderService;
    @Autowired private BrImportTxService txService;
    @Autowired private BrPushSwitch pushSwitch;

    // ==================== 对外入口 ====================

    public AjaxResult importInbound(MultipartFile file)
    {
        List<String> errors = new ArrayList<>();
        try (Workbook wb = open(file))
        {
            List<Doc<BrInbound>> docs = parseInbound(wb, errors);
            if (docs == null) { return fail(errors); }
            assignNos(docs, errors, inboundService::nextInboundNo, BrInbound::getInboundNo, BrInbound::setInboundNo);
            preflight(docs, errors, inboundService::validateForImport);
            if (!errors.isEmpty()) { return fail(errors); }
            List<BrInbound> list = objects(docs);
            txService.persistInbound(list);
            return ok("入库单", nos(list, BrInbound::getInboundNo));
        }
        catch (ServiceException e) { return AjaxResult.error(e.getMessage()); }
        catch (Exception e) { return AjaxResult.error("导入失败：文件解析异常 " + e.getMessage()); }
    }

    public AjaxResult importOutbound(MultipartFile file)
    {
        List<String> errors = new ArrayList<>();
        try (Workbook wb = open(file))
        {
            List<Doc<BrOutbound>> docs = parseOutbound(wb, errors);
            if (docs == null) { return fail(errors); }
            assignNos(docs, errors, outboundService::nextOutboundNo, BrOutbound::getOutboundNo, BrOutbound::setOutboundNo);
            preflight(docs, errors, outboundService::validateForImport);
            if (!errors.isEmpty()) { return fail(errors); }
            List<BrOutbound> list = objects(docs);
            txService.persistOutbound(list);
            return ok("出库单", nos(list, BrOutbound::getOutboundNo));
        }
        catch (ServiceException e) { return AjaxResult.error(e.getMessage()); }
        catch (Exception e) { return AjaxResult.error("导入失败：文件解析异常 " + e.getMessage()); }
    }

    public AjaxResult importIssue(MultipartFile file)
    {
        List<String> errors = new ArrayList<>();
        try (Workbook wb = open(file))
        {
            List<Doc<BrIssue>> docs = parseIssue(wb, errors);
            if (docs == null) { return fail(errors); }
            assignNos(docs, errors, issueService::nextIssueNo, BrIssue::getIssueNo, BrIssue::setIssueNo);
            for (Doc<BrIssue> d : docs)
            {
                if (StringUtils.isNotEmpty(d.obj.getWorkNo()) && workOrderService.findByWorkNo(d.obj.getWorkNo()) == null)
                {
                    errors.add(tag(d, "表头") + "维修工单【" + d.obj.getWorkNo() + "】不存在，请先在 维修工单 页面创建");
                }
            }
            preflight(docs, errors, issueService::validateForImport);
            if (!errors.isEmpty()) { return fail(errors); }
            List<BrIssue> list = objects(docs);
            txService.persistIssue(list);
            return ok("发料单", nos(list, BrIssue::getIssueNo));
        }
        catch (ServiceException e) { return AjaxResult.error(e.getMessage()); }
        catch (Exception e) { return AjaxResult.error("导入失败：文件解析异常 " + e.getMessage()); }
    }

    public AjaxResult importReceive(MultipartFile file)
    {
        List<String> errors = new ArrayList<>();
        try (Workbook wb = open(file))
        {
            List<Doc<BrReceive>> docs = parseReceive(wb, errors);
            if (docs == null) { return fail(errors); }
            assignNos(docs, errors, receiveService::nextReceiveNo, BrReceive::getReceiveNo, BrReceive::setReceiveNo);
            for (Doc<BrReceive> d : docs)
            {
                if (StringUtils.isNotEmpty(d.obj.getWorkNo()) && workOrderService.findByWorkNo(d.obj.getWorkNo()) == null)
                {
                    errors.add(tag(d, "表头") + "维修工单【" + d.obj.getWorkNo() + "】不存在，请先在 维修工单 页面创建");
                }
            }
            preflight(docs, errors, receiveService::validateForImport);
            if (!errors.isEmpty()) { return fail(errors); }
            List<BrReceive> list = objects(docs);
            txService.persistReceive(list);
            return ok("收料单", nos(list, BrReceive::getReceiveNo));
        }
        catch (ServiceException e) { return AjaxResult.error(e.getMessage()); }
        catch (Exception e) { return AjaxResult.error("导入失败：文件解析异常 " + e.getMessage()); }
    }

    /** 物料备案导入：单 sheet；updateSupport=true 时已存在物料按更新处理（仅未申报/退单可覆盖） */
    public AjaxResult importMaterial(MultipartFile file, boolean updateSupport)
    {
        List<String> errors = new ArrayList<>();
        try (Workbook wb = open(file))
        {
            Sheet sh = requireSheet(wb, "物料备案", errors);
            if (sh == null || !matchHeader(sh, MAT_COLS, errors)) { return fail(errors); }
            List<BrMaterial> list = new ArrayList<>();
            int count = 0, updated = 0;
            for (int r = 1; r <= sh.getLastRowNum(); r++)
            {
                Row row = sh.getRow(r);
                if (isBlank(row)) { continue; }
                if (++count > MAX_ITEMS) { errors.add("第 " + (r + 1) + " 行：超出单次导入上限 " + MAX_ITEMS + " 行"); break; }
                int rn = r + 1;
                BrMaterial m = new BrMaterial();
                String cd = str(row, 0);
                String version = orDefault(str(row, 2), "1");
                String calcUnit = codeOf(str(row, 3));
                if (StringUtils.isEmpty(calcUnit)) { errors.add("第 " + rn + " 行：计量单位 为必填"); }
                m.setMaterialCd(cd);
                m.setMaterialName(req(row, 1, "物料名称", rn, errors));
                m.setVersion(version);
                m.setCalcUnit(calcUnit);
                m.setMarkType(enumCell(str(row, 4), MARK_TYPES, "物料属性", rn, errors));
                m.setgType(enumCell(str(row, 5), G_TYPES, "料件成品标志", rn, errors));
                m.setIsBonded(enumCell(str(row, 6), BONDED, "是否保税", rn, errors));
                m.setCodeTs(str(row, 7));
                m.setgName(str(row, 8));
                m.setgModel(req(row, 9, "规格型号", rn, errors));
                m.setUnit1(codeOf(str(row, 10)));
                m.setTotalGrossWt(str(row, 11));
                m.setTotalNetWt(str(row, 12));
                if (StringUtils.isNotEmpty(cd))
                {
                    BrMaterial exist = materialMapper.selectBrMaterialByBizKey(m);
                    if (exist != null)
                    {
                        if (!updateSupport)
                        {
                            errors.add("第 " + rn + " 行：物料 " + cd + " V" + version + "（" + calcUnit + "）已存在（如需覆盖请勾选“覆盖更新”）");
                        }
                        else if ("1".equals(exist.getDeclareStatus()))
                        {
                            errors.add("第 " + rn + " 行：物料 " + cd + " 申报在途，等待海关回执后才可覆盖");
                        }
                        else if ("2".equals(exist.getDeclareStatus()))
                        {
                            errors.add("第 " + rn + " 行：物料 " + cd + " 已备案通过，禁止覆盖，请走【变更申报】");
                        }
                        else
                        {
                            m.setId(exist.getId());
                            updated++;
                        }
                    }
                }
                try { materialService.validateForImport(m); }
                catch (ServiceException e) { errors.add("第 " + rn + " 行：" + e.getMessage()); }
                list.add(m);
            }
            if (!errors.isEmpty()) { return fail(errors); }
            if (list.isEmpty()) { return AjaxResult.error("导入失败：文件没有数据行"); }
            txService.persistMaterials(list);
            String tail = pushSwitch.isEnabled()
                    ? "自动申报开关开启，保税物料已随导入自动提交 EPD101 备案。"
                    : "备案状态为未申报，请在物料页勾选提交 EPD101 申报。";
            return AjaxResult.success("导入成功：共 " + list.size() + " 条物料（新增 " + (list.size() - updated) + "、覆盖 " + updated
                    + "）。" + tail);
        }
        catch (ServiceException e) { return AjaxResult.error(e.getMessage()); }
        catch (Exception e) { return AjaxResult.error("导入失败：文件解析异常 " + e.getMessage()); }
    }

    /** 模板下载：resources/template/ 静态文件原样输出 */
    public static void writeTemplate(HttpServletResponse response, String resource, String downloadName) throws java.io.IOException
    {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setCharacterEncoding("utf-8");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''"
                + URLEncoder.encode(downloadName, StandardCharsets.UTF_8));
        try (InputStream in = new ClassPathResource("template/" + resource).getInputStream())
        {
            StreamUtils.copy(in, response.getOutputStream());
        }
    }

    // ==================== 各单据解析 ====================

    private static final String[] IN_HEAD_COLS = { "入库单号", "*入库业务类型", "*关联申报单证类型", "*入库时间" };
    private static final String[] IN_ITEM_COLS = { "*单据编号", "*物料编号", "版本号", "计量单位", "*数量", "*单价", "币制",
            "◇第一法定数量", "◇品牌类型", "◇监管方式", "◇原产国", "◇启抵国", "◇业务说明" };

    private List<Doc<BrInbound>> parseInbound(Workbook wb, List<String> errors)
    {
        Sheet hs = requireSheet(wb, "入库单表头", errors);
        Sheet is = requireSheet(wb, "入库单明细", errors);
        if (hs == null || is == null) { return null; }
        if (!matchHeader(hs, IN_HEAD_COLS, errors) || !matchHeader(is, IN_ITEM_COLS, errors)) { return null; }
        List<Doc<BrInbound>> docs = new ArrayList<>();
        for (int r = 1; r <= hs.getLastRowNum(); r++)
        {
            Row row = hs.getRow(r);
            if (isBlank(row)) { continue; }
            int rn = r + 1;
            BrInbound h = new BrInbound();
            h.setInboundNo(str(row, 0));
            h.setBusiType(enumCell(str(row, 1), BUSI_IN, "入库业务类型", rn, errors));
            h.setRelaCustomsFormType(enumCell(str(row, 2), FORM_IN, "关联申报单证类型", rn, errors));
            h.setInOutTime(dateCell(str(row, 3), "入库时间", rn, errors));
            docs.add(new Doc<>(rn, h.getInboundNo(), h));
        }
        if (!checkLimits(docs, errors)) { return docs; }
        Link<BrInbound> link = buildLink(docs, errors);
        int itemCount = 0;
        for (int r = 1; r <= is.getLastRowNum(); r++)
        {
            Row row = is.getRow(r);
            if (isBlank(row)) { continue; }
            if (++itemCount > MAX_ITEMS) { errors.add("明细超过单次导入上限 " + MAX_ITEMS + " 行（第 " + (r + 1) + " 行起）"); break; }
            int rn = r + 1;
            Doc<BrInbound> d = resolveLink(link, str(row, 0), rn, errors);
            BrInboundItem item = new BrInboundItem();
            BrMaterial m = resolveMaterial(row, 1, 2, 3, rn, errors);
            if (m != null) { item.setMaterialId(m.getId()); }
            item.setStorageCnt(decCell(row, 4, "数量", true, rn, errors));
            item.setPrice(decCell(row, 5, "单价", true, rn, errors));
            item.setCurrency(currencyCell(str(row, 6), rn, errors));
            item.setUnit1Num(decCell(row, 7, "第一法定数量", false, rn, errors));
            item.setBrandType(str(row, 8));
            item.setTradeModeCd(codeOf(str(row, 9)));
            item.setEndCountryCode(codeOf(str(row, 10)));
            item.setArrivingCountryCode(codeOf(str(row, 11)));
            item.setBusiDesc(str(row, 12));
            if (d == null) { continue; }
            d.obj.setItems(computeIfAbsent(d.obj.getItems()));
            d.obj.getItems().add(item);
        }
        checkDocsHaveItems(docs, errors);
        return docs;
    }

    private static final String[] OUT_HEAD_COLS = { "出库单号", "*出库业务类型", "*关联申报单证类型", "*出库时间" };
    private static final String[] OUT_ITEM_COLS = { "*单据编号", "*物料编号", "版本号", "计量单位", "*出库数量", "*单价",
            "*来源类型", "*来源单号", "币制", "◇业务说明" };

    private List<Doc<BrOutbound>> parseOutbound(Workbook wb, List<String> errors)
    {
        Sheet hs = requireSheet(wb, "出库单表头", errors);
        Sheet is = requireSheet(wb, "出库单明细", errors);
        if (hs == null || is == null) { return null; }
        if (!matchHeader(hs, OUT_HEAD_COLS, errors) || !matchHeader(is, OUT_ITEM_COLS, errors)) { return null; }
        List<Doc<BrOutbound>> docs = new ArrayList<>();
        for (int r = 1; r <= hs.getLastRowNum(); r++)
        {
            Row row = hs.getRow(r);
            if (isBlank(row)) { continue; }
            int rn = r + 1;
            BrOutbound h = new BrOutbound();
            h.setOutboundNo(str(row, 0));
            h.setBusiType(enumCell(str(row, 1), BUSI_OUT, "出库业务类型", rn, errors));
            h.setRelaCustomsFormType(enumCell(str(row, 2), FORM_OUT, "关联申报单证类型", rn, errors));
            h.setInOutTime(dateCell(str(row, 3), "出库时间", rn, errors));
            docs.add(new Doc<>(rn, h.getOutboundNo(), h));
        }
        if (!checkLimits(docs, errors)) { return docs; }
        Link<BrOutbound> link = buildLink(docs, errors);
        int itemCount = 0;
        for (int r = 1; r <= is.getLastRowNum(); r++)
        {
            Row row = is.getRow(r);
            if (isBlank(row)) { continue; }
            if (++itemCount > MAX_ITEMS) { errors.add("明细超过单次导入上限 " + MAX_ITEMS + " 行（第 " + (r + 1) + " 行起）"); break; }
            int rn = r + 1;
            Doc<BrOutbound> d = resolveLink(link, str(row, 0), rn, errors);
            BrOutboundItem item = new BrOutboundItem();
            BrMaterial m = resolveMaterial(row, 1, 2, 3, rn, errors);
            if (m != null) { item.setMaterialId(m.getId()); }
            item.setDeliveryCnt(decCell(row, 4, "出库数量", true, rn, errors));
            item.setPrice(decCell(row, 5, "单价", true, rn, errors));
            item.setGoodsSourceType(enumCell(str(row, 6), SOURCE_GI, "来源类型", rn, errors));
            item.setGoodsSourceNo(req(row, 7, "来源单号", rn, errors));
            item.setCurrency(currencyCell(str(row, 8), rn, errors));
            item.setBusiDesc(str(row, 9));
            item.setSpecificationsModels(null);
            if (d == null) { continue; }
            d.obj.setItems(computeIfAbsent(d.obj.getItems()));
            d.obj.getItems().add(item);
        }
        checkDocsHaveItems(docs, errors);
        return docs;
    }

    private static final String[] ISS_HEAD_COLS = { "发料单号", "*维修工单号", "*发料日期" };
    private static final String[] ISS_ITEM_COLS = { "*单据编号", "*物料编号", "版本号", "计量单位", "*发料数量", "*单价",
            "*来源类型", "*来源单号" };

    private List<Doc<BrIssue>> parseIssue(Workbook wb, List<String> errors)
    {
        Sheet hs = requireSheet(wb, "发料单表头", errors);
        Sheet is = requireSheet(wb, "发料单明细", errors);
        if (hs == null || is == null) { return null; }
        if (!matchHeader(hs, ISS_HEAD_COLS, errors) || !matchHeader(is, ISS_ITEM_COLS, errors)) { return null; }
        List<Doc<BrIssue>> docs = new ArrayList<>();
        for (int r = 1; r <= hs.getLastRowNum(); r++)
        {
            Row row = hs.getRow(r);
            if (isBlank(row)) { continue; }
            int rn = r + 1;
            BrIssue h = new BrIssue();
            h.setIssueNo(str(row, 0));
            h.setWorkNo(req(row, 1, "维修工单号", rn, errors));
            h.setIssueTime(dateCell(str(row, 2), "发料日期", rn, errors));
            docs.add(new Doc<>(rn, h.getIssueNo(), h));
        }
        if (!checkLimits(docs, errors)) { return docs; }
        Link<BrIssue> link = buildLink(docs, errors);
        int itemCount = 0;
        for (int r = 1; r <= is.getLastRowNum(); r++)
        {
            Row row = is.getRow(r);
            if (isBlank(row)) { continue; }
            if (++itemCount > MAX_ITEMS) { errors.add("明细超过单次导入上限 " + MAX_ITEMS + " 行（第 " + (r + 1) + " 行起）"); break; }
            int rn = r + 1;
            Doc<BrIssue> d = resolveLink(link, str(row, 0), rn, errors);
            BrIssueItem item = new BrIssueItem();
            BrMaterial m = resolveMaterial(row, 1, 2, 3, rn, errors);
            if (m != null) { item.setMaterialId(m.getId()); }
            item.setIssueQty(decCell(row, 4, "发料数量", true, rn, errors));
            item.setPrice(decCell(row, 5, "单价", true, rn, errors));
            item.setGoodsSourceType(enumCell(str(row, 6), SOURCE_GI, "来源类型", rn, errors));
            item.setGoodsSourceNo(req(row, 7, "来源单号", rn, errors));
            if (d == null) { continue; }
            d.obj.setItems(computeIfAbsent(d.obj.getItems()));
            d.obj.getItems().add(item);
        }
        checkDocsHaveItems(docs, errors);
        return docs;
    }

    private static final String[] RCV_HEAD_COLS = { "收料单号", "*维修工单号", "*收料日期" };
    private static final String[] RCV_ITEM_COLS = { "*单据编号", "*物料编号", "版本号", "计量单位", "*数量", "*收料类型" };

    private List<Doc<BrReceive>> parseReceive(Workbook wb, List<String> errors)
    {
        Sheet hs = requireSheet(wb, "收料单表头", errors);
        Sheet is = requireSheet(wb, "收料单明细", errors);
        if (hs == null || is == null) { return null; }
        if (!matchHeader(hs, RCV_HEAD_COLS, errors) || !matchHeader(is, RCV_ITEM_COLS, errors)) { return null; }
        List<Doc<BrReceive>> docs = new ArrayList<>();
        for (int r = 1; r <= hs.getLastRowNum(); r++)
        {
            Row row = hs.getRow(r);
            if (isBlank(row)) { continue; }
            int rn = r + 1;
            BrReceive h = new BrReceive();
            h.setReceiveNo(str(row, 0));
            h.setWorkNo(req(row, 1, "维修工单号", rn, errors));
            h.setReceiveTime(dateCell(str(row, 2), "收料日期", rn, errors));
            docs.add(new Doc<>(rn, h.getReceiveNo(), h));
        }
        if (!checkLimits(docs, errors)) { return docs; }
        Link<BrReceive> link = buildLink(docs, errors);
        int itemCount = 0;
        for (int r = 1; r <= is.getLastRowNum(); r++)
        {
            Row row = is.getRow(r);
            if (isBlank(row)) { continue; }
            if (++itemCount > MAX_ITEMS) { errors.add("明细超过单次导入上限 " + MAX_ITEMS + " 行（第 " + (r + 1) + " 行起）"); break; }
            int rn = r + 1;
            Doc<BrReceive> d = resolveLink(link, str(row, 0), rn, errors);
            BrReceiveItem item = new BrReceiveItem();
            BrMaterial m = resolveMaterial(row, 1, 2, 3, rn, errors);
            if (m != null) { item.setMaterialId(m.getId()); }
            item.setMaterialNum(decCell(row, 4, "数量", true, rn, errors));
            String rt = enumCell(str(row, 5), RETURN_TYPES, "收料类型", rn, errors);
            if ("8".equals(rt))
            {
                errors.add("第 " + rn + " 行：维修服务费行(收料类型8)不支持导入，由系统按工单服务费自动生成");
                rt = null;
            }
            item.setReturnType(rt);
            if (d == null) { continue; }
            d.obj.setItems(computeIfAbsent(d.obj.getItems()));
            d.obj.getItems().add(item);
        }
        checkDocsHaveItems(docs, errors);
        return docs;
    }

    private static final String[] MAT_COLS = { "物料编号", "*物料名称", "版本号", "*计量单位", "*物料属性", "*料件成品标志",
            "*是否保税", "◇HS编码", "◇HS商品名称", "*规格型号", "◇法定计量单位1", "◇总毛重", "◇总净重" };

    // ==================== 枚举/校验集合（与表单下拉一致） ====================

    private static final List<String> BUSI_IN = List.of("04", "05", "99");
    private static final List<String> FORM_IN = List.of("01", "02", "03", "05", "99");
    private static final List<String> BUSI_OUT = List.of("03", "04", "05", "99");
    private static final List<String> FORM_OUT = List.of("03", "04", "99");
    private static final List<String> SOURCE_GI = List.of("g", "i");
    private static final List<String> RETURN_TYPES = List.of("1", "5", "6", "7", "8", "9", "a");
    private static final List<String> MARK_TYPES = List.of("1", "2", "3", "4", "5", "6", "8");
    private static final List<String> G_TYPES = List.of("I", "E", "S");
    private static final List<String> BONDED = List.of("0", "1");

    // ==================== 通用工具 ====================

    /** 单据 + 其表头 Excel 行号 + 用户填写的单号（可能为空=自动） */
    private static class Doc<T>
    {
        final int headerRow;
        String no;
        final T obj;
        Doc(int headerRow, String no, T obj) { this.headerRow = headerRow; this.no = no; this.obj = obj; }
    }

    private static class Link<T>
    {
        Map<String, Doc<T>> byNo = new HashMap<>();
        List<Doc<T>> docs;
        Link(List<Doc<T>> docs) { this.docs = docs; }
    }

    private <T> Link<T> buildLink(List<Doc<T>> docs, List<String> errors)
    {
        Link<T> link = new Link<>(docs);
        for (Doc<T> d : docs)
        {
            if (StringUtils.isNotEmpty(d.no))
            {
                Doc<T> dup = link.byNo.put(d.no, d);
                if (dup != null) { errors.add("第 " + d.headerRow + " 行：表头单号 " + d.no + " 在文件内重复（第 " + dup.headerRow + " 行）"); }
            }
        }
        return link;
    }

    private <T> Doc<T> resolveLink(Link<T> link, String ref, int excelRow, List<String> errors)
    {
        if (StringUtils.isEmpty(ref))
        {
            if (link.docs.size() == 1) { return link.docs.get(0); }
            errors.add("第 " + excelRow + " 行：单据编号为空，但文件含 " + link.docs.size() + " 张单据，无法归属（单张单据才可留空）");
            return null;
        }
        Doc<T> d = link.byNo.get(ref);
        if (d != null) { return d; }
        if (ref.matches("\\d{1,3}"))
        {
            int i = Integer.parseInt(ref) - 1;
            if (i >= 0 && i < link.docs.size()) { return link.docs.get(i); }
        }
        errors.add("第 " + excelRow + " 行：单据编号 " + ref + " 在表头 sheet 中不存在（填表头单号或表头行序号）");
        return null;
    }

    private <T> boolean checkLimits(List<Doc<T>> docs, List<String> errors)
    {
        if (docs.isEmpty()) { errors.add("表头 sheet 没有数据行"); return false; }
        if (docs.size() > MAX_DOCS) { errors.add("单据数 " + docs.size() + " 超过单次导入上限 " + MAX_DOCS + " 张"); return false; }
        return true;
    }

    private <T> void checkDocsHaveItems(List<Doc<T>> docs, List<String> errors)
    {
        for (Doc<T> d : docs)
        {
            List<?> items = itemsOf(d.obj);
            if (items == null || items.isEmpty())
            {
                errors.add(tag(d, "表头") + "没有任何明细行（明细 sheet 按单据编号/行序号回链）");
            }
        }
    }

    private List<?> itemsOf(Object doc)
    {
        if (doc instanceof BrInbound h) { return h.getItems(); }
        if (doc instanceof BrOutbound h) { return h.getItems(); }
        if (doc instanceof BrIssue h) { return h.getItems(); }
        if (doc instanceof BrReceive h) { return h.getItems(); }
        return null;
    }

    private <T> List<T> computeIfAbsent(List<T> list) { return list == null ? new ArrayList<>() : list; }

    /** 单号留空 = 自动生成流水（解析期即分配，失败回滚不占号，修正重传不跳号） */
    private <T> void assignNos(List<Doc<T>> docs, List<String> errors, java.util.function.Supplier<String> nextNo,
            java.util.function.Function<T, String> getter, java.util.function.BiConsumer<T, String> setter)
    {
        long blanks = docs.stream().filter(d -> StringUtils.isEmpty(d.no)).count();
        if (blanks == 0) { return; }
        String first = nextNo.get();
        Matcher mt = Pattern.compile("^(.*?)(\\d{3,})$").matcher(first);
        if (!mt.matches())
        {
            errors.add("单号自动生成失败（前缀参数异常）：" + first);
            return;
        }
        String head = mt.group(1);
        long seq = Long.parseLong(mt.group(2));
        for (Doc<T> d : docs)
        {
            if (StringUtils.isEmpty(d.no))
            {
                d.no = head + String.format("%0" + Math.max(3, Long.toString(seq).length()) + "d", seq++);
                setter.accept(d.obj, d.no);
            }
        }
    }

    private <T> void preflight(List<Doc<T>> docs, List<String> errors, java.util.function.Consumer<T> validate)
    {
        for (Doc<T> d : docs)
        {
            try { validate.accept(d.obj); }
            catch (ServiceException e) { errors.add(tag(d, "表头") + e.getMessage()); }
        }
    }

    private <T> String tag(Doc<T> d, String sheet)
    {
        return "第 " + d.headerRow + " 行（" + sheet + (StringUtils.isEmpty(d.no) ? "" : " " + d.no) + "）：";
    }

    private <T> List<String> nos(List<T> docs, java.util.function.Function<T, String> getter)
    {
        List<String> list = new ArrayList<>();
        for (T d : docs) { list.add(getter.apply(d)); }
        return list;
    }

    private <T> List<T> objects(List<Doc<T>> docs)
    {
        List<T> list = new ArrayList<>();
        for (Doc<T> d : docs) { list.add(d.obj); }
        return list;
    }

    private AjaxResult ok(String name, List<String> nos)
    {
        String shown = nos.size() <= 20 ? String.join("、", nos)
                : String.join("、", nos.subList(0, 20)) + " …";
        return AjaxResult.success("导入成功：共 " + nos.size() + " 张" + name + "。<br>单号：" + shown);
    }

    private AjaxResult fail(List<String> errors)
    {
        StringBuilder sb = new StringBuilder("导入失败：共 ").append(errors.size()).append(" 处校验不合格，未导入任何数据。请修正后重新上传同一文件。<br>");
        int n = Math.min(errors.size(), MAX_ERR_SHOWN);
        for (int i = 0; i < n; i++) { sb.append(i + 1).append(". ").append(errors.get(i)).append("<br>"); }
        if (errors.size() > n) { sb.append("…（其余 ").append(errors.size() - n).append(" 处错误略）"); }
        return AjaxResult.error(sb.toString());
    }

    private Workbook open(MultipartFile file) throws Exception
    {
        if (file == null || file.isEmpty()) { throw new ServiceException("请选择要导入的 xls/xlsx 文件"); }
        String name = StringUtils.defaultString(file.getOriginalFilename()).toLowerCase();
        if (!name.endsWith(".xls") && !name.endsWith(".xlsx")) { throw new ServiceException("仅允许导入 xls、xlsx 格式文件"); }
        try (InputStream in = file.getInputStream())
        {
            return WorkbookFactory.create(in);
        }
    }

    private Sheet requireSheet(Workbook wb, String name, List<String> errors)
    {
        Sheet sh = wb.getSheet(name);
        if (sh == null) { errors.add("缺少工作表「" + name + "」，请使用下载的最新模板（sheet 不可改名/删除）"); }
        return sh;
    }

    private boolean matchHeader(Sheet sh, String[] expected, List<String> errors)
    {
        Row head = sh.getRow(0);
        if (head == null) { errors.add("「" + sh.getSheetName() + "」缺少表头行，请使用下载的最新模板"); return false; }
        for (int i = 0; i < expected.length; i++)
        {
            String actual = str(head, i);
            if (!expected[i].equals(actual))
            {
                errors.add("「" + sh.getSheetName() + "」第 " + (i + 1) + " 列应为「" + expected[i] + "」，实际为「" + actual + "」——模板列被修改，请重新下载模板");
                return false;
            }
        }
        return true;
    }

    private boolean isBlank(Row row)
    {
        if (row == null) { return true; }
        for (int c = 0; c < row.getLastCellNum(); c++)
        {
            if (StringUtils.isNotEmpty(str(row, c))) { return false; }
        }
        return true;
    }

    private static String str(Row row, int idx)
    {
        if (row == null) { return ""; }
        Cell cell = row.getCell(idx);
        if (cell == null) { return ""; }
        switch (cell.getCellType())
        {
            case STRING: return cell.getStringCellValue().trim();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell))
                {
                    return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(cell.getDateCellValue());
                }
                BigDecimal num = BigDecimal.valueOf(cell.getNumericCellValue());
                if (num.stripTrailingZeros().scale() <= 0) { return num.toBigInteger().toString(); }
                return num.stripTrailingZeros().toPlainString();
            case BOOLEAN: return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                try { return cell.getStringCellValue().trim(); }
                catch (Exception e)
                {
                    try { return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString(); }
                    catch (Exception e2) { return ""; }
                }
            default: return "";
        }
    }

    private String req(Row row, int idx, String label, int excelRow, List<String> errors)
    {
        String v = str(row, idx);
        if (StringUtils.isEmpty(v)) { errors.add("第 " + excelRow + " 行：" + label + " 为必填"); }
        return v;
    }

    /** "04-待维修货物"/"04" → 04；再校验枚举集合 */
    private String enumCell(String cell, List<String> allowed, String label, int excelRow, List<String> errors)
    {
        String v = codeOf(cell);
        if (StringUtils.isEmpty(v)) { errors.add("第 " + excelRow + " 行：" + label + " 为必填（可选值：" + String.join("/", allowed) + "）"); return null; }
        if (!allowed.contains(v))
        {
            errors.add("第 " + excelRow + " 行：" + label + "「" + cell + "」非法（可选值：" + String.join("/", allowed) + "，可填 代码 或 代码-含义）");
            return null;
        }
        return v;
    }

    /** 取 "代码-含义" 的代码前缀；前缀为 1-4 位字母数字才拆分，否则原样返回 */
    private static String codeOf(String cell)
    {
        if (StringUtils.isEmpty(cell)) { return ""; }
        int dash = cell.indexOf('-');
        if (dash > 0 && dash <= 4 && cell.substring(0, dash).matches("[0-9A-Za-z]{1,4}"))
        {
            return cell.substring(0, dash);
        }
        return cell;
    }

    /** 币制：可空；非空须为 3 位数字代码（与表单下拉存储口径一致） */
    private String currencyCell(String cell, int excelRow, List<String> errors)
    {
        String v = codeOf(cell);
        if (StringUtils.isEmpty(v)) { return ""; }
        if (!v.matches("\\d{3}"))
        {
            errors.add("第 " + excelRow + " 行：币制「" + cell + "」须为 3 位数字代码（见代码表，如 142 或 142-人民币）");
            return null;
        }
        return v;
    }

    private BigDecimal decCell(Row row, int idx, String label, boolean required, int excelRow, List<String> errors)
    {
        String v = str(row, idx);
        if (StringUtils.isEmpty(v))
        {
            if (required) { errors.add("第 " + excelRow + " 行：" + label + " 为必填"); }
            return null;
        }
        try { return new BigDecimal(v.replace(",", "").trim()); }
        catch (NumberFormatException e)
        {
            errors.add("第 " + excelRow + " 行：" + label + "「" + v + "」不是有效数字");
            return null;
        }
    }

    private Date dateCell(String v, String label, int excelRow, List<String> errors)
    {
        if (StringUtils.isEmpty(v)) { errors.add("第 " + excelRow + " 行：" + label + " 为必填（格式 yyyy-MM-dd 或 yyyy-MM-dd HH:mm）"); return null; }
        for (String p : new String[] { "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd" })
        {
            SimpleDateFormat fmt = new SimpleDateFormat(p);
            fmt.setLenient(false);
            try { return fmt.parse(v); } catch (Exception ignored) { }
        }
        errors.add("第 " + excelRow + " 行：" + label + "「" + v + "」格式错误（应为 yyyy-MM-dd 或 yyyy-MM-dd HH:mm）");
        return null;
    }

    /**
     * 明细物料反查（与录入表单一致：版本号/计量单位由物料档案自动带出，Excel 中仅用于同编号多备案行时消歧）：
     * 物料编号必填；留空版本/单位 = 自动关联，同编号多版本时取最新版本，仍无法唯一时要求填写消歧。
     */
    private BrMaterial resolveMaterial(Row row, int cdIdx, int verIdx, int unitIdx, int excelRow, List<String> errors)
    {
        String cd = req(row, cdIdx, "物料编号", excelRow, errors);
        if (StringUtils.isEmpty(cd)) { return null; }
        String version = StringUtils.trimToEmpty(str(row, verIdx));
        String unit = codeOf(str(row, unitIdx));
        List<BrMaterial> all = materialMapper.selectBrMaterialByCd(cd);
        if (all == null || all.isEmpty())
        {
            errors.add("第 " + excelRow + " 行：物料【" + cd + "】不存在，请先在物料页新增/导入并备案通过");
            return null;
        }
        List<BrMaterial> cands = new ArrayList<>();
        for (BrMaterial m0 : all)
        {
            if (!version.isEmpty() && !version.equals(StringUtils.trimToEmpty(m0.getVersion()))) { continue; }
            if (!unit.isEmpty() && !unit.equals(codeOf(m0.getCalcUnit()))) { continue; }
            cands.add(m0);
        }
        if (cands.isEmpty())
        {
            errors.add("第 " + excelRow + " 行：物料【" + cd + "】无 版本号=" + (version.isEmpty() ? "空" : version)
                    + "、计量单位=" + (unit.isEmpty() ? "空" : unit) + " 的备案记录（现有备案：" + briefCandidates(all) + "）");
            return null;
        }
        if (cands.size() > 1)
        {
            int best = Integer.MIN_VALUE;
            for (BrMaterial m0 : cands) { best = Math.max(best, versionOrder(m0)); }
            List<BrMaterial> top = new ArrayList<>();
            for (BrMaterial m0 : cands) { if (versionOrder(m0) == best) { top.add(m0); } }
            if (top.size() > 1)
            {
                errors.add("第 " + excelRow + " 行：物料【" + cd + "】存在多条同版本备案记录（" + briefCandidates(top)
                        + "），请在明细行填写 计量单位 区分");
                return null;
            }
            return top.get(0);
        }
        return cands.get(0);
    }

    /** 版本号排序值：非数字视为 0（不参与“最新”竞争，仅单候选时可用） */
    private static int versionOrder(BrMaterial m)
    {
        try { return Integer.parseInt(StringUtils.trimToEmpty(m.getVersion())); }
        catch (NumberFormatException e) { return 0; }
    }

    private static String briefCandidates(List<BrMaterial> list)
    {
        StringBuilder sb = new StringBuilder();
        for (BrMaterial m : list)
        {
            if (sb.length() > 0) { sb.append("、"); }
            sb.append("V").append(m.getVersion()).append("/").append(StringUtils.defaultString(m.getCalcUnit()));
        }
        return sb.toString();
    }

    private static String orDefault(String v, String def) { return StringUtils.isEmpty(v) ? def : v; }
}
