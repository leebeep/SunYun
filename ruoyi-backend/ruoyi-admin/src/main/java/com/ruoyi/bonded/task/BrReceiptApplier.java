package com.ruoyi.bonded.task;

import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.bonded.domain.BrDeclareLog;
import com.ruoyi.bonded.mapper.BrDeclareLogMapper;
import com.ruoyi.bonded.mapper.BrInboundMapper;
import com.ruoyi.bonded.mapper.BrIssueMapper;
import com.ruoyi.bonded.mapper.BrMaterialMapper;
import com.ruoyi.bonded.mapper.BrOutboundMapper;
import com.ruoyi.bonded.mapper.BrReceiveMapper;
import com.ruoyi.bonded.mapper.BrWorkOrderMapper;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.StringUtils;

/**
 * 回执落库共用组件：镜像轮询（来源=1 客户端回写）与公服主动查询（来源=2）统一走此组件，
 * 负责：回执历史追加、来源留痕、业务表状态推进、终态关闸（sync_flag=2）。
 *
 * 状态映射（PRD §4.2）：
 *   manageResult → customs_status：Y→2Y N→2N 1→22 2→23 3→24 其他→21；
 *   manageResult → doc_status：Y/1→05 N/3→06 其他→03；作废回执 成功→07+29 失败→06；
 *   manageResult → 物料 declare_status：Y/1→2 N/3→3 其他→1；作废回执 成功→0+29 失败→2+回执码。
 * sync_flag 三态：0-待回执 → 1-已受理(uuid回写) → 2-已终态；仅终态关闸，
 * 两段式回执（受理→结果、入库成功→审核通过）与主动查询覆盖的结果都能被继续处理。
 */
@Component
public class BrReceiptApplier
{
    private static final Logger logger = LoggerFactory.getLogger(BrReceiptApplier.class);

    /** 回执来源：1-客户端回写镜像库 2-公服主动查询接口 */
    public static final String SOURCE_CLIENT = "1";
    public static final String SOURCE_QUERY = "2";

    /** 终态海关状态：到达后关闸（sync_flag=2），不再被轮询扫描 */
    private static final Set<String> TERMINAL_CUSTOMS =
            new HashSet<>(Arrays.asList("2Y", "2N", "22", "23", "24", "29"));

    @Autowired private BrDeclareLogMapper declareLogMapper;
    @Autowired private BrMaterialMapper materialMapper;
    @Autowired private BrInboundMapper inboundMapper;
    @Autowired private BrIssueMapper issueMapper;
    @Autowired private BrReceiveMapper receiveMapper;
    @Autowired private BrOutboundMapper outboundMapper;
    @Autowired private BrWorkOrderMapper workOrderMapper;
    @Autowired private com.ruoyi.bonded.service.BrLedgerService ledgerService;
    @Autowired private com.ruoyi.bonded.service.BrWorkOrderService workOrderService;

    /**
     * 回执幂等串行化：对申报日志行加行锁并返回库内最新快照。
     * 轮询与主动查询并发 apply 同一日志时，后到者在这里阻塞，醒来看到的就是先落库的结果，据此跳过。
     * 日志已被删除则返回 null，调用方直接放弃本次落库。
     */
    private BrDeclareLog lockForIdempotent(BrDeclareLog log)
    {
        BrDeclareLog fresh = declareLogMapper.selectByIdForUpdate(log.getId());
        if (fresh == null)
        {
            logger.warn("申报日志已不存在，跳过回执落库 logId={}", log.getId());
        }
        return fresh;
    }

