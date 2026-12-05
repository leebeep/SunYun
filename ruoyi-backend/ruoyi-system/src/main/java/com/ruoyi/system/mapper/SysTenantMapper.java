package com.ruoyi.system.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.system.domain.SysPlatformOperLog;
import com.ruoyi.system.domain.SysPlatformUser;
import com.ruoyi.system.domain.SysTenant;
import com.ruoyi.system.domain.SysTenantCustomsClient;

/**
 * SaaS 平台库 sy_platform 数据访问层
 */
public interface SysTenantMapper
{
    SysTenant selectByCodeOrCredit(@Param("identifier") String identifier);

    SysTenant selectByCode(@Param("tenantCode") String tenantCode);

    SysTenant selectById(@Param("tenantId") Long tenantId);

    List<SysTenant> selectTenantList(SysTenant query);

    List<SysTenant> selectActiveTenants();

    int insertTenant(SysTenant tenant);

    int updateTenant(SysTenant tenant);

    int deleteTenantById(@Param("tenantId") Long tenantId);

    SysTenantCustomsClient selectClientByTenantId(@Param("tenantId") Long tenantId);

    SysTenantCustomsClient selectClientByTenantCode(@Param("tenantCode") String tenantCode);

    List<SysTenantCustomsClient> selectClientList(@Param("tenantCode") String tenantCode);

    int insertClient(SysTenantCustomsClient client);

    int updateClient(SysTenantCustomsClient client);

    int updateClientHeartbeat(@Param("tenantCode") String tenantCode);

    SysPlatformUser selectPlatformUserByName(@Param("userName") String userName);

    int insertPlatformOperLog(SysPlatformOperLog log);

    List<SysPlatformOperLog> selectPlatformOperLogList(@Param("tenantCode") String tenantCode);

    String selectPlatformConfigValue(@Param("configKey") String configKey);

    int upsertPlatformConfig(@Param("configKey") String configKey, @Param("configValue") String configValue, @Param("updateBy") String updateBy);
}
