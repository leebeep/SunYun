package com.ruoyi.bonded.domain;

import java.util.Date;
import java.util.List;

/**
 * 申报日志 br_declare_log（业务单据 ↔ 镜像表行映射）
 */
public class BrDeclareLog
{
    private Long id;
    /** EPD101/PTO2/RRD2/MSO2/SDO2 */
    private String bizType;
    private String bizTable;
    private Long bizId;
    /** 单据编号（物料编号/入库单号/发料单号/收料单号/出库单号），日志清单展示用 */
    private String bizNo;
    private String mirrorTable;
    private Long mirrorRowId;
    private String executeType;
    private String uuid;
    private String resultStatus;
    private String msg;
    private Date resultTime;
    /** 最近回执来源: 1-客户端回写镜像库 2-公服主动查询接口 */
    private String receiptSource;
    /** 当日主动查询次数(跨日自动归零) */
    private Integer queryCount;
    /** 最近一次主动查询时间 */
    private Date queryTime;
    /** 回执历史JSON数组[{source,resultStatus,msg,resultTime}]，结果变化时追加 */
    private String receiptHistory;
    /** 回执进度: 0-待回执(未收到任何回执) 1-已受理(uuid已回写) 2-已终态(2Y/2N/22/23/24/29) */
    private String syncFlag;
    private Date createTime;

    /** 查询辅助：申报时间范围（不入库） */
    private String beginTime;
    private String endTime;

    /** 查询辅助：报文类型/执行类型/回执状态多选（列表头筛选） */
    private List<String> bizTypeList;
    private List<String> executeTypeList;
    private List<String> resultStatusList;
    /** 查询辅助：导出勾选的日志 id 集合（非空时忽略其它筛选，只导所选） */
    private List<Long> ids;

    public List<Long> getIds() { return ids; }
    public void setIds(List<Long> ids) { this.ids = ids; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getBizNo() { return bizNo; }
    public void setBizNo(String bizNo) { this.bizNo = bizNo; }
    public String getBizType() { return bizType; }
    public void setBizType(String bizType) { this.bizType = bizType; }
    public String getBizTable() { return bizTable; }
    public void setBizTable(String bizTable) { this.bizTable = bizTable; }
    public Long getBizId() { return bizId; }
    public void setBizId(Long bizId) { this.bizId = bizId; }
    public String getMirrorTable() { return mirrorTable; }
    public void setMirrorTable(String mirrorTable) { this.mirrorTable = mirrorTable; }
    public Long getMirrorRowId() { return mirrorRowId; }
    public void setMirrorRowId(Long mirrorRowId) { this.mirrorRowId = mirrorRowId; }
    public String getExecuteType() { return executeType; }
    public void setExecuteType(String executeType) { this.executeType = executeType; }
    public String getUuid() { return uuid; }
    public void setUuid(String uuid) { this.uuid = uuid; }
    public String getResultStatus() { return resultStatus; }
    public void setResultStatus(String resultStatus) { this.resultStatus = resultStatus; }
    public String getMsg() { return msg; }
    public void setMsg(String msg) { this.msg = msg; }
    public Date getResultTime() { return resultTime; }
    public void setResultTime(Date resultTime) { this.resultTime = resultTime; }
    public String getReceiptSource() { return receiptSource; }
    public void setReceiptSource(String receiptSource) { this.receiptSource = receiptSource; }
    public Integer getQueryCount() { return queryCount; }
    public void setQueryCount(Integer queryCount) { this.queryCount = queryCount; }
    public Date getQueryTime() { return queryTime; }
    public void setQueryTime(Date queryTime) { this.queryTime = queryTime; }
    public String getReceiptHistory() { return receiptHistory; }
    public void setReceiptHistory(String receiptHistory) { this.receiptHistory = receiptHistory; }
    public String getSyncFlag() { return syncFlag; }
    public void setSyncFlag(String syncFlag) { this.syncFlag = syncFlag; }
    public Date getCreateTime() { return createTime; }
    public void setCreateTime(Date createTime) { this.createTime = createTime; }
    public String getBeginTime() { return beginTime; }
    public void setBeginTime(String beginTime) { this.beginTime = beginTime; }
    public String getEndTime() { return endTime; }
    public void setEndTime(String endTime) { this.endTime = endTime; }
    public List<String> getBizTypeList() { return bizTypeList; }
    public void setBizTypeList(List<String> bizTypeList) { this.bizTypeList = bizTypeList; }
    public List<String> getExecuteTypeList() { return executeTypeList; }
    public void setExecuteTypeList(List<String> executeTypeList) { this.executeTypeList = executeTypeList; }
    public List<String> getResultStatusList() { return resultStatusList; }
    public void setResultStatusList(List<String> resultStatusList) { this.resultStatusList = resultStatusList; }
}
