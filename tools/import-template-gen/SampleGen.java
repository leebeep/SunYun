import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** 一次性工具：生成端到端测试样例 xlsx（正常 T / 失败 F / 原子 C 场景） */
public class SampleGen
{
    static void put(Sheet sh, int row, Object... vals)
    {
        Row r = sh.createRow(row);
        for (int i = 0; i < vals.length; i++)
        {
            Cell c = r.createCell(i);
            Object v = vals[i];
            if (v == null) { c.setBlank(); }
            else if (v instanceof Number) { c.setCellValue(((Number) v).doubleValue()); }
            else { c.setCellValue(String.valueOf(v)); }
        }
    }

    static XSSFWorkbook two(String hName, String[] hCols, Object[][] hRows, String iName, String[] iCols, Object[][] iRows)
    {
        XSSFWorkbook wb = new XSSFWorkbook();
        Sheet hs = wb.createSheet(hName);
        put(hs, 0, (Object[]) hCols);
        for (int i = 0; i < hRows.length; i++) { put(hs, i + 1, hRows[i]); }
        Sheet is = wb.createSheet(iName);
        put(is, 0, (Object[]) iCols);
        for (int i = 0; i < iRows.length; i++) { put(is, i + 1, iRows[i]); }
        return wb;
    }

    static String INH[] = { "入库单号", "*入库业务类型", "*关联申报单证类型", "*入库时间" };
    static String INI[] = { "*单据编号", "*物料编号", "版本号", "计量单位", "*数量", "*单价", "币制",
            "◇第一法定数量", "◇品牌类型", "◇监管方式", "◇原产国", "◇启抵国", "◇业务说明" };
    static String OUTH[] = { "出库单号", "*出库业务类型", "*关联申报单证类型", "*出库时间" };
    static String OUTI[] = { "*单据编号", "*物料编号", "版本号", "计量单位", "*出库数量", "*单价",
            "*来源类型", "*来源单号", "币制", "◇业务说明" };
    static String ISH[] = { "发料单号", "*维修工单号", "*发料日期" };
    static String ISI[] = { "*单据编号", "*物料编号", "版本号", "计量单位", "*发料数量", "*单价",
            "*来源类型", "*来源单号" };
    static String RCH[] = { "收料单号", "*维修工单号", "*收料日期" };
    static String RCI[] = { "*单据编号", "*物料编号", "版本号", "计量单位", "*数量", "*收料类型" };
    static String MAT[] = { "物料编号", "*物料名称", "版本号", "*计量单位", "*物料属性", "*料件成品标志",
            "*是否保税", "◇HS编码", "◇HS商品名称", "*规格型号", "◇法定计量单位1", "◇总毛重", "◇总净重" };

    static String D = "2026-11-29";

