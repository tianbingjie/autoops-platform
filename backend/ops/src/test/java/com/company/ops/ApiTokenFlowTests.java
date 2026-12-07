package com.company.ops;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ApiTokenFlowTests {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    @Test
    void tokenIsScopedOneTimeVisibleAndImmediatelyRevocable() throws Exception {
        String registration = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"token_api_user","email":"token-api@example.com","password":"password12345"}
                                """))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String jwt = objectMapper.readTree(registration).get("accessToken").asText();

        String created = mockMvc.perform(post("/api/api-tokens")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"inventory-reader","permissions":["asset:read"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.metadata.permissions[0]").value("asset:read"))
                .andReturn().getResponse().getContentAsString();
        JsonNode tokenJson = objectMapper.readTree(created);
        String apiToken = tokenJson.get("token").asText();
        long tokenId = tokenJson.get("metadata").get("id").asLong();

        mockMvc.perform(get("/api/assets").header("Authorization", "Bearer " + apiToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + apiToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/api-tokens").header("Authorization", "Bearer " + apiToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/api-tokens/{id}", tokenId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/assets").header("Authorization", "Bearer " + apiToken))
                .andExpect(status().isUnauthorized());
    }
}
