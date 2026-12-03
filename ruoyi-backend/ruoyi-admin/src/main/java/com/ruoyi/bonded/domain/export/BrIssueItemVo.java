package com.ruoyi.bonded.domain.export;

import java.math.BigDecimal;
import java.util.Date;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.annotation.Excel.ColumnType;
import lombok.Data;

/**
 * 发料单（RRD2）导出明细 sheet 视图
 */
@Data
public class BrIssueItemVo
{
    @Excel(name = "单据编号", width = 20, type = Excel.Type.EXPORT)
    private String issueNo;

    @Excel(name = "单据状态", type = Excel.Type.EXPORT)
    private String docStatus;

    @Excel(name = "海关状态", type = Excel.Type.EXPORT)
    private String customsStatus;

    @Excel(name = "发料日期", dateFormat = "yyyy-MM-dd HH:mm:ss", width = 30, type = Excel.Type.EXPORT)
    private Date issueTime;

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

    @Excel(name = "发料数量", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private BigDecimal issueQty;

    @Excel(name = "单价", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private BigDecimal price;

    @Excel(name = "来源类型", type = Excel.Type.EXPORT)
    private String goodsSourceType;

    @Excel(name = "来源单号", width = 22, type = Excel.Type.EXPORT)
    private String goodsSourceNo;
}
