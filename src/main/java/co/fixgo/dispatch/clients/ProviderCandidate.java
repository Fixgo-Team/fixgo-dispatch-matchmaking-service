package co.fixgo.dispatch.clients;

/**
 * Profesional verificado y disponible que entrega provider-service, con su última posición (RN-01, RN-02, RF4.10).
 *
 * @param providerId     id del profesional
 * @param latitude       latitud de su última posición
 * @param longitude      longitud de su última posición
 * @param accuracyMeters precisión de la lectura en metros; más de 15 m es aproximada y no se usa (RNF-08)
 */
public record ProviderCandidate(Long providerId, double latitude, double longitude, double accuracyMeters) {
}
