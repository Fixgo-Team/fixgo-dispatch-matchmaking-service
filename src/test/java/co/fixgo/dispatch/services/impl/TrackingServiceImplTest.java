package co.fixgo.dispatch.services.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.fixgo.dispatch.clients.RouteClient;
import co.fixgo.dispatch.dto.PositionDTO;
import co.fixgo.dispatch.dto.StartTrackingDTO;
import co.fixgo.dispatch.dto.TrackingViewDTO;
import co.fixgo.dispatch.exceptions.BusinessRuleException;
import co.fixgo.dispatch.exceptions.ForbiddenOperationException;
import co.fixgo.dispatch.exceptions.ResourceNotFoundException;
import co.fixgo.dispatch.models.ProviderPosition;
import co.fixgo.dispatch.models.Tracking;
import co.fixgo.dispatch.repositories.ProviderPositionRepository;
import co.fixgo.dispatch.repositories.TrackingRepository;
import co.fixgo.dispatch.security.ActorRole;
import co.fixgo.dispatch.security.CurrentActor;
import co.fixgo.dispatch.services.AuditService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * RF4.10 a RF4.12 y RNF-19: quién publica, quién ve la posición, y la distancia con y sin ruta.
 */
class TrackingServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:00:00Z");
    private static final CurrentActor PROVIDER = new CurrentActor(201L, ActorRole.PROVIDER);
    private static final CurrentActor CLIENT = new CurrentActor(55L, ActorRole.CLIENT);
    private static final CurrentActor SERVICE = new CurrentActor(1L, ActorRole.SERVICE);
    private static final BigDecimal DEST_LAT = new BigDecimal("2.927300");
    private static final BigDecimal DEST_LON = new BigDecimal("-75.281900");

    private final ProviderPositionRepository positions = mock(ProviderPositionRepository.class);
    private final TrackingRepository trackings = mock(TrackingRepository.class);
    private final RouteClient routeClient = mock(RouteClient.class);
    private final AuditService audit = mock(AuditService.class);
    private final TrackingServiceImpl service = new TrackingServiceImpl(positions, trackings, routeClient, audit,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private Tracking tracking;

    @BeforeEach
    void setUp() {
        tracking = new Tracking(10L);
        tracking.start(201L, 55L, DEST_LAT, DEST_LON, NOW.minusSeconds(300));
        when(trackings.findByRequestId(10L)).thenReturn(Optional.of(tracking));
        when(trackings.save(any(Tracking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(routeClient.route(anyDouble(), anyDouble(), anyDouble(), anyDouble())).thenReturn(Optional.empty());
    }

    private ProviderPosition position(String lat, String lon, String accuracy, Instant at) {
        ProviderPosition p = new ProviderPosition(201L);
        p.update(new BigDecimal(lat), new BigDecimal(lon), new BigDecimal(accuracy), at);
        when(positions.findById(201L)).thenReturn(Optional.of(p));
        return p;
    }

    @Test
    void theProviderPublishesAndReplacesItsPosition() {
        ProviderPosition existing = position("2.9", "-75.2", "8", NOW.minusSeconds(60));

        service.publishPosition(new PositionDTO(DEST_LAT, DEST_LON, new BigDecimal("6.5")), PROVIDER);

        verify(positions).save(existing);
        assertThat(existing.getLatitude()).isEqualByComparingTo(DEST_LAT);
        assertThat(existing.getRecordedAt()).isEqualTo(NOW);
    }

    @Test
    void theFirstPositionCreatesTheRow() {
        when(positions.findById(201L)).thenReturn(Optional.empty());

        service.publishPosition(new PositionDTO(DEST_LAT, DEST_LON, new BigDecimal("6.5")), PROVIDER);

        ArgumentCaptor<ProviderPosition> captor = ArgumentCaptor.forClass(ProviderPosition.class);
        verify(positions).save(captor.capture());
        assertThat(captor.getValue().getProviderId()).isEqualTo(201L);
    }

    @Test
    void onlyProvidersPublishAndClearTheirPosition() {
        assertThatThrownBy(() -> service.publishPosition(new PositionDTO(DEST_LAT, DEST_LON, BigDecimal.ONE), CLIENT))
                .isInstanceOf(ForbiddenOperationException.class);

        service.clearPosition(PROVIDER);
        verify(positions).deleteById(201L);
        assertThatThrownBy(() -> service.clearPosition(CLIENT)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void theClientSeesThePositionAndTheStraightLineDistanceWithoutMaps() {
        position("2.930000", "-75.280000", "8", NOW.minusSeconds(10));

        TrackingViewDTO view = service.view(10L, CLIENT);

        assertThat(view.latitude()).isEqualByComparingTo("2.930000");
        assertThat(view.stale()).isFalse();
        assertThat(view.approximate()).isFalse();
        assertThat(view.distanceMeters()).isBetween(300, 420);
        assertThat(view.etaSeconds()).isNull();
        assertThat(view.routeSource()).isEqualTo("STRAIGHT_LINE");
    }

    @Test
    void withARouteTheDistanceAndEtaComeFromMaps() {
        position("2.930000", "-75.280000", "8", NOW);
        when(routeClient.route(anyDouble(), anyDouble(), anyDouble(), anyDouble()))
                .thenReturn(Optional.of(new RouteClient.Route(1800, 420)));

        TrackingViewDTO view = service.view(10L, CLIENT);

        assertThat(view.distanceMeters()).isEqualTo(1800);
        assertThat(view.etaSeconds()).isEqualTo(420);
        assertThat(view.routeSource()).isEqualTo("ROUTE");
    }

    @Test
    void anOldOrImpreciseReadingIsFlagged() {
        position("2.930000", "-75.280000", "40", NOW.minusSeconds(45));

        TrackingViewDTO view = service.view(10L, CLIENT);

        assertThat(view.stale()).isTrue();          // IU-11: más de 30 s
        assertThat(view.approximate()).isTrue();    // RNF-08: más de 15 m
    }

    @Test
    void withoutPositionOrDestinationTheMapHasLessData() {
        when(positions.findById(201L)).thenReturn(Optional.empty());
        assertThat(service.view(10L, CLIENT).latitude()).isNull();

        tracking.start(201L, 55L, null, null, NOW);
        position("2.930000", "-75.280000", "8", NOW);
        TrackingViewDTO view = service.view(10L, CLIENT);
        assertThat(view.distanceMeters()).isNull();
        assertThat(view.routeSource()).isNull();
    }

    @Test
    void onlyTheClientOfTheRequestWhileOnTheWayTheProviderAndTheAdmin() {
        position("2.930000", "-75.280000", "8", NOW);

        assertThat(service.view(10L, PROVIDER).providerId()).isEqualTo(201L);
        assertThat(service.view(10L, new CurrentActor(1L, ActorRole.ADMIN))).isNotNull();
        assertThatThrownBy(() -> service.view(10L, new CurrentActor(56L, ActorRole.CLIENT)))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service.view(10L, new CurrentActor(202L, ActorRole.PROVIDER)))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service.view(10L, SERVICE)).isInstanceOf(ForbiddenOperationException.class);

        tracking.end(NOW);
        assertThatThrownBy(() -> service.view(10L, CLIENT))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getCode()).isEqualTo("TRACKING_ENDED"));
        assertThat(service.view(10L, PROVIDER).status()).isEqualTo(Tracking.Status.ENDED);
    }

    @Test
    void aRequestWithoutTrackingIsNotFound() {
        when(trackings.findByRequestId(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.view(99L, CLIENT)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void workOrderStartsAndEndsTheTracking() {
        when(trackings.findByRequestId(11L)).thenReturn(Optional.empty());
        when(positions.findById(202L)).thenReturn(Optional.empty());

        TrackingViewDTO started = service.start(new StartTrackingDTO(11L, 202L, 56L, DEST_LAT, DEST_LON), SERVICE);
        assertThat(started.status()).isEqualTo(Tracking.Status.ACTIVE);
        assertThat(started.requestId()).isEqualTo(11L);

        service.end(10L, SERVICE);
        assertThat(tracking.getStatus()).isEqualTo(Tracking.Status.ENDED);
        assertThat(tracking.getEndedAt()).isEqualTo(NOW);
        verify(audit).record(SERVICE, "TRACKING_ENDED", "trackings", 10L, null);
        verify(audit).record(SERVICE, "TRACKING_STARTED", "trackings", 11L, "profesional 202");

        // Repetirla no cambia nada
        Instant endedAt = tracking.getEndedAt();
        service.end(10L, SERVICE);
        assertThat(tracking.getEndedAt()).isEqualTo(endedAt);

        assertThatThrownBy(() -> service.start(new StartTrackingDTO(11L, 202L, 56L, null, null), CLIENT))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> service.end(10L, PROVIDER)).isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void startingAgainReactivatesTheSameTracking() {
        tracking.end(NOW.minusSeconds(60));

        service.start(new StartTrackingDTO(10L, 201L, 55L, DEST_LAT, DEST_LON), SERVICE);

        assertThat(tracking.isActive()).isTrue();
        assertThat(tracking.getEndedAt()).isNull();
        verify(trackings, never()).save(org.mockito.ArgumentMatchers.argThat(t -> t != tracking));
    }
}
