package com.company.ops;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.asset.repository.AssetCredentialRepository;
import com.company.ops.asset.repository.AssetMonitorRecordRepository;
import com.company.ops.asset.repository.AssetMonitorSnapshotRepository;
import com.company.ops.audit.repository.AuditLogRepository;
import com.company.ops.runner.repository.RunnerRepository;
import com.company.ops.task.repository.AutomationJobRepository;
import com.company.ops.task.repository.JobHostResultRepository;
import com.company.ops.task.repository.JobTargetRepository;
import com.company.ops.task.repository.JobTemplateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class JobFlowTests {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JobHostResultRepository resultRepository;
    @Autowired JobTargetRepository targetRepository;
    @Autowired AutomationJobRepository jobRepository;
    @Autowired JobTemplateRepository templateRepository;
    @Autowired RunnerRepository runnerRepository;
    @Autowired AuditLogRepository auditRepository;
    @Autowired AssetRepository assetRepository;
    @Autowired AssetCredentialRepository credentialRepository;
    @Autowired AssetMonitorRecordRepository monitorRecordRepository;
    @Autowired AssetMonitorSnapshotRepository monitorSnapshotRepository;

    @BeforeEach
    void clean() {
        monitorRecordRepository.deleteAll(); monitorSnapshotRepository.deleteAll(); credentialRepository.deleteAll();
        resultRepository.deleteAll(); targetRepository.deleteAll(); jobRepository.deleteAll();
        templateRepository.deleteAll(); runnerRepository.deleteAll(); auditRepository.deleteAll(); assetRepository.deleteAll();
    }

    @Test
    void productionJobRequiresSeparateApprovalAndRunnerLease() throws Exception {
        String assetJson = """
                {"assetCode":"SRV-PROD-100","hostname":"worker-100.internal","managementIp":"10.50.0.100",
                 "sshPort":22,"osType":"Rocky Linux","environment":"PRODUCTION","criticality":"IMPORTANT",
                 "status":"ONLINE","businessUnit":"payments","owner":"ops","dataCenter":"dc-1","tags":["ansible"]}
                """;
        JsonNode asset = json(mockMvc.perform(post("/api/assets")
                        .with(user("admin").authorities(new SimpleGrantedAuthority("asset:write")))
                        .contentType(MediaType.APPLICATION_JSON).content(assetJson))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        JsonNode secondAsset = json(mockMvc.perform(post("/api/assets")
                        .with(user("admin").authorities(new SimpleGrantedAuthority("asset:write")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assetJson.replace("SRV-PROD-100", "SRV-PROD-101")
                                .replace("worker-100", "worker-101").replace("10.50.0.100", "10.50.0.101")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());

        String templateJson = """
                {"name":"service-check","description":"Check a managed systemd service",
                 "playbookPath":"builtin/service_check.yml","gitRevision":"builtin-v1","riskLevel":"LOW",
                 "requiresApproval":false,"allowedParameters":["service_name"]}
                """;
        JsonNode template = json(mockMvc.perform(post("/api/job-templates")
                        .with(user("admin").authorities(new SimpleGrantedAuthority("template:write")))
                        .contentType(MediaType.APPLICATION_JSON).content(templateJson))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());

        String jobJson = """
                {"requestKey":"request-prod-100","templateId":%d,"assetIds":[%d,%d],
                 "reason":"production service health validation","ticketNo":"CHG-2026-100",
                 "parameters":{"service_name":"sshd"}}
                """.formatted(template.get("id").asLong(), asset.get("id").asLong(), secondAsset.get("id").asLong());
        JsonNode job = json(mockMvc.perform(post("/api/jobs")
                        .with(user("alice").authorities(new SimpleGrantedAuthority("job:create"),new SimpleGrantedAuthority("asset:all")))
                        .contentType(MediaType.APPLICATION_JSON).content(jobJson))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andReturn().getResponse().getContentAsString());

        long jobId = job.get("id").asLong();
        mockMvc.perform(post("/api/jobs/{id}/approve", jobId)
                        .with(user("alice").authorities(new SimpleGrantedAuthority("job:approve")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"self\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/jobs/{id}/approve", jobId)
                        .with(user("bob").authorities(new SimpleGrantedAuthority("job:approve")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"approved\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/api/jobs/{id}/queue", jobId)
                        .with(user("operator").authorities(new SimpleGrantedAuthority("job:execute"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("QUEUED"));

        JsonNode runner = json(mockMvc.perform(post("/api/runners")
                        .with(user("admin").authorities(new SimpleGrantedAuthority("runner:manage")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"runner-1\",\"poolName\":\"prod\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());

        JsonNode task = json(mockMvc.perform(post("/api/runner-work/poll")
                        .header("X-Runner-Id", runner.get("id").asLong())
                        .header("X-Runner-Token", runner.get("token").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.jobId").value(jobId))
                .andReturn().getResponse().getContentAsString());

        String incompleteReport = """
                {"succeeded":false,"canceled":false,"exitCode":1,"outputExcerpt":"incomplete",
                 "hostResults":[{"assetCode":"SRV-PROD-100","status":"SUCCEEDED","changed":false,"summary":"sshd active"}]}
                """;
        mockMvc.perform(post("/api/runner-work/jobs/{id}/report", jobId)
                        .header("X-Runner-Id", runner.get("id").asLong())
                        .header("X-Runner-Token", runner.get("token").asText())
                        .header("X-Lease-Token", task.get("leaseToken").asText())
                        .contentType(MediaType.APPLICATION_JSON).content(incompleteReport))
                .andExpect(status().isBadRequest());

        String partialReport = """
                {"succeeded":false,"canceled":false,"exitCode":2,"outputExcerpt":"one target failed",
                 "hostResults":[
                   {"assetCode":"SRV-PROD-100","status":"SUCCEEDED","changed":false,"summary":"sshd active"},
                   {"assetCode":"SRV-PROD-101","status":"FAILED","changed":false,"summary":"service inactive"}
                 ]}
                """;
        mockMvc.perform(post("/api/runner-work/jobs/{id}/report", jobId)
                        .header("X-Runner-Id", runner.get("id").asLong())
                        .header("X-Runner-Token", runner.get("token").asText())
                        .header("X-Lease-Token", task.get("leaseToken").asText())
                        .contentType(MediaType.APPLICATION_JSON).content(partialReport))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/jobs/{id}", jobId)
                        .with(user("auditor").authorities(new SimpleGrantedAuthority("job:read"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PARTIAL"))
                .andExpect(jsonPath("$.approvedBy").value("bob"))
                .andExpect(jsonPath("$.hostResults.length()").value(2))
                .andExpect(jsonPath("$.hostResults[0].status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.hostResults[1].status").value("FAILED"));
    }

    private JsonNode json(String value) throws Exception { return objectMapper.readTree(value); }
}
