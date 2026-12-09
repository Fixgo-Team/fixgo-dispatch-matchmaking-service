package co.fixgo.dispatch.clients;

import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Implementación TEMPORAL mientras se integra Google Maps: nunca hay ruta, así que el seguimiento muestra la
 * distancia en línea recta sin tiempo de llegada, como pide RNF-14 cuando Maps no está disponible.
 */
@Component
public class FakeRouteClient implements RouteClient {

    @Override
    public Optional<Route> route(double fromLat, double fromLon, double toLat, double toLon) {
        return Optional.empty();
    }
}
