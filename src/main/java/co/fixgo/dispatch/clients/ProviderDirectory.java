package co.fixgo.dispatch.clients;

import java.util.List;

/**
 * Lo que este servicio le pide a provider-service: los profesionales verificados y disponibles que ofrecen
 * el subservicio en la zona (RN-01, RN-02). Nunca se leen sus tablas (RNF-22).
 */
public interface ProviderDirectory {

    /**
     * @return candidatos con su última posición; lista vacía si no hay
     * @throws co.fixgo.dispatch.exceptions.DependencyUnavailableException si no responde a tiempo
     */
    List<ProviderCandidate> findAvailableProviders(Long serviceTypeId, Long zoneId);
}
