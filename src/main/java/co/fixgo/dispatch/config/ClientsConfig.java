package co.fixgo.dispatch.config;

import co.fixgo.dispatch.clients.FakeWorkOrderClient;
import co.fixgo.dispatch.clients.WorkOrderClient;
import co.fixgo.dispatch.clients.WorkOrderRestClient;
import java.net.http.HttpClient;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Elige el cliente de cada servicio: el REST real si su dirección está configurada, o el simulado si no
 * (desarrollo local y pruebas). Los servicios de negocio solo conocen las interfaces de clients/.
 */
@Configuration
@EnableConfigurationProperties(ClientsProperties.class)
public class ClientsConfig {

    private static final Logger log = LoggerFactory.getLogger(ClientsConfig.class);

    @Bean
    public WorkOrderClient workOrderClient(ClientsProperties properties) {
        if (!properties.workOrder().configured()) {
            log.warn("WORK_ORDER_BASE_URL no está configurada: se usa el cliente simulado de work-order-service");
            return new FakeWorkOrderClient();
        }
        return new WorkOrderRestClient(restClientBuilder(properties.workOrder().baseUrl(), properties).build());
    }

    /** RestClient con el tiempo máximo de RNF-12 y el token de servicio en cada llamada. */
    static RestClient.Builder restClientBuilder(String baseUrl, ClientsProperties properties) {
        Duration timeout = properties.timeout();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        factory.setReadTimeout(timeout);
        RestClient.Builder builder = RestClient.builder().baseUrl(baseUrl).requestFactory(factory);
        if (properties.serviceToken() != null && !properties.serviceToken().isBlank()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.serviceToken());
        }
        return builder;
    }
}
