package com.ruoyi.bonded.domain.export;

import java.util.Date;
import com.ruoyi.common.annotation.Excel;
import lombok.Data;

/**
 * 入库单（PTO2）导出表头 sheet 视图（字段声明顺序 = 导出列顺序）
 *
 * 仅服务导出文件，不参与业务实体与导入，枚举列由 BondedDicts 统一格式化为「代码-中文」。
 */
@Data
public class BrInboundHeaderVo
{
    @Excel(name = "入库单号", type = Excel.Type.EXPORT)
    private String inboundNo;

    @Excel(name = "入库业务类型", type = Excel.Type.EXPORT)
    private String busiType;

    @Excel(name = "关联申报单证类型", type = Excel.Type.EXPORT)
    private String relaCustomsFormType;

    @Excel(name = "关联申报单证编号", type = Excel.Type.EXPORT)
    private String relaCustomsFormNum;

    @Excel(name = "关联企业名称", type = Excel.Type.EXPORT)
    private String relaEntNm;

    @Excel(name = "入库时间", dateFormat = "yyyy-MM-dd HH:mm:ss", type = Excel.Type.EXPORT)
    private Date inOutTime;

    @Excel(name = "单据状态", type = Excel.Type.EXPORT)
    private String docStatus;

    @Excel(name = "海关状态", type = Excel.Type.EXPORT)
    private String customsStatus;

    @Excel(name = "执行策略", type = Excel.Type.EXPORT)
    private String executeType;

    @Excel(name = "预录入编号", type = Excel.Type.EXPORT)
    private String lastUuid;

    @Excel(name = "申报时间", dateFormat = "yyyy-MM-dd HH:mm:ss", type = Excel.Type.EXPORT)
    private Date declareTime;

    @Excel(name = "回执状态", type = Excel.Type.EXPORT)
    private String receiptStatus;

    @Excel(name = "回执消息", type = Excel.Type.EXPORT)
    private String receiptMsg;

    @Excel(name = "回执时间", dateFormat = "yyyy-MM-dd HH:mm:ss", type = Excel.Type.EXPORT)
    private Date receiptTime;

    @Excel(name = "回执来源", type = Excel.Type.EXPORT)
    private String receiptSource;

    @Excel(name = "创建人", type = Excel.Type.EXPORT)
    private String createBy;

    @Excel(name = "创建时间", dateFormat = "yyyy-MM-dd HH:mm:ss", type = Excel.Type.EXPORT)
    private Date createTime;

    @Excel(name = "备注", type = Excel.Type.EXPORT)
    private String remark;
}
