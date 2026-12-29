-- 阶段六 F-12：初始化权限目录（幂等）。角色与用户仍由管理员或引导流程创建。
-- 权限码与 docs/api.md 第 2 节保持一致。
INSERT IGNORE INTO sys_permission (code, name, permission_type, sort_order, status) VALUES
('sys:user:list', '查看用户列表', 'API', 10, 1),
('sys:user:create', '创建用户', 'API', 20, 1),
('sys:user:update', '更新用户角色', 'API', 30, 1),
('sys:user:status', '启用或停用用户', 'API', 40, 1),
('sys:role:list', '查看角色列表', 'API', 50, 1),
('sys:role:create', '创建角色', 'API', 60, 1),
('sys:role:permission', '配置角色权限', 'API', 70, 1),
('sys:permission:list', '查看权限列表', 'API', 80, 1),
('area:read', '查看区域', 'API', 90, 1),
('area:manage', '管理区域', 'API', 100, 1),
('vehicle:read', '查看车辆', 'API', 110, 1),
('vehicle:manage', '管理车辆', 'API', 120, 1),
('vehicle:status:update', '更新车辆状态', 'API', 130, 1),
('battery:read', '查看电池', 'API', 140, 1),
('battery:manage', '管理电池', 'API', 150, 1),
('reservation:self', '本人预约', 'API', 160, 1),
('reservation:read', '查看预约', 'API', 170, 1),
('rental:self', '本人租还车', 'API', 180, 1),
('rental:read', '查看租还车', 'API', 190, 1),
('fault:create', '故障上报', 'API', 200, 1),
('fault:read', '查看故障上报', 'API', 210, 1),
('inspection:create', '提交巡检记录', 'API', 220, 1),
('inspection:list', '查看巡检记录', 'API', 230, 1),
('workorder:create', '创建维修工单', 'API', 240, 1),
('workorder:list', '查看维修工单', 'API', 250, 1),
('workorder:assign', '指派维修工单', 'API', 260, 1),
('workorder:handle', '处理维修工单', 'API', 270, 1),
('batteryswap:create', '提交换电记录', 'API', 280, 1),
('batteryswap:list', '查看换电记录', 'API', 290, 1),
('dispatch:view', '查看调度', 'API', 300, 1),
('dispatch:generate', '生成调度方案', 'API', 310, 1),
('dispatch:edit', '调整调度方案', 'API', 320, 1),
('dispatch:confirm', '确认或驳回调度方案', 'API', 330, 1),
('alert:list', '查看告警', 'API', 340, 1),
('alert:create', '登记安全告警', 'API', 350, 1),
('alert:handle', '处理告警', 'API', 360, 1),
('dashboard:view', '查看运营看板', 'API', 370, 1),
('file:upload', '上传文件', 'API', 380, 1),
('file:read', '查看文件', 'API', 390, 1);

-- 阶段九：补充权限码（Q-11/Q-06/Q-14）。
INSERT IGNORE INTO sys_permission (code, name, permission_type, sort_order, status) VALUES
('workorder:verify', '验收维修工单', 'API', 275, 1),
('dispatch:task', '生成或指派调度任务', 'API', 335, 1),
('dispatch:execute', '执行调度任务', 'API', 337, 1),
('audit:read', '查看审计日志', 'API', 400, 1),
('demo:reset', '重置演示数据', 'API', 410, 1);

-- 阶段九：预置默认角色与角色-权限矩阵（幂等；已存在角色不覆盖）。
INSERT IGNORE INTO sys_role (code, name, description, status) VALUES
('USER', '师生用户', '师生用户默认角色', 1),
('MAINTENANCE', '运维人员', '巡检、维修、换电与告警处理', 1),
('OPERATOR', '运营调度人员', '运营监控、调度方案与任务、工单验收与看板', 1),
('ADMIN', '系统管理员', '用户、角色、系统配置和全局业务管理', 1);

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
WHERE r.code = 'USER' AND p.code IN ('area:read', 'vehicle:read', 'reservation:self', 'rental:self',
    'fault:create', 'file:upload', 'file:read');

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
WHERE r.code = 'MAINTENANCE' AND p.code IN ('area:read', 'vehicle:read', 'vehicle:status:update', 'battery:read',
    'inspection:create', 'inspection:list', 'workorder:list', 'workorder:handle', 'batteryswap:create',
    'batteryswap:list', 'alert:list', 'alert:create', 'alert:handle', 'dispatch:view', 'dispatch:execute',
    'file:upload', 'file:read');

INSERT IGNORE INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r JOIN sys_permission p
WHERE r.code = 'OPERATOR' AND p.code IN ('area:read', 'vehicle:read', 'battery:read', 'reservation:read', 'rental:read',
    'fault:read', 'inspection:list', 'workorder:list', 'workorder:create', 'workorder:assign', 'workorder:verify',
    'batteryswap:list', 'dispatch:view', 'dispatch:generate', 'dispatch:edit', 'dispatch:confirm', 'dispatch:task',
    'alert:list', 'alert:create', 'alert:handle', 'dashboard:view', 'file:upload', 'file:read');
