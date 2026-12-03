-- ============================================================
-- M5 增量：业务单证/物料 批量导入按钮权限（方案 docs/design/业务单证批量导入方案-20261129.md）
-- 幂等：按 perms 判重，可重复执行。执行后重新登录或清 Redis 菜单缓存生效。
-- 权限串与控制器 @PreAuthorize 对齐：bonded:material:import / bonded:in:import /
--   bonded:out:import / bonded:issue:import / bonded:rcv:import
-- ============================================================

-- 物料清单（component 定位父菜单，order 排在 备案申报=6 之后）
SET @m := (SELECT menu_id FROM sys_menu WHERE component = 'bonded/material/index' LIMIT 1);
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time)
SELECT '物料导入', @m, 7, '', '', '', '', 1, 0, 'F', '0', '0', 'bonded:material:import', '#', 'admin', sysdate()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'bonded:material:import');

-- 入库管理
SET @m := (SELECT menu_id FROM sys_menu WHERE component = 'bonded/inbound/index' LIMIT 1);
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time)
SELECT '入库导入', @m, 7, '', '', '', '', 1, 0, 'F', '0', '0', 'bonded:in:import', '#', 'admin', sysdate()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'bonded:in:import');

-- 出库管理
SET @m := (SELECT menu_id FROM sys_menu WHERE component = 'bonded/outbound/index' LIMIT 1);
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time)
SELECT '出库导入', @m, 7, '', '', '', '', 1, 0, 'F', '0', '0', 'bonded:out:import', '#', 'admin', sysdate()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'bonded:out:import');

-- 工单发料
SET @m := (SELECT menu_id FROM sys_menu WHERE component = 'bonded/issue/index' LIMIT 1);
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time)
SELECT '发料导入', @m, 7, '', '', '', '', 1, 0, 'F', '0', '0', 'bonded:issue:import', '#', 'admin', sysdate()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'bonded:issue:import');

-- 工单收料
SET @m := (SELECT menu_id FROM sys_menu WHERE component = 'bonded/receive/index' LIMIT 1);
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time)
SELECT '收料导入', @m, 7, '', '', '', '', 1, 0, 'F', '0', '0', 'bonded:rcv:import', '#', 'admin', sysdate()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'bonded:rcv:import');

-- 企业管理员(role_id=3)随业务菜单自动带上导入按钮（admin 角色走全权限旁路，无需授权行）
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 3, m.menu_id FROM sys_menu m
WHERE m.perms IN ('bonded:material:import', 'bonded:in:import', 'bonded:out:import', 'bonded:issue:import', 'bonded:rcv:import')
  AND EXISTS (SELECT 1 FROM sys_role WHERE role_id = 3)
  AND NOT EXISTS (SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = 3 AND rm.menu_id = m.menu_id);
