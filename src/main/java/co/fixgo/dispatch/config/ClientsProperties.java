package co.fixgo.dispatch.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Conexión con los otros servicios (RNF-27: todo sale de variables de entorno).
 *
 * @param serviceToken token con rol SERVICE para las llamadas entre servicios. Provisional hasta definir la
 *                     autenticación entre servicios (Q-016); vacío si el otro servicio no exige token
 * @param timeout      tiempo máximo de cada llamada (RNF-12: 2 s)
 * @param workOrder    work-order-service (fixgo-request-service); sin base-url se usa el cliente simulado
 */
@ConfigurationProperties(prefix = "fixgo.clients")
public record ClientsProperties(String serviceToken, Duration timeout, Endpoint workOrder) {

    public ClientsProperties {
        if (timeout == null) {
            timeout = Duration.ofSeconds(2);
        }
        if (workOrder == null) {
            workOrder = new Endpoint(null);
        }
    }

    /** @param baseUrl dirección del servicio, por ejemplo http://request-service:8084 */
    public record Endpoint(String baseUrl) {

        public boolean configured() {
            return baseUrl != null && !baseUrl.isBlank();
        }
    }
}
