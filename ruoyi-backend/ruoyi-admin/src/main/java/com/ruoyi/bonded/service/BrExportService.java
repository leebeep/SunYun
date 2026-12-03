package com.ruoyi.bonded.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.bonded.domain.BrDeclareLog;
import com.ruoyi.bonded.domain.BrInbound;
import com.ruoyi.bonded.domain.BrInboundItem;
import com.ruoyi.bonded.domain.BrIssue;
import com.ruoyi.bonded.domain.BrIssueItem;
import com.ruoyi.bonded.domain.BrOutbound;
import com.ruoyi.bonded.domain.BrOutboundItem;
import com.ruoyi.bonded.domain.BrReceive;
import com.ruoyi.bonded.domain.BrReceiveItem;
import com.ruoyi.bonded.domain.export.BrDeclareLogVo;
import com.ruoyi.bonded.domain.export.BrInboundHeaderVo;
import com.ruoyi.bonded.domain.export.BrInboundItemVo;
import com.ruoyi.bonded.domain.export.BrIssueHeaderVo;
import com.ruoyi.bonded.domain.export.BrIssueItemVo;
import com.ruoyi.bonded.domain.export.BrOutboundHeaderVo;
import com.ruoyi.bonded.domain.export.BrOutboundItemVo;
import com.ruoyi.bonded.domain.export.BrReceiveHeaderVo;
import com.ruoyi.bonded.domain.export.BrReceiveItemVo;
import com.ruoyi.bonded.mapper.BrDeclareLogMapper;
import com.ruoyi.bonded.mapper.BrInboundMapper;
import com.ruoyi.bonded.mapper.BrIssueMapper;
import com.ruoyi.bonded.mapper.BrOutboundMapper;
import com.ruoyi.bonded.mapper.BrReceiveMapper;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.poi.ExcelSheet;
import com.ruoyi.common.utils.poi.ExcelUtil;

/**
 * 业务单证导出（纯只读，不改任何单据状态与台账）
 *
 * 取数口径：勾选（query.ids 非空）→ 只导所选单据，忽略其它筛选；
 * 未勾选 → 按列表筛选条件导全部（不调 startPage，故不受分页限制）。
 * 文件结构：单据类双 sheet（表头 + 明细，明细首列回链，sheet 名与批量导入模板一致）；联网日志单 sheet。
 */
@Service
public class BrExportService
{
    /** 同步生成 xlsx 的明细行数上限，超出提示收窄筛选（Q7） */
    private static final int MAX_ITEM_ROWS = 50000;

    @Autowired private BrInboundMapper inboundMapper;
    @Autowired private BrIssueMapper issueMapper;
    @Autowired private BrReceiveMapper receiveMapper;
    @Autowired private BrOutboundMapper outboundMapper;
    @Autowired private BrDeclareLogMapper declareLogMapper;

    // ==================== 入库单 PTO2 ====================

