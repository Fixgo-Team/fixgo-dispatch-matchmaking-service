package co.fixgo.dispatch.services.impl;

import co.fixgo.dispatch.clients.WorkOrderClient;
import co.fixgo.dispatch.dto.OfferResponseDTO;
import co.fixgo.dispatch.exceptions.BusinessRuleException;
import co.fixgo.dispatch.exceptions.ForbiddenOperationException;
import co.fixgo.dispatch.exceptions.ResourceNotFoundException;
import co.fixgo.dispatch.mappers.DispatchMapper;
import co.fixgo.dispatch.models.Matching;
import co.fixgo.dispatch.models.Offer;
import co.fixgo.dispatch.models.OfferStatus;
import co.fixgo.dispatch.repositories.MatchingRepository;
import co.fixgo.dispatch.repositories.OfferRepository;
import co.fixgo.dispatch.security.ActorRole;
import co.fixgo.dispatch.security.CurrentActor;
import co.fixgo.dispatch.services.AuditService;
import co.fixgo.dispatch.services.OfferService;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aceptar o descartar una oferta de urgencia (RF3.5). Toda escritura bloquea primero el emparejamiento,
 * así dos profesionales que aceptan al mismo tiempo quedan en fila y solo el primero gana.
 */
@Service
public class OfferServiceImpl implements OfferService {

    private final MatchingRepository matchings;
    private final OfferRepository offers;
    private final WorkOrderClient workOrderClient;
    private final DispatchMapper mapper;
    private final AuditService audit;
    private final Clock clock;

    public OfferServiceImpl(MatchingRepository matchings, OfferRepository offers, WorkOrderClient workOrderClient,
                            DispatchMapper mapper, AuditService audit, Clock clock) {
        this.matchings = matchings;
        this.offers = offers;
        this.workOrderClient = workOrderClient;
        this.mapper = mapper;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OfferResponseDTO> findMine(CurrentActor actor) {
        MatchingServiceImpl.requireRole(actor, ActorRole.PROVIDER);
        return offers.findByProviderIdAndStatusOrderBySentAtDesc(actor.userId(), OfferStatus.OFFERED).stream()
                .map(mapper::toDto)
                .toList();
    }

    @Override
    @Transactional
    public OfferResponseDTO accept(Long offerId, CurrentActor actor) {
        MatchingServiceImpl.requireRole(actor, ActorRole.PROVIDER);
        Matching matching = lockMatchingOf(offerId);
        Offer offer = loadOpenOfferOf(offerId, actor);
        if (!matching.getStatus().acceptsOffers()) {
            throw new BusinessRuleException("OFFER_NOT_OPEN", "Esta urgencia ya no está disponible.");
        }
        // Si work-order-service no responde, se revierte todo y el profesional puede volver a intentar (RNF-12)
        workOrderClient.assignProvider(offer.getRequestId(), offer.getProviderId());
        Instant now = now();
        offer.accept(now);
        matching.assign(offer.getProviderId(), now);
        offers.saveAndFlush(offer);
        matchings.saveAndFlush(matching);
        offers.withdrawOpen(matching.getId(), offer.getId());
        audit.record(actor, "OFFER_ACCEPTED", "offers", offer.getRequestId(), "oferta " + offer.getId());
        return mapper.toDto(offer);
    }

    @Override
    @Transactional
    public OfferResponseDTO reject(Long offerId, CurrentActor actor) {
        MatchingServiceImpl.requireRole(actor, ActorRole.PROVIDER);
        Matching matching = lockMatchingOf(offerId);
        Offer offer = loadOpenOfferOf(offerId, actor);
        Instant now = now();
        offer.reject(now);
        offers.saveAndFlush(offer);
        audit.record(actor, "OFFER_REJECTED", "offers", offer.getRequestId(), "oferta " + offer.getId());
        // Si todos descartaron, la siguiente tanda sale ya, sin esperar los 60 s
        if (matching.getStatus().acceptsOffers()
                && offers.countByMatchingIdAndStatus(matching.getId(), OfferStatus.OFFERED) == 0) {
            matching.setNextBatchAt(now);
            matchings.saveAndFlush(matching);
        }
        return mapper.toDto(offer);
    }

    private Matching lockMatchingOf(Long offerId) {
        Long matchingId = offers.findMatchingIdById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("La oferta no existe."));
        return matchings.lockById(matchingId)
                .orElseThrow(() -> new ResourceNotFoundException("La oferta no existe."));
    }

    /** Se carga después de bloquear el emparejamiento, para leer su estado más reciente. */
    private Offer loadOpenOfferOf(Long offerId, CurrentActor actor) {
        Offer offer = offers.findById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("La oferta no existe."));
        if (!offer.belongsTo(actor.userId())) {
            throw new ForbiddenOperationException("Esta oferta no es tuya.");
        }
        if (!offer.isOpen()) {
            throw new BusinessRuleException("OFFER_NOT_OPEN", "Esta oferta ya no está disponible.");
        }
        return offer;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.SECONDS);
    }
}
