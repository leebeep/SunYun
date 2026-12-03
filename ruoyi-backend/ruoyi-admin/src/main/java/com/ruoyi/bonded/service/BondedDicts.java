package com.ruoyi.bonded.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 导出用枚举文案（代码-中文 一列两用，如 04-待维修货物）
 *
 * 与前端展示口径同源，改动时同步 ruoyi-frontend/src/utils/bonded.js、customsDict.js 与各 form.vue 的 el-option：
 * 本类只服务导出文件，不参与页面渲染，故前端硬编码字典不反向依赖此处。
 */
public final class BondedDicts
{
    /** 入库业务类型（PTO2 busiType，inbound/form.vue） */
    private static final Map<String, String> IN_BUSI_TYPE = of("04", "待维修货物", "05", "维修用料", "99", "其他");
    /** 出库业务类型（SDO2 busiType，bonded.js outboundBusiTypes） */
    private static final Map<String, String> OUT_BUSI_TYPE = of("03", "销毁", "04", "复运出境", "05", "复运回境内区外", "99", "其他");
    /** 关联申报单证类型：入库（inbound/form.vue） */
    private static final Map<String, String> IN_FORM_TYPE = of("01", "径予放行申明", "02", "公服入库单", "03", "报关单", "05", "异常调整", "99", "其他");
    /** 关联申报单证类型：出库（outbound/form.vue，02/04 与入库语义不同） */
    private static final Map<String, String> OUT_FORM_TYPE = of("03", "报关单", "04", "公服出库单", "99", "其他");
    /** 单据状态（bonded.js docStatusMap） */
    private static final Map<String, String> DOC_STATUS = of("01", "草稿", "03", "审核通过", "05", "申报通过", "06", "退单", "07", "已作废");
    /** 海关状态（bonded.js customsStatusMap） */
    private static final Map<String, String> CUSTOMS_STATUS = of(
            "00", "未同步镜像", "10", "已同步镜像", "20", "已同步海关", "21", "海关处理中",
            "2Y", "海关入库成功", "2N", "海关入库失败", "22", "海关审核通过", "23", "海关转人工",
            "24", "海关退单", "29", "已作废", "90", "采集超时");
    /** 执行策略 1-备案 2-变更 3-作废 */
    private static final Map<String, String> EXECUTE_TYPE = of("1", "备案", "2", "变更", "3", "作废");
    /** 物料属性（六类标记，bonded.js materialMarkTypes） */
    private static final Map<String, String> MARK_TYPE = of(
            "1", "待维修货物", "2", "已维修货物", "3", "无法维修货物", "4", "维修用料件", "5", "旧件或坏件", "6", "边角料", "8", "维修服务费");
    /** 料件成品标志 */
    private static final Map<String, String> G_TYPE = of("I", "料件", "E", "成品", "S", "半成品");
    /** 是否保税 */
    private static final Map<String, String> IS_BONDED = of("1", "保税", "0", "非保税");
    /** 收料类型（MSO2 returnType，bonded.js returnTypes） */
    private static final Map<String, String> RETURN_TYPE = of(
            "1", "未使用料件", "5", "已维修货物", "6", "维修用料件", "7", "坏损零部件", "8", "维修服务费(自动生成)", "9", "边角料", "a", "残次品");
    /** 来源单证类型（发料/出库 goodsSourceType，BrInboundItem 注释：g/i/h，空=国内采购留空） */
    private static final Map<String, String> SOURCE_TYPE = of("g", "入库清单", "i", "工单收料", "h", "出库清单");
    /** 回执状态（br_declare_log.result_status，bonded.js declareResultMap） */
    private static final Map<String, String> RESULT_STATUS = of(
            "PENDING", "待回执", "Y", "入库成功", "N", "入库失败", "1", "通过", "2", "转人工", "3", "退单");
    /** 回执来源：1 客户端回写 / 2 主动查询（DeclareReceiptDialog.vue） */
    private static final Map<String, String> RECEIPT_SOURCE = of("1", "客户端回写", "2", "主动查询");
    /** 申报报文类型（bonded.js declareBizTypes） */
    private static final Map<String, String> BIZ_TYPE = of(
            "EPD101", "料件成品备案", "PTO2", "入库清单", "RRD2", "工单发料", "MSO2", "工单收料", "SDO2", "出库清单");

