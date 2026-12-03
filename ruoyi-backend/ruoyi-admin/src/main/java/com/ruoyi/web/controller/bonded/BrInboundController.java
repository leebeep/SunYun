package com.ruoyi.web.controller.bonded;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.ruoyi.bonded.domain.BrInbound;
import com.ruoyi.bonded.service.BrImportService;
import com.ruoyi.bonded.service.IBrInboundService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;

/**
 * 入库管理 Controller（PTO2）
 */
@RestController
@RequestMapping("/bonded/inbound")
public class BrInboundController extends BaseController
{
    @Autowired
    private IBrInboundService inboundService;

    @Autowired
    private BrImportService importService;

    @Autowired
    private com.ruoyi.bonded.service.BrExportService exportService;

    @PreAuthorize("@ss.hasPermi('bonded:in:list')")
    @GetMapping("/list")
    public TableDataInfo list(BrInbound inbound)
    {
        startPage();
        return getDataTable(inboundService.selectList(inbound));
    }

    @PreAuthorize("@ss.hasPermi('bonded:in:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable Long id)
    {
        return success(inboundService.selectById(id));
    }

    /** 下一张入库单号（默认自动生成，前缀经 参数设置 br.inbound.no.prefix 修改） */
    @PreAuthorize("@ss.hasPermi('bonded:in:add')")
    @GetMapping("/nextNo")
    public AjaxResult nextNo()
    {
        return AjaxResult.success("操作成功", inboundService.nextInboundNo());
    }

    @PreAuthorize("@ss.hasPermi('bonded:in:add')")
    @Log(title = "入库单", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody BrInbound inbound)
    {
        return toAjax(inboundService.insert(inbound));
    }

    @PreAuthorize("@ss.hasPermi('bonded:in:edit')")
    @Log(title = "入库单", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody BrInbound inbound)
    {
        return toAjax(inboundService.update(inbound));
    }

    @PreAuthorize("@ss.hasPermi('bonded:in:remove')")
    @Log(title = "入库单", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        return toAjax(inboundService.deleteByIds(ids));
    }

    @PreAuthorize("@ss.hasPermi('bonded:in:audit')")
    @Log(title = "入库单审核", businessType = BusinessType.UPDATE)
    @PostMapping("/audit/{id}")
    public AjaxResult audit(@PathVariable Long id)
    {
        return toAjax(inboundService.audit(id));
    }

    @PreAuthorize("@ss.hasPermi('bonded:in:declare')")
    @Log(title = "入库申报", businessType = BusinessType.EXPORT)
    @PostMapping("/declare/{executeType}/{ids}")
    public AjaxResult declare(@PathVariable("executeType") String executeType, @PathVariable Long[] ids)
    {
        return toAjax(inboundService.declare(ids, executeType));
    }

    /** 批量导入（双 sheet：入库单表头/入库单明细），全批原子：任一不合格整批不落库 */
    @PreAuthorize("@ss.hasPermi('bonded:in:import')")
    @Log(title = "入库单导入", businessType = BusinessType.IMPORT)
    @PostMapping("/importData")
    public AjaxResult importData(MultipartFile file)
    {
        return importService.importInbound(file);
    }

    @PreAuthorize("@ss.hasPermi('bonded:in:import')")
    @PostMapping("/importTemplate")
    public void importTemplate(jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException
    {
        BrImportService.writeTemplate(response, "inbound_import_template.xlsx", "入库单批量导入模板_V1.0.xlsx");
    }

    /** 导出（只读）：勾选优先只导所选单据，未勾选按当前筛选导全部；双 sheet 表头 + 明细 */
    @PreAuthorize("@ss.hasPermi('bonded:in:export')")
    @Log(title = "入库单导出", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(jakarta.servlet.http.HttpServletResponse response, BrInbound inbound)
    {
        exportService.inbound(response, inbound);
    }
}
