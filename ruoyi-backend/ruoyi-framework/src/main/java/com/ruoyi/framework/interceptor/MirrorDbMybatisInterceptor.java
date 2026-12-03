package com.ruoyi.framework.interceptor;

import java.lang.reflect.Field;
import java.sql.Connection;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import com.ruoyi.common.tenant.TenantContextHolder;

/**
 * MyBatis 海关镜像库表名动态路由拦截器
 * <p>
 * 当处于租户上下文时，自动将 5 张海关镜像表（epd101_data, pto2_data, rrd2_data, mso2_data, sdo2_data）
 * 重写为 `sy_mirror_<tenantCode>`.`<table>`，实现业务库与海关镜像库物理分离，同时保持同实例本地 ACID 事务。
 */
@Intercepts({
    @Signature(type = StatementHandler.class, method = "prepare", args = { Connection.class, Integer.class })
})
public class MirrorDbMybatisInterceptor implements Interceptor
{
    private static final Pattern MIRROR_TABLE_PATTERN = Pattern.compile(
            "(?<![\\.\\w`])`?(epd101_data|pto2_data|rrd2_data|mso2_data|sdo2_data)`?(?![\\w`])",
            Pattern.CASE_INSENSITIVE);

    @Override
    public Object intercept(Invocation invocation) throws Throwable
    {
        if (!TenantContextHolder.isPlatform())
        {
            StatementHandler handler = (StatementHandler) invocation.getTarget();
            BoundSql boundSql = handler.getBoundSql();
            String sql = boundSql.getSql();
            if (sql != null && containsMirrorTable(sql))
            {
                String mirrorDb = TenantContextHolder.getMirrorDbName();
                Matcher matcher = MIRROR_TABLE_PATTERN.matcher(sql);
                StringBuffer sb = new StringBuffer();
                boolean changed = false;
                while (matcher.find())
                {
                    String table = matcher.group(1);
                    matcher.appendReplacement(sb, "`" + mirrorDb + "`.`" + table + "`");
                    changed = true;
                }
                if (changed)
                {
                    matcher.appendTail(sb);
                    Field sqlField = BoundSql.class.getDeclaredField("sql");
                    sqlField.setAccessible(true);
                    sqlField.set(boundSql, sb.toString());
                }
            }
        }
        return invocation.proceed();
    }

    private boolean containsMirrorTable(String sql)
    {
        String lower = sql.toLowerCase();
        return lower.contains("epd101_data")
                || lower.contains("pto2_data")
                || lower.contains("rrd2_data")
                || lower.contains("mso2_data")
                || lower.contains("sdo2_data");
    }
}
