package com.dairyfarm;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.dairyfarm.repository.RefreshSessionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:dfms-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "ADMIN_USERNAME=test-admin",
        "ADMIN_PASSWORD=secure-test-password-123",
        "ADMIN_FARM_NAME=Test Farm",
        "app.upload-dir=target/test-uploads"
})
class PhaseOneApiTest {
    private static final String TEST_JWT_SECRET = java.util.Base64.getEncoder()
            .encodeToString(new java.security.SecureRandom().generateSeed(48));
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private RefreshSessionRepository refreshSessions;
    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("JWT_SECRET", () -> TEST_JWT_SECRET);
    }

    @Test
    void authenticatesManagesAnimalsAndEnforcesFarmIsolation() throws Exception {
        MvcResult login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test-admin\",\"password\":\"secure-test-password-123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty()).andReturn();
        String adminToken = mapper.readTree(login.getResponse().getContentAsString()).get("token").asText();

        JsonNode breedList = mapper.readTree(mvc.perform(get("/api/breeds").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        org.junit.jupiter.api.Assertions.assertEquals(8, breedList.size());
        String breedUuid = breedList.get(0).get("uuid").asText();
        String animalResponse = mvc.perform(post("/api/animals").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tagNumber\":\"TEST-001\",\"name\":\"Daisy\",\"type\":\"COW\",\"gender\":\"FEMALE\",\"breedUuid\":\""
                                + breedUuid + "\",\"purchasePrice\":1250.50}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tagNumber").value("TEST-001"))
                .andExpect(jsonPath("$.purchasePrice").value(1250.50)).andReturn().getResponse().getContentAsString();
        String animalUuid = mapper.readTree(animalResponse).get("uuid").asText();

        String secondFarm = mvc.perform(post("/api/farms").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Second Farm\",\"ownerName\":\"Second Owner\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String secondFarmUuid = mapper.readTree(secondFarm).get("uuid").asText();
        mvc.perform(get("/api/breeds").header("Authorization", bearer(adminToken)).header("X-Farm-UUID", secondFarmUuid))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(8));
        mvc.perform(get("/api/animals/{uuid}", animalUuid).header("Authorization", bearer(adminToken))
                        .header("X-Farm-UUID", secondFarmUuid))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/users").header("Authorization", bearer(adminToken)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"second-manager\",\"password\":\"secure-manager-password\",\"fullName\":\"Manager Two\","
                                + "\"farmUuid\":\"" + secondFarmUuid + "\",\"roles\":[\"MANAGER\"]}"))
                .andExpect(status().isOk());

        String managerLogin = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"second-manager\",\"password\":\"secure-manager-password\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String managerToken = mapper.readTree(managerLogin).get("token").asText();
        mvc.perform(get("/api/animals/{uuid}", animalUuid).header("Authorization", bearer(managerToken)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/dashboard").header("Authorization", bearer(managerToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalAnimals").value(0));

        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream imageBytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", imageBytes);
        MockMultipartFile photo = new MockMultipartFile("file", "animal.png", "image/png", imageBytes.toByteArray());
        String uploadResponse = mvc.perform(multipart("/api/animals/photos").file(photo)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.url").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String photoUrl = mapper.readTree(uploadResponse).get("url").asText();
        mvc.perform(get(photoUrl).header("Authorization", bearer(adminToken))).andExpect(status().isOk());
        mvc.perform(patch("/api/milk/animals/{uuid}/lactation", animalUuid)
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lactating\":true}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/milk/production").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"animalUuid\":\"" + animalUuid + "\",\"productionDate\":\""
                                + java.time.LocalDate.now() + "\","
                                + "\"session\":\"MORNING\",\"quantity\":18.50,\"notes\":\"Profile test production\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/animals/{uuid}/performance", animalUuid).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cow.uuid").value(animalUuid))
                .andExpect(jsonPath("$.totalRecordedMilk").value(18.50))
                .andExpect(jsonPath("$.averageDailyMilk").value(18.50))
                .andExpect(jsonPath("$.peakDailyMilk").value(18.50))
                .andExpect(jsonPath("$.calvingCount").value(0))
                .andExpect(jsonPath("$.milkQualityStatus").value("Milk quality not recorded in the existing cow/yield entities"));
        mvc.perform(get("/api/animals/{uuid}/report.pdf", animalUuid).header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType(MediaType.APPLICATION_PDF));
        mvc.perform(post("/api/auth/logout").header("Authorization", bearer(adminToken))).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(adminToken))).andExpect(status().isUnauthorized());
    }

    @Test
    void rotatesDeviceRefreshTokensAndRevokesOnlyTheCurrentSession() throws Exception {
        String loginBody = "{\"username\":\"test-admin\",\"password\":\"secure-test-password-123\"}";
        JsonNode mobileOne = mapper.readTree(mvc.perform(post("/api/auth/login")
                        .header("X-Client-Type", "mobile").contentType(MediaType.APPLICATION_JSON).content(loginBody))
                .andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString());
        JsonNode mobileTwo = mapper.readTree(mvc.perform(post("/api/auth/login")
                        .header("X-Client-Type", "mobile").contentType(MediaType.APPLICATION_JSON).content(loginBody))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String firstAccess = mobileOne.get("token").asText();
        String firstRefresh = mobileOne.get("refreshToken").asText();
        String secondAccess = mobileTwo.get("token").asText();
        String secondRefresh = mobileTwo.get("refreshToken").asText();

        java.time.Instant refreshExpiry = java.time.Instant.parse(mobileOne.get("refreshExpiresAt").asText());
        org.junit.jupiter.api.Assertions.assertTrue(refreshExpiry.isAfter(java.time.Instant.now().plus(java.time.Duration.ofDays(179))));
        org.junit.jupiter.api.Assertions.assertTrue(refreshExpiry.isBefore(java.time.Instant.now().plus(java.time.Duration.ofDays(181))));
        JsonNode accessClaims = mapper.readTree(java.util.Base64.getUrlDecoder()
                .decode(firstAccess.split("\\.")[1]));
        org.junit.jupiter.api.Assertions.assertTrue(accessClaims.get("exp").asLong()
                - accessClaims.get("iat").asLong() <= java.time.Duration.ofMinutes(30).toSeconds());
        org.junit.jupiter.api.Assertions.assertTrue(refreshSessions.findAll().stream()
                .noneMatch(session -> session.getTokenHash().equals(firstRefresh)
                        || session.getTokenHash().equals(secondRefresh)));

        JsonNode rotated = mapper.readTree(mvc.perform(post("/api/auth/refresh")
                        .header("X-Client-Type", "mobile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + firstRefresh + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString());
        String rotatedAccess = rotated.get("token").asText();
        String rotatedRefresh = rotated.get("refreshToken").asText();
        org.junit.jupiter.api.Assertions.assertNotEquals(firstRefresh, rotatedRefresh);
        mvc.perform(post("/api/auth/refresh").header("X-Client-Type", "mobile")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + firstRefresh + "\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/auth/me").header("Authorization", bearer(firstAccess)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").header("Authorization", bearer(rotatedAccess)))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/refresh").header("X-Client-Type", "mobile")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + rotatedRefresh + "\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(rotatedAccess)))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(secondAccess)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/refresh").header("X-Client-Type", "mobile")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + secondRefresh + "\"}"))
                .andExpect(status().isOk());

        MvcResult webLogin = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(loginBody))
                .andExpect(status().isOk()).andReturn();
        String cookie = webLogin.getResponse().getHeader("Set-Cookie");
        org.junit.jupiter.api.Assertions.assertTrue(cookie.contains("HttpOnly"));
        org.junit.jupiter.api.Assertions.assertTrue(cookie.contains("SameSite=Lax"));
        jakarta.servlet.http.Cookie requestCookie = new jakarta.servlet.http.Cookie(
                "raxvora_refresh", cookie.substring("raxvora_refresh=".length(), cookie.indexOf(';')));
        mvc.perform(post("/api/auth/refresh").cookie(requestCookie).header("X-Client-Type", "web")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").doesNotExist());
    }

    private static String bearer(String token) { return "Bearer " + token; }
}
