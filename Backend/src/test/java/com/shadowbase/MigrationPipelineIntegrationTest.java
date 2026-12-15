package com.shadowbase;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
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
class MigrationPipelineIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void verifiesFiveSourceDatabasesAndFullNineStepPipelineWithRollbackAndCleanup() throws Exception {
        // 0. Verify all 5 minimal source databases exist with tables & rows
        mockMvc.perform(get("/api/source-databases"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].key").value("ecommerce_db"))
                .andExpect(jsonPath("$[1].key").value("banking_db"))
                .andExpect(jsonPath("$[2].key").value("healthcare_db"))
                .andExpect(jsonPath("$[3].key").value("inventory_db"))
                .andExpect(jsonPath("$[4].key").value("hr_payroll_db"));

        // Inspect banking_db sample rows & foreign keys
        mockMvc.perform(get("/api/source-databases/banking_db"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tables", hasSize(2)))
                .andExpect(jsonPath("$.foreignKeys", hasSize(1)))
                .andExpect(jsonPath("$.sampleRows.accounts", hasSize(4)));

        // Step 1: Analyze banking_db
        MvcResult step1Res = mockMvc.perform(post("/api/pipeline/step1-analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceDbKey": "banking_db"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.run.currentStep").value(1))
                .andExpect(jsonPath("$.step1.tables", hasSize(2)))
                .andExpect(jsonPath("$.step1.foreignKeys", hasSize(1)))
                .andReturn();
        long runId = objectMapper.readTree(step1Res.getResponse().getContentAsString()).get("run").get("id").asLong();

        // Step 2: Create empty Shadow DB with updated schema
        mockMvc.perform(post("/api/pipeline/runs/" + runId + "/step2-create-shadow")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"forceEmbeddedFallback": true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.currentStep").value(2))
                .andExpect(jsonPath("$.step2.sourceModified").value(false));

        // Step 3: Migrate records in batches of 2
        mockMvc.perform(post("/api/pipeline/runs/" + runId + "/step3-migrate-data")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"batchSize": 2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.currentStep").value(3))
                .andExpect(jsonPath("$.step3.totalRowsCopied").value(8))
                .andExpect(jsonPath("$.step3.batches", hasSize(4)));

        // Step 4: Synchronize live CDC changes (INSERT/UPDATE/DELETE)
        mockMvc.perform(post("/api/pipeline/runs/" + runId + "/step4-sync-cdc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"count": 3, "operation": "AUTO"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.currentStep").value(4))
                .andExpect(jsonPath("$.step4.succeeded").value(3));

        // Step 5: Validate record counts, schema & row parity
        mockMvc.perform(post("/api/pipeline/runs/" + runId + "/step5-validate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.currentStep").value(5))
                .andExpect(jsonPath("$.step5.passed").value(true));

        // Step 6: Application compatibility checks
        mockMvc.perform(post("/api/pipeline/runs/" + runId + "/step6-compatibility"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.currentStep").value(6))
                .andExpect(jsonPath("$.step6.passed").value(true));

        // Step 7: Database cutover to Shadow DB
        mockMvc.perform(post("/api/pipeline/runs/" + runId + "/step7-cutover"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.activeTrafficTarget").value("SHADOW"));

        // Step 8: Monitor -> test rollback -> re-cutover for cleanup
        mockMvc.perform(post("/api/pipeline/runs/" + runId + "/step8-monitor"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.step8.rollbackAvailable").value(true));

        mockMvc.perform(post("/api/pipeline/runs/" + runId + "/step8-rollback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Drill rollback test"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.activeTrafficTarget").value("SOURCE"))
                .andExpect(jsonPath("$.run.status").value("ROLLED_BACK"));

        // Re-cutover so Step 9 cleanup can finalize cleanly
        mockMvc.perform(post("/api/pipeline/runs/" + runId + "/step7-cutover"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.activeTrafficTarget").value("SHADOW"));

        // Step 9: Cleanup & Final Migration Report
        mockMvc.perform(post("/api/pipeline/runs/" + runId + "/step9-cleanup"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.status").value("COMPLETED"))
                .andExpect(jsonPath("$.step9.outcome").value("SUCCESSFUL_ZERO_DOWNTIME_MIGRATION"));

        // Verify all 5 full open database details endpoint
        mockMvc.perform(get("/api/source-databases/details"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].sampleRows").isNotEmpty())
                .andExpect(jsonPath("$[4].sampleRows").isNotEmpty());

        // Verify ShadowBase creation from selected database
        MvcResult sbRes = mockMvc.perform(post("/api/workspace/shadowbase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceDbKey": "ecommerce_db", "shadowName": "shadow-ecom-test", "copyData": true, "forceEmbeddedFallback": true}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sourceDbKey").value("ecommerce_db"))
                .andExpect(jsonPath("$.status").value("RUNNING"))
                .andReturn();
        long sbId = objectMapper.readTree(sbRes.getResponse().getContentAsString()).get("id").asLong();

        // Verify database branch creation in SQL Editor
        mockMvc.perform(post("/api/workspace/branches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceDbKey": "ecommerce_db", "branchName": "feature/loyalty-test", "forceEmbeddedFallback": true}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.branch.branchName").value("feature/loyalty-test"))
                .andExpect(jsonPath("$.environment.sourceDbKey").value("ecommerce_db"));

        // Verify sample queries (both RISKY and SAFE)
        mockMvc.perform(get("/api/workspace/sample-queries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ecommerce_db", hasSize(greaterThanOrEqualTo(6))));

        // Verify shifting traffic from original DB to ShadowBase DB
        mockMvc.perform(post("/api/workspace/shift")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceDbKey\":\"ecommerce_db\",\"shadowEnvironmentId\":" + sbId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeTarget").value("SHADOWBASE"))
                .andExpect(jsonPath("$.shadowEnvironmentId").value(sbId));

        // Verify Dashboard Action Log tracks actions
        mockMvc.perform(get("/api/dashboard/actions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(3))));
    }
}