    /** 受理回执（镜像行已回写 uuid、结果未到）：回填 last_uuid 并把海关状态推进到 20 已同步海关。
     * 物料 declare_status 置 1（作废在途同样置 1，挡住并发变更/作废）；单据 doc_status 置 03（03+20 在途锁定编辑）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void applyAccepted(BrDeclareLog log, String uuid)
    {
        log = lockForIdempotent(log);
        if (log == null)
        {
            return;
        }
        // 本次受理已落库（uuid 一致且已置 1）或结果回执先到，均跳过，避免把状态倒退回 20
        if ("2".equals(log.getSyncFlag()) || StringUtils.isNotEmpty(log.getResultStatus())
                || (uuid != null && uuid.equals(log.getUuid()) && "1".equals(log.getSyncFlag())))
        {
            return;
        }
        String bizType = log.getBizType();
        switch (bizType)
        {
            case "EPD101":
                materialMapper.updateDeclareResult(log.getBizId(), uuid, "1", "20", log.getExecuteType());
                break;
            case "PTO2":
                inboundMapper.updateDeclareResult(log.getBizId(), uuid, "03", "20", log.getExecuteType());
                break;
            case "RRD2":
                issueMapper.updateDeclareResult(log.getBizId(), uuid, "03", "20", log.getExecuteType());
                break;
            case "MSO2":
                receiveMapper.updateDeclareResult(log.getBizId(), uuid, "03", "20", log.getExecuteType());
                break;
            case "SDO2":
                outboundMapper.updateDeclareResult(log.getBizId(), uuid, "03", "20", log.getExecuteType());
                break;
            default:
                return;
        }
        log.setUuid(uuid);
        log.setSyncFlag("1");
        log.setReceiptHistory(appendHistory(log.getReceiptHistory(), SOURCE_CLIENT, null, "海关受理，预录入编号回写", new Date()));
        declareLogMapper.updateReceipt(log);
    }

    /**
     * 结果回执落库：推进业务表状态 + 追加历史 + 来源留痕 + 终态关闸。
     * @param uuid         镜像行写回的预录入编号（变更/作废时作为 lastUuid 带回业务表）
     * @param resultStatus 客户端/公服回执的 manageResult（Y/N/1/2/3 等）
     * @param source       BrReceiptApplier.SOURCE_CLIENT / SOURCE_QUERY
     * @return 落库后的海关状态（供日志输出）
     */
    @Transactional(rollbackFor = Exception.class)
    public String applyResult(BrDeclareLog log, String uuid, String resultStatus, String msg, Date resultTime, String source)
    {
        log = lockForIdempotent(log);
        if (log == null)
        {
            return null;
        }
        // 终态已关闸：不再回写（轮询与主动查询可能同时命中同一 uuid）
        if ("2".equals(log.getSyncFlag()))
        {
            logger.info("申报日志已终态，跳过重复回执 logId={} bizId={} result={}", log.getId(), log.getBizId(), resultStatus);
            return null;
        }
        // 同一结果已落库（另一通道先 apply）：跳过，防作废回执双份冲销台账
        if (StringUtils.isNotEmpty(log.getResultStatus()) && log.getResultStatus().equals(resultStatus))
        {
            logger.info("相同结果回执已处理过，跳过重复落库 logId={} bizId={} result={}", log.getId(), log.getBizId(), resultStatus);
            return null;
        }
        String bizType = log.getBizType();
        String execType = log.getExecuteType();
        String customs;
        boolean ok = "Y".equals(resultStatus) || "1".equals(resultStatus);

        if ("EPD101".equals(bizType))
        {
            if ("3".equals(execType))
            {
                // 作废回执：成功→物料回到未申报(0)/海关29已作废；失败→保持通过(2)，海关状态取回执码
                customs = ok ? "29" : mapCustomsStatus(resultStatus);
                materialMapper.updateDeclareResult(log.getBizId(), uuid, ok ? "0" : "2", customs, execType);
            }
            else
            {
                customs = mapCustomsStatus(resultStatus);
                materialMapper.updateDeclareResult(log.getBizId(), uuid, mapDeclareStatus(resultStatus), customs, execType);
            }
        }
        else if ("PTO2".equals(bizType))
        {
            customs = applyDocResult(inboundMapper::updateDeclareResult, "br_inbound", log, uuid,
                    resultStatus, false);
        }
        else if ("RRD2".equals(bizType))
        {
            customs = applyDocResult(issueMapper::updateDeclareResult, "br_issue", log, uuid,
                    resultStatus, true);
        }
        else if ("MSO2".equals(bizType))
        {
            customs = applyDocResult(receiveMapper::updateDeclareResult, "br_receive", log, uuid,
                    resultStatus, true);
        }
        else if ("SDO2".equals(bizType))
        {
            customs = applyDocResult(outboundMapper::updateDeclareResult, "br_outbound", log, uuid,
                    resultStatus, false);
        }
        else
        {
            logger.warn("业务类型 {} 回执处理尚未接入 logId={}", bizType, log.getId());
            return null;
        }

        log.setUuid(uuid);
        log.setResultStatus(resultStatus);
        log.setMsg(msg);
        log.setResultTime(resultTime != null ? resultTime : new Date());
        log.setReceiptSource(source);
        log.setReceiptHistory(appendHistory(log.getReceiptHistory(), source, resultStatus, msg, log.getResultTime()));
        log.setSyncFlag(TERMINAL_CUSTOMS.contains(customs) ? "2" : "1");
        declareLogMapper.updateReceipt(log);
        return customs;
    }

    /** 单据回执推进的函数式入口：updateDeclareResult(id, uuid, docStatus, customsStatus, executeType) */
    private interface DocUpdate
    {
        void update(Long id, String uuid, String docStatus, String customsStatus, String executeType);
    }

