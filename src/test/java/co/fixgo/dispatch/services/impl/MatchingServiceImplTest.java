package co.fixgo.dispatch.services.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

import co.fixgo.dispatch.clients.NotificationClient;
import co.fixgo.dispatch.clients.ProviderCandidate;
import co.fixgo.dispatch.clients.ProviderDirectory;
import co.fixgo.dispatch.clients.WorkOrderClient;
import co.fixgo.dispatch.clients.ZoneResolver;
import co.fixgo.dispatch.exceptions.ZoneNotResolvedException;
import co.fixgo.dispatch.config.DispatchProperties;
import co.fixgo.dispatch.dto.StartMatchingDTO;
import co.fixgo.dispatch.exceptions.DependencyUnavailableException;
import co.fixgo.dispatch.exceptions.ForbiddenOperationException;
import co.fixgo.dispatch.exceptions.ResourceNotFoundException;
import co.fixgo.dispatch.mappers.DispatchMapper;
import co.fixgo.dispatch.models.Matching;
import co.fixgo.dispatch.models.MatchingStatus;
import co.fixgo.dispatch.models.Offer;
import co.fixgo.dispatch.models.OfferStatus;
import co.fixgo.dispatch.policies.CandidatePolicy;
import co.fixgo.dispatch.repositories.MatchingRepository;
import co.fixgo.dispatch.repositories.OfferRepository;
import co.fixgo.dispatch.security.ActorRole;
import co.fixgo.dispatch.security.CurrentActor;
import co.fixgo.dispatch.services.AuditService;
import co.fixgo.dispatch.services.MatchingService.StartResult;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Reglas del emparejamiento (RF3.5, RF3.6) con repositorios y clientes simulados.
 */
