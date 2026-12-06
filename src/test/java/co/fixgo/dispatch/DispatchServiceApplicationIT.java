package co.fixgo.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.fixgo.dispatch.models.OfferStatus;
import co.fixgo.dispatch.repositories.MatchingRepository;
import co.fixgo.dispatch.repositories.OfferRepository;
import co.fixgo.dispatch.services.MatchingService;
import co.fixgo.dispatch.support.MySqlContainerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Arranca la aplicación completa contra MySQL real y recorre el flujo de una urgencia: emparejar, enviar la
 * primera tanda (con el directorio simulado de Neiva), aceptar y ver que el segundo en aceptar pierde.
 * El temporizador se apaga para mover las tandas a mano.
 */
@SpringBootTest(properties = "fixgo.dispatch.scheduler.enabled=false")
@AutoConfigureMockMvc
@Import(MySqlContainerConfig.class)
class DispatchServiceApplicationIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MatchingService matchingService;

    @Autowired
    private MatchingRepository matchings;

    @Autowired
    private OfferRepository offers;

    private JwtRequestPostProcessor user(Long userId, String role) {
        return jwt().jwt(token -> token.claim("userId", userId).claim("role", role))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void healthAndOpenApiArePublic() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/offers/mine")).andExpect(status().isUnauthorized());
    }

    @Test
    void anUrgencyIsOfferedAndTheFirstToAcceptWins() throws Exception {
        mockMvc.perform(post("/api/v1/matchings").with(user(1L, "SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\": 500, \"serviceTypeId\": 7, \"zoneId\": 3, "
                                + "\"latitude\": 2.9273, \"longitude\": -75.2819}"))
                .andExpect(status().isAccepted());

        Long matchingId = matchings.findByRequestId(500L).orElseThrow().getId();
        assertThat(matchingService.findDueMatchingIds()).contains(matchingId);
        matchingService.processDue(matchingId);

        // Directorio simulado: 8 candidatos, uno aproximado y uno a ~19 km; salen los 5 más cercanos
        assertThat(offers.findProviderIdsByMatchingId(matchingId)).containsExactlyInAnyOrder(101L, 102L, 103L, 104L, 105L);

        String mine = mockMvc.perform(get("/api/v1/offers/mine").with(user(103L, "PROVIDER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        Long offerOf103 = Long.valueOf(mine.replaceAll("(?s).*\"id\":(\\d+).*", "$1"));
        Long offerOf101 = offers.findByProviderIdAndStatusOrderBySentAtDesc(101L, OfferStatus.OFFERED).get(0).getId();

        mockMvc.perform(post("/api/v1/offers/" + offerOf103 + "/accept").with(user(103L, "PROVIDER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"));

        mockMvc.perform(post("/api/v1/offers/" + offerOf101 + "/accept").with(user(101L, "PROVIDER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("OFFER_NOT_OPEN"));

        mockMvc.perform(get("/api/v1/matchings/500").with(user(1L, "SERVICE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.data.assignedProviderId").value(103));
        assertThat(offers.countByMatchingIdAndStatus(matchingId, OfferStatus.WITHDRAWN)).isEqualTo(4);

        // Cancelar después de asignar no cambia nada
        mockMvc.perform(post("/api/v1/matchings/500/withdraw").with(user(1L, "SERVICE")))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/matchings/500").with(user(1L, "SERVICE")))
                .andExpect(jsonPath("$.data.status").value("ASSIGNED"));
    }
}
