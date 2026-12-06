package co.fixgo.dispatch.clients;

import co.fixgo.dispatch.models.Matching;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Implementación TEMPORAL mientras notification-service publica su API: solo escribe en el log.
 */
@Component
public class FakeNotificationClient implements NotificationClient {

    private static final Logger log = LoggerFactory.getLogger(FakeNotificationClient.class);

    @Override
    public void notifyUrgentOffer(Matching matching, List<Long> providerIds) {
        log.info("Notificación simulada: tanda {} de la urgencia {} enviada a {}",
                matching.getCurrentBatch(), matching.getRequestId(), providerIds);
    }
}
