package co.fixgo.dispatch.clients;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import co.fixgo.dispatch.config.ClientsConfigAccess;
import co.fixgo.dispatch.config.ClientsProperties;
import co.fixgo.dispatch.exceptions.BusinessRuleException;
import co.fixgo.dispatch.exceptions.DependencyUnavailableException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Contrato con work-order-service: ruta, método, cuerpo (ChangeStatusDTO de request-service), token de servicio
 * y cómo se interpreta cada respuesta.
 */
class WorkOrderRestClientTest {

    private static final String BASE = "http://request-service:8084";

    private MockRestServiceServer server;
    private WorkOrderRestClient client;

    @BeforeEach
    void setUp() {
        ClientsProperties properties = new ClientsProperties("token-de-servicio", Duration.ofSeconds(2),
                new ClientsProperties.Endpoint(BASE));
        RestClient.Builder builder = ClientsConfigAccess.restClientBuilder(BASE, properties);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new WorkOrderRestClient(builder.build());
    }

    @Test
    void assignProviderMovesTheUrgencyToAcceptedWithTheProvider() {
        server.expect(requestTo(BASE + "/api/v1/requests/10/status"))
                .andExpect(method(HttpMethod.PATCH))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-de-servicio"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.providerId").value(103))
                .andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));

        client.assignProvider(10L, 103L);

        server.verify();
    }

    @Test
    void assigningAnUrgencyThatIsNoLongerWaitingIsABusinessRule() {
        server.expect(requestTo(BASE + "/api/v1/requests/10/status")).andRespond(withStatus(HttpStatus.CONFLICT));
        server.expect(requestTo(BASE + "/api/v1/requests/11/status")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.assignProvider(10L, 103L))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code").isEqualTo("REQUEST_NOT_AVAILABLE");
        assertThatThrownBy(() -> client.assignProvider(11L, 103L)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void assignFailuresAreDependencyUnavailable() {
        server.expect(requestTo(BASE + "/api/v1/requests/10/status")).andRespond(withServerError());
        server.expect(requestTo(BASE + "/api/v1/requests/11/status"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> client.assignProvider(10L, 103L))
                .isInstanceOf(DependencyUnavailableException.class).hasMessageContaining("HTTP 500");
        assertThatThrownBy(() -> client.assignProvider(11L, 103L))
                .isInstanceOf(DependencyUnavailableException.class).hasMessageContaining("No respondió a tiempo");
    }

    @Test
    void notifyUnansweredCallsTheUnansweredRoute() {
        server.expect(requestTo(BASE + "/api/v1/requests/10/unanswered"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-de-servicio"))
                .andRespond(withSuccess());

        client.notifyUnanswered(10L);

        server.verify();
    }

    @Test
    void cancelUnansweredCancelsWithTheReason() {
        server.expect(requestTo(BASE + "/api/v1/requests/10/cancel"))
                .andExpect(method(HttpMethod.PATCH))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-de-servicio"))
                .andExpect(jsonPath("$.reason").value("Nadie aceptó"))
                .andRespond(withSuccess());
        server.expect(requestTo(BASE + "/api/v1/requests/11/cancel")).andRespond(withStatus(HttpStatus.CONFLICT));
        server.expect(requestTo(BASE + "/api/v1/requests/12/cancel")).andRespond(withServerError());
        server.expect(requestTo(BASE + "/api/v1/requests/13/cancel"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        client.cancelUnanswered(10L, "Nadie aceptó");
        assertThatCode(() -> client.cancelUnanswered(11L, "x")).doesNotThrowAnyException();
        assertThatThrownBy(() -> client.cancelUnanswered(12L, "x")).isInstanceOf(DependencyUnavailableException.class);
        assertThatThrownBy(() -> client.cancelUnanswered(13L, "x")).isInstanceOf(DependencyUnavailableException.class);
        server.verify();
    }

    @Test
    void theWarningIsSkippedIfTheUrgencyIsNoLongerWaiting() {
        server.expect(requestTo(BASE + "/api/v1/requests/10/unanswered")).andRespond(withStatus(HttpStatus.CONFLICT));
        server.expect(requestTo(BASE + "/api/v1/requests/11/unanswered")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatCode(() -> client.notifyUnanswered(10L)).doesNotThrowAnyException();
        assertThatCode(() -> client.notifyUnanswered(11L)).doesNotThrowAnyException();
    }

    @Test
    void warningFailuresAreRetriedLater() {
        server.expect(requestTo(BASE + "/api/v1/requests/10/unanswered")).andRespond(withStatus(HttpStatus.FORBIDDEN));
        server.expect(requestTo(BASE + "/api/v1/requests/11/unanswered"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> client.notifyUnanswered(10L))
                .isInstanceOf(DependencyUnavailableException.class).hasMessageContaining("HTTP 403");
        assertThatThrownBy(() -> client.notifyUnanswered(11L)).isInstanceOf(DependencyUnavailableException.class);
    }
}
