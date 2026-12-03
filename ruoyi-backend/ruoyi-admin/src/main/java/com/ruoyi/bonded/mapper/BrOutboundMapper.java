package com.ruoyi.bonded.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.bonded.domain.BrOutbound;
import com.ruoyi.bonded.domain.BrOutboundItem;

/**
 * 出库单 Mapper（SDO2）
 */
public interface BrOutboundMapper
{
    public BrOutbound selectById(@Param("id") Long id);

    public List<BrOutbound> selectList(BrOutbound outbound);

    public BrOutbound selectByOutboundNo(@Param("outboundNo") String outboundNo);

    /** 按outboundNo查询（含软删除行，用于编号占用校验的友好提示） */
    public BrOutbound selectByOutboundNoAny(@Param("outboundNo") String outboundNo);

    /** 按前缀查最大出库单号（自动编号流水用，含逻辑删除行避免流水撞号） */
    public String selectMaxOutboundNoByPrefix(@Param("prefix") String prefix);

    public int insert(BrOutbound outbound);

    public int update(BrOutbound outbound);

    public int deleteByIds(@Param("ids") Long[] ids);

    public List<BrOutboundItem> selectItemsByOutboundId(@Param("outboundId") Long outboundId);

    /** 导出用：按单据 id 集合批查明细 */
    public List<BrOutboundItem> selectItemsForExport(@Param("ids") List<Long> ids);

    public int insertItem(BrOutboundItem item);

    public int deleteItemsByOutboundId(@Param("outboundId") Long outboundId);

    public int updateDeclareResult(@Param("id") Long id, @Param("uuid") String uuid,
            @Param("docStatus") String docStatus, @Param("customsStatus") String customsStatus,
            @Param("executeType") String executeType);

    /** 审核抢占：doc_status 仍为 from 才置 03，返回 0 表示并发审核已抢占（防二次入账） */
    public int claimAudit(@Param("id") Long id, @Param("fromDocStatus") String fromDocStatus);

    /** 申报抢占：customs_status 仍为 from 才置 10，返回 0 表示并发申报已抢占 */
    public int claimDeclare(@Param("id") Long id, @Param("fromCustomsStatus") String fromCustomsStatus);

    /** 删除拦截：统计未删除出库单明细中按来源(type=g 入库清单/i 工单收料)引用指定单号的行数 */
    public int countGoodsSourceRef(@Param("type") String type, @Param("no") String no);
}
