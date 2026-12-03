package com.ruoyi.bonded.domain.export;

import java.math.BigDecimal;
import java.util.Date;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.annotation.Excel.ColumnType;
import lombok.Data;

/**
 * 收料单（MSO2）导出明细 sheet 视图
 */
@Data
public class BrReceiveItemVo
{
    @Excel(name = "单据编号", width = 20, type = Excel.Type.EXPORT)
    private String receiveNo;

    @Excel(name = "单据状态", type = Excel.Type.EXPORT)
    private String docStatus;

    @Excel(name = "海关状态", type = Excel.Type.EXPORT)
    private String customsStatus;

    @Excel(name = "收料日期", dateFormat = "yyyy-MM-dd HH:mm:ss", width = 30, type = Excel.Type.EXPORT)
    private Date receiveTime;

    @Excel(name = "行号", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private Integer rowNo;

    @Excel(name = "物料编号", width = 20, type = Excel.Type.EXPORT)
    private String materialCd;

    @Excel(name = "版本号", type = Excel.Type.EXPORT)
    private String version;

    @Excel(name = "物料名称", width = 30, type = Excel.Type.EXPORT)
    private String materialName;

    @Excel(name = "规格型号", width = 24, type = Excel.Type.EXPORT)
    private String gModel;

    @Excel(name = "计量单位", type = Excel.Type.EXPORT)
    private String calcUnit;

    @Excel(name = "收料数量", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private BigDecimal materialNum;

    @Excel(name = "收料类型", width = 22, type = Excel.Type.EXPORT)
    private String returnType;
}
