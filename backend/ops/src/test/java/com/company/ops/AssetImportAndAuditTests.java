package com.company.ops;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.ops.asset.importer.repository.AssetImportBatchRepository;
import com.company.ops.asset.repository.AssetCredentialRepository;
import com.company.ops.asset.repository.AssetMonitorRecordRepository;
import com.company.ops.asset.repository.AssetMonitorSnapshotRepository;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.audit.entity.AuditLog;
import com.company.ops.audit.repository.AuditLogRepository;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class AssetImportAndAuditTests {
    private static final String HEADER = "assetCode,hostname,managementIp,sshPort,osType,osVersion,environment,criticality,status,businessUnit,owner,dataCenter,zone,description,tags\n";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired AssetImportBatchRepository batchRepository;
    @Autowired AssetRepository assetRepository;
    @Autowired AssetCredentialRepository credentialRepository;
    @Autowired AssetMonitorRecordRepository monitorRecordRepository;
    @Autowired AssetMonitorSnapshotRepository monitorSnapshotRepository;
    @Autowired AuditLogRepository auditRepository;

    @BeforeEach
    void clean() {
        batchRepository.deleteAll(); auditRepository.deleteAll(); monitorRecordRepository.deleteAll();
        monitorSnapshotRepository.deleteAll(); credentialRepository.deleteAll(); assetRepository.deleteAll();
    }

    @Test
    void previewsThenAtomicallyCommitsValidCsv() throws Exception {
        MockMultipartFile file = csv(HEADER
                + "CSV-001,csv-01.internal,10.90.0.1,22,Rocky Linux,9.4,TESTING,GENERAL,ONLINE,payment,ops,dc-1,z1,app node,linux|app\n"
                + "CSV-002,csv-02.internal,10.90.0.2,22,Ubuntu,24.04,STAGING,IMPORTANT,ONLINE,payment,ops,dc-1,z1,worker,linux|worker\n");
        String response = mockMvc.perform(multipart("/api/assets/imports/preview").file(file)
                        .with(user("admin").authorities(new SimpleGrantedAuthority("asset:write"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.validRows").value(2))
                .andExpect(jsonPath("$.invalidRows").value(0)).andReturn().getResponse().getContentAsString();
        JsonNode preview = objectMapper.readTree(response);

        mockMvc.perform(post("/api/assets/imports/{id}/commit", preview.get("batchId").asText())
                        .with(user("admin").authorities(new SimpleGrantedAuthority("asset:write"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.createdCount").value(2))
                .andExpect(jsonPath("$.status").value("COMMITTED"));
        assertTrue(assetRepository.existsByAssetCode("CSV-001"));
        assertTrue(assetRepository.existsByAssetCode("CSV-002"));
    }

    @Test
    void rejectsCommitWhenPreviewContainsInvalidOrDuplicateRows() throws Exception {
        MockMultipartFile file = csv(HEADER
                + "CSV-BAD,bad.internal,999.1.1.1,22,Linux,,TESTING,GENERAL,ONLINE,biz,ops,dc-1,,,linux\n"
                + "CSV-BAD,bad-2.internal,10.90.0.9,22,Linux,,TESTING,GENERAL,ONLINE,biz,ops,dc-1,,,linux\n");
        String response = mockMvc.perform(multipart("/api/assets/imports/preview").file(file)
                        .with(user("admin").authorities(new SimpleGrantedAuthority("asset:write"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.invalidRows").value(2))
                .andReturn().getResponse().getContentAsString();
        String batchId = objectMapper.readTree(response).get("batchId").asText();
        mockMvc.perform(post("/api/assets/imports/{id}/commit", batchId)
                        .with(user("admin").authorities(new SimpleGrantedAuthority("asset:write"))))
                .andExpect(status().isConflict());
    }

    @Test
    void exportsFilteredAuditEvidenceWithSpreadsheetInjectionProtection() throws Exception {
        auditRepository.save(new AuditLog("=cmd", "TEST_ACTION", "TEST", "1", "127.0.0.1", "SUCCESS", "+formula"));
        byte[] content = mockMvc.perform(get("/api/audit-logs/export").param("action", "TEST_ACTION")
                        .with(user("auditor").authorities(new SimpleGrantedAuthority("audit:read"))))
                .andExpect(status().isOk()).andExpect(header().string("X-Export-Truncated", "false"))
                .andReturn().getResponse().getContentAsByteArray();
        String csv = new String(content, StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFFid,createdAt"));
        assertTrue(csv.contains("\"'=cmd\""));
        assertTrue(csv.contains("\"'+formula\""));
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "assets.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }
}
