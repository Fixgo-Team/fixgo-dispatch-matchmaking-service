package co.fixgo.dispatch.clients;

/**
 * Lo que este servicio le pide a work-order-service (fixgo-request-service), dueño de la solicitud y sus estados.
 */
public interface WorkOrderClient {

    /**
     * Asigna el profesional que aceptó la oferta (RF3.5).
     *
     * @throws co.fixgo.dispatch.exceptions.DependencyUnavailableException si no responde a tiempo
     */
    void assignProvider(Long requestId, Long providerId);

    /**
     * Avisa que nadie aceptó a tiempo o que no hubo candidatos, para que el cliente convierta o cancele (RF3.6).
     *
     * @throws co.fixgo.dispatch.exceptions.DependencyUnavailableException si no responde a tiempo
     */
    void notifyUnanswered(Long requestId);

    /**
     * RF3.6: pasados 60 minutos desde el aviso sin que el cliente decida, la urgencia se cancela con el motivo.
     * Si la urgencia ya no espera profesional (409 o 404), no hay nada que cancelar.
     *
     * @throws co.fixgo.dispatch.exceptions.DependencyUnavailableException si no responde a tiempo
     */
    void cancelUnanswered(Long requestId, String reason);
}
