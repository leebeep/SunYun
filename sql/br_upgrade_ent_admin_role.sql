-- ============================================================
-- 增量升级：新增「企业管理员」默认角色与账号（2026-11-29）
-- 适用：已按旧版 br_init_org.sql（仅 admin + manager 两账号）初始化的存量库
--       新库直接跑最新版 br_init_org.sql 即可，无需执行本脚本
-- 内容：纯新增（role_id=3 / user_id=3），不改动 admin、manager 及其授权
-- 执行后请重新登录刷新菜单缓存（或清空 Redis cache:sys_menu）
-- ============================================================

-- 1. 企业管理员角色：维修管理业务菜单 + 用户/角色/岗位管理
--    不授予 菜单管理(102)/部门管理(103)/字典(105)/参数设置(106)/通知公告(107)/日志管理(108)
--    data_scope=1（全部数据）：2=自定义 需配 sys_role_dept，留空会查不到任何部门数据
--    权限边界（admin 受保护、角色分配需人工管控）见 br_init_org.sql 第 4 节说明
DELETE FROM sys_role_menu WHERE role_id = 3;
INSERT INTO sys_role (role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly, dept_check_strictly,
                      status, del_flag, create_by, create_time, remark)
SELECT 3, '企业管理员', 'ent_admin', 3, '1', 1, 1, '0', '0', 'admin', sysdate(),
       '维修管理全部业务菜单 + 用户/角色/岗位管理，供企业自助开通账号'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE role_id = 3 OR role_key = 'ent_admin');
UPDATE sys_role
SET role_name = '企业管理员', role_key = 'ent_admin', role_sort = 3, data_scope = '1',
    status = '0', del_flag = '0', update_by = 'admin', update_time = sysdate()
WHERE role_id = 3;

INSERT INTO sys_role_menu (role_id, menu_id)
WITH RECURSIVE biz AS (
    SELECT menu_id FROM sys_menu WHERE menu_id = 2000
    UNION ALL
    SELECT m.menu_id FROM sys_menu m JOIN biz b ON m.parent_id = b.menu_id
),
ent AS (
    SELECT menu_id FROM biz
    UNION
    SELECT menu_id FROM sys_menu WHERE menu_id IN (1, 100, 101, 104) OR parent_id IN (100, 101, 104)
)
SELECT 3, menu_id FROM ent;

-- 2. 企业管理员默认账号 entadmin（办公室，密码 admin123）
INSERT INTO sys_user (user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex,
                      password, status, del_flag, create_by, create_time, remark)
SELECT 3, 101, 'entadmin', '企业管理员', '00', '', '', '0',
       '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', 'admin', sysdate(),
       '企业管理员（初始密码 admin123）'
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE user_id = 3 OR user_name = 'entadmin');
INSERT INTO sys_user_role (user_id, role_id)
SELECT 3, 3 WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 3 AND role_id = 3);

-- 3. 校验：应返回 角色1行 / 账号1行 / 授权=业务子树+系统管理(1,100,101,104)及按钮
SELECT role_id, role_name, role_key, data_scope, status FROM sys_role WHERE role_id = 3;
SELECT user_id, dept_id, user_name, nick_name, status, del_flag FROM sys_user WHERE user_id = 3;
SELECT COUNT(*) AS granted_menus FROM sys_role_menu WHERE role_id = 3;
SELECT menu_id, menu_name FROM sys_role_menu rm JOIN sys_menu m USING (menu_id)
WHERE rm.role_id = 3 AND m.menu_type = 'C' ORDER BY m.menu_id;
