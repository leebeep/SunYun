package com.ruoyi.bonded.domain;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import com.ruoyi.common.annotation.Excel;
import lombok.Data;

/**
 * 物料库存余额 br_material_stock（物料为唯一维度，唯一库存事实）
 */
@Data
public class BrMaterialStock
{
    private Long materialId;
    private Date updateTime;

    /** 关联物料基本信息（联查 br_material，非本表字段）。@Excel 按字段声明顺序输出，导出列序对齐库存页面 */
    @Excel(name = "物料编号")
    private String materialCd;
    @Excel(name = "版本号")
    private String version;
    @Excel(name = "物料名称")
    private String materialName;
    @Excel(name = "规格型号")
    private String gModel;
    @Excel(name = "HS编码")
    private String codeTs;
    /** 冗余：货物类型(六类标记)，导出按 readConverterExp 转中文 */
    @Excel(name = "物料属性", readConverterExp = "1=待维修货物,2=已维修货物,3=无法维修货物,4=维修用料件,5=旧件或坏件,6=边角料,8=维修服务费")
    private String markType;
    @Excel(name = "是否保税", readConverterExp = "1=保税,0=非保税")
    private String isBonded;
    @Excel(name = "计量单位")
    private String calcUnit;
    @Excel(name = "企业库存")
    private BigDecimal qty;
    /** 海关库存：终审通过（海关状态22）单据自动计算 = 入库成功累计 − 出库成功累计 */
    @Excel(name = "海关库存")
    private BigDecimal customsQty;
    @Excel(name = "最近变动时间", dateFormat = "yyyy-MM-dd HH:mm:ss")
    private Date lastBizTime;

    private String declareStatus;

    /** 查询用：最近变动时间范围 */
    private Date beginTime;
    private Date endTime;

    /** 查询辅助：物料属性/保税标志多选（列表头筛选） */
    private List<String> markTypeList;
    private List<String> isBondedList;

    /** 查询辅助：导出勾选的物料 id 集合（非空时忽略其它筛选，只导所选结存行） */
    private List<Long> materialIds;
}
