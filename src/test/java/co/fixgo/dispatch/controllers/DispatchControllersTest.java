package co.fixgo.dispatch.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.fixgo.dispatch.config.SecurityConfig;
import co.fixgo.dispatch.dto.MatchingResponseDTO;
import co.fixgo.dispatch.dto.OfferResponseDTO;
import co.fixgo.dispatch.exceptions.BusinessRuleException;
import co.fixgo.dispatch.models.MatchingStatus;
import co.fixgo.dispatch.models.OfferStatus;
import co.fixgo.dispatch.security.ApiSecurityErrorHandler;
import co.fixgo.dispatch.security.CurrentActor;
import co.fixgo.dispatch.security.JwtCurrentActorProvider;
import co.fixgo.dispatch.services.MatchingService;
import co.fixgo.dispatch.services.MatchingService.StartResult;
import co.fixgo.dispatch.services.OfferService;
import java.time.Instant;
import java.util.List;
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
 * Capa HTTP de dispatch: rutas, validación del cuerpo, códigos de respuesta y wrapper ApiResponse.
 */
@WebMvcTest({MatchingController.class, OfferController.class})
@Import({SecurityConfig.class, ApiSecurityErrorHandler.class, JwtCurrentActorProvider.class})
class DispatchControllersTest {

    private static final Instant NOW = Instant.parse("2026-12-06T15:00:00Z");
    private static final String BODY = """
            {"requestId": 10, "serviceTypeId": 7, "zoneId": 3, "latitude": 2.9273, "longitude": -75.2819}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MatchingService matchingService;

    @MockitoBean
    private OfferService offerService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private JwtRequestPostProcessor user(Long userId, String role) {
        return jwt().jwt(token -> token.claim("userId", userId).claim("role", role))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private MatchingResponseDTO matching() {
        return new MatchingResponseDTO(1L, 10L, MatchingStatus.SEARCHING, 0, NOW, NOW, null, null, null);
    }

    private OfferResponseDTO offer(OfferStatus status) {
        return new OfferResponseDTO(5L, 10L, 101L, 1, 360, NOW, NOW.plusSeconds(60), status, null);
    }

    @Test
    void startingAMatchingAnswers202WithLocation() throws Exception {
        when(matchingService.start(any(), any(CurrentActor.class))).thenReturn(new StartResult(matching(), true));

        mockMvc.perform(post("/api/v1/matchings").with(user(1L, "SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "http://localhost/api/v1/matchings/10"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("SEARCHING"));
    }

    @Test
    void startingTwiceAnswers200() throws Exception {
        when(matchingService.start(any(), any(CurrentActor.class))).thenReturn(new StartResult(matching(), false));

        mockMvc.perform(post("/api/v1/matchings").with(user(1L, "SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requestId").value(10));
    }

    @Test
    void invalidCoordinatesAreRejected() throws Exception {
        mockMvc.perform(post("/api/v1/matchings").with(user(1L, "SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\": 10, \"serviceTypeId\": 7, \"zoneId\": 3, \"latitude\": 95, \"longitude\": -75.2}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.latitude").exists());
    }

    @Test
    void endpointsRequireAToken() throws Exception {
        mockMvc.perform(get("/api/v1/offers/mine"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void readingAndWithdrawingAMatching() throws Exception {
        when(matchingService.findByRequest(eq(10L), any(CurrentActor.class))).thenReturn(matching());

        mockMvc.perform(get("/api/v1/matchings/10").with(user(2L, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentBatch").value(0));

        mockMvc.perform(post("/api/v1/matchings/10/withdraw").with(user(1L, "SERVICE")))
                .andExpect(status().isNoContent());
        verify(matchingService).withdraw(eq(10L), any(CurrentActor.class));
    }

    @Test
    void providersListAcceptAndRejectOffers() throws Exception {
        when(offerService.findMine(any(CurrentActor.class))).thenReturn(List.of(offer(OfferStatus.OFFERED)));
        when(offerService.accept(eq(5L), any(CurrentActor.class))).thenReturn(offer(OfferStatus.ACCEPTED));
        when(offerService.reject(eq(6L), any(CurrentActor.class))).thenReturn(offer(OfferStatus.REJECTED));

        mockMvc.perform(get("/api/v1/offers/mine").with(user(101L, "PROVIDER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].batchExpiresAt").value("2026-12-06T15:01:00Z"));
        mockMvc.perform(post("/api/v1/offers/5/accept").with(user(101L, "PROVIDER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"));
        mockMvc.perform(post("/api/v1/offers/6/reject").with(user(101L, "PROVIDER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));
    }

    @Test
    void acceptingLateAnswers409() throws Exception {
        when(offerService.accept(eq(5L), any(CurrentActor.class)))
                .thenThrow(new BusinessRuleException("OFFER_NOT_OPEN", "Esta oferta ya no está disponible."));

        mockMvc.perform(post("/api/v1/offers/5/accept").with(user(101L, "PROVIDER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("OFFER_NOT_OPEN"));
    }
}
