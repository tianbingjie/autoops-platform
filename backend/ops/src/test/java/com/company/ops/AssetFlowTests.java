package com.company.ops;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.company.ops.asset.repository.AssetCredentialRepository;
import com.company.ops.asset.repository.AssetMonitorRecordRepository;
import com.company.ops.asset.repository.AssetMonitorSnapshotRepository;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.asset.service.CredentialCipherService;
import com.company.ops.asset.terminal.SshTerminalSessionRepository;
import com.company.ops.asset.terminal.SshTerminalSessionService;
import com.company.ops.asset.terminal.SshTerminalTicketService;
import com.company.ops.audit.repository.AuditLogRepository;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;

@SpringBootTest
@AutoConfigureMockMvc
class AssetFlowTests {

    private static final String ASSET = """
            {
              "assetCode":"SRV-PROD-001",
              "hostname":"web-01.example.internal",
              "managementIp":"10.20.1.10",
              "sshPort":22,
              "osType":"Rocky Linux",
              "osVersion":"9.4",
              "environment":"PRODUCTION",
              "criticality":"CORE",
              "status":"ONLINE",
              "businessUnit":"payment",
              "owner":"ops-team",
              "dataCenter":"dc-shanghai-1",
              "zone":"prod-a",
              "description":"payment ingress"
            }
            """;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AssetRepository assetRepository;

    @Autowired
    AuditLogRepository auditLogRepository;

    @Autowired AssetCredentialRepository credentialRepository;
    @Autowired AssetMonitorRecordRepository monitorRecordRepository;
    @Autowired AssetMonitorSnapshotRepository monitorSnapshotRepository;
    @Autowired CredentialCipherService cipherService;
    @Autowired SshTerminalSessionRepository terminalSessionRepository;
    @Autowired SshTerminalSessionService terminalSessionService;

    @BeforeEach
    void cleanDatabase() {
        auditLogRepository.deleteAll();
        terminalSessionRepository.deleteAll();
        monitorRecordRepository.deleteAll();
        monitorSnapshotRepository.deleteAll();
        credentialRepository.deleteAll();
        assetRepository.deleteAll();
    }

    @Test
    @WithMockUser(username = "admin", authorities = {"asset:read", "asset:write", "asset:all"})
    void adminCanCreateSearchAndAuditAsset() throws Exception {
        mockMvc.perform(post("/api/assets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ASSET))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assetCode").value("SRV-PROD-001"))
                .andExpect(jsonPath("$.hostname").value("web-01.example.internal"))
                .andExpect(jsonPath("$.version").value(0));

        mockMvc.perform(get("/api/assets")
                        .param("environment", "PRODUCTION")
                        .param("keyword", "web-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].managementIp").value("10.20.1.10"));

        assertEquals(1, auditLogRepository.count());
        assertEquals("ASSET_CREATE", auditLogRepository.findAll().get(0).getAction());
    }

