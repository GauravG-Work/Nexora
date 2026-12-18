package com.nexora.incidentservice;

import com.nexora.common.SecurityConfig;
import com.nexora.common.ApiErrors;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers=IncidentController.class, properties={
    "nexora.jwt.secret=unit-test-only-secret-with-at-least-32-bytes",
    "nexora.jwt.issuer=nexora-test"
})
@Import({SecurityConfig.class, ApiErrors.class})
class IncidentSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate db;
    private static final String SECRET="unit-test-only-secret-with-at-least-32-bytes";

    String token(String role, String issuer) throws Exception {
        var claims = new JWTClaimsSet.Builder().subject("test-user").issuer(issuer)
            .claim("role",role).issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256),claims);
        jwt.sign(new MACSigner(SECRET.getBytes(StandardCharsets.UTF_8)));
        return "Bearer "+jwt.serialize();
    }
    @Test void rejectsMissingAndWrongIssuer() throws Exception {
        mvc.perform(get("/api/v1/services")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/services").header("Authorization",token("VIEWER","wrong")))
            .andExpect(status().isUnauthorized());
    }
    @Test void enforcesRoleForWrites() throws Exception {
        mvc.perform(post("/api/v1/services").header("Authorization",token("VIEWER","nexora-test"))
            .contentType("application/json").content("{\"name\":\"svc\",\"environment\":\"local\"}"))
            .andExpect(status().isForbidden());
    }
    @Test void validatesInputAndAllowsRead() throws Exception {
        when(db.queryForList(anyString())).thenReturn(List.of());
        mvc.perform(get("/api/v1/services").header("Authorization",token("VIEWER","nexora-test")))
            .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(post("/api/v1/services").header("Authorization",token("OPERATOR","nexora-test"))
            .contentType("application/json").content("{\"name\":\"\",\"environment\":\"local\"}"))
            .andExpect(status().isBadRequest());
    }
}