    public void inbound(HttpServletResponse response, BrInbound query)
    {
        List<BrInbound> heads = inboundMapper.selectList(inboundScope(query));
        if (heads.isEmpty()) { throw new ServiceException("没有符合条件的入库单，请调整筛选或勾选记录"); }
        List<Long> docIds = docIds(heads, BrInbound::getId);
        Map<Long, BrDeclareLog> logs = latestLogs("br_inbound", docIds);
        Map<Long, BrInbound> byId = new HashMap<>();
        List<BrInboundHeaderVo> headVos = new ArrayList<>(heads.size());
        for (BrInbound h : heads)
        {
            byId.put(h.getId(), h);
            BrInboundHeaderVo vo = new BrInboundHeaderVo();
            vo.setInboundNo(h.getInboundNo());
            vo.setBusiType(BondedDicts.inBusiType(h.getBusiType()));
            vo.setRelaCustomsFormType(BondedDicts.inFormType(h.getRelaCustomsFormType()));
            vo.setRelaCustomsFormNum(h.getRelaCustomsFormNum());
            vo.setRelaEntNm(h.getRelaEntNm());
            vo.setInOutTime(h.getInOutTime());
            vo.setDocStatus(BondedDicts.docStatus(h.getDocStatus()));
            vo.setCustomsStatus(BondedDicts.customsStatus(h.getCustomsStatus()));
            vo.setExecuteType(BondedDicts.executeType(h.getExecuteType()));
            vo.setLastUuid(h.getLastUuid());
            fillReceipt(vo::setDeclareTime, vo::setReceiptStatus, vo::setReceiptMsg, vo::setReceiptTime, vo::setReceiptSource, logs.get(h.getId()));
            vo.setCreateBy(h.getCreateBy());
            vo.setCreateTime(h.getCreateTime());
            vo.setRemark(h.getRemark());
            headVos.add(vo);
        }
        List<BrInboundItemVo> itemVos = new ArrayList<>();
        Map<String, Integer> seq = new HashMap<>();
        for (BrInboundItem i : inboundMapper.selectItemsForExport(docIds))
        {
            BrInbound h = byId.get(i.getInboundId());
            if (h == null) { continue; }
            BrInboundItemVo vo = new BrInboundItemVo();
            vo.setInboundNo(h.getInboundNo());
            vo.setDocStatus(BondedDicts.docStatus(h.getDocStatus()));
            vo.setCustomsStatus(BondedDicts.customsStatus(h.getCustomsStatus()));
            vo.setInOutTime(h.getInOutTime());
            vo.setRowNo(seq.merge(h.getInboundNo(), 1, Integer::sum));
            vo.setMaterialCd(i.getMaterialCd());
            vo.setVersion(i.getVersion());
            vo.setMaterialName(i.getMaterialName());
            vo.setMarkType(BondedDicts.markType(i.getMarkType()));
            vo.setGType(BondedDicts.gType(i.getGType()));
            vo.setIsBonded(BondedDicts.isBonded(i.getIsBonded()));
            vo.setCodeTs(i.getCodeTs());
            vo.setGName(i.getGName());
            vo.setSpecificationsModels(firstNonEmpty(i.getGModel(), i.getSpecificationsModels()));
            vo.setCalcUnit(BondedDicts.unit(i.getCalcUnit()));
            vo.setStorageCnt(i.getStorageCnt());
            vo.setPrice(i.getPrice());
            vo.setCurrency(i.getCurrency());
            vo.setUnit1Num(i.getUnit1Num());
            vo.setUnit2Num(i.getUnit2Num());
            vo.setBrandType(i.getBrandType());
            vo.setTradeModeCd(i.getTradeModeCd());
            vo.setArrivingCountryCode(i.getArrivingCountryCode());
            vo.setEndCountryCode(i.getEndCountryCode());
            vo.setGoodsSourceType(BondedDicts.sourceType(i.getGoodsSourceType()));
            vo.setGoodsSourceNo(i.getGoodsSourceNo());
            vo.setBusiDesc(i.getBusiDesc());
            itemVos.add(vo);
            guardRows(itemVos.size());
        }
        ExcelUtil.exportMultiSheet(response, Arrays.asList(
                new ExcelSheet<>("入库单表头", headVos, BrInboundHeaderVo.class),
                new ExcelSheet<>("入库单明细", itemVos, BrInboundItemVo.class)));
    }

    // ==================== 发料单 RRD2 ====================

    public void issue(HttpServletResponse response, BrIssue query)
    {
        List<BrIssue> heads = issueMapper.selectList(issueScope(query));
        if (heads.isEmpty()) { throw new ServiceException("没有符合条件的发料单，请调整筛选或勾选记录"); }
        List<Long> docIds = docIds(heads, BrIssue::getId);
        Map<Long, BrDeclareLog> logs = latestLogs("br_issue", docIds);
        Map<Long, BrIssue> byId = new HashMap<>();
        List<BrIssueHeaderVo> headVos = new ArrayList<>(heads.size());
        for (BrIssue h : heads)
        {
            byId.put(h.getId(), h);
            BrIssueHeaderVo vo = new BrIssueHeaderVo();
            vo.setIssueNo(h.getIssueNo());
            vo.setWorkNo(h.getWorkNo());
            vo.setIssueTime(h.getIssueTime());
            vo.setDocStatus(BondedDicts.docStatus(h.getDocStatus()));
            vo.setCustomsStatus(BondedDicts.customsStatus(h.getCustomsStatus()));
            vo.setExecuteType(BondedDicts.executeType(h.getExecuteType()));
            vo.setLastUuid(h.getLastUuid());
            fillReceipt(vo::setDeclareTime, vo::setReceiptStatus, vo::setReceiptMsg, vo::setReceiptTime, null, logs.get(h.getId()));
            vo.setCreateBy(h.getCreateBy());
            vo.setCreateTime(h.getCreateTime());
            vo.setRemark(h.getRemark());
            headVos.add(vo);
        }
        List<BrIssueItemVo> itemVos = new ArrayList<>();
        Map<String, Integer> seq = new HashMap<>();
        for (BrIssueItem i : issueMapper.selectItemsForExport(docIds))
        {
            BrIssue h = byId.get(i.getIssueId());
            if (h == null) { continue; }
            BrIssueItemVo vo = new BrIssueItemVo();
            vo.setIssueNo(h.getIssueNo());
            vo.setDocStatus(BondedDicts.docStatus(h.getDocStatus()));
            vo.setCustomsStatus(BondedDicts.customsStatus(h.getCustomsStatus()));
            vo.setIssueTime(h.getIssueTime());
            vo.setRowNo(seq.merge(h.getIssueNo(), 1, Integer::sum));
            vo.setMaterialCd(i.getMaterialCd());
            vo.setVersion(i.getVersion());
            vo.setMaterialName(i.getMaterialName());
            vo.setGModel(i.getGModel());
            vo.setCalcUnit(BondedDicts.unit(i.getCalcUnit()));
            vo.setIssueQty(i.getIssueQty());
            vo.setPrice(i.getPrice());
            vo.setGoodsSourceType(BondedDicts.sourceType(i.getGoodsSourceType()));
            vo.setGoodsSourceNo(i.getGoodsSourceNo());
            itemVos.add(vo);
            guardRows(itemVos.size());
        }
        ExcelUtil.exportMultiSheet(response, Arrays.asList(
                new ExcelSheet<>("发料单表头", headVos, BrIssueHeaderVo.class),
                new ExcelSheet<>("发料单明细", itemVos, BrIssueItemVo.class)));
    }

