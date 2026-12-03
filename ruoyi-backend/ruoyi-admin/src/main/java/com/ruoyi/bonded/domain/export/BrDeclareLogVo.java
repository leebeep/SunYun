package com.ruoyi.bonded.domain.export;

import java.util.Date;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.annotation.Excel.ColumnType;
import lombok.Data;

/**
 * 联网日志（申报记录 br_declare_log）导出视图（单 sheet）。列序对齐日志清单页面：时间→报文/单证→申报→回执组
 */
@Data
public class BrDeclareLogVo
{
    @Excel(name = "日志编号", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private Long id;

    @Excel(name = "申报时间", dateFormat = "yyyy-MM-dd HH:mm:ss", width = 30, type = Excel.Type.EXPORT)
    private Date declareTime;

    @Excel(name = "报文类型", type = Excel.Type.EXPORT)
    private String bizType;

    @Excel(name = "单证编号", width = 22, type = Excel.Type.EXPORT)
    private String bizNo;

    @Excel(name = "执行类型", type = Excel.Type.EXPORT)
    private String executeType;

    @Excel(name = "预录入编号", width = 34, type = Excel.Type.EXPORT)
    private String uuid;

    @Excel(name = "回执状态", type = Excel.Type.EXPORT)
    private String resultStatus;

    @Excel(name = "回执消息", width = 34, type = Excel.Type.EXPORT)
    private String msg;

    @Excel(name = "回执时间", dateFormat = "yyyy-MM-dd HH:mm:ss", width = 30, type = Excel.Type.EXPORT)
    private Date resultTime;

    @Excel(name = "回执来源", type = Excel.Type.EXPORT)
    private String receiptSource;

    @Excel(name = "回执进度", type = Excel.Type.EXPORT)
    private String syncFlag;

    @Excel(name = "主动查询次数", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private Integer queryCount;
}