    /** 海关计量单位（customsUnits.js，125 项；导出转「007-个」格式，导入 codeOf 可回读） */
    private static final Map<String, String> CUSTOMS_UNIT = of(
            "001", "台",
            "002", "座",
            "003", "辆",
            "004", "艘",
            "005", "架",
            "006", "套",
            "007", "个",
            "008", "只",
            "009", "头",
            "010", "张",
            "011", "件",
            "012", "支",
            "013", "枝",
            "014", "根",
            "015", "条",
            "016", "把",
            "017", "块",
            "018", "卷",
            "019", "副",
            "020", "片",
            "021", "组",
            "022", "份",
            "023", "幅",
            "025", "双",
            "026", "对",
            "027", "棵",
            "028", "株",
            "029", "井",
            "030", "米",
            "031", "盘",
            "032", "平方米",
            "033", "立方米",
            "034", "筒",
            "035", "千克",
            "036", "克",
            "037", "盆",
            "038", "万个",
            "039", "具",
            "040", "百副",
            "041", "百支",
            "042", "百把",
            "043", "百个",
            "044", "百片",
            "045", "刀",
            "046", "疋",
            "047", "公担",
            "048", "扇",
            "049", "百枝",
            "050", "千只",
            "051", "千块",
            "052", "千盒",
            "053", "千枝",
            "054", "千个",
            "055", "亿支",
            "056", "亿个",
            "057", "万套",
            "058", "千张",
            "059", "万张",
            "060", "千伏安",
            "061", "千瓦",
            "062", "千瓦时",
            "063", "千升",
            "064", "毫克",
            "067", "英尺",
            "070", "吨",
            "071", "长吨",
            "072", "短吨",
            "073", "司马担",
            "074", "司马斤",
            "075", "斤",
            "076", "磅",
            "077", "担",
            "078", "英担",
            "079", "短担",
            "080", "两",
            "081", "市担",
            "083", "盎司",
            "084", "克拉",
            "085", "市尺",
            "086", "码",
            "088", "英寸",
            "089", "寸",
            "095", "升",
            "096", "毫升",
            "097", "英加仑",
            "098", "美加仑",
            "099", "立方英尺",
            "101", "立方尺",
            "110", "平方码",
            "111", "平方英尺",
            "112", "平方尺",
            "115", "英制马力",
            "116", "公制马力",
            "118", "令",
            "120", "箱",
            "121", "批",
            "122", "罐",
            "123", "桶",
            "124", "扎",
            "125", "包",
            "126", "箩",
            "127", "打",
            "128", "筐",
            "129", "罗",
            "130", "匹",
            "131", "册",
            "132", "本",
            "133", "发",
            "134", "枚",
            "135", "捆",
            "136", "袋",
            "139", "粒",
            "140", "盒",
            "141", "合",
            "142", "瓶",
            "143", "千支",
            "144", "万双",
            "145", "万粒",
            "146", "千粒",
            "147", "千米",
            "148", "千英尺",
            "149", "百万贝可",
            "163", "部",
            "164", "亿株",
            "170", "人份"
    );

    private BondedDicts() { }

    public static String inBusiType(String code) { return label(IN_BUSI_TYPE, code); }

    public static String outBusiType(String code) { return label(OUT_BUSI_TYPE, code); }

    public static String inFormType(String code) { return label(IN_FORM_TYPE, code); }

    public static String outFormType(String code) { return label(OUT_FORM_TYPE, code); }

    public static String docStatus(String code) { return label(DOC_STATUS, code); }

    public static String customsStatus(String code) { return label(CUSTOMS_STATUS, code); }

    public static String executeType(String code) { return label(EXECUTE_TYPE, code); }

    public static String markType(String code) { return label(MARK_TYPE, code); }

    public static String gType(String code) { return label(G_TYPE, code); }

    public static String isBonded(String code) { return label(IS_BONDED, code); }

    public static String returnType(String code) { return label(RETURN_TYPE, code); }

    public static String sourceType(String code) { return label(SOURCE_TYPE, code); }

    public static String resultStatus(String code) { return label(RESULT_STATUS, code); }

    public static String receiptSource(String code) { return label(RECEIPT_SOURCE, code); }

    public static String bizType(String code) { return label(BIZ_TYPE, code); }

    public static String unit(String code) { return label(CUSTOMS_UNIT, code); }

    /** 命中字典出「代码-中文」，未命中或代码为空则原样输出（导出口径：不编造、不填占位符） */
    private static String label(Map<String, String> dict, String code)
    {
        if (code == null || code.isEmpty()) { return ""; }
        String name = dict.get(code);
        return name == null ? code : code + "-" + name;
    }

    private static Map<String, String> of(String... kv)
    {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) { m.put(kv[i], kv[i + 1]); }
        return m;
    }
}
