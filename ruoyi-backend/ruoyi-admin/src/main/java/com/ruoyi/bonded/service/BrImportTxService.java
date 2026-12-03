package com.ruoyi.bonded.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ruoyi.bonded.domain.BrInbound;
import com.ruoyi.bonded.domain.BrIssue;
import com.ruoyi.bonded.domain.BrMaterial;
import com.ruoyi.bonded.domain.BrOutbound;
import com.ruoyi.bonded.domain.BrReceive;

/**
 * 批量导入落库阶段：整批单事务，逐单复用现有 insert()（REQUIRED 传播加入本事务），
 * 任一异常（含审核台账、申报开关触发的镜像写入）整批回滚。
 * 独立成 bean 是为了让 @Transactional 经代理生效（BrImportService 预检阶段无事务）。
 */
@Service
public class BrImportTxService
{
    @Autowired private IBrInboundService inboundService;
    @Autowired private IBrOutboundService outboundService;
    @Autowired private IBrIssueService issueService;
    @Autowired private IBrReceiveService receiveService;
    @Autowired private IBrMaterialService materialService;

    @Transactional(rollbackFor = Exception.class)
    public void persistInbound(List<BrInbound> list)
    {
        for (BrInbound h : list) { inboundService.insert(h); }
    }

    @Transactional(rollbackFor = Exception.class)
    public void persistOutbound(List<BrOutbound> list)
    {
        for (BrOutbound h : list) { outboundService.insert(h); }
    }

    @Transactional(rollbackFor = Exception.class)
    public void persistIssue(List<BrIssue> list)
    {
        for (BrIssue h : list) { issueService.insert(h); }
    }

    @Transactional(rollbackFor = Exception.class)
    public void persistReceive(List<BrReceive> list)
    {
        for (BrReceive h : list) { receiveService.insert(h); }
    }

    @Transactional(rollbackFor = Exception.class)
    public void persistMaterials(List<BrMaterial> list)
    {
        for (BrMaterial m : list)
        {
            if (m.getId() != null) { materialService.updateBrMaterial(m); }
            else { materialService.insertBrMaterial(m); }
        }
    }
}
