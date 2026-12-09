package co.fixgo.dispatch.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.fixgo.dispatch.config.SecurityConfig;
import co.fixgo.dispatch.dto.AuditEntryDTO;
import co.fixgo.dispatch.models.AuditEntry;
import co.fixgo.dispatch.security.ActorRole;
import co.fixgo.dispatch.security.ApiSecurityErrorHandler;
import co.fixgo.dispatch.security.CurrentActor;
import co.fixgo.dispatch.security.JwtCurrentActorProvider;
import co.fixgo.dispatch.services.AuditService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Capa HTTP de la auditoría.
 */
@WebMvcTest(AuditController.class)
@Import({SecurityConfig.class, ApiSecurityErrorHandler.class, JwtCurrentActorProvider.class})
class AuditControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuditService auditService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void theAdminSearchesTheAudit() throws Exception {
        when(auditService.search(eq(LocalDate.parse("2026-12-01")), isNull(), isNull(), eq("REQUEST_CREATED"), isNull(),
                anyInt(), any(CurrentActor.class))).thenReturn(List.of(new AuditEntryDTO(1L, "dispatch-matchmaking", 55L,
                ActorRole.CLIENT, "REQUEST_CREATED", "requests", 10L, AuditEntry.Result.SUCCESS, null, "127.0.0.1",
                Instant.parse("2026-12-09T15:00:00Z"))));

        mockMvc.perform(get("/api/v1/audit").param("from", "2026-12-01").param("action", "REQUEST_CREATED")
                        .with(jwt().jwt(t -> t.claim("userId", 1L).claim("role", "ADMIN"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].service").value("dispatch-matchmaking"))
                .andExpect(jsonPath("$.data[0].result").value("SUCCESS"));
    }

    @Test
    void theAuditNeedsAToken() throws Exception {
        mockMvc.perform(get("/api/v1/audit")).andExpect(status().isUnauthorized());
    }
}
