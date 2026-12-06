package co.fixgo.dispatch.mappers;

import co.fixgo.dispatch.dto.MatchingResponseDTO;
import co.fixgo.dispatch.dto.OfferResponseDTO;
import co.fixgo.dispatch.models.Matching;
import co.fixgo.dispatch.models.Offer;
import org.springframework.stereotype.Component;

/**
 * Convierte las entidades en DTO de respuesta; la API nunca expone entidades.
 */
@Component
public class DispatchMapper {

    public MatchingResponseDTO toDto(Matching m) {
        return new MatchingResponseDTO(m.getId(), m.getRequestId(), m.getStatus(), m.getCurrentBatch(),
                m.getNextBatchAt(), m.getStartedAt(), m.getUnansweredAt(), m.getClosedAt(), m.getAssignedProviderId());
    }

    public OfferResponseDTO toDto(Offer o) {
        return new OfferResponseDTO(o.getId(), o.getRequestId(), o.getProviderId(), o.getBatchNumber(),
                o.getDistanceMeters(), o.getSentAt(), o.getBatchExpiresAt(), o.getStatus(), o.getRespondedAt());
    }
}
