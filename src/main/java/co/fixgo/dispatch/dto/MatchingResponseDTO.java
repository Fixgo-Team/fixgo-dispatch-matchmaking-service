package co.fixgo.dispatch.dto;

import co.fixgo.dispatch.models.MatchingStatus;
import java.time.Instant;

/**
 * Estado del emparejamiento de una urgencia. Fechas en UTC (ISO 8601).
 */
public record MatchingResponseDTO(Long id,
                                  Long requestId,
                                  MatchingStatus status,
                                  int currentBatch,
                                  Instant nextBatchAt,
                                  Instant startedAt,
                                  Instant unansweredAt,
                                  Instant closedAt,
                                  Long assignedProviderId) {
}
