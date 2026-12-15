package com.shadowbase;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ShadowBaseIntegrationTest {

        private static final Logger log = LoggerFactory.getLogger(ShadowBaseIntegrationTest.class);

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private ObjectMapper objectMapper;

        @Test
        void fullZeroDowntimeMigrationWorkflowEndToEnd() throws Exception {
                log.info("=== STEP 1: Create Shadow Environment ===");
                MvcResult createEnvResult = mockMvc.perform(post("/api/environments")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"name": "ci-shadow-db", "seedBaseline": true, "forceEmbeddedFallback": true}
                                                """))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.status").value("RUNNING"))
                                .andExpect(jsonPath("$.activeTarget").value(true))
                                .andExpect(jsonPath("$.tableCount").value(greaterThanOrEqualTo(5)))
                                .andReturn();

                JsonNode envJson = objectMapper.readTree(createEnvResult.getResponse().getContentAsString());
                long envId = envJson.get("id").asLong();

                log.info("=== STEP 2: Generate & Replay CDC Traffic ===");
                mockMvc.perform(post("/api/cdc/generate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"count": 2, "tableName": "orders", "operation": "INSERT"}
                                                """))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$", hasSize(2)))
                                .andExpect(jsonPath("$[0].replayStatus").value("SUCCESS"))
                                .andExpect(jsonPath("$[1].replayStatus").value("SUCCESS"));

                log.info("=== STEP 3: Blocked Breaking Migration (409) ===");
                mockMvc.perform(post("/api/migrations/execute")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "scriptName": "drop_shipping_address.sql",
                                                  "sqlContent": "ALTER TABLE orders DROP COLUMN shipping_address;",
                                                  "forceExecute": false
                                                }
                                                """))
                                .andExpect(status().isConflict())
                                .andExpect(jsonPath("$.details.requiresConfirmation").value(true))
                                .andExpect(jsonPath("$.details.analysis.overallRiskLevel").value("HIGH"));

                log.info("=== STEP 4: Execute Breaking Migration ===");
                mockMvc.perform(post("/api/migrations/execute")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "scriptName": "drop_shipping_address.sql",
                                                  "sqlContent": "ALTER TABLE orders DROP COLUMN shipping_address;",
                                                  "forceExecute": true
                                                }
                                                """))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("SUCCESS"));

                log.info("=== STEP 5: Replay Failing CDC Traffic ===");
                mockMvc.perform(post("/api/cdc/generate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {"count": 1, "tableName": "orders", "operation": "INSERT"}
                                                """))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].replayStatus").value("FAILED"))
                                .andExpect(jsonPath("$[0].errorMessage").isNotEmpty());

                log.info("=== STEP 6: Verify Error Monitoring ===");
                mockMvc.perform(get("/api/errors"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].category").value("MISSING_COLUMN"))
                                .andExpect(jsonPath("$[0].tableName").value("orders"));

                log.info("=== STEP 7: Verify Dashboard Stats ===");
                mockMvc.perform(get("/api/dashboard/stats"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.totalQueriesReplayed").value(greaterThanOrEqualTo(3)))
                                .andExpect(jsonPath("$.successfulOperations").value(greaterThanOrEqualTo(2)))
                                .andExpect(jsonPath("$.failedOperations").value(greaterThanOrEqualTo(1)))
                                .andExpect(jsonPath("$.sqlErrorRate").value(greaterThan(0.0)));

                log.info("=== STEP 8: Script CRUD & Export ===");
                MvcResult scriptRes = mockMvc.perform(post("/api/scripts")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                                {
                                                  "name": "custom_test_migration.sql",
                                                  "description": "Integration test script",
                                                  "sqlContent": "ALTER TABLE customers ADD COLUMN vip_badge BOOLEAN DEFAULT FALSE;",
                                                  "tags": "test"
                                                }
                                                """))
                                .andExpect(status().isCreated())
                                .andReturn();
                long scriptId = objectMapper.readTree(scriptRes.getResponse().getContentAsString()).get("id").asLong();

                mockMvc.perform(get("/api/scripts/" + scriptId + "/export"))
                                .andExpect(status().isOk())
                                .andExpect(header().string("Content-Disposition",
                                                containsString("custom_test_migration.sql")));

                log.info("=== STEP 9: Stop & Destroy Environment ===");
                mockMvc.perform(post("/api/environments/" + envId + "/stop"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("STOPPED"));

                mockMvc.perform(delete("/api/environments/" + envId))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.destroyed").value(true));
                log.info("=== ALL STEPS COMPLETE ===");
        }
}
