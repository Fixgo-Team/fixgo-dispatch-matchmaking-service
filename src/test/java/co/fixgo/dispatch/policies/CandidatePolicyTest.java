package co.fixgo.dispatch.policies;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import co.fixgo.dispatch.clients.ProviderCandidate;
import co.fixgo.dispatch.config.DispatchProperties;
import co.fixgo.dispatch.models.Matching;
import co.fixgo.dispatch.policies.CandidatePolicy.RankedCandidate;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Selección de la tanda (RF3.5): cercanía, 15 km, lecturas precisas (RNF-08) y una oferta por profesional.
 */
class CandidatePolicyTest {

    private final CandidatePolicy policy = new CandidatePolicy(DispatchProperties.defaults());

    // Centro de Neiva
    private final Matching matching = new Matching(1L, 7L, 3L, new BigDecimal("2.927300"),
            new BigDecimal("-75.281900"), Instant.parse("2026-12-06T15:00:00Z"));

    @Test
    void distanceIsComputedInMeters() {
        // Un grado de latitud mide unos 111,2 km
        assertThat(CandidatePolicy.distanceMeters(0, 0, 1, 0)).isCloseTo(111_195, within(10.0));
        assertThat(CandidatePolicy.distanceMeters(2.9273, -75.2819, 2.9273, -75.2819)).isZero();
    }

    @Test
    void picksTheNearestFirstUpToTheBatchSize() {
        List<ProviderCandidate> candidates = List.of(
                new ProviderCandidate(1L, 2.9700, -75.3100, 5),
                new ProviderCandidate(2L, 2.9300, -75.2800, 5),
                new ProviderCandidate(3L, 2.9350, -75.2900, 5),
                new ProviderCandidate(4L, 2.9200, -75.2700, 5),
                new ProviderCandidate(5L, 2.9500, -75.3000, 5),
                new ProviderCandidate(6L, 2.9000, -75.2600, 5));

        List<RankedCandidate> batch = policy.nextBatch(matching, candidates, Set.of());

        assertThat(batch).hasSize(5);
        assertThat(batch).extracting(RankedCandidate::providerId).containsExactly(2L, 3L, 4L, 5L, 6L);
        assertThat(batch).extracting(RankedCandidate::distanceMeters).isSorted();
    }

    @Test
    void skipsFarApproximateAndAlreadyOfferedProviders() {
        List<ProviderCandidate> candidates = List.of(
                new ProviderCandidate(1L, 3.1000, -75.2800, 5),    // ~19 km
                new ProviderCandidate(2L, 2.9300, -75.2800, 40),   // lectura aproximada
                new ProviderCandidate(3L, 2.9300, -75.2800, 15),   // justo en el límite de precisión
                new ProviderCandidate(4L, 2.9300, -75.2800, 5),    // ya recibió la oferta
                new ProviderCandidate(null, 2.9300, -75.2800, 5)); // dato incompleto

        List<RankedCandidate> batch = policy.nextBatch(matching, candidates, Set.of(4L));

        assertThat(batch).extracting(RankedCandidate::providerId).containsExactly(3L);
    }

    @Test
    void tiesAreBrokenByProviderIdAndDuplicatesRemoved() {
        List<ProviderCandidate> candidates = List.of(
                new ProviderCandidate(9L, 2.9300, -75.2800, 5),
                new ProviderCandidate(8L, 2.9300, -75.2800, 5),
                new ProviderCandidate(8L, 2.9300, -75.2800, 5));

        assertThat(policy.nextBatch(matching, candidates, Set.of()))
                .extracting(RankedCandidate::providerId).containsExactly(8L, 9L);
    }

    @Test
    void usesTheConfiguredValues() {
        CandidatePolicy small = new CandidatePolicy(
                new DispatchProperties(1, Duration.ofSeconds(30), 1, Duration.ofMinutes(5), Duration.ofMinutes(5)));
        List<ProviderCandidate> candidates = List.of(
                new ProviderCandidate(1L, 2.9300, -75.2800, 5),   // ~360 m
                new ProviderCandidate(2L, 2.9350, -75.2900, 5),   // ~1,2 km: fuera de 1 km
                new ProviderCandidate(3L, 2.9280, -75.2820, 5));

        assertThat(small.nextBatch(matching, candidates, Set.of()))
                .extracting(RankedCandidate::providerId).containsExactly(3L);
    }
}
