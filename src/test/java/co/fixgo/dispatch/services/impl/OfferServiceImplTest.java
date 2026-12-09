package co.fixgo.dispatch.services.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import co.fixgo.dispatch.clients.WorkOrderClient;
import co.fixgo.dispatch.dto.OfferResponseDTO;
import co.fixgo.dispatch.exceptions.BusinessRuleException;
import co.fixgo.dispatch.exceptions.DependencyUnavailableException;
import co.fixgo.dispatch.exceptions.ForbiddenOperationException;
import co.fixgo.dispatch.exceptions.ResourceNotFoundException;
import co.fixgo.dispatch.mappers.DispatchMapper;
import co.fixgo.dispatch.models.Matching;
import co.fixgo.dispatch.models.MatchingStatus;
import co.fixgo.dispatch.models.Offer;
import co.fixgo.dispatch.models.OfferStatus;
import co.fixgo.dispatch.repositories.MatchingRepository;
import co.fixgo.dispatch.repositories.OfferRepository;
import co.fixgo.dispatch.security.ActorRole;
import co.fixgo.dispatch.security.CurrentActor;
import co.fixgo.dispatch.services.AuditService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Respuesta de los profesionales a las ofertas (RF3.5).
 */
@ExtendWith(MockitoExtension.class)
class OfferServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-06T15:00:00Z");
    private static final CurrentActor PROVIDER = new CurrentActor(101L, ActorRole.PROVIDER);
    private static final CurrentActor OTHER_PROVIDER = new CurrentActor(102L, ActorRole.PROVIDER);
    private static final CurrentActor CLIENT = new CurrentActor(55L, ActorRole.CLIENT);

    @Mock
    private MatchingRepository matchings;
    @Mock
    private OfferRepository offers;
    @Mock
    private WorkOrderClient workOrderClient;
    @Mock
    private AuditService audit;

    private OfferServiceImpl service;
    private Matching matching;
    private Offer offer;

    @BeforeEach
    void setUp() {
        service = new OfferServiceImpl(matchings, offers, workOrderClient, new DispatchMapper(), audit,
                Clock.fixed(NOW, ZoneOffset.UTC));
        matching = new Matching(10L, 7L, 3L, new BigDecimal("2.9273"), new BigDecimal("-75.2819"), NOW);
        matching.setId(1L);
        matching.startNextBatch(NOW.plusSeconds(60));
        offer = new Offer(matching, 101L, 1, 360, NOW, NOW.plusSeconds(60));
        offer.setId(5L);
    }

    private void offerExists() {
        when(offers.findMatchingIdById(5L)).thenReturn(Optional.of(1L));
        when(matchings.lockById(1L)).thenReturn(Optional.of(matching));
        when(offers.findById(5L)).thenReturn(Optional.of(offer));
    }

    @Test
    void providersSeeTheirOpenOffers() {
        when(offers.findByProviderIdAndStatusOrderBySentAtDesc(101L, OfferStatus.OFFERED)).thenReturn(List.of(offer));

        List<OfferResponseDTO> mine = service.findMine(PROVIDER);

        assertThat(mine).singleElement().satisfies(dto -> {
            assertThat(dto.id()).isEqualTo(5L);
            assertThat(dto.batchExpiresAt()).isEqualTo(NOW.plusSeconds(60));
            assertThat(dto.distanceMeters()).isEqualTo(360);
        });
        assertThatThrownBy(() -> service.findMine(CLIENT)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void theFirstToAcceptIsAssignedAndTheOthersLoseTheOffer() {
        offerExists();

        OfferResponseDTO dto = service.accept(5L, PROVIDER);

        assertThat(dto.status()).isEqualTo(OfferStatus.ACCEPTED);
        assertThat(dto.respondedAt()).isEqualTo(NOW);
        assertThat(matching.getStatus()).isEqualTo(MatchingStatus.ASSIGNED);
        assertThat(matching.getAssignedProviderId()).isEqualTo(101L);
        verify(workOrderClient).assignProvider(10L, 101L);
        verify(offers).withdrawOpen(1L, 5L);
        verify(audit).record(PROVIDER, "OFFER_ACCEPTED", "offers", 10L, "oferta 5");
    }

    @Test
    void anUnansweredUrgencyCanStillBeAccepted() {
        matching.markUnanswered(NOW);
        offerExists();

        service.accept(5L, PROVIDER);

        assertThat(matching.getStatus()).isEqualTo(MatchingStatus.ASSIGNED);
    }

    @Test
    void acceptingSomeoneElsesOfferIsForbidden() {
        offerExists();

        assertThatThrownBy(() -> service.accept(5L, OTHER_PROVIDER)).isInstanceOf(ForbiddenOperationException.class);
        verifyNoInteractions(workOrderClient);
    }

    @Test
    void acceptingAClosedOfferFails() {
        offer.setStatus(OfferStatus.WITHDRAWN);
        offerExists();

        assertThatThrownBy(() -> service.accept(5L, PROVIDER))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code").isEqualTo("OFFER_NOT_OPEN");
    }

    @Test
    void acceptingWhenTheUrgencyIsNoLongerAvailableFails() {
        matching.withdraw(NOW);
        offerExists();

        assertThatThrownBy(() -> service.accept(5L, PROVIDER)).isInstanceOf(BusinessRuleException.class);
        verifyNoInteractions(workOrderClient);
    }

    @Test
    void ifWorkOrderServiceIsDownNothingChanges() {
        offerExists();
        doThrow(new DependencyUnavailableException("work-order-service", "sin respuesta"))
                .when(workOrderClient).assignProvider(10L, 101L);

        assertThatThrownBy(() -> service.accept(5L, PROVIDER)).isInstanceOf(DependencyUnavailableException.class);
        assertThat(offer.getStatus()).isEqualTo(OfferStatus.OFFERED);
        assertThat(matching.getStatus()).isEqualTo(MatchingStatus.SEARCHING);
        verify(offers, never()).withdrawOpen(any(), any());
    }

    @Test
    void missingOffersOrMatchingsAreNotFound() {
        when(offers.findMatchingIdById(9L)).thenReturn(Optional.empty());
        when(offers.findMatchingIdById(8L)).thenReturn(Optional.of(2L));
        when(matchings.lockById(2L)).thenReturn(Optional.empty());
        when(offers.findMatchingIdById(7L)).thenReturn(Optional.of(1L));
        when(matchings.lockById(1L)).thenReturn(Optional.of(matching));
        when(offers.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.accept(9L, PROVIDER)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.accept(8L, PROVIDER)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.reject(7L, PROVIDER)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void onlyProvidersRespond() {
        assertThatThrownBy(() -> service.accept(5L, CLIENT)).isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service.reject(5L, CLIENT)).isInstanceOf(ForbiddenOperationException.class);
        verifyNoInteractions(offers, matchings);
    }

    @Test
    void whenEveryoneRejectsTheNextBatchGoesOutRightAway() {
        offerExists();
        when(offers.countByMatchingIdAndStatus(1L, OfferStatus.OFFERED)).thenReturn(0L);

        OfferResponseDTO dto = service.reject(5L, PROVIDER);

        assertThat(dto.status()).isEqualTo(OfferStatus.REJECTED);
        assertThat(matching.getNextBatchAt()).isEqualTo(NOW);
        verify(matchings).saveAndFlush(matching);
    }

    @Test
    void rejectingWhileOthersStillHaveItKeepsTheTimer() {
        offerExists();
        when(offers.countByMatchingIdAndStatus(1L, OfferStatus.OFFERED)).thenReturn(3L);

        service.reject(5L, PROVIDER);

        assertThat(matching.getNextBatchAt()).isEqualTo(NOW.plusSeconds(60));
        verify(matchings, never()).saveAndFlush(any());
    }

    @Test
    void rejectingOnAClosedMatchingDoesNotMoveTheTimer() {
        matching.withdraw(NOW);
        offerExists();

        service.reject(5L, PROVIDER);

        assertThat(matching.getNextBatchAt()).isNull();
        verify(offers, never()).countByMatchingIdAndStatus(any(), any());
    }
}
