package com.dairyfarm;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:dfms-aavin-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "ADMIN_USERNAME=aavin-admin",
        "ADMIN_PASSWORD=secure-aavin-password-123",
        "ADMIN_FARM_NAME=Aavin Procurement Farm"
})
class AavinProcurementApiTest {
    private static final String TEST_JWT_SECRET = Base64.getEncoder()
            .encodeToString(new java.security.SecureRandom().generateSeed(48));
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) { registry.add("JWT_SECRET", () -> TEST_JWT_SECRET); }

    @Test
    void ratesVerificationSettlementAndPartialPaymentsUseHistoricalSnapshots() throws Exception {
        String auth = login();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        mvc.perform(post("/api/milk/stock/opening").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("quantity", 300, "note", "Procurement stock test opening"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.availableQuantity").value(300));
        JsonNode buyer = json(mvc.perform(post("/api/aavin/buyers").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("companyName", "Aavin",
                                "centreName", "Central Collection", "centreCode", "AAVIN-CENTRAL",
                                "status", "ACTIVE"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paymentCycleDays").value(15)).andReturn());
        String buyerUuid = buyer.get("uuid").asText();

        JsonNode chart = json(mvc.perform(post("/api/aavin/rate-charts").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"buyerUuid":"%s","name":"April actual chart","effectiveFrom":"%s",
                                 "slabs":[{"fatPercentage":4.00,"snfPercentage":8.50,"ratePerLitre":40.00}]}
                                """.formatted(buyerUuid, today.minusDays(1))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.slabs[0].ratePerLitre").value(40)).andReturn());
        mvc.perform(post("/api/aavin/rate-charts").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"buyerUuid":"%s","name":"Overlapping chart","effectiveFrom":"%s",
                                 "slabs":[{"fatPercentage":4.00,"snfPercentage":8.50,"ratePerLitre":41.00}]}
                                """.formatted(buyerUuid, today)))
                .andExpect(status().isConflict());

        // Create a non-admin worker to submit a pending supply for the verification/settlement flow
        mvc.perform(post("/api/users").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("username", "aavin-worker", "fullName", "Aavin Worker",
                                "password", "worker-pass-12345", "roles", java.util.List.of("WORKER")))))
                .andExpect(status().isOk());
        String workerAuth = "Bearer " + json(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"aavin-worker\",\"password\":\"worker-pass-12345\"}"))
                .andExpect(status().isOk()).andReturn()).get("token").asText();

        JsonNode supply = json(mvc.perform(post("/api/aavin/supplies").header("Authorization", workerAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("buyerUuid", buyerUuid,
                                "supplyDate", today.toString(), "session", "MORNING", "quantity", 100,
                                "farmFat", 4, "farmSnf", 8.5, "receiptNumber", "RCPT-100"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.transactionNumber").value(org.hamcrest.Matchers.matchesPattern("CSP-\\d{4}-\\d{6}")))
                .andExpect(jsonPath("$.matchedRate").value(40))
                .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$.valueIsEstimate").value(true)).andReturn());
        String supplyUuid = supply.get("uuid").asText();
        for (int day = 1; day <= 5; day++) {
            mvc.perform(post("/api/aavin/supplies").header("Authorization", workerAuth)
                            .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("buyerUuid", buyerUuid,
                                    "supplyDate", today.minusDays(day).toString(), "session", "MORNING",
                                    "quantity", 10, "buyerFat", 4, "buyerSnf", 8.5, "companyRate", 40))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"));
        }
        mvc.perform(post("/api/aavin/supplies").header("Authorization", workerAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("buyerUuid", buyerUuid,
                                "supplyDate", today.toString(), "session", "EVENING", "quantity", 100,
                                "farmFat", 4, "farmSnf", 8.5, "receiptNumber", "RCPT-100"))))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/aavin/supplies/{uuid}/rate", supplyUuid).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("ratePerLitre", 43))))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/aavin/supplies/{uuid}/rate", supplyUuid).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("ratePerLitre", 43, "reason", "Corrected to the signed Aavin chart"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.manualRate").value(43));

        // Non-admin cannot verify, dispute, or edit
        mvc.perform(patch("/api/aavin/supplies/{uuid}/verification", supplyUuid).header("Authorization", workerAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("status", "VERIFIED",
                                "reason", "Attempt by worker"))))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/aavin/supplies/{uuid}/edit", supplyUuid).header("Authorization", workerAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("quantity", 90,
                                "aavinFat", 4.0, "aavinSnf", 8.5, "aavinRate", 42, "reason", "Attempt by worker"))))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/aavin/supplies/{uuid}/verification", supplyUuid).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("status", "VERIFIED",
                                "aavinFat", 3.9, "aavinSnf", 8.4, "aavinRate", 42, "acceptedQuantity", 98,
                                "receiptNumber", "RCPT-100", "reason", "Verified against collection receipt"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fatDifference").doesNotExist())
                .andExpect(jsonPath("$.finalValue").value(4214)).andExpect(jsonPath("$.valueIsEstimate").value(false));
        mvc.perform(get("/api/milk/stock").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.availableQuantity").value(202));
        mvc.perform(get("/api/aavin/supplies/{uuid}/audit", supplyUuid).header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3));

        JsonNode settlement = json(mvc.perform(post("/api/aavin/settlements").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("buyerUuid", buyerUuid,
                                "settlementNumber", "SET-001", "periodStart", today.toString(), "periodEnd", today.toString()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalQuantity").value(100))
                .andExpect(jsonPath("$.totalAcceptedQuantity").value(98))
                .andExpect(jsonPath("$.grossMilkValue").value(4214))
                .andExpect(jsonPath("$.supplies.length()").value(1)).andReturn());
        String settlementUuid = settlement.get("uuid").asText();

        JsonNode firstPayment = json(mvc.perform(post("/api/aavin/settlements/{uuid}/payments", settlementUuid).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("paymentDate", today.toString(),
                                "amount", 1000, "paymentReference", "BANK-1"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.payments[0].transactionNumber").value(org.hamcrest.Matchers.matchesPattern("RCP-\\d{4}-\\d{6}")))
                .andExpect(jsonPath("$.payments[0].verificationStatus").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.remainingBalance").value(4214)).andReturn());
        mvc.perform(post("/api/finance/payments/PROCUREMENT/{uuid}/verification",firstPayment.at("/payments/0/uuid").asText())
                        .header("Authorization",workerAuth).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("verified",true))))
                .andExpect(status().isForbidden());
        JsonNode secondPayment = json(mvc.perform(post("/api/aavin/settlements/{uuid}/payments", settlementUuid).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("paymentDate", today.toString(),
                                "amount", 3214, "paymentReference", "BANK-2"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.remainingBalance").value(4214)).andReturn());
        mvc.perform(post("/api/finance/payments/PROCUREMENT/{uuid}/verification", firstPayment.at("/payments/0/uuid").asText())
                        .header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("verified", true))))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/aavin/settlements/{uuid}", settlementUuid).header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PARTIALLY_PAID"))
                .andExpect(jsonPath("$.remainingBalance").value(3214));
        mvc.perform(post("/api/finance/payments/PROCUREMENT/{uuid}/verification", secondPayment.at("/payments/1/uuid").asText())
                        .header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("verified", true))))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/aavin/settlements/{uuid}", settlementUuid).header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.remainingBalance").value(0));
        mvc.perform(post("/api/aavin/settlements").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("buyerUuid", buyerUuid,
                                "settlementNumber", "SET-DUP", "periodStart", today.toString(), "periodEnd", today.toString()))))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/aavin/supplies/{uuid}/rate", supplyUuid).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("ratePerLitre", 45, "reason", "Late change not permitted"))))
                .andExpect(status().isConflict());

        // Admin creates a transaction -> automatically VERIFIED
        mvc.perform(post("/api/aavin/supplies").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("buyerUuid", buyerUuid,
                                "supplyDate", today.toString(), "session", "EVENING", "quantity", 20,
                                "buyerFat", 4.2, "buyerSnf", 8.6, "companyRate", 45))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.aavinRate").value(45))
                .andExpect(jsonPath("$.transactionNumber").value(org.hamcrest.Matchers.matchesPattern("CSP-\\d{4}-\\d{6}")));
        mvc.perform(get("/api/procurement/supplies").header("Authorization", auth)
                        .param("status", "PENDING_VERIFICATION").param("page", "0").param("size", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.content.length()").value(4))
                .andExpect(jsonPath("$.content[*].status",
                        org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("PENDING_VERIFICATION"))));
        mvc.perform(get("/api/procurement/supplies").header("Authorization", auth)
                        .param("status", "PENDING_VERIFICATION").param("page", "1").param("size", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].status").value("PENDING_VERIFICATION"));
        JsonNode allReportRows = json(mvc.perform(get("/api/procurement/reports").header("Authorization", auth)
                        .param("type", "all").param("from", today.toString()).param("to", today.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5)).andReturn());
        boolean reportIncludesCompanyQuality = false;
        for (JsonNode row : allReportRows) {
            if ("SUPPLY".equals(row.path("category").asText())
                    && row.path("fat").decimalValue().compareTo(new java.math.BigDecimal("4.20")) == 0
                    && row.path("snf").decimalValue().compareTo(new java.math.BigDecimal("8.60")) == 0) {
                reportIncludesCompanyQuality = true;
                break;
            }
        }
        org.junit.jupiter.api.Assertions.assertTrue(reportIncludesCompanyQuality);
        MvcResult procurementPdf = mvc.perform(get("/api/procurement/reports.pdf").header("Authorization", auth)
                        .param("type", "all").param("from", today.toString()).param("to", today.toString()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PDF))
                .andReturn();
        String pdfText = new String(procurementPdf.getResponse().getContentAsByteArray(), StandardCharsets.US_ASCII);
        org.junit.jupiter.api.Assertions.assertTrue(pdfText.startsWith("%PDF-1.4"));
        org.junit.jupiter.api.Assertions.assertTrue(pdfText.contains("/MediaBox [0 0 842 595]"));
        org.junit.jupiter.api.Assertions.assertTrue(pdfText.contains("94.00 443.00 m 94.00 465.00 l S"));
        org.junit.jupiter.api.Assertions.assertTrue(pdfText.contains("RCPT-100"));
        org.junit.jupiter.api.Assertions.assertTrue(pdfText.contains("4.20"));
        org.junit.jupiter.api.Assertions.assertTrue(pdfText.contains("8.60"));

        // Non-admin creates a pending transaction -> Admin disputes with reason (preserves original values)
        JsonNode toDispute = json(mvc.perform(post("/api/aavin/supplies").header("Authorization", workerAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("buyerUuid", buyerUuid,
                                "supplyDate", today.toString(), "session", "EVENING", "quantity", 30,
                                "buyerFat", 4.0, "buyerSnf", 8.5, "companyRate", 44))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING_VERIFICATION")).andReturn());
        mvc.perform(patch("/api/aavin/supplies/{uuid}/verification", toDispute.get("uuid").asText())
                        .header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("status", "DISPUTED", "reason", "Fat reading mismatch"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPUTED"))
                .andExpect(jsonPath("$.aavinRate").value(44))
                .andExpect(jsonPath("$.quantity").value(30));

        // Non-admin creates a pending transaction -> Admin edits & confirms -> VERIFIED, original values in audit
        JsonNode toEdit = json(mvc.perform(post("/api/aavin/supplies").header("Authorization", workerAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("buyerUuid", buyerUuid,
                                "supplyDate", today.toString(), "session", "EVENING", "quantity", 40,
                                "buyerFat", 4.1, "buyerSnf", 8.4, "companyRate", 43))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING_VERIFICATION")).andReturn());
        String editTxn = toEdit.get("transactionNumber").asText();
        mvc.perform(patch("/api/aavin/supplies/{uuid}/edit", toEdit.get("uuid").asText())
                        .header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("quantity", 42, "aavinFat", 4.3, "aavinSnf", 8.6,
                                "aavinRate", 46, "reason", "Corrected per final slip"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.transactionNumber").value(editTxn))
                .andExpect(jsonPath("$.quantity").value(42))
                .andExpect(jsonPath("$.aavinRate").value(46));
        mvc.perform(get("/api/aavin/supplies/{uuid}/audit", toEdit.get("uuid").asText()).header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].previousRate").value(43))
                .andExpect(jsonPath("$[0].newRate").value(46))
                .andExpect(jsonPath("$[0].previousAavinFat").value(4.1))
                .andExpect(jsonPath("$[0].newAavinFat").value(4.3));
        mvc.perform(put("/api/aavin/rate-charts/{uuid}/period", chart.get("uuid").asText())
                        .header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("effectiveUntil", today.toString(), "reason", "Close actual chart period"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.effectiveUntil").value(today.toString()));
        mvc.perform(get("/api/aavin/rate-charts/{uuid}/audit", chart.get("uuid").asText()).header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(post("/api/aavin/rate-charts").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"buyerUuid":"%s","name":"Next actual chart","effectiveFrom":"%s",
                                 "slabs":[{"fatPercentage":4.00,"snfPercentage":8.50,"ratePerLitre":41.00}]}
                                """.formatted(buyerUuid, today.plusDays(1))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.effectiveFrom").value(today.plusDays(1).toString()));

        JsonNode otherFarm = json(mvc.perform(post("/api/farms").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("name", "Other Aavin Farm", "ownerName", "Other Owner"))))
                .andExpect(status().isOk()).andReturn());
        mvc.perform(get("/api/aavin/supplies/{uuid}", supplyUuid).header("Authorization", auth)
                        .header("X-Farm-UUID", otherFarm.get("uuid").asText()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/aavin/rate-charts").header("Authorization", auth)
                        .header("X-Farm-UUID", otherFarm.get("uuid").asText()).param("buyerUuid", buyerUuid))
                .andExpect(status().isNotFound());
    }

    private String login() throws Exception {
        return "Bearer " + json(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"aavin-admin\",\"password\":\"secure-aavin-password-123\"}"))
                .andExpect(status().isOk()).andReturn()).get("token").asText();
    }
    private String body(Object value) throws Exception { return mapper.writeValueAsString(value); }
    private JsonNode json(MvcResult result) throws Exception { return mapper.readTree(result.getResponse().getContentAsString()); }
}
