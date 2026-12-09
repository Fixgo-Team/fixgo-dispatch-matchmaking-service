package co.fixgo.dispatch.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * Lectura del GPS del profesional (RF4.10). La app la envía cada 5 s mientras publica (RNF-07).
 */
public record PositionDTO(
        @NotNull(message = "La latitud es obligatoria.")
        @DecimalMin(value = "-90", message = "La latitud debe estar entre -90 y 90.")
        @DecimalMax(value = "90", message = "La latitud debe estar entre -90 y 90.")
        @Digits(integer = 3, fraction = 6, message = "La latitud admite hasta 6 decimales.")
        BigDecimal latitude,

        @NotNull(message = "La longitud es obligatoria.")
        @DecimalMin(value = "-180", message = "La longitud debe estar entre -180 y 180.")
        @DecimalMax(value = "180", message = "La longitud debe estar entre -180 y 180.")
        @Digits(integer = 3, fraction = 6, message = "La longitud admite hasta 6 decimales.")
        BigDecimal longitude,

        @NotNull(message = "La precisión es obligatoria.")
        @DecimalMin(value = "0", message = "La precisión no puede ser negativa.")
        @DecimalMax(value = "99999", message = "La precisión no es válida.")
        BigDecimal accuracyMeters) {
}
