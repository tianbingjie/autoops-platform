package com.company.ops.config;

import com.company.ops.user.entity.Permission;
import com.company.ops.user.entity.Role;
import com.company.ops.user.repository.PermissionRepository;
import com.company.ops.user.repository.RoleRepository;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccessControlService {
    private static final Map<String, String> PERMISSIONS = Map.ofEntries(
            Map.entry("asset:read", "查看资产"), Map.entry("asset:write", "维护资产"), Map.entry("asset:all", "访问全部资产范围"),
            Map.entry("asset:credential", "维护资产 SSH 凭据"), Map.entry("asset:connect", "测试资产 SSH 连接"),
            Map.entry("asset:console", "使用资产 Web SSH 终端"),
            Map.entry("asset:file:read", "从资产下载文件"),
            Map.entry("asset:file:write", "向资产上传文件"),
            Map.entry("asset:terminal:manage", "管理在线 SSH 终端会话"),
            Map.entry("quick-command:read", "查看快捷命令"),
            Map.entry("quick-command:execute", "执行快捷命令"),
            Map.entry("quick-command:manage", "维护快捷命令"),
            Map.entry("monitor:read", "查看监控与告警"), Map.entry("monitor:write", "维护监控规则与维护窗口"),
            Map.entry("alert:handle", "处置告警事件"),
            Map.entry("topology:read", "查看应用服务拓扑"), Map.entry("topology:write", "维护应用服务拓扑"),
            Map.entry("schedule:read", "查看定时作业"), Map.entry("schedule:write", "维护定时作业"),
            Map.entry("access:read", "查看临时访问申请"), Map.entry("access:request", "申请临时访问"),
            Map.entry("access:approve", "审批和撤销临时访问"),
            Map.entry("workorder:read", "查看工单"), Map.entry("workorder:create", "创建工单"),
            Map.entry("workorder:manage", "处置工单"), Map.entry("workorder:approve", "审批变更工单"),
            Map.entry("user:read", "查看用户"), Map.entry("user:write", "维护用户"),
            Map.entry("audit:read", "查看审计日志"),
            Map.entry("template:read", "查看任务模板"), Map.entry("template:write", "维护任务模板"),
            Map.entry("job:read", "查看任务"), Map.entry("job:create", "创建任务"),
            Map.entry("job:approve", "审批任务"), Map.entry("job:execute", "执行任务"),
            Map.entry("job:cancel", "取消任务"),
            Map.entry("runner:poll", "领取任务"), Map.entry("runner:report", "上报任务结果"),
            Map.entry("runner:manage", "管理执行器"));

    private final PermissionRepository permissionRepository;
    private final RoleRepository roleRepository;

    public AccessControlService(PermissionRepository permissionRepository, RoleRepository roleRepository) {
        this.permissionRepository = permissionRepository;
        this.roleRepository = roleRepository;
    }

    @Transactional
    public void initialize() {
        Map<String, Permission> permissions = new LinkedHashMap<>();
        PERMISSIONS.forEach((code, description) -> permissions.put(code,
                permissionRepository.findByCode(code)
                        .orElseGet(() -> permissionRepository.save(new Permission(code, description)))));

        upsertRole("ADMIN", "平台管理员", permissions, PERMISSIONS.keySet());
        upsertRole("OPS_MANAGER", "运维负责人", permissions, Set.of("asset:read", "asset:write", "asset:all",
                "asset:credential", "asset:connect", "asset:console", "asset:terminal:manage", "audit:read", "monitor:read", "monitor:write", "alert:handle", "topology:read", "topology:write", "schedule:read", "schedule:write", "access:read", "access:request", "access:approve", "workorder:read", "workorder:create", "workorder:manage", "workorder:approve",
                "asset:file:read", "asset:file:write",
                "quick-command:read", "quick-command:execute", "quick-command:manage",
                "template:read", "template:write", "job:read", "job:create", "job:approve", "job:execute", "job:cancel",
                "runner:manage"));
        upsertRole("OPERATOR", "运维操作员", permissions,
                Set.of("asset:read", "asset:connect", "asset:console", "asset:file:read", "asset:file:write", "quick-command:read", "quick-command:execute", "monitor:read", "alert:handle", "topology:read", "schedule:read", "access:read", "access:request", "workorder:read", "workorder:create", "workorder:manage", "template:read", "job:read", "job:create", "job:execute", "job:cancel"));
        upsertRole("AUDITOR", "审计员", permissions,
                Set.of("asset:read", "asset:all", "audit:read", "monitor:read", "topology:read", "schedule:read", "workorder:read", "template:read", "job:read"));
        upsertRole("VIEWER", "只读用户", permissions,
                Set.of("asset:read", "monitor:read", "topology:read", "schedule:read", "workorder:read", "template:read", "job:read"));
    }

    private void upsertRole(String code, String name, Map<String, Permission> permissions, Set<String> codes) {
        Role role = roleRepository.findByCode(code).orElseGet(() -> roleRepository.save(new Role(code, name)));
        Set<Permission> assigned = new LinkedHashSet<>();
        codes.forEach(permissionCode -> assigned.add(permissions.get(permissionCode)));
        role.replacePermissions(assigned);
    }
}
