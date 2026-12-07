package com.company.ops.config;

import com.company.ops.task.entity.JobTemplate;
import com.company.ops.task.entity.RiskLevel;
import com.company.ops.task.repository.JobTemplateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BuiltinTemplateService {
    private final JobTemplateRepository repository;
    public BuiltinTemplateService(JobTemplateRepository repository) { this.repository = repository; }

    @Transactional
    public void initialize() {
        create("连通性检查", "使用 Ansible ping 检查主机连通性", "builtin/ping.yml", RiskLevel.LOW, false, "");
        create("系统信息采集", "只读采集操作系统和硬件 facts", "builtin/facts.yml", RiskLevel.LOW, false, "");
        create("磁盘空间巡检", "检查磁盘使用率是否超过阈值", "builtin/disk_check.yml", RiskLevel.LOW, false, "threshold");
        create("服务状态检查", "只读检查 systemd 服务状态", "builtin/service_check.yml", RiskLevel.LOW, false, "service_name");
        create("服务重启", "重启指定 systemd 服务", "builtin/service_restart.yml", RiskLevel.HIGH, true, "service_name");
        create("账号解锁", "使用 faillock 解锁指定账号", "builtin/faillock_reset.yml", RiskLevel.HIGH, true, "username");
        create("快捷命令执行", "执行平台白名单内的批量诊断命令", "builtin/quick_command.yml", RiskLevel.LOW, false,
                "command,timeout_seconds,working_directory");
    }

    private void create(String name, String description, String path, RiskLevel risk, boolean approval, String parameters) {
        if (!repository.existsByName(name)) {
            repository.save(new JobTemplate(name, description, path, "builtin-v1", risk, approval, parameters, "system"));
        }
    }
}
