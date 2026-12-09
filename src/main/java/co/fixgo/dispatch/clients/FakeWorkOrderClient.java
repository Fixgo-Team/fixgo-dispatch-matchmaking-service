package co.fixgo.dispatch.clients;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cliente simulado: acepta todo y solo escribe en el log. ClientsConfig lo usa cuando WORK_ORDER_BASE_URL no
 * está configurada (desarrollo local y pruebas); con la dirección se usa WorkOrderRestClient.
 */
public class FakeWorkOrderClient implements WorkOrderClient {

    private static final Logger log = LoggerFactory.getLogger(FakeWorkOrderClient.class);

    @Override
    public void assignProvider(Long requestId, Long providerId) {
        log.info("Work order simulado: profesional {} asignado a la urgencia {}", providerId, requestId);
    }

    @Override
    public void cancelUnanswered(Long requestId, String reason) {
        log.info("Work order simulado: urgencia {} cancelada ({})", requestId, reason);
    }

    @Override
    public void notifyUnanswered(Long requestId) {
        log.info("Work order simulado: la urgencia {} quedó sin respuesta", requestId);
    }
}
