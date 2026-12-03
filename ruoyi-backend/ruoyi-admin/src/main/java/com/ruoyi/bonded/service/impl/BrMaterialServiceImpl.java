package com.ruoyi.bonded.service.impl;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruoyi.bonded.domain.BrDeclareLog;
import com.ruoyi.bonded.domain.BrMaterial;
import com.ruoyi.bonded.domain.Epd101Data;
import com.ruoyi.bonded.mapper.BrDeclareLogMapper;
import com.ruoyi.bonded.mapper.BrMaterialMapper;
import com.ruoyi.bonded.mapper.Epd101DataMapper;
import com.ruoyi.bonded.service.BrDeclareSupport;
import com.ruoyi.bonded.service.BrPushSwitch;
import com.ruoyi.bonded.service.IBrMaterialService;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.common.utils.StringUtils;

/**
 * 物料清单服务实现
 */
@Service
public class BrMaterialServiceImpl implements IBrMaterialService
{
    @Autowired
    private BrMaterialMapper materialMapper;

    @Autowired
    private Epd101DataMapper epd101DataMapper;

    @Autowired
    private BrDeclareLogMapper declareLogMapper;

    @Autowired
    private BrPushSwitch pushSwitch;

    @Autowired
    private BrDeclareSupport declareSupport;
    /** 物料编号自动生成参数（sys_config，默认 true） */
    public static final String AUTO_NO_KEY = "br.material.auto.no";

    @Autowired
    private com.ruoyi.system.service.ISysConfigService configService;
    @Autowired
    private com.ruoyi.bonded.service.BrCollectStale collectStale;

    /** 物料编号自动生成开关（未配置视为开） */
    public boolean isAutoNoEnabled()
    {
        String v = configService.selectConfigByKey(AUTO_NO_KEY);
        return v == null || v.isEmpty() || "true".equalsIgnoreCase(v);
    }

    /** 生成物料编号：WL + yyyyMMdd + 4 位当日流水（与备案联合主键唯一性配套） */
    private String generateMaterialCd()
    {
        String prefix = "WL" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String max = materialMapper.selectMaxMaterialCdByPrefix(prefix);
        int seq = 1;
        if (max != null && max.length() > prefix.length())
        {
            try
            {
                seq = Integer.parseInt(max.substring(prefix.length())) + 1;
            }
            catch (NumberFormatException ignored)
            {
            }
        }
        return prefix + String.format("%04d", seq);
    }

    /** 物料名称口径：按字面原样展示/申报，不拼接货物类型后缀（六类标记 markType 为独立字段） */
    private String enterpCd() { return requireConfig("br.enterpCd", "企业编号"); }

    private String enterpNm() { return requireConfig("br.enterpNm", "企业名称"); }

    private String masterCuscd() { return requireConfig("br.masterCuscd", "主管关区代码"); }

    private String requireConfig(String key, String label)
    {
        String v = configService.selectConfigByKey(key);
        if (StringUtils.isEmpty(v)) { throw new ServiceException("请在【系统管理-参数设置】配置企业资料：" + label + "（" + key + "）"); }
        return v;
    }

    /** 货物类型（六类标记）为独立字段，仅做类型标识；物料名称不拼接任何类型后缀 */
    @Override
    public List<BrMaterial> selectBrMaterialList(BrMaterial material)
    {
        List<BrMaterial> list = materialMapper.selectBrMaterialList(material);
        for (BrMaterial m : list) { m.setStale(collectStale.isStale(m.getCustomsStatus(), m.getUpdateTime())); }
        return list;
    }

