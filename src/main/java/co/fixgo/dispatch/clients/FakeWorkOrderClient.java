package co.fixgo.dispatch.clients;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Implementación TEMPORAL mientras se conecta con fixgo-request-service: acepta todo y solo escribe en el log.
 * Se reemplaza por WorkOrderRestClient sin tocar los servicios.
 */
@Component
public class FakeWorkOrderClient implements WorkOrderClient {

    private static final Logger log = LoggerFactory.getLogger(FakeWorkOrderClient.class);

    @Override
    public void assignProvider(Long requestId, Long providerId) {
        log.info("Work order simulado: profesional {} asignado a la urgencia {}", providerId, requestId);
    }

    @Override
    public void notifyUnanswered(Long requestId) {
        log.info("Work order simulado: la urgencia {} quedó sin respuesta", requestId);
    }
}
