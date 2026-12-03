import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** 一次性工具：生成 5 份导入模板到 ruoyi-admin/src/main/resources/template/（列名必须与 BrImportService 常量完全一致） */
public class TemplateGen
{
    static CellStyle headerStyle(XSSFWorkbook wb)
    {
        CellStyle s = wb.createCellStyle();
        Font f = wb.createFont();
        f.setBold(true);
        s.setFont(f);
        s.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        s.setBorderBottom(BorderStyle.THIN);
        s.setAlignment(HorizontalAlignment.CENTER);
        return s;
    }

    static void sheet(Sheet sh, String[] cols, XSSFWorkbook wb)
    {
        Row head = sh.createRow(0);
        CellStyle hs = headerStyle(wb);
        for (int i = 0; i < cols.length; i++)
        {
            Cell c = head.createCell(i);
            c.setCellValue(cols[i]);
            c.setCellStyle(hs);
            sh.setColumnWidth(i, 18 * 256);
        }
        sh.createFreezePane(0, 1);
    }

    static void dropdown(Sheet sh, int col, int fromRow, int toRow, String[] values, XSSFWorkbook wb)
    {
        DataValidationHelper dv = sh.getDataValidationHelper();
        DataValidationConstraint c = dv.createExplicitListConstraint(values);
        CellRangeAddressList range = new CellRangeAddressList(fromRow, toRow, col, col);
        DataValidation v = dv.createValidation(c, range);
        v.setShowErrorBox(false); // 允许手输代码（引擎兼容 代码 / 代码-含义）
        sh.addValidationData(v);
    }

    static void note(Sheet sh, int startRow, String... lines)
    {
        int r = startRow;
        for (String line : lines)
        {
            Row row = sh.createRow(r++);
            row.createCell(0).setCellValue(line);
        }
        sh.setColumnWidth(0, 110 * 256);
    }

