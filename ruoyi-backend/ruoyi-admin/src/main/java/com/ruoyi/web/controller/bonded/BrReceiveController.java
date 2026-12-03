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
import com.ruoyi.bonded.domain.BrReceive;
import com.ruoyi.bonded.service.BrImportService;
import com.ruoyi.bonded.service.BrWorkOrderService;
import com.ruoyi.bonded.service.IBrReceiveService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;

/**
 * 工单收料 Controller（MSO2）
 */
@RestController
@RequestMapping("/bonded/receive")
public class BrReceiveController extends BaseController
{
    @Autowired
    private IBrReceiveService receiveService;

    @Autowired
    private BrWorkOrderService workOrderService;

    @Autowired
    private BrImportService importService;

    @Autowired
    private com.ruoyi.bonded.service.BrExportService exportService;

    /** 按维修工单号查工单（收料表单带出服务费总额/币制；不存在返回 null） */
    @PreAuthorize("@ss.hasPermi('bonded:rcv:query')")
    @GetMapping("/workOrder/{workNo}")
    public AjaxResult workOrder(@PathVariable("workNo") String workNo)
    {
        return AjaxResult.success("操作成功", workOrderService.findByWorkNo(workNo));
    }

    @PreAuthorize("@ss.hasPermi('bonded:rcv:list')")
    @GetMapping("/list")
    public TableDataInfo list(BrReceive receive)
    {
        startPage();
        return getDataTable(receiveService.selectList(receive));
    }

    @PreAuthorize("@ss.hasPermi('bonded:rcv:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable Long id)
    {
        return success(receiveService.selectById(id));
    }

    /** 下一张收料单号（默认自动生成，前缀经 参数设置 br.receive.no.prefix 修改） */
    @PreAuthorize("@ss.hasPermi('bonded:rcv:add')")
    @GetMapping("/nextNo")
    public AjaxResult nextNo()
    {
        return AjaxResult.success("操作成功", receiveService.nextReceiveNo());
    }

    @PreAuthorize("@ss.hasPermi('bonded:rcv:add')")
    @Log(title = "工单收料", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody BrReceive receive)
    {
        return toAjax(receiveService.insert(receive));
    }

    @PreAuthorize("@ss.hasPermi('bonded:rcv:edit')")
    @Log(title = "工单收料", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody BrReceive receive)
    {
        return toAjax(receiveService.update(receive));
    }

    @PreAuthorize("@ss.hasPermi('bonded:rcv:remove')")
    @Log(title = "工单收料", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        return toAjax(receiveService.deleteByIds(ids));
    }

    @PreAuthorize("@ss.hasPermi('bonded:rcv:audit')")
    @Log(title = "收料单审核", businessType = BusinessType.UPDATE)
    @PostMapping("/audit/{id}")
    public AjaxResult audit(@PathVariable Long id)
    {
        return toAjax(receiveService.audit(id));
    }

    @PreAuthorize("@ss.hasPermi('bonded:rcv:declare')")
    @Log(title = "收料申报", businessType = BusinessType.EXPORT)
    @PostMapping("/declare/{executeType}/{ids}")
    public AjaxResult declare(@PathVariable("executeType") String executeType, @PathVariable Long[] ids)
    {
        return toAjax(receiveService.declare(ids, executeType));
    }

    /** 批量导入（双 sheet：收料单表头/收料单明细），全批原子；服务费行由系统按工单自动生成 */
    @PreAuthorize("@ss.hasPermi('bonded:rcv:import')")
    @Log(title = "收料单导入", businessType = BusinessType.IMPORT)
    @PostMapping("/importData")
    public AjaxResult importData(MultipartFile file)
    {
        return importService.importReceive(file);
    }

    @PreAuthorize("@ss.hasPermi('bonded:rcv:import')")
    @PostMapping("/importTemplate")
    public void importTemplate(jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException
    {
        BrImportService.writeTemplate(response, "receive_import_template.xlsx", "收料单批量导入模板_V1.0.xlsx");
    }

    /** 导出（只读）：勾选优先只导所选单据，未勾选按当前筛选导全部；双 sheet 表头 + 明细 */
    @PreAuthorize("@ss.hasPermi('bonded:rcv:export')")
    @Log(title = "收料单导出", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(jakarta.servlet.http.HttpServletResponse response, BrReceive receive)
    {
        exportService.receive(response, receive);
    }
}
