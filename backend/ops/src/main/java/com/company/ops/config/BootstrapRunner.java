package com.company.ops.config;

import com.company.ops.user.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class BootstrapRunner implements ApplicationRunner {
    private final AccessControlService accessControlService;
    private final UserService userService;
    private final BuiltinTemplateService builtinTemplateService;
    private final String adminUsername;
    private final String adminEmail;
    private final String adminPassword;

    public BootstrapRunner(AccessControlService accessControlService, UserService userService,
                           BuiltinTemplateService builtinTemplateService,
                           @Value("${app.bootstrap.admin-username:}") String adminUsername,
                           @Value("${app.bootstrap.admin-email:}") String adminEmail,
                           @Value("${app.bootstrap.admin-password:}") String adminPassword) {
        this.accessControlService = accessControlService;
        this.userService = userService;
        this.builtinTemplateService = builtinTemplateService;
        this.adminUsername = adminUsername;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        accessControlService.initialize();
        builtinTemplateService.initialize();
        boolean anyAdminValue = !adminUsername.isBlank() || !adminEmail.isBlank() || !adminPassword.isBlank();
        if (anyAdminValue && (adminUsername.isBlank() || adminEmail.isBlank() || adminPassword.isBlank())) {
            throw new IllegalStateException("ADMIN_USERNAME、ADMIN_EMAIL、ADMIN_PASSWORD 必须同时配置");
        }
        if (anyAdminValue) {
            userService.createBootstrapAdmin(adminUsername, adminEmail, adminPassword);
        }
    }
}
