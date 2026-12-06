package co.fixgo.dispatch.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * Lo que envía work-order-service para emparejar una urgencia recién creada (RF3.5).
 * La zona ya viene resuelta; la geocodificación inversa con Google Maps (RF2.9) queda para después.
 */
public record StartMatchingDTO(
        @NotNull(message = "La solicitud es obligatoria.")
        @Positive(message = "La solicitud no es válida.")
        Long requestId,

        @NotNull(message = "El subservicio es obligatorio.")
        @Positive(message = "El subservicio no es válido.")
        Long serviceTypeId,

        @NotNull(message = "La zona es obligatoria.")
        @Positive(message = "La zona no es válida.")
        Long zoneId,

        @NotNull(message = "La latitud es obligatoria.")
        @DecimalMin(value = "-90", message = "La latitud debe estar entre -90 y 90.")
        @DecimalMax(value = "90", message = "La latitud debe estar entre -90 y 90.")
        @Digits(integer = 3, fraction = 6, message = "La latitud admite hasta 6 decimales.")
        BigDecimal latitude,

        @NotNull(message = "La longitud es obligatoria.")
        @DecimalMin(value = "-180", message = "La longitud debe estar entre -180 y 180.")
        @DecimalMax(value = "180", message = "La longitud debe estar entre -180 y 180.")
        @Digits(integer = 3, fraction = 6, message = "La longitud admite hasta 6 decimales.")
        BigDecimal longitude) {
}
