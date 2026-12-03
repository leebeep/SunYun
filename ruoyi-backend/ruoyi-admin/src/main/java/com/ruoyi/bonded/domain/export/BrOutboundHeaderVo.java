package com.ruoyi.bonded.domain.export;

import java.util.Date;
import com.ruoyi.common.annotation.Excel;
import lombok.Data;

/**
 * 出库单（SDO2）导出表头 sheet 视图
 *
 * 列名取 outbound/detail.vue 的实际标签：calculatingRecordNo=核扣记录编号、busiFormNum=出库业务单证编号。
 */
@Data
public class BrOutboundHeaderVo
{
    @Excel(name = "出库单号", width = 20, type = Excel.Type.EXPORT)
    private String outboundNo;

    @Excel(name = "出库业务类型", type = Excel.Type.EXPORT)
    private String busiType;

    @Excel(name = "出库业务单证编号", width = 22, type = Excel.Type.EXPORT)
    private String busiFormNum;

    @Excel(name = "关联申报单证类型", type = Excel.Type.EXPORT)
    private String relaCustomsFormType;

    @Excel(name = "关联申报单证编号", width = 22, type = Excel.Type.EXPORT)
    private String relaCustomsFormNum;

    @Excel(name = "关联企业名称", width = 26, type = Excel.Type.EXPORT)
    private String relaEntNm;

    @Excel(name = "核扣记录编号", width = 22, type = Excel.Type.EXPORT)
    private String calculatingRecordNo;

    @Excel(name = "出库时间", dateFormat = "yyyy-MM-dd HH:mm:ss", width = 30, type = Excel.Type.EXPORT)
    private Date inOutTime;

    @Excel(name = "单据状态", type = Excel.Type.EXPORT)
    private String docStatus;

    @Excel(name = "海关状态", type = Excel.Type.EXPORT)
    private String customsStatus;

    @Excel(name = "执行策略", type = Excel.Type.EXPORT)
    private String executeType;

    @Excel(name = "预录入编号", width = 34, type = Excel.Type.EXPORT)
    private String lastUuid;

    @Excel(name = "申报时间", dateFormat = "yyyy-MM-dd HH:mm:ss", width = 30, type = Excel.Type.EXPORT)
    private Date declareTime;

    @Excel(name = "回执状态", type = Excel.Type.EXPORT)
    private String receiptStatus;

    @Excel(name = "回执消息", width = 34, type = Excel.Type.EXPORT)
    private String receiptMsg;

    @Excel(name = "回执时间", dateFormat = "yyyy-MM-dd HH:mm:ss", width = 30, type = Excel.Type.EXPORT)
    private Date receiptTime;

    @Excel(name = "创建人", type = Excel.Type.EXPORT)
    private String createBy;

    @Excel(name = "创建时间", dateFormat = "yyyy-MM-dd HH:mm:ss", width = 30, type = Excel.Type.EXPORT)
    private Date createTime;

    @Excel(name = "备注", width = 26, type = Excel.Type.EXPORT)
    private String remark;
}
