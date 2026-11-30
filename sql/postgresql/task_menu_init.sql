-- 任务管理工作台二期：动态菜单初始化脚本（幂等可重入）
-- 固定使用 50001-50099 高位 ID 段，避开上游 system_menu（max id 12939）与自增序列
-- 执行后清理 Redis 中的菜单与角色权限缓存（或重启后端），再重新登录前端，新菜单与删除才会生效

BEGIN;

DELETE FROM system_menu WHERE id BETWEEN 50001 AND 50099;

INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component, component_name, status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
VALUES
  (50001, '我的任务', '', 2, 1, 0, '/my-tasks', 'lucide:circle-check-big', 'task/my-tasks/index', 'TaskMyTasks', 0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0),
  (50010, '任务管理', '', 1, 2, 0, '/task', 'lucide:clipboard-list', NULL, NULL, 0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0),
  (50011, '通知消息', '', 2, 1, 50010, 'notify', 'lucide:bell', 'system/notify/my/index', 'TaskNotifyMessage', 0, true, false, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0),
  (50012, '工作区概览', '', 2, 2, 50010, 'overview', 'lucide:presentation', 'task/overview/index', 'TaskOverview', 0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0),
  (50013, '项目列表', '', 2, 3, 50010, 'projects', 'lucide:folder-kanban', 'task/projects/index', 'TaskProjects', 0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0),
  (50015, '全部任务', '', 2, 4, 50010, 'list', 'lucide:list-todo', 'task/tasks/index', 'TaskList', 0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0),
  (50016, '任务日历', '', 2, 5, 50010, 'calendar', 'lucide:calendar-days', 'task/calendar/index', 'TaskCalendar', 0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0),
  (50017, '时间线', '', 2, 6, 50010, 'timeline', 'lucide:chart-gantt', 'task/timeline/index', 'TaskTimeline', 0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0),
  (50018, '动态记录', '', 2, 7, 50010, 'activity', 'lucide:activity', 'task/activity/index', 'TaskActivity', 0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0),
  (50019, '成员列表', '', 2, 8, 50010, 'members', 'lucide:users', 'task/members/index', 'TaskMembers', 0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0),
  -- 使用 sort = -1 置顶在「租户管理」(sort = 0) 之前，无需改动上游记录
  (50020, '系统概览', '', 2, -1, 1, 'overview', 'lucide:gauge', 'Home/Index', 'SystemOverview', 0, true, true, true, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 0);

-- 清理指向本 ID 段内已不存在菜单的角色授权（含已删除的 50014 Product Launch），避免缓存读出死菜单
DELETE FROM system_role_menu
WHERE menu_id BETWEEN 50001 AND 50099
  AND menu_id NOT IN (SELECT id FROM system_menu WHERE id BETWEEN 50001 AND 50099);

COMMIT;

-- 回滚语句（按需手动执行）:
-- BEGIN;
-- DELETE FROM system_role_menu WHERE menu_id BETWEEN 50001 AND 50099;
-- DELETE FROM system_menu WHERE id BETWEEN 50001 AND 50099;
-- COMMIT;
