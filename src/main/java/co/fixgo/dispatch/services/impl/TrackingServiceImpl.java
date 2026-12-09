package co.fixgo.dispatch.services.impl;

import co.fixgo.dispatch.clients.RouteClient;
import co.fixgo.dispatch.dto.PositionDTO;
import co.fixgo.dispatch.dto.StartTrackingDTO;
import co.fixgo.dispatch.dto.TrackingViewDTO;
import co.fixgo.dispatch.exceptions.BusinessRuleException;
import co.fixgo.dispatch.exceptions.ForbiddenOperationException;
import co.fixgo.dispatch.exceptions.ResourceNotFoundException;
import co.fixgo.dispatch.models.ProviderPosition;
import co.fixgo.dispatch.models.Tracking;
import co.fixgo.dispatch.policies.CandidatePolicy;
import co.fixgo.dispatch.repositories.ProviderPositionRepository;
import co.fixgo.dispatch.repositories.TrackingRepository;
import co.fixgo.dispatch.security.ActorRole;
import co.fixgo.dispatch.security.CurrentActor;
import co.fixgo.dispatch.services.AuditService;
import co.fixgo.dispatch.services.TrackingService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Posición en vivo (RF4.10), seguimiento (RF4.11) y distancia y tiempo de llegada (RF4.12). La posición solo la ve
 * el cliente de la solicitud en camino (RNF-19). Sin ruta de Google Maps se muestra la distancia en línea recta sin
 * tiempo de llegada (RNF-14).
 */
@Service
public class TrackingServiceImpl implements TrackingService {

    /** IU-11: pasado este tiempo sin lecturas, la posición se muestra como desactualizada. */
    static final Duration STALE_AFTER = Duration.ofSeconds(30);

    private final ProviderPositionRepository positions;
    private final TrackingRepository trackings;
    private final RouteClient routeClient;
    private final AuditService audit;
    private final Clock clock;

    public TrackingServiceImpl(ProviderPositionRepository positions, TrackingRepository trackings,
                               RouteClient routeClient, AuditService audit, Clock clock) {
        this.positions = positions;
        this.trackings = trackings;
        this.routeClient = routeClient;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void publishPosition(PositionDTO dto, CurrentActor actor) {
        MatchingServiceImpl.requireRole(actor, ActorRole.PROVIDER);
        ProviderPosition position = positions.findById(actor.userId()).orElseGet(() -> new ProviderPosition(actor.userId()));
        position.update(dto.latitude(), dto.longitude(), dto.accuracyMeters(), now());
        positions.save(position);
    }

    @Override
    @Transactional
    public void clearPosition(CurrentActor actor) {
        MatchingServiceImpl.requireRole(actor, ActorRole.PROVIDER);
        positions.deleteById(actor.userId());
    }

    @Override
    @Transactional
    public TrackingViewDTO start(StartTrackingDTO dto, CurrentActor actor) {
        MatchingServiceImpl.requireRole(actor, ActorRole.SERVICE);
        Tracking tracking = trackings.findByRequestId(dto.requestId()).orElseGet(() -> new Tracking(dto.requestId()));
        tracking.start(dto.providerId(), dto.clientId(), dto.latitude(), dto.longitude(), now());
        Tracking saved = trackings.save(tracking);
        audit.record(actor, "TRACKING_STARTED", "trackings", saved.getRequestId(), "profesional " + saved.getProviderId());
        return toView(saved);
    }

    @Override
    @Transactional
    public void end(Long requestId, CurrentActor actor) {
        MatchingServiceImpl.requireRole(actor, ActorRole.SERVICE);
        trackings.findByRequestId(requestId).filter(Tracking::isActive).ifPresent(tracking -> {
            tracking.end(now());
            trackings.save(tracking);
            audit.record(actor, "TRACKING_ENDED", "trackings", requestId, null);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public TrackingViewDTO view(Long requestId, CurrentActor actor) {
        Tracking tracking = trackings.findByRequestId(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("La solicitud no tiene seguimiento."));
        boolean allowed = switch (actor.role()) {
            case ADMIN -> true;
            case PROVIDER -> actor.userId().equals(tracking.getProviderId());
            case CLIENT -> actor.userId().equals(tracking.getClientId());
            default -> false;
        };
        if (!allowed) {
            throw new ForbiddenOperationException("No tienes permiso para ver este seguimiento.");
        }
        // RNF-19: el cliente solo ve la posición mientras el profesional va en camino
        if (actor.is(ActorRole.CLIENT) && !tracking.isActive()) {
            throw new BusinessRuleException("TRACKING_ENDED", "El profesional ya no está en camino.");
        }
        return toView(tracking);
    }

    private TrackingViewDTO toView(Tracking tracking) {
        Optional<ProviderPosition> found = positions.findById(tracking.getProviderId());
        if (found.isEmpty()) {
            return new TrackingViewDTO(tracking.getRequestId(), tracking.getStatus(), tracking.getProviderId(),
                    null, null, null, null, false, false, null, null, null);
        }
        ProviderPosition p = found.get();
        Integer distance = null;
        Integer eta = null;
        String source = null;
        if (tracking.hasDestination()) {
            double fromLat = p.getLatitude().doubleValue(), fromLon = p.getLongitude().doubleValue();
            double toLat = tracking.getDestLatitude().doubleValue(), toLon = tracking.getDestLongitude().doubleValue();
            Optional<RouteClient.Route> route = routeClient.route(fromLat, fromLon, toLat, toLon);
            if (route.isPresent()) {
                distance = route.get().distanceMeters();
                eta = route.get().etaSeconds();
                source = "ROUTE";
            } else {
                distance = (int) Math.round(CandidatePolicy.distanceMeters(fromLat, fromLon, toLat, toLon));
                source = "STRAIGHT_LINE";
            }
        }
        return new TrackingViewDTO(tracking.getRequestId(), tracking.getStatus(), tracking.getProviderId(),
                p.getLatitude(), p.getLongitude(), p.getAccuracyMeters(), p.getRecordedAt(),
                p.isStaleAt(now(), STALE_AFTER), p.isApproximate(CandidatePolicy.MAX_ACCURACY_METERS),
                distance, eta, source);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.SECONDS);
    }
}
