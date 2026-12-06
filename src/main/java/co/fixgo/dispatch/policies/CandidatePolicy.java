package co.fixgo.dispatch.policies;

import co.fixgo.dispatch.clients.ProviderCandidate;
import co.fixgo.dispatch.config.DispatchProperties;
import co.fixgo.dispatch.models.Matching;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Elige la siguiente tanda de una urgencia (RF3.5): profesionales a quienes no se les ha ofrecido, con una
 * lectura precisa (15 m o menos, RNF-08), dentro de la distancia máxima en línea recta, los más cercanos primero.
 */
@Component
public class CandidatePolicy {

    /** Precisión máxima de una lectura que se usa para emparejar (RNF-08). */
    public static final double MAX_ACCURACY_METERS = 15;

    private static final double EARTH_RADIUS_METERS = 6_371_000;

    private final DispatchProperties properties;

    public CandidatePolicy(DispatchProperties properties) {
        this.properties = properties;
    }

    /**
     * @param matching       la urgencia
     * @param candidates     profesionales disponibles que entregó provider-service
     * @param alreadyOffered profesionales que ya recibieron esta urgencia
     * @return hasta batchSize candidatos ordenados por distancia; vacío si no queda nadie
     */
    public List<RankedCandidate> nextBatch(Matching matching, List<ProviderCandidate> candidates,
                                           Collection<Long> alreadyOffered) {
        double lat = matching.getLatitude().doubleValue();
        double lon = matching.getLongitude().doubleValue();
        double maxMeters = properties.maxDistanceKm() * 1000;
        return candidates.stream()
                .filter(c -> c.providerId() != null && !alreadyOffered.contains(c.providerId()))
                .filter(c -> c.accuracyMeters() <= MAX_ACCURACY_METERS)
                .map(c -> new RankedCandidate(c.providerId(),
                        (int) Math.round(distanceMeters(lat, lon, c.latitude(), c.longitude()))))
                .filter(r -> r.distanceMeters() <= maxMeters)
                .distinct()
                .sorted(Comparator.comparingInt(RankedCandidate::distanceMeters)
                        .thenComparing(RankedCandidate::providerId))
                .limit(properties.batchSize())
                .toList();
    }

    /** Distancia en línea recta entre dos puntos (fórmula del haversine), en metros. */
    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(a));
    }

    /** Candidato elegido con su distancia a la urgencia. */
    public record RankedCandidate(Long providerId, int distanceMeters) {
    }
}