    @Override
    public BrMaterial selectBrMaterialById(Long id)
    {
        return materialMapper.selectBrMaterialById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int insertBrMaterial(BrMaterial material)
    {
        material.setVersion(StringUtils.defaultString(material.getVersion(), "1"));
        if (materialMapper.selectBrMaterialByBizKey(material) != null)
        {
            throw new ServiceException("物料编号+版本号+计量单位已存在（备案联合业务主键唯一）");
        }
        // 物料编号：未填时按参数自动生成（br.material.auto.no，默认开）；关闭则必填
        if (StringUtils.isEmpty(material.getMaterialCd()))
        {
            if (isAutoNoEnabled())
            {
                material.setMaterialCd(generateMaterialCd());
            }
            else
            {
                throw new ServiceException("物料编号必填（自动生成已关闭，可在 系统管理-参数设置 br.material.auto.no 调整）");
            }
        }
        validate(material);
        material.setCreateBy(SecurityUtils.getUsername());
        int rows;
        try
        {
            rows = materialMapper.insertBrMaterial(material);
        }
        catch (org.springframework.dao.DuplicateKeyException e)
        {
            // uk_biz(material_cd, version, calc_unit) 为硬唯一键，软删除(del_flag='2')的记录仍占用编号
            throw new ServiceException("物料编号【" + material.getMaterialCd() + "】+版本号+计量单位已存在"
                    + "（联合业务主键唯一，已删除记录仍占用编号）");
        }
        // 自动备案：保存即写入镜像库（服务费虚物料 markType=8 非报关对象，仅本地记账）
        if (pushSwitch.isEnabled() && !"8".equals(material.getMarkType()))
        {
            declareEPD101(new Long[] { material.getId() }, "1");
        }
        return rows;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updateBrMaterial(BrMaterial material)
    {
        BrMaterial db = materialMapper.selectBrMaterialById(material.getId());
        if (db == null)
        {
            throw new ServiceException("物料不存在");
        }
        // 在途锁定按海关状态为准（20 已同步海关 / 21 申报中等待回执），declare_status 仅作辅助：
        // 补报任务等链路可能推进 customs_status 而未同步 declare_status，只看后者会绕过锁定
        if ("20".equals(db.getCustomsStatus()) || "21".equals(db.getCustomsStatus()) || "1".equals(db.getDeclareStatus()))
        {
            throw new ServiceException("物料【" + db.getMaterialName() + "】申报在途，等待海关回执后再修改");
        }
        if ("2".equals(db.getDeclareStatus()))
        {
            throw new ServiceException("已备案通过的物料禁止修改，请使用【变更申报】");
        }
        validate(material);
        material.setUpdateBy(SecurityUtils.getUsername());
        int rows = materialMapper.updateBrMaterial(material);
        // 退单改单后自动重报备案（首报口径），保证不滞留
        if ("3".equals(db.getDeclareStatus()) && pushSwitch.isEnabled() && !"8".equals(db.getMarkType()))
        {
            declareEPD101(new Long[] { material.getId() }, "1");
        }
        return rows;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteBrMaterialByIds(Long[] ids)
    {
        for (Long id : ids)
        {
            BrMaterial db = materialMapper.selectBrMaterialById(id);
            if (db == null)
            {
                continue;
            }
            // 删除分界 = 公服是否受理建档过（uuid 已回写），而非申报流程状态：
            // 受理过的物料本地删除会在公服留孤儿备案，只能变更/作废
            if (StringUtils.isNotEmpty(db.getUuid()))
            {
                throw new ServiceException("物料【" + db.getMaterialName() + "】公服已受理建档，不可删除，请走【变更申报】或【作废申报】");
            }
            // 海关状态未进海关链路（20 已同步海关之前：00 未同步镜像 / 10 已同步镜像 / 90 采集超时）才允许删除
            if (!"00".equals(db.getCustomsStatus()) && !"10".equals(db.getCustomsStatus()) && !"90".equals(db.getCustomsStatus()))
            {
                throw new ServiceException("物料【" + db.getMaterialName() + "】海关状态为" + db.getCustomsStatus() + "，不可删除，请走【变更申报】或【作废申报】");
            }
            // 下游引用拦截：四类单据明细/工单投入明细仍挂着本物料，删除会悬空
            if (materialMapper.countActiveDocRefs(id) > 0)
            {
                throw new ServiceException("物料【" + db.getMaterialName() + "】已被维修工单或发料/收料/入库/出库单明细引用，不可删除，请先删除相关单据");
            }
            // 连带清理未采集镜像行与申报日志（任一日志已被采集/回执则抛出，封死"公服已受理但业务表未推进"的竞态窗口）
            declareSupport.purgePending("br_material", id, db.getMaterialCd());
        }
        return materialMapper.deleteBrMaterialByIds(ids);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int declareEPD101(Long[] ids, String executeType)
    {
        int count = 0;
        for (Long id : ids)
        {
            BrMaterial material = materialMapper.selectBrMaterialById(id);
            if (material == null)
            {
                throw new ServiceException("物料 id=" + id + " 不存在");
            }
            checkDeclareAllowed(material, executeType);
            // 并发抢占：declare_status 未被他人推进才进入申报，防并发重复写 EPD101 镜像行
            if (materialMapper.claimDeclare(id, material.getDeclareStatus()) == 0)
            {
                throw new ServiceException("物料【" + material.getMaterialName() + "】状态已变更（可能正在被并发申报），请刷新后重试");
            }
            // 公服已受理建档（有预录入编号）的退单物料，重报自动升级为变更口径并携带原编号，避免公服判"物料已存在"
            String exec = executeType;
            if ("1".equals(exec) && StringUtils.isNotEmpty(material.getUuid()))
            {
                exec = "2";
            }
            if ("1".equals(exec))
            {
                validate(material);
            }

            Epd101Data data = buildEpd101(material, exec);
            // 变更/作废（executeType=2/3）必须携带原预录入编号（规范 §2.2.x）
            String lastUuid = "1".equals(exec) ? null : material.getUuid();
            data.setUuid(lastUuid);
            epd101DataMapper.insertEpd101Data(data);

            BrDeclareLog log = new BrDeclareLog();
            log.setBizType("EPD101");
            log.setBizTable("br_material");
            log.setBizId(id);
            log.setMirrorTable("epd101_data");
            log.setMirrorRowId(data.getId());
            log.setBizNo(material.getMaterialCd());
            log.setExecuteType(exec);
            log.setUuid(StringUtils.defaultString(lastUuid, StringUtils.EMPTY));
            declareLogMapper.insertBrDeclareLog(log);

            materialMapper.updateDeclareResult(id, lastUuid, "1", "10", exec);
            count++;
        }
        return count;
    }

    /** 构造 EPD101 镜像行（品名取物料名称原样） */
    private Epd101Data buildEpd101(BrMaterial m, String executeType)
    {
        Epd101Data d = new Epd101Data();
        d.setExecuteType(executeType);
        d.setDclTypecd(executeType);
        d.setEnterpCd(enterpCd());
        d.setEnterpNm(enterpNm());
        d.setMasterCuscd(masterCuscd());
        d.setIntProductNo(m.getMaterialCd());
        d.setIntProductName(m.getMaterialName());
        d.setVersion(m.getVersion());
        d.setgType(m.getgType());
        d.setgModel(StringUtils.defaultString(m.getgModel(), "无"));
        d.setIsBonded(m.getIsBonded());
        // 非保税不下发 HS 编码/商品名称（公服对非保税 HS 会做库内校验易判不合规，保税才申报 HS）
        if ("1".equals(m.getIsBonded()))
        {
            d.setCodeTs(m.getCodeTs());
            d.setgName(m.getgName());
        }
        d.setCalcUnit(m.getCalcUnit());
        d.setUnit1(m.getUnit1());
        d.setUnit2(m.getUnit2());
        d.setDutyMode(m.getDutyMode());
        d.setTotalGrossWt(m.getTotalGrossWt());
        d.setTotalNetWt(m.getTotalNetWt());
        d.setNote(m.getRemark());
        return d;
    }

    private void checkDeclareAllowed(BrMaterial m, String executeType)
    {
        // 样例集 00 注2：维修服务费不单独备案，禁止 markType=8 执行 EPD101
        if ("8".equals(m.getMarkType()))
        {
            throw new ServiceException("维修服务费虚物料【" + m.getMaterialName() + "】不单独备案（样例集 00 注2），仅作台账库存载体");
        }
        String st = m.getDeclareStatus();
        switch (executeType)
        {
            case "1":
                if (!"0".equals(st) && !"3".equals(st))
                {
                    throw new ServiceException("物料【" + m.getMaterialName() + "】当前状态不允许备案申报");
                }
                break;
            case "2":
            case "3":
                if ("1".equals(st))
                {
                    throw new ServiceException("物料【" + m.getMaterialName() + "】申报回执未到（已申报待回执），请等待回执后再申报");
                }
                if (!"2".equals(st))
                {
                    throw new ServiceException("变更/作废仅适用于已备案通过的物料【" + m.getMaterialName() + "】");
                }
                break;
            default:
                throw new ServiceException("非法执行策略: " + executeType);
        }
    }

    @Override
    public void validateForImport(BrMaterial material)
    {
        validate(material);
    }

    /** 数据预检：复刻客户端校验规则，减少采集失败 */
    private void validate(BrMaterial m)
    {
        if (StringUtils.isNotEmpty(m.getMaterialName()) && m.getMaterialName().length() > 500)
        {
            throw new ServiceException("物料名称不得超过 500 字符（镜像表 material_desc/int_product_name varchar(500)）");
        }
        // 镜像表毛净重列为 decimal(19,5)，录入即校验数值格式，避免申报时插入失败
        checkWeight("货物毛重", m.getTotalGrossWt());
        checkWeight("货物净重", m.getTotalNetWt());
        if ("1".equals(m.getIsBonded()))
        {
            if (StringUtils.isEmpty(m.getCodeTs()))
            {
                throw new ServiceException("保税货物必填 HS 编码（规范 §2.2.1）");
            }
            if (StringUtils.isEmpty(m.getgName()))
            {
                throw new ServiceException("保税货物必填 HS 商品名称（规范 §2.2.1）");
            }
            if (StringUtils.isEmpty(m.getUnit1()))
            {
                throw new ServiceException("保税货物必填法定计量单位（规范 §2.2.1）");
            }
            // 公服校验保税状态下毛净重必填，申报前先拦下避免回执失败
            if (m.getTotalGrossWt() == null)
            {
                throw new ServiceException("保税货物必填货物毛重");
            }
            if (m.getTotalNetWt() == null)
            {
                throw new ServiceException("保税货物必填货物净重");
            }
        }
        if (StringUtils.isEmpty(m.getgModel()))
        {
            throw new ServiceException("商品规格型号必填");
        }
        if (StringUtils.isEmpty(m.getCalcUnit()))
        {
            throw new ServiceException("计量单位必填（联合业务主键）");
        }
    }

    /** 毛净重必须可写入镜像表 decimal(19,5)：最多 14 位整数、5 位小数 */
    private static void checkWeight(String label, String v)
    {
        if (StringUtils.isEmpty(v)) { return; }
        if (!v.trim().matches("\\d{1,14}(\\.\\d{1,5})?"))
        {
            throw new ServiceException(label + "必须为数字（镜像表 decimal(19,5)：最多 14 位整数、5 位小数）：" + v);
        }
    }
}