    public static void main(String[] args) throws IOException
    {
        String out = args[0];
        Files.createDirectories(Paths.get(out));

        // ===== 入库 =====
        {
            XSSFWorkbook wb = new XSSFWorkbook();
            Sheet hs = wb.createSheet("入库单表头");
            sheet(hs, new String[] { "入库单号", "*入库业务类型", "*关联申报单证类型", "*入库时间" }, wb);
            dropdown(hs, 1, 1, 200, new String[] { "04-待维修货物", "05-维修用料", "99-其他" }, wb);
            dropdown(hs, 2, 1, 200, new String[] { "01-径予放行申明", "02-公服入库单", "03-报关单", "05-异常调整", "99-其他" }, wb);
            Sheet is = wb.createSheet("入库单明细");
            sheet(is, new String[] { "*单据编号", "*物料编号", "版本号", "计量单位", "*数量", "*单价", "币制",
                    "◇第一法定数量", "◇品牌类型", "◇监管方式", "◇原产国", "◇启抵国", "◇业务说明" }, wb);
            Sheet ns = wb.createSheet("填写说明与代码表");
            note(ns, 0,
                    "【入库单(PTO2)批量导入说明】",
                    "1. 表头 sheet 一行一张单；明细 sheet 一行一条物料。「*」列必填，「◇」列为条件必填（见下）。",
                    "2. 明细「单据编号」= 表头填写的入库单号；若文件只有一张单可留空；也可填表头行序号（第1行=1）。",
                    "3. 入库单号留空 = 系统自动按参数前缀生成流水号；填写则校验唯一且不可复用已删除单号。",
                    "4. 时间格式：yyyy-MM-dd 或 yyyy-MM-dd HH:mm；Excel 日期单元格可直接填写。",
                    "5. 物料按「物料编号」自动关联物料档案（与录入表单一致，版本号/计量单位由档案带出，选填仅用于同编号存在多条备案记录时消歧；留空多版本时取最新）。物料须已在物料页备案通过（状态=通过）。",
                    "6. 条件必填：关联申报单证类型=01径予放行申明时，每行必填 品牌类型/监管方式/原产国/启抵国；",
                    "   保税物料必填第一法定数量；入库业务类型=99其他时每行必填业务说明。",
                    "7. 枚举列可填「代码」或「代码-含义」（如 04 或 04-待维修货物）。",
                    "8. 币制选填，填 3 位数字代码（见代码表，如 142 或 142-人民币）；留空不写入申报报文，可在单据编辑页补录。",
                    "9. 单次上限 50 张单据 / 500 行明细；任一不合格整批不落库（全批原子），保存即生效并按开关自动申报。",
                    "",
                    "【入库业务类型】04-待维修货物  05-维修用料  99-其他",
                    "【关联申报单证类型】01-径予放行申明  02-公服入库单  03-报关单  05-异常调整  99-其他",
                    "【常用币制】142-人民币  502-美元  300-港币  303-日元  305-欧元（完整代码见海关币制表）",
                    "【品牌类型】填品牌文字（如 无品牌 / Apple）",
                    "【监管方式/原产国/启抵国】可填代码或代码-名称（如 直退 或 0110-一般贸易 口径见公服代码表）");
            save(wb, out + "/inbound_import_template.xlsx");
        }

        // ===== 出库 =====
        {
            XSSFWorkbook wb = new XSSFWorkbook();
            Sheet hs = wb.createSheet("出库单表头");
            sheet(hs, new String[] { "出库单号", "*出库业务类型", "*关联申报单证类型", "*出库时间" }, wb);
            dropdown(hs, 1, 1, 200, new String[] { "03-销毁", "04-复运出境", "05-复运回境内区外", "99-其他" }, wb);
            dropdown(hs, 2, 1, 200, new String[] { "03-报关单", "04-公服出库单", "99-其他" }, wb);
            Sheet is = wb.createSheet("出库单明细");
            sheet(is, new String[] { "*单据编号", "*物料编号", "版本号", "计量单位", "*出库数量", "*单价",
                    "*来源类型", "*来源单号", "币制", "◇业务说明" }, wb);
            dropdown(is, 6, 1, 500, new String[] { "g-入库清单", "i-工单收料" }, wb);
            Sheet ns = wb.createSheet("填写说明与代码表");
            note(ns, 0,
                    "【出库单(SDO2)批量导入说明】",
                    "1. 「*」必填，「◇」条件必填。明细回链规则与入库单相同（单号或表头行序号）。",
                    "2. 出库数量必须大于 0（退回场景走收料单，不用负数出库）。",
                    "3. 来源类型 g=入库清单（来源单号填入库单号）；i=工单收料（来源单号收复料单号）。",
                    "4. 出库业务类型=05复运回境内区外时，明细必须包含一行维修服务费物料（物料属性=8），",
                    "   且该行数量固定 0.1 —— 服务费行允许手填，也可在收料单录入服务费后由系统自动生成。",
                    "5. 出库业务类型=99其他时每行必填业务说明。",
                    "6. 物料按「物料编号」自动关联档案，版本号/计量单位选填（同编号多备案行时消歧用）。",
                    "7. 单次上限 50 张 / 500 行；任一不合格整批不落库，保存即生效并按开关自动申报。",
                    "",
                    "【出库业务类型】03-销毁  04-复运出境  05-复运回境内区外  99-其他",
                    "【关联申报单证类型】03-报关单  04-公服出库单  99-其他",
                    "【币制】3 位数字代码：142-人民币  502-美元 等");
            save(wb, out + "/outbound_import_template.xlsx");
        }

        // ===== 发料 =====
        {
            XSSFWorkbook wb = new XSSFWorkbook();
            Sheet hs = wb.createSheet("发料单表头");
            sheet(hs, new String[] { "发料单号", "*维修工单号", "*发料日期" }, wb);
            Sheet is = wb.createSheet("发料单明细");
            sheet(is, new String[] { "*单据编号", "*物料编号", "版本号", "计量单位", "*发料数量", "*单价",
                    "*来源类型", "*来源单号" }, wb);
            dropdown(is, 6, 1, 500, new String[] { "g-入库清单", "i-工单收料" }, wb);
            Sheet ns = wb.createSheet("填写说明与代码表");
            note(ns, 0,
                    "【工单发料(RRD2)批量导入说明】",
                    "1. 维修工单号必填且工单须已在「维修工单」页面创建（导入不会自动建工单）。",
                    "2. 每张发料单明细必须至少包含一行待维修货物物料（物料属性=1），否则校验不通过。",
                    "3. 来源类型 g=入库清单 / i=工单收料；来源单号须是能支撑发料数量的已生效单据（按来源可发余额硬校验）。",
                    "4. 发料数量>0 且不得超过来源单据可发余额（超发整批回滚）。",
                    "5. 明细回链规则与入库单相同；单次上限 50 张 / 500 行；任一不合格整批不落库，保存即生效并按开关自动申报。",
                    "6. 物料按「物料编号」自动关联档案，版本号/计量单位选填（同编号多备案行时消歧用）。");
            save(wb, out + "/issue_import_template.xlsx");
        }

        // ===== 收料 =====
        {
            XSSFWorkbook wb = new XSSFWorkbook();
            Sheet hs = wb.createSheet("收料单表头");
            sheet(hs, new String[] { "收料单号", "*维修工单号", "*收料日期" }, wb);
            Sheet is = wb.createSheet("收料单明细");
            sheet(is, new String[] { "*单据编号", "*物料编号", "版本号", "计量单位", "*数量", "*收料类型" }, wb);
            dropdown(is, 5, 1, 500, new String[] { "1-未使用料件", "5-已维修货物", "6-维修用料件", "7-坏损零部件", "9-边角料", "a-残次品" }, wb);
            Sheet ns = wb.createSheet("填写说明与代码表");
            note(ns, 0,
                    "【工单收料(MSO2)批量导入说明】",
                    "1. 维修工单号必填且工单须已存在；数量必须大于 0。",
                    "2. 收料类型可选：1-未使用料件 5-已维修货物 6-维修用料件 7-坏损零部件 9-边角料 a-残次品。",
                    "3. 维修服务费行(收料类型8)不支持导入：由「维修工单」页服务费金额自动生成，收料时系统自动追加。",
                    "4. 明细回链规则与入库单相同；单次上限 50 张 / 500 行；任一不合格整批不落库，保存即生效并按开关自动申报。",
                    "5. 物料按「物料编号」自动关联档案，版本号/计量单位选填（同编号多备案行时消歧用）。");
            save(wb, out + "/receive_import_template.xlsx");
        }

        // ===== 物料 =====
        {
            XSSFWorkbook wb = new XSSFWorkbook();
            Sheet ms = wb.createSheet("物料备案");
            sheet(ms, new String[] { "物料编号", "*物料名称", "版本号", "*计量单位", "*物料属性", "*料件成品标志",
                    "*是否保税", "◇HS编码", "◇HS商品名称", "*规格型号", "◇法定计量单位1", "◇总毛重", "◇总净重" }, wb);
            dropdown(ms, 4, 1, 500, new String[] { "1-待维修货物", "2-已维修货物", "3-无法维修货物", "4-维修用料件", "5-旧件或坏件", "6-边角料", "8-维修服务费" }, wb);
            dropdown(ms, 5, 1, 500, new String[] { "I-料件", "E-成品", "S-半成品" }, wb);
            dropdown(ms, 6, 1, 500, new String[] { "0-非保税", "1-保税" }, wb);
            Sheet ns = wb.createSheet("填写说明与代码表");
            note(ns, 0,
                    "【物料备案(EPD101)批量导入说明】",
                    "1. 物料编号留空 = 按参数自动编号（前缀+日期+流水）；填写则按 编号+版本号+计量单位 三键判重。",
                    "2. 勾选「覆盖更新」时：已存在且未申报/退单的物料按更新处理；申报在途与备案通过的物料不可覆盖。",
                    "3. 是否保税=1（保税）时条件必填：HS编码、HS商品名称、法定计量单位1、总毛重、总净重。",
                    "4. 毛净重格式：最多14位整数、5位小数；计量单位代码见海关计量单位表（如 035-千克、011-台）。",
                    "5. 导入后备案状态=未申报；自动申报开关开启时保存即提交 EPD101 备案，关闭时请在物料页勾选申报。",
                    "6. 单次上限 500 行；任一不合格整批不落库。",
                    "",
                    "【物料属性(六类标记)】1-待维修货物 2-已维修货物 3-无法维修货物 4-维修用料件 5-旧件或坏件 6-边角料 8-维修服务费",
                    "【料件成品标志】I-料件  E-成品  S-半成品",
                    "【是否保税】0-非保税  1-保税");
            save(wb, out + "/material_import_template.xlsx");
        }
        System.out.println("OK templates -> " + out);
    }

    static void save(XSSFWorkbook wb, String path) throws IOException
    {
        try (FileOutputStream fos = new FileOutputStream(path)) { wb.write(fos); }
        wb.close();
    }
}
