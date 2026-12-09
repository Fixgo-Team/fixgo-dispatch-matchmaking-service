package co.fixgo.dispatch.clients;

import co.fixgo.dispatch.exceptions.BusinessRuleException;
import co.fixgo.dispatch.exceptions.DependencyUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Cliente REST de work-order-service (fixgo-request-service, SRS tabla 24).
 * <ul>
 *   <li>404 o 409: la urgencia ya no espera profesional (cancelada, convertida o asignada).</li>
 *   <li>Otro error o sin respuesta en 2 s: dependencia no disponible (RNF-12).</li>
 * </ul>
 */
public class WorkOrderRestClient implements WorkOrderClient {

    static final String NAME = "work-order-service";

    private static final Logger log = LoggerFactory.getLogger(WorkOrderRestClient.class);

    private final RestClient restClient;

    public WorkOrderRestClient(RestClient restClient) {
        this.restClient = restClient;
    }

    /** Cuerpo que espera PATCH /api/v1/requests/{id}/status (ChangeStatusDTO de request-service). */
    record ChangeStatus(String status, Long providerId) {
    }

    /** RF3.5: si la urgencia ya no está disponible, el profesional recibe 409 y no queda asignado. */
    @Override
    public void assignProvider(Long requestId, Long providerId) {
        try {
            restClient.patch()
                    .uri("/api/v1/requests/{id}/status", requestId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ChangeStatus("ACCEPTED", providerId))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (noLongerWaiting(ex)) {
                throw new BusinessRuleException("REQUEST_NOT_AVAILABLE", "Esta urgencia ya no está disponible.");
            }
            throw unavailable("No se pudo asignar el profesional.", ex);
        } catch (RestClientException ex) {
            throw unavailable("No se pudo asignar el profesional.", ex);
        }
    }

    /** RF3.6: si la urgencia ya no espera profesional, el aviso sobra y no se reintenta. */
    @Override
    public void notifyUnanswered(Long requestId) {
        try {
            restClient.post()
                    .uri("/api/v1/requests/{id}/unanswered", requestId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (noLongerWaiting(ex)) {
                log.info("La urgencia {} ya no espera profesional: no se avisa (HTTP {})",
                        requestId, ex.getStatusCode().value());
                return;
            }
            throw unavailable("No se pudo avisar la urgencia sin respuesta.", ex);
        } catch (RestClientException ex) {
            throw unavailable("No se pudo avisar la urgencia sin respuesta.", ex);
        }
    }

    /** Cuerpo que espera PATCH /api/v1/requests/{id}/cancel (CancelRequestDTO de request-service). */
    record Cancel(String reason) {
    }

    @Override
    public void cancelUnanswered(Long requestId, String reason) {
        try {
            restClient.patch()
                    .uri("/api/v1/requests/{id}/cancel", requestId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new Cancel(reason))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (noLongerWaiting(ex)) {
                log.info("La urgencia {} ya no espera profesional: no se cancela (HTTP {})",
                        requestId, ex.getStatusCode().value());
                return;
            }
            throw unavailable("No se pudo cancelar la urgencia sin respuesta.", ex);
        } catch (RestClientException ex) {
            throw unavailable("No se pudo cancelar la urgencia sin respuesta.", ex);
        }
    }

    private static boolean noLongerWaiting(RestClientResponseException ex) {
        return ex.getStatusCode().isSameCodeAs(HttpStatus.CONFLICT) || ex.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND);
    }

    private static DependencyUnavailableException unavailable(String message, RestClientException ex) {
        String detail = ex instanceof RestClientResponseException r
                ? " Respondió HTTP " + r.getStatusCode().value() + "."
                : " No respondió a tiempo.";
        return new DependencyUnavailableException(NAME, message + detail, ex);
    }
}
