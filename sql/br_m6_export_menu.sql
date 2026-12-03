-- ============================================================
-- M6 增量：业务单证 导出按钮权限（方案 docs/design/业务单证导出方案-20261129.md）
-- 幂等：按 perms 判重，可重复执行。执行后重新登录或清 Redis 菜单缓存生效。
-- 权限串与控制器 @PreAuthorize 对齐：bonded:in:export / bonded:issue:export /
--   bonded:rcv:export / bonded:out:export
-- 不新增按钮的三类：物料导出（bonded:material:export 已在 M1）、库存结存与库存台账
--   （沿用 bonded:stock:list，独立 :export 权限另开小提交）、联网日志（沿用 bonded:declare:list）
-- 注意：必须用 utf8mb4 连接执行，否则菜单名落成乱码（参考 M5 在部分环境的执行结果）
--   docker exec -i br-mysql mysql --default-character-set=utf8mb4 -uroot -p… < br_m6_export_menu.sql
-- ============================================================

-- 入库管理（order 排在 导入=7 之后）
SET @m := (SELECT menu_id FROM sys_menu WHERE component = 'bonded/inbound/index' LIMIT 1);
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time)
SELECT '入库导出', @m, 8, '', '', '', '', 1, 0, 'F', '0', '0', 'bonded:in:export', '#', 'admin', sysdate()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'bonded:in:export');

-- 工单发料
SET @m := (SELECT menu_id FROM sys_menu WHERE component = 'bonded/issue/index' LIMIT 1);
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time)
SELECT '发料导出', @m, 8, '', '', '', '', 1, 0, 'F', '0', '0', 'bonded:issue:export', '#', 'admin', sysdate()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'bonded:issue:export');

-- 工单收料
SET @m := (SELECT menu_id FROM sys_menu WHERE component = 'bonded/receive/index' LIMIT 1);
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time)
SELECT '收料导出', @m, 8, '', '', '', '', 1, 0, 'F', '0', '0', 'bonded:rcv:export', '#', 'admin', sysdate()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'bonded:rcv:export');

-- 出库管理
SET @m := (SELECT menu_id FROM sys_menu WHERE component = 'bonded/outbound/index' LIMIT 1);
INSERT INTO sys_menu (menu_name, parent_id, order_num, path, component, query, route_name, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time)
SELECT '出库导出', @m, 8, '', '', '', '', 1, 0, 'F', '0', '0', 'bonded:out:export', '#', 'admin', sysdate()
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'bonded:out:export');

-- 企业管理员(role_id=3)随业务菜单带上导出按钮（admin 角色走全权限旁路，无需授权行）
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 3, m.menu_id FROM sys_menu m
WHERE m.perms IN ('bonded:in:export', 'bonded:issue:export', 'bonded:rcv:export', 'bonded:out:export')
  AND EXISTS (SELECT 1 FROM sys_role WHERE role_id = 3)
  AND NOT EXISTS (SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = 3 AND rm.menu_id = m.menu_id);
