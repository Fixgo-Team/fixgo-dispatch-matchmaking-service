package co.fixgo.dispatch.clients;

import java.util.Optional;

/**
 * Ruta, distancia y tiempo de llegada por calles (RF4.12) con Google Maps Platform. dispatch es el único servicio
 * que llama a Maps (DEC-002).
 */
public interface RouteClient {

    /**
     * @return la ruta; vacío si Maps no está configurado, falló o se agotó su cuota. En ese caso se muestra la
     *         distancia en línea recta sin tiempo de llegada (RNF-14)
     */
    Optional<Route> route(double fromLat, double fromLon, double toLat, double toLon);

    /**
     * @param distanceMeters distancia por calles
     * @param etaSeconds     tiempo estimado de llegada
     */
    record Route(int distanceMeters, int etaSeconds) {
    }
}
