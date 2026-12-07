package com.company.ops;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.entity.AssetCriticality;
import com.company.ops.asset.entity.AssetEnvironment;
import com.company.ops.asset.entity.AssetStatus;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.task.entity.JobTemplate;
import com.company.ops.task.entity.RiskLevel;
import com.company.ops.task.repository.JobTemplateRepository;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class QuickCommandAndJobManagementTests {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired AssetRepository assetRepository;
    @Autowired JobTemplateRepository templateRepository;

    private Asset asset;
    private JobTemplate jobTemplate;

    @BeforeEach
    void seed() {
        asset = assetRepository.save(new Asset(
                "QC-TEST-" + System.nanoTime(), "qc-" + System.nanoTime() + ".internal",
                "10.88." + (System.nanoTime() % 200 + 1) + ".20", 22, "Rocky Linux", "9.4",
                AssetEnvironment.STAGING, AssetCriticality.IMPORTANT, AssetStatus.ONLINE,
                "platform", "ops", "dc-test", "zone-a", "quick command target", Set.of("test")));
        if (templateRepository.findByName("快捷命令执行").isEmpty()) {
            templateRepository.save(new JobTemplate(
                    "快捷命令执行", "安全白名单快捷命令", "builtin/quick_command.yml", "builtin-v1",
                    RiskLevel.LOW, false, "command,working_directory,timeout_seconds", "system"));
        }
        jobTemplate = templateRepository.findByName("作业管理测试模板").orElseGet(() ->
                templateRepository.save(new JobTemplate(
                        "作业管理测试模板", "连通性检查", "builtin/ping.yml", "builtin-v1",
                        RiskLevel.LOW, false, "", "system")));
    }

    @Test
    void savesAndExecutesAllowlistedQuickCommandButRejectsArbitraryShell() throws Exception {
        var operator = user("operator").authorities(
                new SimpleGrantedAuthority("quick-command:manage"),
                new SimpleGrantedAuthority("quick-command:execute"),
                new SimpleGrantedAuthority("asset:all"));

        mockMvc.perform(post("/api/quick-commands").with(operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"主机名检查","description":"确认主机名","command":"hostname",
                                 "workingDirectory":"/tmp","timeoutSeconds":30,"shared":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.command").value("hostname"))
                .andExpect(jsonPath("$.shared").value(true));

        String execution = """
                {"command":"hostname","workingDirectory":"/tmp","timeoutSeconds":30,
                 "assetIds":[%d],"reason":"staging hostname validation","ticketNo":"OPS-2026-1",
                 "maxConcurrency":5,"batchSize":10,"failurePolicy":"CONTINUE","retryCount":1}
                """.formatted(asset.getId());
        mockMvc.perform(post("/api/quick-commands/execute").with(operator)
                        .contentType(MediaType.APPLICATION_JSON).content(execution))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.maxConcurrency").value(5))
                .andExpect(jsonPath("$.batchSize").value(10));

        mockMvc.perform(post("/api/quick-commands/execute").with(operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(execution.replace("hostname", "rm -rf /")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createsReusableManualJobAndRunsItImmediately() throws Exception {
        var manager = user("manager").authorities(
                new SimpleGrantedAuthority("schedule:write"),
                new SimpleGrantedAuthority("job:execute"),
                new SimpleGrantedAuthority("asset:all"));
        String definition = """
                {"name":"日常连通性检查","templateId":%d,"triggerType":"MANUAL","cronExpression":null,
                 "zoneId":"Asia/Shanghai","assetIds":[%d],"reason":"staging connectivity validation",
                 "ticketNo":"OPS-2026-2","parameters":{},"windowStart":null,"windowEnd":null,
                 "maxConcurrency":3,"batchSize":20,"failurePolicy":"CONTINUE","retryCount":0,"enabled":true}
                """.formatted(jobTemplate.getId(), asset.getId());
        JsonNode saved = objectMapper.readTree(mockMvc.perform(post("/api/job-schedules").with(manager)
                        .contentType(MediaType.APPLICATION_JSON).content(definition))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.triggerType").value("MANUAL"))
                .andExpect(jsonPath("$.nextRunAt").doesNotExist())
                .andReturn().getResponse().getContentAsString());

        mockMvc.perform(post("/api/job-schedules/{id}/run", saved.get("id").asLong()).with(manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.maxConcurrency").value(3))
                .andExpect(jsonPath("$.batchSize").value(20));
    }
}
