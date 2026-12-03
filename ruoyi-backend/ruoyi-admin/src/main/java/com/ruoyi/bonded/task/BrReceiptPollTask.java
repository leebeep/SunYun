package com.ruoyi.bonded.task;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.ruoyi.bonded.domain.BrDeclareLog;
import com.ruoyi.bonded.domain.Epd101Data;
import com.ruoyi.bonded.domain.Mso2Data;
import com.ruoyi.bonded.domain.Pto2Data;
import com.ruoyi.bonded.domain.Rrd2Data;
import com.ruoyi.bonded.domain.Sdo2Data;
import com.ruoyi.bonded.mapper.BrDeclareLogMapper;
import com.ruoyi.bonded.mapper.Epd101DataMapper;
import com.ruoyi.bonded.mapper.Mso2DataMapper;
import com.ruoyi.bonded.mapper.Pto2DataMapper;
import com.ruoyi.bonded.mapper.Rrd2DataMapper;
import com.ruoyi.bonded.mapper.Sdo2DataMapper;
import com.ruoyi.common.utils.StringUtils;

/**
 * 海关回执轮询任务（兜底通道）
 * 扫描 br_declare_log sync_flag in (0,1)，回读镜像表回执字段，经 BrReceiptApplier 回写业务单据状态：
 * 1) 镜像行只有 uuid（受理回执先行）→ 回填 last_uuid，海关状态推进到 20 已同步海关；
 * 2) 镜像行有 manageResult → 按映射推进终态/中间态，终态(2Y/2N/22/23/24/29)关闸 sync_flag=2；
 * 3) 与日志已记录的回执去重（resultStatus+resultTime 相同跳过），避免主动查询已落库的结果被重复处理。
 */
@Component
public class BrReceiptPollTask
{
    private static final Logger log = LoggerFactory.getLogger(BrReceiptPollTask.class);

    @Autowired private BrDeclareLogMapper declareLogMapper;
    @Autowired private Epd101DataMapper epd101DataMapper;
    @Autowired private Pto2DataMapper pto2DataMapper;
    @Autowired private Rrd2DataMapper rrd2DataMapper;
    @Autowired private Mso2DataMapper mso2DataMapper;
    @Autowired private Sdo2DataMapper sdo2DataMapper;
    @Autowired private BrReceiptApplier applier;
    @Autowired private TenantTaskRunner tenantTaskRunner;
    @Autowired private com.ruoyi.system.mapper.SysTenantMapper sysTenantMapper;

    /** 默认 60 秒一轮，可用 br.poll.intervalMs 配置 */
    @Scheduled(fixedDelayString = "${br.poll.intervalMs:60000}")
    public void poll()
    {
        tenantTaskRunner.runForAllActiveTenants("BrReceiptPollTask", 55, tenant -> pollCurrentTenant(tenant.getTenantCode()));
    }

    public void pollCurrentTenant(String tenantCode)
    {
        List<BrDeclareLog> logs = declareLogMapper.selectPendingLogs(200);
        for (BrDeclareLog decl : logs)
        {
            try
            {
                receiveReceipt(decl);
                if (StringUtils.isNotEmpty(tenantCode))
                {
                    sysTenantMapper.updateClientHeartbeat(tenantCode);
                }
            }
            catch (Exception e)
            {
                log.error("回执处理失败 tenant={} logId={}", tenantCode, decl.getId(), e);
            }
        }
    }

    /** 单条日志的回执处理：poll 内直接调用（自调用不走代理），事务边界在 BrReceiptApplier 的各落库方法上 */
    public void receiveReceipt(BrDeclareLog decl)
    {
        String bizType = decl.getBizType();

        if ("EPD101".equals(bizType))
        {
            Epd101Data row = epd101DataMapper.selectEpd101DataById(decl.getMirrorRowId());
            applyMirrorRow(decl, row == null ? null : row.getUuid(), row == null ? null : row.getResultStatus(),
                    row == null ? null : row.getMsg(), row == null ? null : row.getResultTime());
        }
        else if ("PTO2".equals(bizType))
        {
            Pto2Data row = pto2DataMapper.selectById(decl.getMirrorRowId());
            applyMirrorRow(decl, row == null ? null : row.getUuid(), row == null ? null : row.getResultStatus(),
                    row == null ? null : row.getMsg(), row == null ? null : row.getResultTime());
        }
        else if ("RRD2".equals(bizType))
        {
            Rrd2Data row = rrd2DataMapper.selectById(decl.getMirrorRowId());
            applyMirrorRow(decl, row == null ? null : row.getUuid(), row == null ? null : row.getResultStatus(),
                    row == null ? null : row.getMsg(), row == null ? null : row.getResultTime());
        }
        else if ("MSO2".equals(bizType))
        {
            Mso2Data row = mso2DataMapper.selectById(decl.getMirrorRowId());
            applyMirrorRow(decl, row == null ? null : row.getUuid(), row == null ? null : row.getResultStatus(),
                    row == null ? null : row.getMsg(), row == null ? null : row.getResultTime());
        }
        else if ("SDO2".equals(bizType))
        {
            Sdo2Data row = sdo2DataMapper.selectById(decl.getMirrorRowId());
            applyMirrorRow(decl, row == null ? null : row.getUuid(), row == null ? null : row.getResultStatus(),
                    row == null ? null : row.getMsg(), row == null ? null : row.getResultTime());
        }
        else
        {
            log.warn("业务类型 {} 回执处理尚未接入，logId={}", bizType, decl.getId());
        }
    }

    /** 镜像行回执应用：受理先行回填 → 结果去重落库 */
    private void applyMirrorRow(BrDeclareLog decl, String uuid, String resultStatus, String msg, java.util.Date resultTime)
    {
        if (StringUtils.isEmpty(resultStatus))
        {
            // 受理回执先行：uuid 已写回、结果未到 → 回填 last_uuid，海关状态推进到 20 已同步海关（此前直接 return 丢失受理事件）
            // 已受理（sync_flag=1 且 uuid 一致）则跳过，避免每轮重复落库
            boolean accepted = "1".equals(decl.getSyncFlag()) && uuid != null && uuid.equals(decl.getUuid());
            if (StringUtils.isNotEmpty(uuid) && StringUtils.isEmpty(decl.getResultStatus()) && !accepted)
            {
                applier.applyAccepted(decl, uuid);
                log.info("{} 受理: bizId={} uuid={} → 20 已同步海关", decl.getBizType(), decl.getBizId(), uuid);
            }
            return;
        }
        // 去重：与日志已落库的回执（含主动查询经 Applier 落库的）完全相同则跳过
        if (resultStatus.equals(decl.getResultStatus())
                && decl.getResultTime() != null && !resultTime.after(decl.getResultTime()))
        {
            return;
        }
        String customs = applier.applyResult(decl, uuid, resultStatus, msg, resultTime, BrReceiptApplier.SOURCE_CLIENT);
        log.info("{} 回执: bizId={} result={} customs={} msg={}", decl.getBizType(), decl.getBizId(), resultStatus, customs, msg);
    }
}
