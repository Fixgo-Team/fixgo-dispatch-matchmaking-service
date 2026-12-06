package co.fixgo.dispatch.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Valores del emparejamiento (RF3.5, RF3.6; SRS tabla 34, Q-011). Se cambian con variables de entorno (RNF-27).
 * Si falta un valor se usa el del SRS.
 *
 * @param batchSize            profesionales por tanda (5)
 * @param batchDuration        duración de cada tanda (60 s)
 * @param maxDistanceKm        distancia máxima en línea recta (15 km)
 * @param unansweredAfter      tiempo sin aceptación antes de avisar al cliente (10 min)
 * @param keepOpenAfterWarning tiempo que la oferta sigue abierta después del aviso (60 min)
 */
@ConfigurationProperties(prefix = "fixgo.dispatch")
public record DispatchProperties(int batchSize,
                                 Duration batchDuration,
                                 double maxDistanceKm,
                                 Duration unansweredAfter,
                                 Duration keepOpenAfterWarning) {

    public DispatchProperties {
        if (batchSize <= 0) {
            batchSize = 5;
        }
        if (batchDuration == null) {
            batchDuration = Duration.ofSeconds(60);
        }
        if (maxDistanceKm <= 0) {
            maxDistanceKm = 15;
        }
        if (unansweredAfter == null) {
            unansweredAfter = Duration.ofMinutes(10);
        }
        if (keepOpenAfterWarning == null) {
            keepOpenAfterWarning = Duration.ofMinutes(60);
        }
    }

    /** Valores por defecto del SRS. */
    public static DispatchProperties defaults() {
        return new DispatchProperties(0, null, 0, null, null);
    }
}