    /**
     * 单据（入库/发料/收料/出库）回执推进，返回落库后的海关状态。
     * 作废回执：成功→07 已作废（冲销台账、刷新工单）；失败→06 退单，海关状态取回执码（原实现置 null 会清空状态，一并修正）。
     */
    private String applyDocResult(DocUpdate updater, String bizTable, BrDeclareLog log, String uuid,
            String resultStatus, boolean refreshWorkOrder)
    {
        String execType = log.getExecuteType();
        String docStatus, customs;
        if ("3".equals(execType))
        {
            boolean ok = "Y".equals(resultStatus) || "1".equals(resultStatus);
            docStatus = ok ? "07" : "06";
            customs = ok ? "29" : mapCustomsStatus(resultStatus);
        }
        else
        {
            docStatus = mapDocStatus(resultStatus);
            customs = mapCustomsStatus(resultStatus);
        }
        updater.update(log.getBizId(), uuid, docStatus, customs, execType);
        if ("07".equals(docStatus))
        {
            // 作废是海关权威结果：冲销不能被负库存闸挡住导致整笔回执回滚、轮询无限重试
            ledgerService.forceReverseDoc(bizTable, log.getBizId());
            refreshRelatedWorkOrders(bizTable, log.getBizId());
        }
        return customs;
    }

    /** 已作废单据关联的工单状态刷新（发料/收料按工单号、出库按明细货物来源收料单号） */
    private void refreshRelatedWorkOrders(String bizTable, Long bizId)
    {
        try
        {
            if ("br_issue".equals(bizTable))
            {
                com.ruoyi.bonded.domain.BrIssue ih = issueMapper.selectById(bizId);
                if (ih != null && ih.getWorkOrderId() != null) { workOrderService.refreshWorkOrderStatus(ih.getWorkOrderId()); }
            }
            else if ("br_receive".equals(bizTable))
            {
                com.ruoyi.bonded.domain.BrReceive rh = receiveMapper.selectById(bizId);
                if (rh != null && rh.getWorkOrderId() != null) { workOrderService.refreshWorkOrderStatus(rh.getWorkOrderId()); }
            }
            else if ("br_outbound".equals(bizTable))
            {
                java.util.Set<Long> woIds = new java.util.HashSet<>();
                for (com.ruoyi.bonded.domain.BrOutboundItem item : outboundMapper.selectItemsByOutboundId(bizId))
                {
                    if ("i".equals(item.getGoodsSourceType()) && StringUtils.isNotEmpty(item.getGoodsSourceNo()))
                    {
                        Long woId = workOrderMapper.selectWorkOrderIdByReceiveNo(item.getGoodsSourceNo());
                        if (woId != null) { woIds.add(woId); }
                    }
                }
                for (Long woId : woIds) { workOrderService.refreshOutClearStatus(woId); }
            }
        }
        catch (Exception e)
        {
            logger.error("作废回执刷新工单状态失败 bizTable={} bizId={}", bizTable, bizId, e);
        }
    }

    /** 回执历史追加：[{source,resultStatus,msg,resultTime}]，解析失败则从当前条重建 */
    private String appendHistory(String existing, String source, String resultStatus, String msg, Date resultTime)
    {
        JSONArray arr = null;
        if (StringUtils.isNotEmpty(existing))
        {
            try { arr = JSONArray.parseArray(existing); } catch (Exception ignore) { }
        }
        if (arr == null) { arr = new JSONArray(); }
        JSONObject entry = new JSONObject();
        entry.put("source", source);
        entry.put("resultStatus", resultStatus == null ? "" : resultStatus);
        entry.put("msg", msg == null ? "" : msg);
        entry.put("resultTime", DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD_HH_MM_SS, resultTime));
        arr.add(entry);
        return arr.toJSONString();
    }

    /** manageResult → customs_status（PRD §4.2）；公服失败态 SendFailed/Rejected 视同退单 */
    public String mapCustomsStatus(String result)
    {
        switch (result)
        {
            case "Y": return "2Y";
            case "N": return "2N";
            case "1":
            case "数据上报成功": return "22";
            case "2": return "23";
            case "3": return "24";
            case "SendFailed":
            case "Rejected":
            case "变更失败": return "24";
            default: return "21";
        }
    }

    /** manageResult → 物料 declare_status（0-未申报 1-已申报 2-通过 3-退单）；失败态→3 改单后自动重报 */
    public String mapDeclareStatus(String result)
    {
        switch (result)
        {
            case "Y":
            case "1":
            case "数据上报成功": return "2";
            case "N":
            case "3":
            case "SendFailed":
            case "Rejected":
            case "变更失败": return "3";
            default: return "1";
        }
    }

    /** manageResult → 单据 doc_status（Y/1→05 申报通过，N/3/公服失败态→06 退单，其余 03 申报中） */
    public String mapDocStatus(String result)
    {
        switch (result)
        {
            case "Y":
            case "1":
            case "数据上报成功": return "05";
            case "N":
            case "3":
            case "SendFailed":
            case "Rejected":
            case "变更失败": return "06";
            default: return "03";
        }
    }

    /** 是否终态海关状态 */
    public boolean isTerminal(String customsStatus)
    {
        return customsStatus != null && TERMINAL_CUSTOMS.contains(customsStatus);
    }
}
