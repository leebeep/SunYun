package com.ruoyi.web.controller.bonded;

import java.util.List;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.ruoyi.bonded.domain.BrMaterial;
import com.ruoyi.bonded.service.BrImportService;
import com.ruoyi.bonded.service.IBrMaterialService;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.bonded.service.BondedDicts;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.poi.ExcelUtil;

/**
 * 物料清单（EPD101）Controller
 */
@RestController
@RequestMapping("/bonded/material")
public class BrMaterialController extends BaseController
{
    @Autowired
    private IBrMaterialService materialService;

    @Autowired
    private BrImportService importService;

    @PreAuthorize("@ss.hasPermi('bonded:material:list')")
    @GetMapping("/list")
    public TableDataInfo list(BrMaterial material)
    {
        startPage();
        List<BrMaterial> list = materialService.selectBrMaterialList(material);
        return getDataTable(list);
    }

    /** 物料编号是否自动生成（表单据此禁用手输；参数 br.material.auto.no，默认开） */
    @GetMapping("/cd-mode")
    public AjaxResult cdMode()
    {
        return success(materialService.isAutoNoEnabled());
    }

    @PreAuthorize("@ss.hasPermi('bonded:material:export')")
    @PostMapping("/export")
    public void export(HttpServletResponse response, BrMaterial material)
    {
        // 勾选优先：ids 非空时只导所选物料，忽略页面其它筛选（与四类单据导出口径一致）
        if (material.getIds() != null && !material.getIds().isEmpty())
        {
            BrMaterial scoped = new BrMaterial();
            scoped.setIds(material.getIds());
            material = scoped;
        }
        List<BrMaterial> list = materialService.selectBrMaterialList(material);
        for (BrMaterial m : list)
        {
            m.setCalcUnit(BondedDicts.unit(m.getCalcUnit()));
            m.setUnit1(BondedDicts.unit(m.getUnit1()));
            m.setUnit2(BondedDicts.unit(m.getUnit2()));
        }
        ExcelUtil<BrMaterial> util = new ExcelUtil<BrMaterial>(BrMaterial.class);
        util.exportExcel(response, list, "物料清单数据");
    }

    @PreAuthorize("@ss.hasPermi('bonded:material:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id)
    {
        return success(materialService.selectBrMaterialById(id));
    }

    @PreAuthorize("@ss.hasPermi('bonded:material:add')")
    @Log(title = "物料清单", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody BrMaterial material)
    {
        return toAjax(materialService.insertBrMaterial(material));
    }

    @PreAuthorize("@ss.hasPermi('bonded:material:edit')")
    @Log(title = "物料清单", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody BrMaterial material)
    {
        return toAjax(materialService.updateBrMaterial(material));
    }

    @PreAuthorize("@ss.hasPermi('bonded:material:remove')")
    @Log(title = "物料清单", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        return toAjax(materialService.deleteBrMaterialByIds(ids));
    }

    /**
     * 提交 EPD101 申报（1-备案 2-变更 3-作废）
     */
    @PreAuthorize("@ss.hasPermi('bonded:material:declare')")
    @Log(title = "物料清单申报", businessType = BusinessType.EXPORT)
    @PostMapping("/declare/{executeType}/{ids}")
    public AjaxResult declare(@PathVariable("executeType") String executeType, @PathVariable Long[] ids)
    {
        return toAjax(materialService.declareEPD101(ids, executeType));
    }

    /** 物料备案批量导入（单 sheet），全批原子；updateSupport=true 覆盖未申报/退单物料 */
    @PreAuthorize("@ss.hasPermi('bonded:material:import')")
    @Log(title = "物料清单导入", businessType = BusinessType.IMPORT)
    @PostMapping("/importData")
    public AjaxResult importData(MultipartFile file, boolean updateSupport)
    {
        return importService.importMaterial(file, updateSupport);
    }

    @PreAuthorize("@ss.hasPermi('bonded:material:import')")
    @PostMapping("/importTemplate")
    public void importTemplate(HttpServletResponse response) throws java.io.IOException
    {
        BrImportService.writeTemplate(response, "material_import_template.xlsx", "物料备案批量导入模板_V1.0.xlsx");
    }
}
