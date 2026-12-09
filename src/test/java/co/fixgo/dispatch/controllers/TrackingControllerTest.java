package co.fixgo.dispatch.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.fixgo.dispatch.config.SecurityConfig;
import co.fixgo.dispatch.dto.TrackingViewDTO;
import co.fixgo.dispatch.models.Tracking;
import co.fixgo.dispatch.security.ApiSecurityErrorHandler;
import co.fixgo.dispatch.security.CurrentActor;
import co.fixgo.dispatch.security.JwtCurrentActorProvider;
import co.fixgo.dispatch.services.TrackingService;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Capa HTTP de la posición y el seguimiento.
 */
@WebMvcTest(TrackingController.class)
@Import({SecurityConfig.class, ApiSecurityErrorHandler.class, JwtCurrentActorProvider.class})
class TrackingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TrackingService trackingService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private JwtRequestPostProcessor user(Long userId, String role) {
        return jwt().jwt(token -> token.claim("userId", userId).claim("role", role))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void theProviderPublishesAndClearsItsPosition() throws Exception {
        mockMvc.perform(put("/api/v1/positions/me").with(user(201L, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":2.9273,\"longitude\":-75.2819,\"accuracyMeters\":8}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/positions/me").with(user(201L, "PROVIDER")))
                .andExpect(status().isNoContent());
        verify(trackingService).clearPosition(any(CurrentActor.class));
    }

    @Test
    void anInvalidPositionIsRejected() throws Exception {
        mockMvc.perform(put("/api/v1/positions/me").with(user(201L, "PROVIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":95,\"longitude\":-75.2819}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.latitude").exists())
                .andExpect(jsonPath("$.error.details.accuracyMeters").exists());
    }

    @Test
    void startEndAndViewTheTracking() throws Exception {
        TrackingViewDTO view = new TrackingViewDTO(10L, Tracking.Status.ACTIVE, 201L, new BigDecimal("2.93"),
                new BigDecimal("-75.28"), new BigDecimal("8"), Instant.parse("2026-12-09T15:00:00Z"), false, false,
                360, null, "STRAIGHT_LINE");
        when(trackingService.start(any(), any(CurrentActor.class))).thenReturn(view);
        when(trackingService.view(eq(10L), any(CurrentActor.class))).thenReturn(view);

        mockMvc.perform(post("/api/v1/trackings").with(user(1L, "SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":10,\"providerId\":201,\"clientId\":55,\"latitude\":2.9273,\"longitude\":-75.2819}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        mockMvc.perform(get("/api/v1/trackings/10").with(user(55L, "CLIENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.distanceMeters").value(360))
                .andExpect(jsonPath("$.data.routeSource").value("STRAIGHT_LINE"));
        mockMvc.perform(post("/api/v1/trackings/10/end").with(user(1L, "SERVICE")))
                .andExpect(status().isNoContent());
        verify(trackingService).end(eq(10L), any(CurrentActor.class));
    }
}
