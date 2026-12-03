package com.ruoyi.framework.datasource;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;
import com.alibaba.druid.pool.DruidDataSource;
import com.ruoyi.common.enums.DataSourceType;
import com.ruoyi.common.tenant.TenantContext;
import com.ruoyi.common.tenant.TenantContextHolder;

/**
 * SaaS 动态数据源：支持 MASTER(平台库 sy_platform) 与懒加载租户业务库 (sy_tenant_<code >)
 */
public class DynamicDataSource extends AbstractRoutingDataSource
{
    private static final Logger log = LoggerFactory.getLogger(DynamicDataSource.class);

    private static final String TENANT_PREFIX = "TENANT:";

    private final DruidDataSource masterTemplate;
    private final ConcurrentHashMap<String, DruidDataSource> tenantDataSources = new ConcurrentHashMap<>();

    public DynamicDataSource(DataSource defaultTargetDataSource, Map<Object, Object> targetDataSources)
    {
        this.masterTemplate = (defaultTargetDataSource instanceof DruidDataSource)
                ? (DruidDataSource) defaultTargetDataSource
                : null;
        super.setDefaultTargetDataSource(defaultTargetDataSource);
        super.setTargetDataSources(targetDataSources);
        super.afterPropertiesSet();
    }

    @Override
    protected Object determineCurrentLookupKey()
    {
        String explicit = DynamicDataSourceContextHolder.getDataSourceType();
        if (explicit != null && !explicit.isBlank())
        {
            return explicit;
        }
        TenantContext ctx = TenantContextHolder.get();
        if (ctx != null && !ctx.isPlatform() && ctx.getBizDbName() != null)
        {
            return TENANT_PREFIX + ctx.getBizDbName();
        }
        return DataSourceType.MASTER.name();
    }

    @Override
    protected DataSource determineTargetDataSource()
    {
        Object lookupKey = determineCurrentLookupKey();
        if (lookupKey instanceof String key && key.startsWith(TENANT_PREFIX))
        {
            String bizDbName = key.substring(TENANT_PREFIX.length());
            return getOrCreateTenantDataSource(bizDbName);
        }
        return super.determineTargetDataSource();
    }

    private DataSource getOrCreateTenantDataSource(String bizDbName)
    {
        TenantContextHolder.validateBizDb(bizDbName);
        return tenantDataSources.computeIfAbsent(bizDbName, db -> {
            if (masterTemplate == null)
            {
                throw new IllegalStateException("主数据源不是 DruidDataSource，无法派生租户数据源: " + db);
            }
            DruidDataSource ds = new DruidDataSource();
            ds.setDriverClassName(masterTemplate.getDriverClassName());
            ds.setUrl(replaceDatabaseName(masterTemplate.getUrl(), db));
            ds.setUsername(masterTemplate.getUsername());
            ds.setPassword(masterTemplate.getPassword());
            // 10~30 家租户规模下的轻量级连接池参数
            ds.setInitialSize(1);
            ds.setMinIdle(1);
            ds.setMaxActive(10);
            ds.setMaxWait(60000);
            ds.setValidationQuery("SELECT 1 FROM DUAL");
            ds.setTestWhileIdle(true);
            ds.setTestOnBorrow(false);
            ds.setTestOnReturn(false);
            ds.setTimeBetweenEvictionRunsMillis(60000);
            ds.setMinEvictableIdleTimeMillis(300000);
            log.info("[SaaS] 懒加载创建租户数据源: {}", db);
            return ds;
        });
    }

    /**
     * 停用/删除租户时关闭并移除其连接池
     */
    public void evictTenantDataSource(String bizDbName)
    {
        DruidDataSource removed = tenantDataSources.remove(bizDbName);
        if (removed != null)
        {
            try
            {
                removed.close();
                log.info("[SaaS] 已释放租户数据源连接池: {}", bizDbName);
            }
            catch (Exception e)
            {
                log.warn("[SaaS] 释放租户数据源异常: {}", bizDbName, e);
            }
        }
    }

    /**
     * 将 JDBC URL 中的数据库名替换为目标库名
     */
    public static String replaceDatabaseName(String jdbcUrl, String targetDb)
    {
        int qIdx = jdbcUrl.indexOf('?');
        String base = qIdx >= 0 ? jdbcUrl.substring(0, qIdx) : jdbcUrl;
        String query = qIdx >= 0 ? jdbcUrl.substring(qIdx) : "";
        int lastSlash = base.lastIndexOf('/');
        if (lastSlash < 0)
        {
            throw new IllegalArgumentException("无法解析 JDBC URL 中的数据库名: " + jdbcUrl);
        }
        return base.substring(0, lastSlash + 1) + targetDb + query;
    }
}
