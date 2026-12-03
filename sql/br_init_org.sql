-- =====================================================================
-- 组织机构 / 默认账号 / 角色授权 种子数据
-- 执行顺序：ry 脚本（含 quartz）→ br_m1~m4_menu.sql → br_init_config.sql → 本脚本
--          （第 1 步用参数 br.enterpNm 命名根部门，故本脚本须在参数种子之后执行）
-- 内容：
--   1. 根部门=企业名称（跟【系统管理-参数设置】br.enterpNm 联动），默认 办公室、维修部门
--   2. 默认 3 个账号：admin/系统管理员（办公室）、manager/仓储经理（维修部门）、
--      entadmin/企业管理员（办公室），密码均为 admin123
--   3. 普通角色（common）仅授予【维修管理】业务菜单，不可见 系统管理/系统监控/系统工具
--   4. 企业管理员角色（ent_admin）= 普通角色业务菜单 + 用户/角色/岗位管理，方便企业自助开通账号
-- =====================================================================

-- ---------- 1. 组织机构 ----------
-- 根部门 = 企业名称（参数设置 br.enterpNm）
UPDATE sys_dept
SET dept_name = (SELECT config_value FROM sys_config WHERE config_key = 'br.enterpNm' LIMIT 1),
    update_by = 'admin', update_time = sysdate()
WHERE dept_id = 100;

-- 清理若依演示部门，建立默认两部门
DELETE FROM sys_dept WHERE dept_id BETWEEN 101 AND 109;
INSERT INTO sys_dept (dept_id, parent_id, ancestors, dept_name, order_num, leader, phone, email, status, del_flag, create_by, create_time)
VALUES (101, 100, '0,100', '办公室', 1, '', '', '', '0', '0', 'admin', sysdate()),
       (102, 100, '0,100', '维修部门', 2, '', '', '', '0', '0', 'admin', sysdate());

-- ---------- 2. 默认账号 ----------
-- admin → 昵称 系统管理员（办公室）
UPDATE sys_user
SET nick_name = '系统管理员', dept_id = 101, update_by = 'admin', update_time = sysdate()
WHERE user_id = 1;

-- 移除若依演示账号 ry，建立/更新 仓储经理（密码与 admin 相同：admin123）；可重复执行
DELETE FROM sys_user_role WHERE user_id = 2;
DELETE FROM sys_user WHERE user_name = 'ry';
INSERT INTO sys_user (user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex,
                      password, status, del_flag, create_by, create_time, remark)
SELECT 2, 102, 'manager', '仓储经理', '00', '', '', '0',
       '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', 'admin', sysdate(),
       '仓储经理（初始密码 admin123）'
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE user_id = 2 OR user_name = 'manager');
UPDATE sys_user
SET dept_id = 102, nick_name = '仓储经理', status = '0', del_flag = '0',
    password = '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2',
    update_by = 'admin', update_time = sysdate()
WHERE user_id = 2;
INSERT INTO sys_user_role (user_id, role_id)
SELECT 2, 2 WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 2 AND role_id = 2);

-- 企业管理员（办公室，密码与 admin 相同：admin123）；可重复执行
DELETE FROM sys_user_role WHERE user_id = 3;
INSERT INTO sys_user (user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex,
                      password, status, del_flag, create_by, create_time, remark)
SELECT 3, 101, 'entadmin', '企业管理员', '00', '', '', '0',
       '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0', 'admin', sysdate(),
       '企业管理员（初始密码 admin123）'
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE user_id = 3 OR user_name = 'entadmin');
UPDATE sys_user
SET dept_id = 101, nick_name = '企业管理员', status = '0', del_flag = '0',
    password = '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2',
    update_by = 'admin', update_time = sysdate()
WHERE user_id = 3;
INSERT INTO sys_user_role (user_id, role_id)
SELECT 3, 3 WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 3 AND role_id = 3);

-- ---------- 3. 普通角色（common，仓储经理）菜单授权 ----------
-- 仅授予【维修管理】(2000) 及其全部子菜单；系统管理(1)/系统监控(2)/系统工具(3) 不可见
DELETE FROM sys_role_menu WHERE role_id = 2;
INSERT INTO sys_role_menu (role_id, menu_id)
WITH RECURSIVE biz AS (
    SELECT menu_id FROM sys_menu WHERE menu_id = 2000
    UNION ALL
    SELECT m.menu_id FROM sys_menu m JOIN biz b ON m.parent_id = b.menu_id
)
SELECT 2, menu_id FROM biz;

-- ---------- 4. 企业管理员角色（ent_admin）菜单授权 ----------
-- 业务菜单同普通角色，另加 系统管理(1) 目录下的 用户管理(100)/角色管理(101)/岗位管理(104) 及各自按钮，
-- 供企业自助开通账号；菜单管理(102)/部门管理(103)/字典(105)/参数设置(106)/公告(107)/日志(108) 不授予。
-- 用户页部门树 /system/user/deptTree、角色页菜单树 /system/menu/roleMenuTreeselect 均无权限注解，故不授部门/菜单管理也能用。
-- data_scope 取 1（全部数据）：2=自定义 需配 sys_role_dept，留空会查不到任何部门数据。
-- 权限边界：admin 账号由 checkUserAllowed 保护（企业管理员改不动）；但若依原生不限制角色分配，
--          企业管理员仍可把「超级管理员」角色授予新建账号，需严格管控时请在交付后收回其 角色管理 权限。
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
)
SELECT 3, menu_id FROM biz
UNION
SELECT 3, menu_id FROM sys_menu WHERE menu_id IN (1, 100, 101, 104) OR parent_id IN (100, 101, 104);

-- ---------- 5. 公告 ----------
-- 清理若依演示公告，保留一条欢迎公告
DELETE FROM sys_notice;
INSERT INTO sys_notice (notice_title, notice_type, notice_content, status, create_by, create_time)
VALUES ('欢迎使用隼云ERP', '2', '<p>平台已上线。请各账号首次登录后及时修改初始密码。</p>', '0', 'admin', sysdate());
