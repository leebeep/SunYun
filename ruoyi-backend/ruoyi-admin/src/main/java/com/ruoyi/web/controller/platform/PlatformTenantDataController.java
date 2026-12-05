package com.ruoyi.web.controller.platform;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.bonded.service.PlatformTenantDataService;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.model.LoginUser;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;

/**
 * 平台「企业数据查询」接口（方案C：概览 + 下钻，平台管理员跨租户只读查看申报数据）
 *
 * 只读契约：本控制器仅暴露 GET 映射，任何非查询请求由 Spring 直接 405 拒绝；
 * 数据访问全部收敛在 PlatformTenantDataService 的 SELECT 中（master 连接 + 库名限定，
 * 不切换租户上下文），每次明细访问写平台审计日志。
 */
@RestController
@RequestMapping("/platform/data")
public class PlatformTenantDataController
{
    @Autowired
    private PlatformTenantDataService tenantDataService;

    private void requirePlatformAdmin()
    {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null || !loginUser.isPlatform())
        {
            throw new ServiceException("无权访问平台运营后台", 403);
        }
    }

    /** 申报概览（第一层）：每企业一行 —— 物料备案分布 / 单据量 / 待回执 / 最近回执 */
    @GetMapping("/overview")
    public AjaxResult overview()
    {
        requirePlatformAdmin();
        return AjaxResult.success(tenantDataService.overview());
    }

    /** 物料备案（第二层下钻，只读分页列表） */
    @GetMapping("/{tenantCode}/material/list")
    public AjaxResult materials(@PathVariable String tenantCode,
                                @RequestParam(required = false) String keyword,
                                @RequestParam(required = false) Integer pageNum,
                                @RequestParam(required = false) Integer pageSize)
    {
        requirePlatformAdmin();
        return AjaxResult.success(tenantDataService.listMaterials(tenantCode, keyword, pageNum, pageSize));
    }

    /** 业务单证（只读分页列表）：type = inbound 入库 / receive 收料 / issue 发料 / outbound 出库 */
    @GetMapping("/{tenantCode}/docs/list")
    public AjaxResult docs(@PathVariable String tenantCode,
                           @RequestParam String type,
                           @RequestParam(required = false) String keyword,
                           @RequestParam(required = false) Integer pageNum,
                           @RequestParam(required = false) Integer pageSize)
    {
        requirePlatformAdmin();
        return AjaxResult.success(tenantDataService.listDocs(tenantCode, type, keyword, pageNum, pageSize));
    }

    /** 维修工单（只读分页列表） */
    @GetMapping("/{tenantCode}/workorder/list")
    public AjaxResult workOrders(@PathVariable String tenantCode,
                                 @RequestParam(required = false) String keyword,
                                 @RequestParam(required = false) Integer pageNum,
                                 @RequestParam(required = false) Integer pageSize)
    {
        requirePlatformAdmin();
        return AjaxResult.success(tenantDataService.listWorkOrders(tenantCode, keyword, pageNum, pageSize));
    }

    /** 海关镜像回执（只读分页列表，5 张镜像表 UNION） */
    @GetMapping("/{tenantCode}/receipt/list")
    public AjaxResult receipts(@PathVariable String tenantCode,
                               @RequestParam(required = false) String keyword,
                               @RequestParam(required = false) Integer pageNum,
                               @RequestParam(required = false) Integer pageSize)
    {
        requirePlatformAdmin();
        return AjaxResult.success(tenantDataService.listReceipts(tenantCode, keyword, pageNum, pageSize));
    }

    /** 库存结存（只读分页列表）：每物料一行，海关口径与企业端同源 */
    @GetMapping("/{tenantCode}/stock/list")
    public AjaxResult stocks(@PathVariable String tenantCode,
                             @RequestParam(required = false) String keyword,
                             @RequestParam(required = false) Integer pageNum,
                             @RequestParam(required = false) Integer pageSize)
    {
        requirePlatformAdmin();
        return AjaxResult.success(tenantDataService.listStocks(tenantCode, keyword, pageNum, pageSize));
    }

    /** 库存台账流水（只读分页下钻，按物料） */
    @GetMapping("/{tenantCode}/stock/ledger")
    public AjaxResult stockLedger(@PathVariable String tenantCode,
                                  @RequestParam Long materialId,
                                  @RequestParam(required = false) Integer pageNum,
                                  @RequestParam(required = false) Integer pageSize)
    {
        requirePlatformAdmin();
        return AjaxResult.success(tenantDataService.listStockLedger(tenantCode, materialId, pageNum, pageSize));
    }

    /** 业务单证详情（只读）：type = inbound/receive/issue/outbound，返回主表全字段 + items 物料明细 */
    @GetMapping("/{tenantCode}/docs/{type}/{id}")
    public AjaxResult docDetail(@PathVariable String tenantCode,
                                @PathVariable String type,
                                @PathVariable Long id)
    {
        requirePlatformAdmin();
        return AjaxResult.success(tenantDataService.docDetail(tenantCode, type, id));
    }

    /** 物料备案详情（只读，完整申报字段） */
    @GetMapping("/{tenantCode}/material/{id}")
    public AjaxResult materialDetail(@PathVariable String tenantCode,
                                     @PathVariable Long id)
    {
        requirePlatformAdmin();
        return AjaxResult.success(tenantDataService.materialDetail(tenantCode, id));
    }

    /** 镜像回执行详情（只读）：bizType + 预录入编号定位最新一条 */
    @GetMapping("/{tenantCode}/receipt/{bizType}/{uuid}")
    public AjaxResult receiptDetail(@PathVariable String tenantCode,
                                    @PathVariable String bizType,
                                    @PathVariable String uuid)
    {
        requirePlatformAdmin();
        return AjaxResult.success(tenantDataService.receiptDetail(tenantCode, bizType, uuid));
    }
}
