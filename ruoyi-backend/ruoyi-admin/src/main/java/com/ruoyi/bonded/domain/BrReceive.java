package com.ruoyi.bonded.domain;

import java.util.Date;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 工单收料单 br_receive（MSO2）
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class BrReceive extends BaseEntity
{
    private Long id;
    /** 收料单号(return_material_no) */
    private String receiveNo;
    private Long workOrderId;
    /** 工单号(表单录入，自动建档；列表为关联查询) */
    private String workNo;
    /** 维修服务费总额(表单录入，写入工单) */
    private java.math.BigDecimal serviceFee;
    /** 服务费币制(表单录入，写入工单) */
    private String currency;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date receiveTime;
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
    private List<BrReceiveItem> items;

    public Boolean getStale() { return stale; }
    public void setStale(Boolean stale) { this.stale = stale; }
}
