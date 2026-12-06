package co.fixgo.dispatch.dto;

import co.fixgo.dispatch.models.OfferStatus;
import java.time.Instant;

/**
 * Oferta de una urgencia vista por el profesional. batchExpiresAt alimenta la cuenta regresiva de 60 s (IU-08).
 */
public record OfferResponseDTO(Long id,
                               Long requestId,
                               Long providerId,
                               int batchNumber,
                               int distanceMeters,
                               Instant sentAt,
                               Instant batchExpiresAt,
                               OfferStatus status,
                               Instant respondedAt) {
}
