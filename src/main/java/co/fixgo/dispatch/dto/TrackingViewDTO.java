package co.fixgo.dispatch.dto;

import co.fixgo.dispatch.models.Tracking;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Lo que ve el cliente en el mapa mientras su profesional va en camino (RF4.11, RF4.12, IU-11).
 *
 * @param latitude       última posición del profesional; null si todavía no publica
 * @param stale          true si la última lectura tiene más de 30 s (IU-11: "posición desactualizada")
 * @param approximate    true si la lectura tiene más de 15 m de error (RNF-08)
 * @param distanceMeters distancia al destino: por calles con ruta, o en línea recta sin ella; null sin destino
 * @param etaSeconds     tiempo estimado de llegada; null sin ruta (RNF-14)
 * @param routeSource    ROUTE (Google Maps) o STRAIGHT_LINE
 */
public record TrackingViewDTO(Long requestId, Tracking.Status status, Long providerId,
                              BigDecimal latitude, BigDecimal longitude, BigDecimal accuracyMeters, Instant recordedAt,
                              boolean stale, boolean approximate,
                              Integer distanceMeters, Integer etaSeconds, String routeSource) {
}
