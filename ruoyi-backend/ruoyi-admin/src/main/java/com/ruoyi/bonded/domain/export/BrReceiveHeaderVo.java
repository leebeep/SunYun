package com.ruoyi.bonded.domain.export;

import java.math.BigDecimal;
import java.util.Date;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.annotation.Excel.ColumnType;
import lombok.Data;

/**
 * 收料单（MSO2）导出表头 sheet 视图（维修服务费/币制 join 自 br_work_order）
 */
@Data
public class BrReceiveHeaderVo
{
    @Excel(name = "收料单号", width = 20, type = Excel.Type.EXPORT)
    private String receiveNo;

    @Excel(name = "维修工单号", width = 20, type = Excel.Type.EXPORT)
    private String workNo;

    @Excel(name = "收料日期", dateFormat = "yyyy-MM-dd HH:mm:ss", width = 30, type = Excel.Type.EXPORT)
    private Date receiveTime;

    @Excel(name = "维修服务费", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private BigDecimal serviceFee;

    @Excel(name = "服务费币制", type = Excel.Type.EXPORT)
    private String currency;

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
