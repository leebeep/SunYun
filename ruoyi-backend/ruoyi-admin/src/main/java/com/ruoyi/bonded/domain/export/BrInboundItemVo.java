package com.ruoyi.bonded.domain.export;

import java.math.BigDecimal;
import java.util.Date;
import com.ruoyi.common.annotation.Excel;
import com.ruoyi.common.annotation.Excel.ColumnType;
import lombok.Data;

/**
 * 入库单（PTO2）导出明细 sheet 视图（字段声明顺序 = 导出列顺序，首列回链表头 sheet）
 */
@Data
public class BrInboundItemVo
{
    @Excel(name = "单据编号", width = 20, type = Excel.Type.EXPORT)
    private String inboundNo;

    @Excel(name = "单据状态", type = Excel.Type.EXPORT)
    private String docStatus;

    @Excel(name = "海关状态", type = Excel.Type.EXPORT)
    private String customsStatus;

    @Excel(name = "入库时间", dateFormat = "yyyy-MM-dd HH:mm:ss", width = 30, type = Excel.Type.EXPORT)
    private Date inOutTime;

    @Excel(name = "行号", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private Integer rowNo;

    @Excel(name = "物料编号", width = 20, type = Excel.Type.EXPORT)
    private String materialCd;

    @Excel(name = "版本号", type = Excel.Type.EXPORT)
    private String version;

    @Excel(name = "物料名称", width = 30, type = Excel.Type.EXPORT)
    private String materialName;

    @Excel(name = "物料属性", width = 20, type = Excel.Type.EXPORT)
    private String markType;

    @Excel(name = "料件成品标志", type = Excel.Type.EXPORT)
    private String gType;

    @Excel(name = "是否保税", type = Excel.Type.EXPORT)
    private String isBonded;

    @Excel(name = "HS编码", width = 20, type = Excel.Type.EXPORT)
    private String codeTs;

    @Excel(name = "HS商品名称", width = 26, type = Excel.Type.EXPORT)
    private String gName;

    @Excel(name = "规格型号", width = 24, type = Excel.Type.EXPORT)
    private String specificationsModels;

    @Excel(name = "计量单位", type = Excel.Type.EXPORT)
    private String calcUnit;

    @Excel(name = "入库数量", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private BigDecimal storageCnt;

    @Excel(name = "单价", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private BigDecimal price;

    @Excel(name = "币制", type = Excel.Type.EXPORT)
    private String currency;

    @Excel(name = "第一法定数量", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private BigDecimal unit1Num;

    @Excel(name = "第二法定数量", cellType = ColumnType.NUMERIC, type = Excel.Type.EXPORT)
    private BigDecimal unit2Num;

    @Excel(name = "品牌类型", type = Excel.Type.EXPORT)
    private String brandType;

    @Excel(name = "监管方式", type = Excel.Type.EXPORT)
    private String tradeModeCd;

    @Excel(name = "启抵国", type = Excel.Type.EXPORT)
    private String arrivingCountryCode;

    @Excel(name = "原产国", type = Excel.Type.EXPORT)
    private String endCountryCode;

    @Excel(name = "来源单证类型", type = Excel.Type.EXPORT)
    private String goodsSourceType;

    @Excel(name = "来源单证编号", width = 22, type = Excel.Type.EXPORT)
    private String goodsSourceNo;

    @Excel(name = "入库说明", width = 26, type = Excel.Type.EXPORT)
    private String busiDesc;
}