    public static void main(String[] args) throws IOException
    {
        String out = args[0];
        Files.createDirectories(Paths.get(out));
        String srcIn = args.length > 1 ? args[1] : "IN-SRC01";   // 余额来源入库单号（前置 T1 导入生成）
        String workNo = args.length > 2 ? args[2] : "WO20261129001";

        // T1 正常入库：2 张单（第1张手填单号、第2张留空自动），明细用 单号 / 行序号 / 单张留空规则覆盖前两种回链
        save(two("入库单表头", INH, new Object[][] {
                { "TESTIN001", "04-待维修货物", "03-报关单", D },
                { "", "05", "03", D + " 10:30" } },
                "入库单明细", INI, new Object[][] {
                { "TESTIN001", "PBT-MOD01", 6, "007", 10, 100, "142-人民币", 10, "", "", "", "", "" },
                { "TESTIN001", "PBT-MOD02", "6", "007", 5, 200, "", 5, "", "", "", "", "" },
                { "2", "PBT-CELL01", "6", "007", 8, 50, "502", 8, "", "", "", "", "" } }), out + "/ok_inbound.xlsx");

        // F 失败入库：枚非法/数量非数字/物料三键不存在/回链孤儿/文件内单号重复/单张留空归属（此处两张单留空应报错）
        save(two("入库单表头", INH, new Object[][] {
                { "TESTIN002", "07", "03-报关单", D },
                { "TESTIN002", "04", "03", "2026/11/29" } },
                "入库单明细", INI, new Object[][] {
                { "", "PBT-MOD01", "6", "007", "abc", 100, "", "", "", "", "", "", "" },
                { "NOPE001", "PBT-XXXX", "9", "007", 3, 10, "12-美元", "", "", "", "", "", "" },
                { "TESTIN002", "PBT-MOD01", "6", "007", 2, 99, "", "", "", "", "", "", "" } }), out + "/fail_inbound.xlsx");

        // F 模板列被改
        save(two("入库单表头", INH, new Object[][] { { "TESTINX", "04", "03", D } },
                "入库单明细", new String[] { "*单据编号", "*物料编码", "版本号", "计量单位", "*数量", "*单价", "币制",
                        "◇第一法定数量", "◇品牌类型", "◇监管方式", "◇原产国", "◇启抵国", "◇业务说明" },
                new Object[][] { { "TESTINX", "PBT-MOD01", "6", "007", 1, 1, "", "", "", "", "", "", "" } }), out + "/fail_columns.xlsx");

        // T1b 自动关联：版本号/计量单位留空，仅按物料编号反查（唯一备案行直接命中）
        save(two("入库单表头", INH, new Object[][] {
                { "TESTINAK", "04", "03", D } },
                "入库单明细", INI, new Object[][] {
                { "", "PBT-MOD01", "", "", 1, 10, "142", 1, "", "", "", "", "" } }), out + "/ok_autokey_inbound.xlsx");

        // F12 消歧：填写的版本号无对应备案行 → 报错并列出现有备案
        save(two("入库单表头", INH, new Object[][] {
                { "TESTINFV", "04", "03", D } },
                "入库单明细", INI, new Object[][] {
                { "", "PBT-MOD01", "99", "007", 1, 10, "142", 1, "", "", "", "", "" } }), out + "/fail_version_inbound.xlsx");

        // T 正常发料：含待维修货物行，来源=T1 入库单（qty 4 ≤ 10 余额）
        save(two("发料单表头", ISH, new Object[][] { { "", workNo, D } },
                "发料单明细", ISI, new Object[][] { { "1", "PBT-MOD01", "6", "007", 4, 100, "g-入库清单", srcIn } }), out + "/ok_issue.xlsx");

        // C2 原子：两张单各自≤余额但合计超发（4+8>10）→ 预检通过、落库第二张失败 → 全批回滚
        save(two("发料单表头", ISH, new Object[][] {
                { "TESTIS101", workNo, D },
                { "TESTIS102", workNo, D } },
                "发料单明细", ISI, new Object[][] {
                { "TESTIS101", "PBT-MOD01", "6", "007", 4, 100, "g", srcIn },
                { "TESTIS102", "PBT-MOD01", "6", "007", 8, 100, "g", srcIn } }), out + "/atomic_issue.xlsx");

        // F 失败发料：无待维修货物行 + 工单不存在
        save(two("发料单表头", ISH, new Object[][] {
                { "TESTIS103", "WO-NOT-EXIST", D } },
                "发料单明细", ISI, new Object[][] {
                { "TESTIS103", "PBT-MOD02", "6", "007", 1, 100, "g", srcIn } }), out + "/fail_issue.xlsx");

        // T 正常出库：来源=T1 入库单（待维修货物 10-4=6 余额，出 1）
        save(two("出库单表头", OUTH, new Object[][] { { "TESTOUT001", "04-复运出境", "03-报关单", D } },
                "出库单明细", OUTI, new Object[][] { { "1", "PBT-MOD01", "6", "007", 1, 100, "g-入库清单", srcIn, "142", "" } }), out + "/ok_outbound.xlsx");

        // T 正常收料
        save(two("收料单表头", RCH, new Object[][] { { "", workNo, D } },
                "收料单明细", RCI, new Object[][] { { "1", "PBT-CELL01", "6", "007", 2, "1-未使用料件" } }), out + "/ok_receive.xlsx");

        // F 收料服务费行
        save(two("收料单表头", RCH, new Object[][] { { "TESTRCV9", workNo, D } },
                "收料单明细", RCI, new Object[][] { { "TESTRCV9", "PBT-CELL01", "6", "007", 1, "8-维修服务费" } }), out + "/fail_receive_fee.xlsx");

        // T 物料：一行手编号码（非保税最小集）+ 一行自动编号（保税全量）
        XSSFWorkbook mw = new XSSFWorkbook();
        Sheet ms = mw.createSheet("物料备案");
        put(ms, 0, (Object[]) MAT);
        put(ms, 1, "TESTWZ01", "测试导入物料甲", "1", "011-台", "1-待维修货物", "I-料件", "0-非保税", "", "", "TEST-SPEC-A", "", "", "");
        put(ms, 2, "", "测试导入物料乙", "", "035-千克", "4", "I", "1", "8517130000", "智能手机", "TEST-SPEC-B", "035-千克", "1.5", "1.2");
        save(mw, out + "/ok_material.xlsx");

        // F 物料重复（不勾选覆盖）
        XSSFWorkbook dw = new XSSFWorkbook();
        Sheet ds = dw.createSheet("物料备案");
        put(ds, 0, (Object[]) MAT);
        put(ds, 1, "TESTWZ01", "测试导入物料甲-改名", "1", "011", "1", "I", "0", "", "", "TEST-SPEC-A", "", "", "");
        put(ds, 2, "", "测试物料丙", "", "011", "9", "X", "2", "", "", "SPE C-C", "", "", "");
        save(dw, out + "/dup_material.xlsx");

        // T 物料覆盖更新（勾选 updateSupport 后重传，改名生效）
        XSSFWorkbook uw = new XSSFWorkbook();
        Sheet us = uw.createSheet("物料备案");
        put(us, 0, (Object[]) MAT);
        put(us, 1, "TESTWZ01", "测试导入物料甲-覆盖名", "1", "011", "1-待维修货物", "I-料件", "0", "", "", "TEST-SPEC-A2", "", "", "");
        save(uw, out + "/update_material.xlsx");

        // C 不占号：留空单号(会分配候选号) + 无待维修货物(预检失败) → 回滚后候选号不应被烧掉
        save(two("发料单表头", ISH, new Object[][] { { "", workNo, D } },
                "发料单明细", ISI, new Object[][] { { "1", "PBT-MOD02", "6", "007", 1, 100, "g", srcIn } }), out + "/fail_blank_issue.xlsx");

        System.out.println("OK samples -> " + out);
    }

    static void save(XSSFWorkbook wb, String path) throws IOException
    {
        try (FileOutputStream fos = new FileOutputStream(path)) { wb.write(fos); }
        wb.close();
    }
}
