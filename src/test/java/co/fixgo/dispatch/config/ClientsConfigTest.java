package co.fixgo.dispatch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import co.fixgo.dispatch.clients.FakeWorkOrderClient;
import co.fixgo.dispatch.clients.WorkOrderRestClient;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Sin la dirección de work-order se usa el cliente simulado (desarrollo local); con ella, el REST real.
 */
class ClientsConfigTest {

    private final ClientsConfig config = new ClientsConfig();

    @Test
    void withoutABaseUrlTheFakeClientIsUsed() {
        assertThat(config.workOrderClient(new ClientsProperties(null, null, null))).isInstanceOf(FakeWorkOrderClient.class);
        assertThat(config.workOrderClient(new ClientsProperties("", null, new ClientsProperties.Endpoint(" "))))
                .isInstanceOf(FakeWorkOrderClient.class);
    }

    @Test
    void withABaseUrlTheRestClientIsUsed() {
        ClientsProperties properties = new ClientsProperties("t", null,
                new ClientsProperties.Endpoint("http://request-service:8084"));

        assertThat(config.workOrderClient(properties)).isInstanceOf(WorkOrderRestClient.class);
        assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(2));
    }

    @Test
    void withoutATokenNoAuthorizationHeaderIsSent() {
        RestClient.Builder builder = ClientsConfig.restClientBuilder("http://request-service:8084",
                new ClientsProperties("", null, null));
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://request-service:8084/api/v1/requests/1/unanswered"))
                .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
                .andRespond(withSuccess());

        new WorkOrderRestClient(builder.build()).notifyUnanswered(1L);

        server.verify();
    }
}
