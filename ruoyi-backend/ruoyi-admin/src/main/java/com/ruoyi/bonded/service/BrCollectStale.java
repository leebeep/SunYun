package com.ruoyi.bonded.service;

import java.util.Date;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.ruoyi.system.service.ISysConfigService;

/**
 * 待采集超时派生标记：海关状态=10 已同步镜像，超过 br.collect.staleHours（默认 2）小时未被客户端采集。
 * 纯展示派生——不改库值，列表据此标红提醒"打开客户端采集"；客户端平时关闭属正常等待，超时才提示。
 */
@Component
public class BrCollectStale
{
    public static final String KEY = "br.collect.staleHours";

    private static final long DEFAULT_HOURS = 2;

    @Autowired
    private ISysConfigService configService;

    /** 超时阈值（毫秒），参数缺失/非法时回退默认 2 小时 */
    public long staleMillis()
    {
        try
        {
            String v = configService.selectConfigByKey(KEY);
            if (v != null && !v.isEmpty())
            {
                long hours = Long.parseLong(v.trim());
                if (hours > 0) { return hours * 3600000L; }
            }
        }
        catch (NumberFormatException ignore) { }
        return DEFAULT_HOURS * 3600000L;
    }

    /** 海关状态=10 且状态写入时刻（update_time，即申报时间）超过阈值 → 超时 */
    public boolean isStale(String customsStatus, Date updateTime)
    {
        if (!"10".equals(customsStatus) || updateTime == null) { return false; }
        return System.currentTimeMillis() - updateTime.getTime() >= staleMillis();
    }
}
