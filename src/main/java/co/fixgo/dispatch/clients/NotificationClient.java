package co.fixgo.dispatch.clients;

import co.fixgo.dispatch.models.Matching;
import java.util.List;

/**
 * Lo que este servicio le pide a notification-service (RF3.5).
 * Un fallo al notificar no debe frenar el emparejamiento (RNF-12): las implementaciones no lanzan excepciones.
 */
public interface NotificationClient {

    /** Envía la oferta de una urgencia a los profesionales de una tanda (RF3.5). */
    void notifyUrgentOffer(Matching matching, List<Long> providerIds);
}