    // ==================== 收料单 MSO2 ====================

    public void receive(HttpServletResponse response, BrReceive query)
    {
        List<BrReceive> heads = receiveMapper.selectList(receiveScope(query));
        if (heads.isEmpty()) { throw new ServiceException("没有符合条件的收料单，请调整筛选或勾选记录"); }
        List<Long> docIds = docIds(heads, BrReceive::getId);
        Map<Long, BrDeclareLog> logs = latestLogs("br_receive", docIds);
        Map<Long, BrReceive> byId = new HashMap<>();
        List<BrReceiveHeaderVo> headVos = new ArrayList<>(heads.size());
        for (BrReceive h : heads)
        {
            byId.put(h.getId(), h);
            BrReceiveHeaderVo vo = new BrReceiveHeaderVo();
            vo.setReceiveNo(h.getReceiveNo());
            vo.setWorkNo(h.getWorkNo());
            vo.setReceiveTime(h.getReceiveTime());
            vo.setServiceFee(h.getServiceFee());
            vo.setCurrency(h.getCurrency());
            vo.setDocStatus(BondedDicts.docStatus(h.getDocStatus()));
            vo.setCustomsStatus(BondedDicts.customsStatus(h.getCustomsStatus()));
            vo.setExecuteType(BondedDicts.executeType(h.getExecuteType()));
            vo.setLastUuid(h.getLastUuid());
            fillReceipt(vo::setDeclareTime, vo::setReceiptStatus, vo::setReceiptMsg, vo::setReceiptTime, null, logs.get(h.getId()));
            vo.setCreateBy(h.getCreateBy());
            vo.setCreateTime(h.getCreateTime());
            vo.setRemark(h.getRemark());
            headVos.add(vo);
        }
        List<BrReceiveItemVo> itemVos = new ArrayList<>();
        Map<String, Integer> seq = new HashMap<>();
        for (BrReceiveItem i : receiveMapper.selectItemsForExport(docIds))
        {
            BrReceive h = byId.get(i.getReceiveId());
            if (h == null) { continue; }
            BrReceiveItemVo vo = new BrReceiveItemVo();
            vo.setReceiveNo(h.getReceiveNo());
            vo.setDocStatus(BondedDicts.docStatus(h.getDocStatus()));
            vo.setCustomsStatus(BondedDicts.customsStatus(h.getCustomsStatus()));
            vo.setReceiveTime(h.getReceiveTime());
            vo.setRowNo(seq.merge(h.getReceiveNo(), 1, Integer::sum));
            vo.setMaterialCd(i.getMaterialCd());
            vo.setVersion(i.getVersion());
            vo.setMaterialName(i.getMaterialName());
            vo.setGModel(i.getGModel());
            vo.setCalcUnit(BondedDicts.unit(i.getCalcUnit()));
            vo.setMaterialNum(i.getMaterialNum());
            vo.setReturnType(BondedDicts.returnType(i.getReturnType()));
            itemVos.add(vo);
            guardRows(itemVos.size());
        }
        ExcelUtil.exportMultiSheet(response, Arrays.asList(
                new ExcelSheet<>("收料单表头", headVos, BrReceiveHeaderVo.class),
                new ExcelSheet<>("收料单明细", itemVos, BrReceiveItemVo.class)));
    }