    @Test
    @WithMockUser(username = "operator", authorities = "asset:read")
    void regularUserCanReadButCannotChangeAssets() throws Exception {
        mockMvc.perform(get("/api/assets"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/assets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ASSET))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", authorities = {"asset:read", "asset:write", "asset:all"})
    void rejectsDuplicateAssetAndIllegalLifecycleTransition() throws Exception {
        String response = mockMvc.perform(post("/api/assets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ASSET))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String id = response.replaceAll(".*\\\"id\\\":(\\d+).*", "$1");

        mockMvc.perform(post("/api/assets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ASSET))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("资产编号已存在"));

        mockMvc.perform(patch("/api/assets/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RETIRED\",\"version\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("资产状态不能从 ONLINE 变更为 RETIRED"));
    }

    @Test
    @WithMockUser(username = "admin", authorities = {"asset:read", "asset:write", "asset:all"})
    void rejectsInvalidIpAndUnknownSortField() throws Exception {
        mockMvc.perform(post("/api/assets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ASSET.replace("10.20.1.10", "999.20.1.10")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("管理 IP 格式不正确"));

        mockMvc.perform(get("/api/assets").param("sort", "passwordHash"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("不支持按字段 passwordHash 排序"));
    }

    @Test
    @WithMockUser(username = "admin", authorities = {"asset:read", "asset:write", "asset:all", "asset:credential"})
    void storesPasswordAndPrivateKeyCredentialsEncryptedWithoutReturningSecrets() throws Exception {
        String response = mockMvc.perform(post("/api/assets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ASSET))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long assetId = Long.parseLong(response.replaceAll(".*\\\"id\\\":(\\d+).*", "$1"));

        mockMvc.perform(put("/api/assets/{id}/connection", assetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "authType":"PASSWORD",
                                  "username":"autoops",
                                  "password":"Host-Password-2026!",
                                  "hostKeyFingerprint":"SHA256:oQGbQTujGeNIgh0ONthcEpA/BHxtt3rcYY+NxXTxQjs=",
                                  "monitoringEnabled":true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authType").value("PASSWORD"))
                .andExpect(jsonPath("$.secretConfigured").value(true))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.privateKey").doesNotExist());

        var credential = credentialRepository.findByAssetId(assetId).orElseThrow();
        assertNotEquals("Host-Password-2026!", credential.getEncryptedSecret());
        assertEquals("Host-Password-2026!", cipherService.decrypt(credential.getEncryptedSecret(),
                "asset:" + assetId + ":ssh-secret"));

        mockMvc.perform(put("/api/assets/{id}/connection", assetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "authType":"PRIVATE_KEY",
                                  "username":"autoops",
                                  "privateKey":"-----BEGIN PRIVATE KEY-----\\ndGVzdA==\\n-----END PRIVATE KEY-----",
                                  "privateKeyPassphrase":"Key-Passphrase-2026!",
                                  "hostKeyFingerprint":"SHA256:oQGbQTujGeNIgh0ONthcEpA/BHxtt3rcYY+NxXTxQjs=",
                                  "monitoringEnabled":true,
                                  "version":0
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authType").value("PRIVATE_KEY"))
                .andExpect(jsonPath("$.passphraseConfigured").value(true))
                .andExpect(jsonPath("$.privateKey").doesNotExist());
    }

    @Test
    @WithMockUser(username = "operator", authorities = {"asset:read", "asset:write", "asset:all",
            "asset:credential", "asset:console"})
    void consoleExposesCatalogButRejectsCommandsOutsideAllowlist() throws Exception {
        String response = mockMvc.perform(post("/api/assets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ASSET))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long assetId = Long.parseLong(response.replaceAll(".*\\\"id\\\":(\\d+).*", "$1"));

        mockMvc.perform(put("/api/assets/{id}/connection", assetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "authType":"PASSWORD",
                                  "username":"autoops",
                                  "password":"Host-Password-2026!",
                                  "hostKeyFingerprint":"SHA256:oQGbQTujGeNIgh0ONthcEpA/BHxtt3rcYY+NxXTxQjs=",
                                  "monitoringEnabled":false
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/assets/{id}/console/commands", assetId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].command").value("hostname"));

        mockMvc.perform(post("/api/assets/{id}/console/execute", assetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"command\":\"hostname; id\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("命令不在 SSH 控制台白名单内；输入 help 查看允许的命令"));

        mockMvc.perform(post("/api/assets/{id}/terminal/tickets", assetId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket").isNotEmpty())
                .andExpect(jsonPath("$.webSocketPath").value(
                        org.hamcrest.Matchers.startsWith("/ws/ssh-terminal?ticket=")))
                .andExpect(jsonPath("$.idleTimeoutSeconds").value(1800))
                .andExpect(jsonPath("$.maxSessionSeconds").value(14400));
    }

    @Test
    @WithMockUser(username = "operator", authorities = {"asset:read", "asset:write", "asset:all",
            "asset:credential", "asset:file:write"})
    void sftpRequiresOnlineOwnedSessionAndRejectsOversizeAndTraversal() throws Exception {
        String response = mockMvc.perform(post("/api/assets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ASSET))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long assetId = Long.parseLong(response.replaceAll(".*\\\"id\\\":(\\d+).*", "$1"));

        mockMvc.perform(put("/api/assets/{id}/connection", assetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "authType":"PASSWORD",
                                  "username":"autoops",
                                  "password":"Host-Password-2026!",
                                  "hostKeyFingerprint":"SHA256:oQGbQTujGeNIgh0ONthcEpA/BHxtt3rcYY+NxXTxQjs=",
                                  "monitoringEnabled":false
                                }
                                """))
                .andExpect(status().isOk());

        var grant = new SshTerminalTicketService.TicketGrant("ticket", assetId, "SRV-PROD-001",
                "web-01.example.internal", "operator", "127.0.0.1", Instant.now().plusSeconds(30));
        terminalSessionService.start("sftp-session", grant, Instant.now());
        terminalSessionService.markOnline("sftp-session", Instant.now());

        MockMultipartFile oversized = new MockMultipartFile("file", "release.bin",
                MediaType.APPLICATION_OCTET_STREAM_VALUE, "12345678901".getBytes());
        mockMvc.perform(multipart("/api/assets/{id}/files/upload", assetId)
                        .file(oversized)
                        .param("sessionId", "sftp-session")
                        .param("remoteDirectory", "/tmp"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.message").value("上传文件不能超过 10 B"));

        MockMultipartFile small = new MockMultipartFile("file", "release.bin",
                MediaType.APPLICATION_OCTET_STREAM_VALUE, "12345".getBytes());
        mockMvc.perform(multipart("/api/assets/{id}/files/upload", assetId)
                        .file(small)
                        .param("sessionId", "sftp-session")
                        .param("remoteDirectory", "/tmp/../etc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("远程目录不能包含 .. 路径跳转"));
    }
}
