package co.fixgo.dispatch.clients;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * El resolvedor simulado: con DEFAULT_ZONE_ID, todo punto de Huila cae en esa zona; sin ella, nunca resuelve.
 */
class FakeZoneResolverTest {

    private static final BigDecimal NEIVA_LAT = new BigDecimal("2.927300");
    private static final BigDecimal NEIVA_LON = new BigDecimal("-75.281900");

    @Test
    void withADefaultZoneEveryPointInHuilaResolves() {
        FakeZoneResolver resolver = new FakeZoneResolver(3L);

        assertThat(resolver.resolveZone(NEIVA_LAT, NEIVA_LON)).contains(3L);
        assertThat(resolver.resolveZone(new BigDecimal("4.711000"), new BigDecimal("-74.072100"))).isEmpty(); // Bogotá
    }

    @Test
    void withoutADefaultZoneNothingResolves() {
        assertThat(new FakeZoneResolver(null).resolveZone(NEIVA_LAT, NEIVA_LON)).isEmpty();
    }
}
