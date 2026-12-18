package com.nexora.remediationservice;

import com.nexora.common.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers=RemediationReadController.class, properties={
    "nexora.jwt.secret=unit-test-only-secret-with-at-least-32-bytes",
    "nexora.jwt.issuer=nexora-test"
})
@Import(SecurityConfig.class)
class AccessTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate db;
    @Test void requiresAuthentication() throws Exception {
        mvc.perform(get("/api/v1/incidents/00000000-0000-0000-0000-000000000001/recommendations")).andExpect(status().isUnauthorized());
    }
    @Test @WithMockUser(roles="VIEWER") void permitsRead() throws Exception {
        mvc.perform(get("/api/v1/incidents/00000000-0000-0000-0000-000000000001/recommendations")).andExpect(status().isOk());
    }
    @Test @WithMockUser(roles="UNKNOWN") void rejectsUnknownRole() throws Exception {
        mvc.perform(get("/api/v1/incidents/00000000-0000-0000-0000-000000000001/recommendations")).andExpect(status().isForbidden());
    }
}

