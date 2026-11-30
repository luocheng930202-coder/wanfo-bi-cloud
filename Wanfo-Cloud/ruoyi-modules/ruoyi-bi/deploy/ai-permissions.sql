-- RuoYi system database only. Explicit installation, not a BI Flyway migration.
-- Registers permission choices; does NOT grant existing roles new powers.
SET NAMES utf8mb4;
START TRANSACTION;
SET @ai_permission_parent=(SELECT MIN(m.menu_id) FROM sys_menu m JOIN sys_menu p ON p.menu_id=m.parent_id WHERE m.path='workbench' AND m.menu_type='C' AND p.path='bi-admin');
INSERT INTO sys_menu(menu_name,parent_id,order_num,path,menu_type,visible,status,perms,icon,create_by,create_time)
SELECT p.label,@ai_permission_parent,p.position,'#','F','0','0',p.permission,'#','system',NOW()
FROM (
 SELECT '使用AI只读工具' label,90 position,'bi:ai:use' permission
 UNION ALL SELECT '管理AI业务语义',91,'bi:ai:manage'
 UNION ALL SELECT '独立复核AI关联声明',92,'bi:ai:review'
) p WHERE @ai_permission_parent IS NOT NULL AND NOT EXISTS(SELECT 1 FROM sys_menu m WHERE m.perms=p.permission);
COMMIT;
