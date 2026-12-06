package co.fixgo.dispatch.schedulers;

import co.fixgo.dispatch.services.MatchingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Temporizador de las tandas (RF3.5) y del aviso sin respuesta (RF3.6). Cada pasada lee los plazos de la base
 * (RNF-29); cada emparejamiento se procesa en su propia transacción y con su fila bloqueada, así varias
 * instancias pueden correr a la vez sin enviar la misma tanda dos veces.
 */
@Component
@ConditionalOnProperty(prefix = "fixgo.dispatch.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DispatchScheduler {

    private static final Logger log = LoggerFactory.getLogger(DispatchScheduler.class);

    private final MatchingService matchingService;

    public DispatchScheduler(MatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @Scheduled(fixedDelayString = "${fixgo.dispatch.scheduler.delay:5s}")
    public void tick() {
        for (Long id : matchingService.findDueMatchingIds()) {
            try {
                matchingService.processDue(id);
            } catch (RuntimeException ex) {
                // Un emparejamiento con error no frena a los demás; se reintenta en la siguiente pasada
                log.error("Falló el emparejamiento {}", id, ex);
            }
        }
    }
}
