package co.edu.itp.svu.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.itp.svu.IntegrationTest;
import co.edu.itp.svu.domain.Pqrs;
import co.edu.itp.svu.domain.enumeration.PqrsType;
import co.edu.itp.svu.repository.PqrsRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class PqrsCitizenAccessRecoveryIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MongoTemplate mongo;

    @Autowired
    private PqrsRepository pqrsRepository;

    @Autowired
    private ObjectMapper json;

    private Pqrs record;

    @AfterEach
    void cleanup() {
        if (record != null && record.getId() != null) pqrsRepository.deleteById(record.getId());
    }

    @Test
    void recoveryRequestIsIndistinguishableAndDoesNotRotateCurrentToken() throws Exception {
        record = newRecord("registered@example.invalid");
        String tokenBefore = record.getAccessToken();
        mvc
            .perform(
                post("/api/public/pqrs/access-recovery")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"fileNumber\":\"" + record.getFileNumber() + "\"}")
            )
            .andExpect(status().isAccepted());
        Pqrs afterRequest = pqrsRepository.findById(record.getId()).orElseThrow();
        assertThat(afterRequest.getAccessToken()).isEqualTo(tokenBefore);
        assertThat(afterRequest.getAccessRecoveryHash()).isNotBlank();
        assertThat(afterRequest.getAccessRecoveryExpiresAt()).isAfter(Instant.now().plusSeconds(14 * 60));

        mvc
            .perform(
                post("/api/public/pqrs/access-recovery")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"fileNumber\":\"unknown-synthetic\"}")
            )
            .andExpect(status().isAccepted());
    }

    @Test
    void successfulRecoveryAtomicallyConsumesChallengeAndRotatesOnlyThatCaseToken() throws Exception {
        record = newRecord("registered@example.invalid");
        String previousToken = record.getAccessToken();
        String challenge = "synthetic-one-time-challenge-" + UUID.randomUUID();
        mongo.updateFirst(
            Query.query(Criteria.where("_id").is(record.getId())),
            new Update().set("access_recovery_hash", sha256(challenge)).set("access_recovery_expires_at", Instant.now().plusSeconds(900)),
            Pqrs.class
        );

        mvc
            .perform(
                post("/api/public/pqrs/access-recovery/complete")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsBytes(Map.of("challenge", challenge)))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").value(org.hamcrest.Matchers.notNullValue()));

        Pqrs recovered = pqrsRepository.findById(record.getId()).orElseThrow();
        assertThat(recovered.getAccessToken()).isNotEqualTo(previousToken);
        assertThat(recovered.getAccessRecoveryHash()).isNull();
        assertThat(recovered.getCitizenAccessAudit()).hasSize(1);
        assertThat(recovered.getCitizenAccessAudit().get(0)).containsEntry("operation", "EMAIL_RECOVERY");
        mvc.perform(get("/api/public/pqrs/{token}", previousToken)).andExpect(status().isNotFound());
        mvc.perform(get("/api/public/pqrs/{token}", recovered.getAccessToken())).andExpect(status().isOk());
        mvc
            .perform(
                post("/api/public/pqrs/access-recovery/complete")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsBytes(Map.of("challenge", challenge)))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").value(org.hamcrest.Matchers.nullValue()));
        assertThat(pqrsRepository.findById(record.getId()).orElseThrow().getAccessToken()).isEqualTo(recovered.getAccessToken());
    }

    @Test
    void expiredChallengeAndNoEmailRecoveryRequestDoNotInvalidateHistoricalToken() throws Exception {
        record = newRecord(null);
        String historicalToken = record.getAccessToken();
        String challenge = "synthetic-expired-challenge-" + UUID.randomUUID();
        mongo.updateFirst(
            Query.query(Criteria.where("_id").is(record.getId())),
            new Update().set("access_recovery_hash", sha256(challenge)).set("access_recovery_expires_at", Instant.now().minusSeconds(1)),
            Pqrs.class
        );
        mvc
            .perform(
                post("/api/public/pqrs/access-recovery")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"fileNumber\":\"" + record.getFileNumber() + "\"}")
            )
            .andExpect(status().isAccepted());
        mvc
            .perform(
                post("/api/public/pqrs/access-recovery/complete")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsBytes(Map.of("challenge", challenge)))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").value(org.hamcrest.Matchers.nullValue()));
        assertThat(pqrsRepository.findById(record.getId()).orElseThrow().getAccessToken()).isEqualTo(historicalToken);
    }

    @Test
    void publicDetailDoesNotEchoTokenOrRequesterEmail() throws Exception {
        record = newRecord("private@example.invalid");
        mvc
            .perform(get("/api/public/pqrs/{token}", record.getAccessToken()))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
            .andExpect(jsonPath("$.accessToken").value(org.hamcrest.Matchers.nullValue()))
            .andExpect(jsonPath("$.requesterEmail").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    @WithMockUser(authorities = "ROLE_FRONT_DESK_CS")
    void assistedRecoveryRequiresStaffAttestationAndAuditsTheAtomicRotation() throws Exception {
        record = newRecord(null);
        String previousToken = record.getAccessToken();
        mvc
            .perform(
                post("/api/pqrs/{id}/access-recovery/assisted", record.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"institutionalVerificationCompleted\":true}")
            )
            .andExpect(status().isOk());
        Pqrs recovered = pqrsRepository.findById(record.getId()).orElseThrow();
        assertThat(recovered.getAccessToken()).isNotEqualTo(previousToken);
        assertThat(recovered.getCitizenAccessAudit()).hasSize(1);
        assertThat(recovered.getCitizenAccessAudit().get(0)).containsEntry("operation", "ASSISTED_RECOVERY");
        assertThat(recovered.getCitizenAccessAudit().get(0)).containsEntry("institutionalVerificationCompleted", true);
        assertThat(recovered.getCitizenAccessAudit().get(0)).doesNotContainKey("accessToken");
    }

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void assistedRecoveryRejectsMissingInstitutionalVerification() throws Exception {
        record = newRecord(null);
        String previousToken = record.getAccessToken();
        mvc
            .perform(
                post("/api/pqrs/{id}/access-recovery/assisted", record.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"institutionalVerificationCompleted\":false}")
            )
            .andExpect(status().isBadRequest());
        Pqrs unchanged = pqrsRepository.findById(record.getId()).orElseThrow();
        assertThat(unchanged.getAccessToken()).isEqualTo(previousToken);
        assertThat(unchanged.getCitizenAccessAudit()).isNullOrEmpty();
    }

    @Test
    @WithMockUser(authorities = "ROLE_USER")
    void ordinaryUserCannotPerformAssistedRecovery() throws Exception {
        record = newRecord(null);
        String previousToken = record.getAccessToken();
        mvc
            .perform(
                post("/api/pqrs/{id}/access-recovery/assisted", record.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"institutionalVerificationCompleted\":true}")
            )
            .andExpect(status().isForbidden());
        assertThat(pqrsRepository.findById(record.getId()).orElseThrow().getAccessToken()).isEqualTo(previousToken);
    }

    private Pqrs newRecord(String email) {
        Pqrs value = new Pqrs().type(PqrsType.REQUEST).titulo("Caso sintético de recuperación").estado("PENDIENTE");
        value.setFileNumber("SYN" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        value.setAccessToken(UUID.randomUUID().toString());
        value.setRequesterEmail(email);
        return pqrsRepository.save(value);
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }
}
