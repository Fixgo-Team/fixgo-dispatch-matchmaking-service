package co.fixgo.dispatch.repositories;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.fixgo.dispatch.models.ProviderPosition;
import co.fixgo.dispatch.models.Tracking;
import co.fixgo.dispatch.support.MySqlContainerConfig;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Las tablas provider_positions y trackings (V2) contra MySQL 8 real.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MySqlContainerConfig.class)
class TrackingRepositoryIT {

    @Autowired
    private ProviderPositionRepository positions;

    @Autowired
    private TrackingRepository trackings;

    @Autowired
    private JdbcTemplate jdbc;

    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    @Test
    void eachReadingReplacesThePreviousOne() {
        ProviderPosition first = new ProviderPosition(201L);
        first.update(new BigDecimal("2.900000"), new BigDecimal("-75.200000"), new BigDecimal("8.0"), now);
        positions.saveAndFlush(first);
        ProviderPosition second = positions.findById(201L).orElseThrow();
        second.update(new BigDecimal("2.930000"), new BigDecimal("-75.280000"), new BigDecimal("5.0"), now.plusSeconds(5));
        positions.saveAndFlush(second);

        assertThat(positions.count()).isEqualTo(1);
        assertThat(positions.findById(201L)).get().extracting(ProviderPosition::getLatitude)
                .satisfies(lat -> assertThat(lat).isEqualByComparingTo("2.93"));
        positions.deleteById(201L);
        positions.flush();
        assertThat(positions.findById(201L)).isEmpty();
    }

    @Test
    void oneTrackingPerRequest() {
        Tracking tracking = new Tracking(10L);
        tracking.start(201L, 55L, new BigDecimal("2.927300"), new BigDecimal("-75.281900"), now);
        trackings.saveAndFlush(tracking);

        assertThat(trackings.findByRequestId(10L)).isPresent();
        Tracking duplicate = new Tracking(10L);
        duplicate.start(202L, 55L, null, null, now);
        assertThatThrownBy(() -> trackings.saveAndFlush(duplicate)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void theDatabaseRejectsAHalfDestinationOrAnEndedTrackingWithoutDate() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO trackings (request_id, provider_id, client_id, dest_latitude, "
                + "started_at) VALUES (20, 201, 55, 2.9, NOW())")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO trackings (request_id, provider_id, client_id, status, "
                + "started_at) VALUES (21, 201, 55, 'ENDED', NOW())")).isInstanceOf(DataAccessException.class);
    }
}
