package co.fixgo.dispatch.services.impl;

import co.fixgo.dispatch.clients.NotificationClient;
import co.fixgo.dispatch.clients.ProviderCandidate;
import co.fixgo.dispatch.clients.ProviderDirectory;
import co.fixgo.dispatch.clients.WorkOrderClient;
import co.fixgo.dispatch.clients.ZoneResolver;
import co.fixgo.dispatch.config.DispatchProperties;
import co.fixgo.dispatch.dto.MatchingResponseDTO;
import co.fixgo.dispatch.dto.StartMatchingDTO;
import co.fixgo.dispatch.exceptions.DependencyUnavailableException;
import co.fixgo.dispatch.exceptions.ForbiddenOperationException;
import co.fixgo.dispatch.exceptions.ResourceNotFoundException;
import co.fixgo.dispatch.exceptions.ZoneNotResolvedException;
import co.fixgo.dispatch.mappers.DispatchMapper;
import co.fixgo.dispatch.models.Matching;
import co.fixgo.dispatch.models.MatchingStatus;
import co.fixgo.dispatch.models.Offer;
import co.fixgo.dispatch.models.OfferStatus;
import co.fixgo.dispatch.policies.CandidatePolicy;
import co.fixgo.dispatch.policies.CandidatePolicy.RankedCandidate;
import co.fixgo.dispatch.repositories.MatchingRepository;
import co.fixgo.dispatch.repositories.OfferRepository;
import co.fixgo.dispatch.security.ActorRole;
import co.fixgo.dispatch.security.CurrentActor;
import co.fixgo.dispatch.services.AuditService;
import co.fixgo.dispatch.services.MatchingService;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Emparejamiento de las urgencias: tandas por cercanía (RF3.5) y aviso de urgencia sin respuesta (RF3.6).
 */
@Service
public class MatchingServiceImpl implements MatchingService {

    private static final Logger log = LoggerFactory.getLogger(MatchingServiceImpl.class);

    /** RF3.6: motivo de la cancelación cuando nadie aceptó y el cliente no decidió. */
    /** Las tandas, avisos y cierres los hace el temporizador, no una persona. */
    static final CurrentActor SYSTEM = new CurrentActor(null, ActorRole.SERVICE);
    static final String MODULE = "matchings";

    static final String EXPIRY_REASON = "Nadie aceptó la urgencia y el cliente no la convirtió ni la canceló (RF3.6).";

    private final MatchingRepository matchings;
    private final OfferRepository offers;
    private final ProviderDirectory providerDirectory;
    private final NotificationClient notificationClient;
    private final WorkOrderClient workOrderClient;
    private final ZoneResolver zoneResolver;
    private final CandidatePolicy candidatePolicy;
    private final DispatchProperties properties;
    private final DispatchMapper mapper;
    private final AuditService audit;
    private final Clock clock;

