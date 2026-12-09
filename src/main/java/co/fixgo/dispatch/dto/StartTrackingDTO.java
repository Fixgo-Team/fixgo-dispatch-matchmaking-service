package co.fixgo.dispatch.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Lo que envía work-order-service cuando una solicitud pasa a en camino (RF4.11). El destino es el punto de la
 * solicitud; una programada sin coordenadas lo deja vacío y el seguimiento muestra solo la posición.
 */
public record StartTrackingDTO(
        @NotNull(message = "La solicitud es obligatoria.") @Positive Long requestId,
        @NotNull(message = "El profesional es obligatorio.") @Positive Long providerId,
        @NotNull(message = "El cliente es obligatorio.") @Positive Long clientId,
        @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude) {
}