@ExtendWith(MockitoExtension.class)
class MatchingServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-06T15:00:00Z");
    private static final CurrentActor SERVICE = new CurrentActor(1L, ActorRole.SERVICE);
    private static final CurrentActor ADMIN = new CurrentActor(2L, ActorRole.ADMIN);
    private static final CurrentActor PROVIDER = new CurrentActor(101L, ActorRole.PROVIDER);

    @Mock
    private MatchingRepository matchings;
    @Mock
    private OfferRepository offers;
    @Mock
    private ProviderDirectory providerDirectory;
    @Mock
    private NotificationClient notificationClient;
    @Mock
    private WorkOrderClient workOrderClient;
    @Mock
    private ZoneResolver zoneResolver;
    @Mock
    private AuditService audit;

    private MatchingServiceImpl service;

    @BeforeEach
    void setUp() {
        DispatchProperties properties = DispatchProperties.defaults();
        service = new MatchingServiceImpl(matchings, offers, providerDirectory, notificationClient, workOrderClient, zoneResolver,
                new CandidatePolicy(properties), properties, new DispatchMapper(), audit,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Matching matching(Instant startedAt) {
        Matching m = new Matching(10L, 7L, 3L, new BigDecimal("2.927300"), new BigDecimal("-75.281900"), startedAt);
        m.setId(1L);
        return m;
    }

    private StartMatchingDTO dto() {
        return new StartMatchingDTO(10L, 7L, 3L, new BigDecimal("2.927300"), new BigDecimal("-75.281900"));
    }

    private List<ProviderCandidate> sixNearby() {
        return List.of(
                new ProviderCandidate(101L, 2.9300, -75.2800, 8),
                new ProviderCandidate(102L, 2.9350, -75.2900, 8),
                new ProviderCandidate(103L, 2.9200, -75.2700, 8),
                new ProviderCandidate(104L, 2.9500, -75.3000, 8),
                new ProviderCandidate(105L, 2.9000, -75.2600, 8),
                new ProviderCandidate(106L, 2.9700, -75.3100, 8));
    }

    // ---------- start ----------

    @Test
    void startCreatesASearchingMatchingDueNow() {
        when(matchings.findByRequestId(10L)).thenReturn(Optional.empty());
        when(matchings.saveAndFlush(any(Matching.class))).thenAnswer(inv -> {
            Matching m = inv.getArgument(0);
            m.setId(1L);
            return m;
        });

        StartResult result = service.start(dto(), SERVICE);

        assertThat(result.created()).isTrue();
        assertThat(result.matching().status()).isEqualTo(MatchingStatus.SEARCHING);
        assertThat(result.matching().nextBatchAt()).isEqualTo(NOW);
        assertThat(result.matching().requestId()).isEqualTo(10L);
    }

    @Test
    void withoutAZoneDispatchResolvesItFromThePoint() {
        StartMatchingDTO noZone = new StartMatchingDTO(10L, 7L, null, new BigDecimal("2.927300"), new BigDecimal("-75.281900"));
        when(matchings.findByRequestId(10L)).thenReturn(Optional.empty());
        when(zoneResolver.resolveZone(noZone.latitude(), noZone.longitude())).thenReturn(Optional.of(4L));
        when(matchings.saveAndFlush(any(Matching.class))).thenAnswer(inv -> inv.getArgument(0));

        service.start(noZone, SERVICE);

        org.mockito.ArgumentCaptor<Matching> captor = org.mockito.ArgumentCaptor.forClass(Matching.class);
        verify(matchings).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getZoneId()).isEqualTo(4L);
    }

    @Test
    void anUnresolvedZoneAsksTheClientForIt() {
        StartMatchingDTO noZone = new StartMatchingDTO(10L, 7L, null, new BigDecimal("2.927300"), new BigDecimal("-75.281900"));
        when(matchings.findByRequestId(10L)).thenReturn(Optional.empty());
        when(zoneResolver.resolveZone(noZone.latitude(), noZone.longitude()))
                .thenReturn(Optional.empty())
                .thenThrow(new DependencyUnavailableException("google-maps", "sin respuesta"));

        assertThatThrownBy(() -> service.start(noZone, SERVICE))
                .isInstanceOfSatisfying(ZoneNotResolvedException.class,
                        e -> assertThat(e.getCode()).isEqualTo("ZONE_NOT_RESOLVED"));
        assertThatThrownBy(() -> service.start(noZone, SERVICE)).isInstanceOf(ZoneNotResolvedException.class);
        verify(matchings, never()).saveAndFlush(any());
    }

    @Test
    void startIsIdempotent() {
        when(matchings.findByRequestId(10L)).thenReturn(Optional.of(matching(NOW)));

        StartResult result = service.start(dto(), SERVICE);

        assertThat(result.created()).isFalse();
        verify(matchings, never()).saveAndFlush(any());
    }

    @Test
    void onlyServicesStartAMatching() {
        assertThatThrownBy(() -> service.start(dto(), PROVIDER)).isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service.start(dto(), ADMIN)).isInstanceOf(ForbiddenOperationException.class);
        verifyNoInteractions(matchings);
    }

    // ---------- findByRequest ----------

    @Test
    void adminAndServicesCanReadAMatching() {
        when(matchings.findByRequestId(10L)).thenReturn(Optional.of(matching(NOW)));

        assertThat(service.findByRequest(10L, ADMIN).requestId()).isEqualTo(10L);
        assertThat(service.findByRequest(10L, SERVICE).id()).isEqualTo(1L);
    }

    @Test
    void readingAMissingMatchingFails() {
        when(matchings.findByRequestId(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findByRequest(99L, SERVICE)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.findByRequest(10L, PROVIDER)).isInstanceOf(ForbiddenOperationException.class);
    }

    // ---------- withdraw ----------

    @Test
    void withdrawClosesAndWithdrawsOpenOffers() {
        Matching m = matching(NOW);
        when(matchings.lockByRequestId(10L)).thenReturn(Optional.of(m));

        service.withdraw(10L, SERVICE);

        assertThat(m.getStatus()).isEqualTo(MatchingStatus.WITHDRAWN);
        verify(offers).withdrawOpen(1L, null);
    }

    @Test
    void withdrawIsANoOpWhenClosedOrMissing() {
        Matching assigned = matching(NOW);
        assigned.assign(101L, NOW);
        when(matchings.lockByRequestId(10L)).thenReturn(Optional.of(assigned));
        when(matchings.lockByRequestId(11L)).thenReturn(Optional.empty());

        service.withdraw(10L, SERVICE);
        service.withdraw(11L, SERVICE);

        assertThat(assigned.getStatus()).isEqualTo(MatchingStatus.ASSIGNED);
        verifyNoInteractions(offers);
        assertThatThrownBy(() -> service.withdraw(10L, PROVIDER)).isInstanceOf(ForbiddenOperationException.class);
    }

    // ---------- temporizador ----------

    @Test
    void dueIdsUseTheConfiguredLimits() {
        when(matchings.findDueIds(NOW, NOW.minus(Duration.ofMinutes(10)), NOW.minus(Duration.ofMinutes(60))))
                .thenReturn(List.of(1L, 2L));

        assertThat(service.findDueMatchingIds()).containsExactly(1L, 2L);
    }

    @Test
    void skipsAMatchingLockedByAnotherInstanceOrClosed() {
        Matching closed = matching(NOW);
        closed.withdraw(NOW);
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.empty());
        when(matchings.lockForProcessing(2L)).thenReturn(Optional.of(closed));

        service.processDue(1L);
        service.processDue(2L);

        verifyNoInteractions(providerDirectory, offers, notificationClient, workOrderClient);
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendsTheFirstBatchToTheFiveNearest() {
        Matching m = matching(NOW);
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.of(m));
        when(providerDirectory.findAvailableProviders(7L, 3L)).thenReturn(sixNearby());
        when(offers.findProviderIdsByMatchingId(1L)).thenReturn(Set.of());

        service.processDue(1L);

        ArgumentCaptor<List<Offer>> saved = ArgumentCaptor.forClass(List.class);
        verify(offers).saveAll(saved.capture());
        assertThat(saved.getValue()).hasSize(5)
                .allSatisfy(o -> {
                    assertThat(o.getBatchNumber()).isEqualTo(1);
                    assertThat(o.getBatchExpiresAt()).isEqualTo(NOW.plusSeconds(60));
                    assertThat(o.getStatus()).isEqualTo(OfferStatus.OFFERED);
                })
                .extracting(Offer::getProviderId).doesNotContain(106L);
        verify(notificationClient).notifyUrgentOffer(m, List.of(101L, 102L, 103L, 104L, 105L));
        verify(audit).record(MatchingServiceImpl.SYSTEM, "BATCH_SENT", "matchings", 10L, "tanda 1: 5 profesionales");
        assertThat(m.getCurrentBatch()).isEqualTo(1);
        assertThat(m.getNextBatchAt()).isEqualTo(NOW.plusSeconds(60));
        verify(matchings).saveAndFlush(m);
    }

    @Test
    void theNextBatchSkipsWhoAlreadyReceivedIt() {
        Matching m = matching(NOW.minusSeconds(60));
        m.startNextBatch(NOW);
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.of(m));
        when(providerDirectory.findAvailableProviders(7L, 3L)).thenReturn(sixNearby());
        when(offers.findProviderIdsByMatchingId(1L)).thenReturn(Set.of(101L, 102L, 103L, 104L, 105L));

        service.processDue(1L);

        verify(notificationClient).notifyUrgentOffer(m, List.of(106L));
        assertThat(m.getCurrentBatch()).isEqualTo(2);
    }

    @Test
    void withoutCandidatesTheClientIsWarnedRightAway() {
        Matching m = matching(NOW);
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.of(m));
        when(providerDirectory.findAvailableProviders(7L, 3L)).thenReturn(List.of());
        when(offers.findProviderIdsByMatchingId(1L)).thenReturn(Set.of());
        when(offers.countByMatchingIdAndStatus(1L, OfferStatus.OFFERED)).thenReturn(0L);

        service.processDue(1L);

        verify(workOrderClient).notifyUnanswered(10L);
        assertThat(m.getStatus()).isEqualTo(MatchingStatus.UNANSWERED);
        assertThat(m.getUnansweredAt()).isEqualTo(NOW);
        assertThat(m.getNextBatchAt()).isEqualTo(NOW.plusSeconds(60));
        verify(offers, never()).saveAll(anyList());
    }

    @Test
    void ifProviderServiceIsDownItCountsAsNoCandidates() {
        Matching m = matching(NOW);
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.of(m));
        when(providerDirectory.findAvailableProviders(7L, 3L))
                .thenThrow(new DependencyUnavailableException("provider-service", "sin respuesta"));
        when(offers.findProviderIdsByMatchingId(1L)).thenReturn(Set.of());
        when(offers.countByMatchingIdAndStatus(1L, OfferStatus.OFFERED)).thenReturn(0L);

        service.processDue(1L);

        assertThat(m.getStatus()).isEqualTo(MatchingStatus.UNANSWERED);
    }

    @Test
    void anEmptyBatchWithOpenOffersKeepsWaiting() {
        Matching m = matching(NOW.minusSeconds(60));
        m.startNextBatch(NOW);
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.of(m));
        when(providerDirectory.findAvailableProviders(7L, 3L)).thenReturn(List.of());
        when(offers.findProviderIdsByMatchingId(1L)).thenReturn(Set.of(101L));
        when(offers.countByMatchingIdAndStatus(1L, OfferStatus.OFFERED)).thenReturn(1L);

        service.processDue(1L);

        assertThat(m.getStatus()).isEqualTo(MatchingStatus.SEARCHING);
        assertThat(m.getNextBatchAt()).isEqualTo(NOW.plusSeconds(60));
        verifyNoInteractions(workOrderClient);
    }

    @Test
    void afterTenMinutesWithoutAcceptanceTheClientIsWarned() {
        Matching m = matching(NOW.minus(Duration.ofMinutes(10)));
        m.startNextBatch(NOW.plusSeconds(30)); // la tanda actual todavía no vence
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.of(m));

        service.processDue(1L);

        verify(workOrderClient).notifyUnanswered(10L);
        assertThat(m.getStatus()).isEqualTo(MatchingStatus.UNANSWERED);
        verifyNoInteractions(providerDirectory);
    }

    @Test
    void ifTheWarningFailsItIsRetriedLater() {
        Matching m = matching(NOW.minus(Duration.ofMinutes(10)));
        m.startNextBatch(NOW.plusSeconds(30));
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.of(m));
        doThrow(new DependencyUnavailableException("work-order-service", "sin respuesta"))
                .when(workOrderClient).notifyUnanswered(10L);

        service.processDue(1L);

        assertThat(m.getStatus()).isEqualTo(MatchingStatus.SEARCHING);
        assertThat(m.getUnansweredAt()).isNull();
    }

    @Test
    void anHourAfterTheWarningTheMatchingExpires() {
        Matching m = matching(NOW.minus(Duration.ofMinutes(70)));
        m.markUnanswered(NOW.minus(Duration.ofMinutes(60)));
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.of(m));

        service.processDue(1L);

        assertThat(m.getStatus()).isEqualTo(MatchingStatus.EXPIRED);
        verify(offers).withdrawOpen(1L, null);
        verify(workOrderClient).cancelUnanswered(10L, MatchingServiceImpl.EXPIRY_REASON);
        verify(audit).record(MatchingServiceImpl.SYSTEM, "MATCHING_EXPIRED", "matchings", 10L, MatchingServiceImpl.EXPIRY_REASON);
        verifyNoInteractions(providerDirectory);
    }

    @Test
    void ifTheCancellationFailsTheMatchingStaysOpenAndIsRetried() {
        Matching m = matching(NOW.minus(Duration.ofMinutes(70)));
        m.markUnanswered(NOW.minus(Duration.ofMinutes(60)));
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.of(m));
        doThrow(new DependencyUnavailableException("work-order-service", "sin respuesta"))
                .when(workOrderClient).cancelUnanswered(10L, MatchingServiceImpl.EXPIRY_REASON);

        service.processDue(1L);

        assertThat(m.getStatus()).isEqualTo(MatchingStatus.UNANSWERED);
        verify(offers, never()).withdrawOpen(any(), any());
    }

    @Test
    void anUnansweredMatchingKeepsLookingForNewProviders() {
        Matching m = matching(NOW.minus(Duration.ofMinutes(20)));
        m.markUnanswered(NOW.minus(Duration.ofMinutes(10)));
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.of(m));
        when(providerDirectory.findAvailableProviders(7L, 3L))
                .thenReturn(List.of(new ProviderCandidate(101L, 2.9300, -75.2800, 8)));
        when(offers.findProviderIdsByMatchingId(1L)).thenReturn(Set.of());

        service.processDue(1L);

        verify(notificationClient).notifyUrgentOffer(m, List.of(101L));
        assertThat(m.getStatus()).isEqualTo(MatchingStatus.UNANSWERED);
        verifyNoInteractions(workOrderClient);
    }

    @Test
    void nothingHappensBeforeTheBatchIsDue() {
        Matching m = matching(NOW.minusSeconds(30));
        m.startNextBatch(NOW.plusSeconds(30));
        when(matchings.lockForProcessing(1L)).thenReturn(Optional.of(m));

        service.processDue(1L);

        verifyNoInteractions(providerDirectory, workOrderClient, notificationClient);
    }
}
