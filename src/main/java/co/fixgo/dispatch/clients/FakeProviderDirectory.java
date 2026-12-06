package co.fixgo.dispatch.clients;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Implementación TEMPORAL mientras provider-service publica su API: devuelve profesionales de ejemplo
 * alrededor del centro de Neiva para poder probar las tandas. Se reemplaza por ProviderDirectoryRestClient
 * sin tocar los servicios.
 */
@Component
public class FakeProviderDirectory implements ProviderDirectory {

    private static final Logger log = LoggerFactory.getLogger(FakeProviderDirectory.class);

    private static final List<ProviderCandidate> SAMPLE = List.of(
            new ProviderCandidate(101L, 2.9300, -75.2800, 8),
            new ProviderCandidate(102L, 2.9350, -75.2900, 10),
            new ProviderCandidate(103L, 2.9200, -75.2700, 5),
            new ProviderCandidate(104L, 2.9500, -75.3000, 12),
            new ProviderCandidate(105L, 2.9000, -75.2600, 9),
            new ProviderCandidate(106L, 2.9700, -75.3100, 15),
            new ProviderCandidate(107L, 2.9273, -75.2819, 40),   // lectura aproximada: no se usa
            new ProviderCandidate(108L, 3.1000, -75.2800, 6));   // a unos 19 km: fuera de rango

    @Override
    public List<ProviderCandidate> findAvailableProviders(Long serviceTypeId, Long zoneId) {
        log.warn("Directorio de profesionales simulado: {} candidatos de ejemplo para el subservicio {} en la zona {}",
                SAMPLE.size(), serviceTypeId, zoneId);
        return SAMPLE;
    }
}
