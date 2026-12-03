package com.ruoyi.bonded.domain;

import java.util.Date;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 工单发料单 br_issue（RRD2）
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class BrIssue extends BaseEntity
{
    private Long id;
    /** 发料单号(finish_material_num) */
    private String issueNo;
    private Long workOrderId;
    /** 工单号(表单录入，自动建档；列表为关联查询) */
    private String workNo;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date issueTime;
    private String docStatus;
    private String customsStatus;
    /** 查询辅助：待采集超时派生标记（海关状态=10 超阈值未采集，列表标红用，不入库） */
    private Boolean stale;

    /** 查询辅助：单据状态/海关状态多选（列表头筛选） */
    private List<String> docStatusList;
    private List<String> customsStatusList;
    private String executeType;
    private String lastUuid;
    private String delFlag;
    /** 查询辅助：导出勾选的单据 id 集合（非空时忽略其它筛选，只导所选） */
    private List<Long> ids;
    private List<BrIssueItem> items;

    public Boolean getStale() { return stale; }
    public void setStale(Boolean stale) { this.stale = stale; }
}
