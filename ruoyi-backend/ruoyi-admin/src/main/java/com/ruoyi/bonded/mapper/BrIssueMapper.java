package com.ruoyi.bonded.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.bonded.domain.BrIssue;
import com.ruoyi.bonded.domain.BrIssueItem;

/**
 * 工单发料单 Mapper（RRD2）
 */
public interface BrIssueMapper
{
    public BrIssue selectById(@Param("id") Long id);

    public List<BrIssue> selectList(BrIssue issue);

    public BrIssue selectByIssueNo(@Param("issueNo") String issueNo);

    /** 按issueNo查询（含软删除行，用于编号占用校验的友好提示） */
    public BrIssue selectByIssueNoAny(@Param("issueNo") String issueNo);

    /** 按前缀查最大发料单号（自动编号流水用，含逻辑删除行避免流水撞号） */
    public String selectMaxIssueNoByPrefix(@Param("prefix") String prefix);

    public int insert(BrIssue issue);

    public int update(BrIssue issue);

    public int deleteByIds(@Param("ids") Long[] ids);

    public List<BrIssueItem> selectItemsByIssueId(@Param("issueId") Long issueId);

    /** 导出用：按单据 id 集合批查明细 */
    public List<BrIssueItem> selectItemsForExport(@Param("ids") List<Long> ids);

    public int insertItem(BrIssueItem item);

    public int deleteItemsByIssueId(@Param("issueId") Long issueId);

    public int updateDeclareResult(@Param("id") Long id, @Param("uuid") String uuid,
            @Param("docStatus") String docStatus, @Param("customsStatus") String customsStatus,
            @Param("executeType") String executeType);

    /** 审核抢占：doc_status 仍为 from 才置 03，返回 0 表示并发审核已抢占（防二次入账） */
    public int claimAudit(@Param("id") Long id, @Param("fromDocStatus") String fromDocStatus);

    /** 申报抢占：customs_status 仍为 from 才置 10，返回 0 表示并发申报已抢占 */
    public int claimDeclare(@Param("id") Long id, @Param("fromCustomsStatus") String fromCustomsStatus);

    /** 删除拦截：统计未删除发料单明细中按来源(type=g 入库清单/i 工单收料)引用指定单号的行数 */
    public int countGoodsSourceRef(@Param("type") String type, @Param("no") String no);
}
