package co.fixgo.dispatch.repositories;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.fixgo.dispatch.models.Matching;
import co.fixgo.dispatch.models.MatchingStatus;
import co.fixgo.dispatch.models.Offer;
import co.fixgo.dispatch.models.OfferStatus;
import co.fixgo.dispatch.support.MySqlContainerConfig;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Prueba las tablas matchings y offers contra un MySQL 8 real: las reglas de BD-05 se cumplen aunque el código falle.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MySqlContainerConfig.class)
class DispatchRepositoryIT {

    @Autowired
    private MatchingRepository matchings;

    @Autowired
    private OfferRepository offers;

    @Autowired
    private JdbcTemplate jdbc;

    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private Matching matching;

    @BeforeEach
    void setUp() {
        matching = matchings.saveAndFlush(new Matching(10L, 7L, 3L, new BigDecimal("2.927300"),
                new BigDecimal("-75.281900"), now));
    }

    private Offer offer(Long providerId) {
        return new Offer(matching, providerId, 1, 360, now, now.plusSeconds(60));
    }

    @Test
    void savesAndFindsMatchingsAndOffers() {
        offers.saveAllAndFlush(java.util.List.of(offer(101L), offer(102L)));

        assertThat(matchings.findByRequestId(10L)).isPresent();
        assertThat(matchings.lockByRequestId(10L)).isPresent();
        assertThat(matchings.lockById(matching.getId())).isPresent();
        assertThat(matchings.lockForProcessing(matching.getId())).isPresent();
        assertThat(offers.findProviderIdsByMatchingId(matching.getId())).containsExactlyInAnyOrder(101L, 102L);
        assertThat(offers.findByProviderIdAndStatusOrderBySentAtDesc(101L, OfferStatus.OFFERED)).hasSize(1);
        assertThat(offers.countByMatchingIdAndStatus(matching.getId(), OfferStatus.OFFERED)).isEqualTo(2);
        Long offerId = offers.findByMatchingIdOrderByIdAsc(matching.getId()).get(0).getId();
        assertThat(offers.findMatchingIdById(offerId)).contains(matching.getId());
    }

    @Test
    void oneMatchingPerRequest() {
        assertThatThrownBy(() -> matchings.saveAndFlush(new Matching(10L, 7L, 3L, new BigDecimal("2.9"),
                new BigDecimal("-75.2"), now))).isInstanceOf(DataAccessException.class);
    }

    @Test
    void anOfferGoesToEachProviderOnce() {
        offers.saveAndFlush(offer(101L));

        assertThatThrownBy(() -> offers.saveAndFlush(offer(101L))).isInstanceOf(DataAccessException.class);
    }

    @Test
    void neverTwoAcceptedOffersForTheSameRequest() {
        Offer first = offers.saveAndFlush(offer(101L));
        Offer second = offers.saveAndFlush(offer(102L));
        jdbc.update("UPDATE offers SET status = 'ACCEPTED' WHERE id = ?", first.getId());

        assertThatThrownBy(() -> jdbc.update("UPDATE offers SET status = 'ACCEPTED' WHERE id = ?", second.getId()))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void onlyAnAssignedMatchingHasAProvider() {
        assertThatThrownBy(() -> jdbc.update("UPDATE matchings SET assigned_provider_id = 101 WHERE id = ?",
                matching.getId())).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE matchings SET status = 'ASSIGNED' WHERE id = ?",
                matching.getId())).isInstanceOf(DataAccessException.class);
    }

    @Test
    void withdrawOpenKeepsTheAcceptedOne() {
        Offer keep = offers.saveAndFlush(offer(101L));
        offers.saveAndFlush(offer(102L));
        offers.saveAndFlush(offer(103L));

        assertThat(offers.withdrawOpen(matching.getId(), keep.getId())).isEqualTo(2);
        assertThat(offers.findById(keep.getId())).get().extracting(Offer::getStatus).isEqualTo(OfferStatus.OFFERED);
        assertThat(offers.withdrawOpen(matching.getId(), null)).isEqualTo(1);
    }

    @Test
    void findsDueMatchings() {
        Instant unansweredLimit = now.minus(Duration.ofMinutes(10));
        Instant expireLimit = now.minus(Duration.ofMinutes(60));

        // Recién creado: la primera tanda vence ya
        assertThat(matchings.findDueIds(now, unansweredLimit, expireLimit)).containsExactly(matching.getId());

        // Con la tanda en curso y sin pasar los 10 min, no hay nada pendiente
        matching.startNextBatch(now.plusSeconds(60));
        matchings.saveAndFlush(matching);
        assertThat(matchings.findDueIds(now, unansweredLimit, expireLimit)).isEmpty();

        // Pasados los 10 min sin aceptación, toca avisar
        assertThat(matchings.findDueIds(now, now.plusSeconds(1), expireLimit)).containsExactly(matching.getId());

        // Cerrado, nunca vuelve a salir
        matching.withdraw(now);
        matchings.saveAndFlush(matching);
        assertThat(matchings.findDueIds(now.plusSeconds(3600), now.plusSeconds(3600), now.plusSeconds(3600))).isEmpty();
        assertThat(matchings.findById(matching.getId())).get()
                .extracting(Matching::getStatus).isEqualTo(MatchingStatus.WITHDRAWN);
    }
}