    public MatchingServiceImpl(MatchingRepository matchings, OfferRepository offers,
                               ProviderDirectory providerDirectory, NotificationClient notificationClient,
                               WorkOrderClient workOrderClient, ZoneResolver zoneResolver, CandidatePolicy candidatePolicy,
                               DispatchProperties properties, DispatchMapper mapper, AuditService audit, Clock clock) {
        this.matchings = matchings;
        this.offers = offers;
        this.providerDirectory = providerDirectory;
        this.notificationClient = notificationClient;
        this.workOrderClient = workOrderClient;
        this.zoneResolver = zoneResolver;
        this.candidatePolicy = candidatePolicy;
        this.properties = properties;
        this.mapper = mapper;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional
    public StartResult start(StartMatchingDTO dto, CurrentActor actor) {
        requireRole(actor, ActorRole.SERVICE);
        Optional<Matching> existing = matchings.findByRequestId(dto.requestId());
        if (existing.isPresent()) {
            return new StartResult(mapper.toDto(existing.get()), false);
        }
        Long zoneId = dto.zoneId() != null ? dto.zoneId() : resolveZone(dto);
        Matching matching = new Matching(dto.requestId(), dto.serviceTypeId(), zoneId,
                dto.latitude(), dto.longitude(), now());
        Matching saved = matchings.saveAndFlush(matching);
        audit.record(actor, "MATCHING_STARTED", MODULE, saved.getRequestId(), "zona " + saved.getZoneId());
        return new StartResult(mapper.toDto(saved), true);
    }

    @Override
    @Transactional(readOnly = true)
    public MatchingResponseDTO findByRequest(Long requestId, CurrentActor actor) {
        requireRole(actor, ActorRole.SERVICE, ActorRole.ADMIN);
        return matchings.findByRequestId(requestId)
                .map(mapper::toDto)
                .orElseThrow(() -> new ResourceNotFoundException("La urgencia no tiene emparejamiento."));
    }

    @Override
    @Transactional
    public void withdraw(Long requestId, CurrentActor actor) {
        requireRole(actor, ActorRole.SERVICE);
        matchings.lockByRequestId(requestId)
                .filter(m -> !m.isClosed())
                .ifPresent(m -> {
                    m.withdraw(now());
                    matchings.saveAndFlush(m);
                    offers.withdrawOpen(m.getId(), null);
                    audit.record(actor, "MATCHING_WITHDRAWN", MODULE, m.getRequestId(), null);
                });
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findDueMatchingIds() {
        Instant now = now();
        return matchings.findDueIds(now, now.minus(properties.unansweredAfter()),
                now.minus(properties.keepOpenAfterWarning()));
    }

    @Override
    @Transactional
    public void processDue(Long matchingId) {
        Optional<Matching> locked = matchings.lockForProcessing(matchingId);
        if (locked.isEmpty() || locked.get().isClosed()) {
            return;
        }
        Matching matching = locked.get();
        Instant now = now();

        // RF3.6: pasado el tiempo extra después del aviso, se cancela la urgencia, se cierra y se retiran las ofertas
        if (matching.getStatus() == MatchingStatus.UNANSWERED
                && !matching.getUnansweredAt().plus(properties.keepOpenAfterWarning()).isAfter(now)) {
            try {
                workOrderClient.cancelUnanswered(matching.getRequestId(), EXPIRY_REASON);
            } catch (DependencyUnavailableException ex) {
                // Se reintenta en la siguiente pasada: la urgencia no debe quedar abierta en work-order-service
                log.warn("No se pudo cancelar la urgencia {}: {}", matching.getRequestId(), ex.getMessage());
                return;
            }
            matching.expire(now);
            matchings.saveAndFlush(matching);
            offers.withdrawOpen(matching.getId(), null);
            audit.record(SYSTEM, "MATCHING_EXPIRED", MODULE, matching.getRequestId(), EXPIRY_REASON);
            log.info("Urgencia {} cerrada sin profesional", matching.getRequestId());
            return;
        }

        // RF3.6: nadie aceptó en el tiempo configurable
        if (matching.getStatus() == MatchingStatus.SEARCHING
                && !matching.getStartedAt().plus(properties.unansweredAfter()).isAfter(now)) {
            warnUnanswered(matching, now);
        }

        if (matching.getNextBatchAt() != null && !matching.getNextBatchAt().isAfter(now)) {
            sendNextBatch(matching, now);
        }
        matchings.saveAndFlush(matching);
    }

    /** RF3.5: la siguiente tanda; si no queda nadie y ninguna oferta sigue abierta, se avisa (RF3.6). */
    private void sendNextBatch(Matching matching, Instant now) {
        List<RankedCandidate> batch = candidatePolicy.nextBatch(matching, findCandidates(matching),
                offers.findProviderIdsByMatchingId(matching.getId()));
        Instant expiresAt = now.plus(properties.batchDuration());
        if (batch.isEmpty()) {
            matching.setNextBatchAt(expiresAt); // se vuelve a buscar en la siguiente tanda por si alguien se conecta
            if (matching.getStatus() == MatchingStatus.SEARCHING
                    && offers.countByMatchingIdAndStatus(matching.getId(), OfferStatus.OFFERED) == 0) {
                warnUnanswered(matching, now);
            }
            return;
        }
        int number = matching.startNextBatch(expiresAt);
        List<Offer> sent = batch.stream()
                .map(c -> new Offer(matching, c.providerId(), number, c.distanceMeters(), now, expiresAt))
                .toList();
        offers.saveAll(sent);
        notificationClient.notifyUrgentOffer(matching, batch.stream().map(RankedCandidate::providerId).toList());
        audit.record(SYSTEM, "BATCH_SENT", MODULE, matching.getRequestId(), "tanda " + number + ": " + batch.size() + " profesionales");
    }

    /** RF2.9 y RNF-14: si la zona no se puede resolver, o Maps no responde, la app pide municipio y barrio. */
    private Long resolveZone(StartMatchingDTO dto) {
        try {
            return zoneResolver.resolveZone(dto.latitude(), dto.longitude()).orElseThrow(ZoneNotResolvedException::new);
        } catch (DependencyUnavailableException ex) {
            log.warn("No se pudo resolver la zona de la urgencia {}: {}", dto.requestId(), ex.getMessage());
            throw new ZoneNotResolvedException();
        }
    }

    /** RNF-12: si provider-service no responde, la urgencia se trata como sin candidatos. */
    private List<ProviderCandidate> findCandidates(Matching matching) {
        try {
            return providerDirectory.findAvailableProviders(matching.getServiceTypeId(), matching.getZoneId());
        } catch (DependencyUnavailableException ex) {
            log.warn("provider-service no respondió para la urgencia {}: {}", matching.getRequestId(), ex.getMessage());
            return List.of();
        }
    }

    /** RF3.6: si work-order-service no responde, se reintenta en la siguiente pasada del temporizador. */
    private void warnUnanswered(Matching matching, Instant now) {
        try {
            workOrderClient.notifyUnanswered(matching.getRequestId());
            matching.markUnanswered(now);
            audit.record(SYSTEM, "URGENCY_UNANSWERED", MODULE, matching.getRequestId(), null);
        } catch (DependencyUnavailableException ex) {
            log.warn("No se pudo avisar la urgencia {} sin respuesta: {}", matching.getRequestId(), ex.getMessage());
        }
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.SECONDS);
    }

    static void requireRole(CurrentActor actor, ActorRole... allowed) {
        for (ActorRole role : allowed) {
            if (actor.is(role)) {
                return;
            }
        }
        throw new ForbiddenOperationException("No tienes permiso para realizar esta acción.");
    }
}
