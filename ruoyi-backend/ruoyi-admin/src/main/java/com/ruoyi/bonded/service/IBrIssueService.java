package com.ruoyi.bonded.service;

import java.util.List;
import com.ruoyi.bonded.domain.BrIssue;

/**
 * 工单发料服务（RRD2）
 */
public interface IBrIssueService
{
    public List<BrIssue> selectList(BrIssue issue);

    public BrIssue selectById(Long id);

    public int insert(BrIssue issue);

    /** 批量导入预检：与 insert 相同的只读校验，不合格抛 ServiceException */
    public void validateForImport(BrIssue issue);

    public int update(BrIssue issue);

    public int deleteByIds(Long[] ids);

    /** 审核：校验来源余额，登记台账 ISSUE（负数） */
    public int audit(Long id);

    /** 提交 RRD2 申报 */
    public int declare(Long[] ids, String executeType);

    /** 下一张发料单号（默认自动生成，前缀经 参数设置 br.issue.no.prefix 修改） */
    public String nextIssueNo();

    /** 草稿保存软校验：来源余额不足时返回提示（不阻断保存，审核时硬拦截） */
    public String draftWarning(BrIssue issue);
}