    // ==================== 出库单 SDO2 ====================

    public void outbound(HttpServletResponse response, BrOutbound query)
    {
        List<BrOutbound> heads = outboundMapper.selectList(outboundScope(query));
        if (heads.isEmpty()) { throw new ServiceException("没有符合条件的出库单，请调整筛选或勾选记录"); }
        List<Long> docIds = docIds(heads, BrOutbound::getId);
        Map<Long, BrDeclareLog> logs = latestLogs("br_outbound", docIds);
        Map<Long, BrOutbound> byId = new HashMap<>();
        List<BrOutboundHeaderVo> headVos = new ArrayList<>(heads.size());
        for (BrOutbound h : heads)
        {
            byId.put(h.getId(), h);
            BrOutboundHeaderVo vo = new BrOutboundHeaderVo();
            vo.setOutboundNo(h.getOutboundNo());
            vo.setBusiType(BondedDicts.outBusiType(h.getBusiType()));
            vo.setBusiFormNum(h.getBusiFormNum());
            vo.setRelaCustomsFormType(BondedDicts.outFormType(h.getRelaCustomsFormType()));
            vo.setRelaCustomsFormNum(h.getRelaCustomsFormNum());
            vo.setRelaEntNm(h.getRelaEntNm());
            vo.setCalculatingRecordNo(h.getCalculatingRecordNo());
            vo.setInOutTime(h.getInOutTime());
            vo.setDocStatus(BondedDicts.docStatus(h.getDocStatus()));
            vo.setCustomsStatus(BondedDicts.customsStatus(h.getCustomsStatus()));
            vo.setExecuteType(BondedDicts.executeType(h.getExecuteType()));
            vo.setLastUuid(h.getLastUuid());
            fillReceipt(vo::setDeclareTime, vo::setReceiptStatus, vo::setReceiptMsg, vo::setReceiptTime, null, logs.get(h.getId()));
            vo.setCreateBy(h.getCreateBy());
            vo.setCreateTime(h.getCreateTime());
            vo.setRemark(h.getRemark());
            headVos.add(vo);
        }
        List<BrOutboundItemVo> itemVos = new ArrayList<>();
        Map<String, Integer> seq = new HashMap<>();
        for (BrOutboundItem i : outboundMapper.selectItemsForExport(docIds))
        {
            BrOutbound h = byId.get(i.getOutboundId());
            if (h == null) { continue; }
            BrOutboundItemVo vo = new BrOutboundItemVo();
            vo.setOutboundNo(h.getOutboundNo());
            vo.setDocStatus(BondedDicts.docStatus(h.getDocStatus()));
            vo.setCustomsStatus(BondedDicts.customsStatus(h.getCustomsStatus()));
            vo.setInOutTime(h.getInOutTime());
            vo.setRowNo(seq.merge(h.getOutboundNo(), 1, Integer::sum));
            vo.setMaterialCd(i.getMaterialCd());
            vo.setVersion(i.getVersion());
            vo.setMaterialName(i.getMaterialName());
            vo.setSpecificationsModels(firstNonEmpty(i.getGModel(), i.getSpecificationsModels()));
            vo.setCalcUnit(BondedDicts.unit(i.getCalcUnit()));
            vo.setDeliveryCnt(i.getDeliveryCnt());
            vo.setPrice(i.getPrice());
            vo.setCurrency(i.getCurrency());
            vo.setGoodsSourceType(BondedDicts.sourceType(i.getGoodsSourceType()));
            vo.setGoodsSourceNo(i.getGoodsSourceNo());
            vo.setBusiDesc(i.getBusiDesc());
            itemVos.add(vo);
            guardRows(itemVos.size());
        }
        ExcelUtil.exportMultiSheet(response, Arrays.asList(
                new ExcelSheet<>("出库单表头", headVos, BrOutboundHeaderVo.class),
                new ExcelSheet<>("出库单明细", itemVos, BrOutboundItemVo.class)));
    }

    // ==================== 联网日志（申报记录）====================

