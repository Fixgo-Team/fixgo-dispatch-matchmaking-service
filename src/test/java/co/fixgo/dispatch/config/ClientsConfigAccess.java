package co.fixgo.dispatch.config;

import org.springframework.web.client.RestClient;

/** Da acceso a las pruebas de otros paquetes al builder de ClientsConfig (es de paquete a propósito). */
public final class ClientsConfigAccess {

    private ClientsConfigAccess() {
    }

    public static RestClient.Builder restClientBuilder(String baseUrl, ClientsProperties properties) {
        return ClientsConfig.restClientBuilder(baseUrl, properties);
    }
}
