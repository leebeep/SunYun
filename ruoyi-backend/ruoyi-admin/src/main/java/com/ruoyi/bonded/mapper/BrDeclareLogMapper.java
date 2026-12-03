package com.ruoyi.bonded.mapper;

import java.util.List;
import com.ruoyi.bonded.domain.BrDeclareLog;
import org.apache.ibatis.annotations.Param;

/**
 * 申报日志 Mapper
 */
public interface BrDeclareLogMapper
{
    public int insertBrDeclareLog(BrDeclareLog log);

    public List<BrDeclareLog> selectPendingLogs(@Param("limit") int limit);

    public int updateReceipt(BrDeclareLog log);

    /** 行锁读取申报日志（回执幂等：串行化轮询与主动查询的并发 apply，防双份冲销） */
    public BrDeclareLog selectByIdForUpdate(@Param("id") Long id);

    /** 按报文类型+uuid 定位申报日志（主动查询记账用） */
    public BrDeclareLog selectLogByUuid(@Param("bizType") String bizType, @Param("uuid") String uuid);

    /** 主动查询记账：当日次数与最近查询时间 */
    public int updateQueryMark(@Param("id") Long id, @Param("queryCount") Integer queryCount, @Param("queryTime") java.util.Date queryTime);

    /** 申报日志分页查询（看板明细） */
    public List<BrDeclareLog> selectLogList(BrDeclareLog query);

    /** 看板汇总：按 biz_type + result_status 分组计数 */
    public List<java.util.Map<String, Object>> selectBoard();

    /** 单据的全部申报日志（修改前清理未采集镜像行用） */
    public List<BrDeclareLog> selectLogsByBiz(@Param("bizTable") String bizTable, @Param("bizId") Long bizId);

    /** 导出用：一批单据各自的最近一条申报日志（表头 sheet 的申报/回执列） */
    public List<BrDeclareLog> selectLatestByBizIds(@Param("bizTable") String bizTable, @Param("bizIds") List<Long> bizIds);

    /** 删除单条申报日志 */
    public int deleteLogById(@Param("id") Long id);

    /** 删除镜像表行（mirrorTable 仅限白名单，由服务层校验） */
    public int deleteMirrorRow(@Param("mirrorTable") String mirrorTable, @Param("mirrorRowId") Long mirrorRowId);
}