    public void declareLog(HttpServletResponse response, BrDeclareLog query)
    {
        List<BrDeclareLog> list = declareLogMapper.selectLogList(logScope(query));
        if (list.isEmpty()) { throw new ServiceException("没有符合条件的申报日志，请调整筛选或勾选记录"); }
        guardRows(list.size());
        List<BrDeclareLogVo> vos = new ArrayList<>(list.size());
        for (BrDeclareLog l : list)
        {
            BrDeclareLogVo vo = new BrDeclareLogVo();
            vo.setId(l.getId());
            vo.setBizType(BondedDicts.bizType(l.getBizType()));
            vo.setBizNo(l.getBizNo());
            vo.setExecuteType(BondedDicts.executeType(l.getExecuteType()));
            vo.setUuid(l.getUuid());
            vo.setResultStatus(BondedDicts.resultStatus(l.getResultStatus()));
            vo.setMsg(l.getMsg());
            vo.setDeclareTime(l.getCreateTime());
            vo.setResultTime(l.getResultTime());
            vo.setReceiptSource(BondedDicts.receiptSource(l.getReceiptSource()));
            vo.setQueryCount(l.getQueryCount());
            vo.setSyncFlag(syncFlagLabel(l.getSyncFlag()));
            vos.add(vo);
        }
        ExcelUtil.exportMultiSheet(response, Collections.singletonList(
                new ExcelSheet<>("申报日志", vos, BrDeclareLogVo.class)));
    }

    private static String syncFlagLabel(String flag)
    {
        return switch (flag == null ? "" : flag)
        {
            case "0" -> "0-待回执";
            case "1" -> "1-已受理";
            case "2" -> "2-已终态";
            default -> flag == null ? "" : flag;
        };
    }

    // ==================== 公共 ========

    /** 勾选优先：ids 非空时只按 id 取数，忽略页面上其它筛选（所见即所得，导出的就是勾选的那些） */
    private static BrInbound inboundScope(BrInbound query)
    {
        List<Long> ids = query.getIds();
        if (ids == null || ids.isEmpty()) { return query; }
        BrInbound scoped = new BrInbound();
        scoped.setIds(ids);
        return scoped;
    }

    private static BrIssue issueScope(BrIssue query)
    {
        List<Long> ids = query.getIds();
        if (ids == null || ids.isEmpty()) { return query; }
        BrIssue scoped = new BrIssue();
        scoped.setIds(ids);
        return scoped;
    }

    private static BrReceive receiveScope(BrReceive query)
    {
        List<Long> ids = query.getIds();
        if (ids == null || ids.isEmpty()) { return query; }
        BrReceive scoped = new BrReceive();
        scoped.setIds(ids);
        return scoped;
    }

    private static BrOutbound outboundScope(BrOutbound query)
    {
        List<Long> ids = query.getIds();
        if (ids == null || ids.isEmpty()) { return query; }
        BrOutbound scoped = new BrOutbound();
        scoped.setIds(ids);
        return scoped;
    }

    private static BrDeclareLog logScope(BrDeclareLog query)
    {
        List<Long> ids = query.getIds();
        if (ids == null || ids.isEmpty()) { return query; }
        BrDeclareLog scoped = new BrDeclareLog();
        scoped.setIds(ids);
        return scoped;
    }

    private static <H> List<Long> docIds(List<H> heads, java.util.function.Function<H, Long> idGetter)
    {
        List<Long> ids = new ArrayList<>(heads.size());
        for (H h : heads) { ids.add(idGetter.apply(h)); }
        return ids;
    }

    /** 表头 sheet 的申报/回执列取该单据最近一条申报日志；无日志（未申报）留空 */
    private static void fillReceipt(java.util.function.Consumer<java.util.Date> declareTime,
            java.util.function.Consumer<String> receiptStatus, java.util.function.Consumer<String> receiptMsg,
            java.util.function.Consumer<java.util.Date> receiptTime, java.util.function.Consumer<String> receiptSource,
            BrDeclareLog log)
    {
        if (log == null) { return; }
        declareTime.accept(log.getCreateTime());
        receiptStatus.accept(BondedDicts.resultStatus(log.getResultStatus()));
        receiptMsg.accept(log.getMsg());
        receiptTime.accept(log.getResultTime());
        if (receiptSource != null) { receiptSource.accept(BondedDicts.receiptSource(log.getReceiptSource())); }
    }

    private Map<Long, BrDeclareLog> latestLogs(String bizTable, List<Long> docIds)
    {
        Map<Long, BrDeclareLog> map = new HashMap<>();
        for (BrDeclareLog l : declareLogMapper.selectLatestByBizIds(bizTable, docIds))
        {
            map.put(l.getBizId(), l);
        }
        return map;
    }

    private static String firstNonEmpty(String a, String b)
    {
        return a != null && !a.isEmpty() ? a : b;
    }

    private static void guardRows(int rows)
    {
        if (rows > MAX_ITEM_ROWS)
        {
            throw new ServiceException("导出数据超过 " + MAX_ITEM_ROWS + " 行明细，请缩小筛选范围或分批导出");
        }
    }
}
