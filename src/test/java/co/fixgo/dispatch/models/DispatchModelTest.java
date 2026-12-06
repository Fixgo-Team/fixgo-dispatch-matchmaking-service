package co.fixgo.dispatch.models;

import static org.assertj.core.api.Assertions.assertThat;

import co.fixgo.dispatch.config.DispatchProperties;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/**
 * Transiciones del emparejamiento y de la oferta.
 */
class DispatchModelTest {

    private final Instant now = Instant.parse("2026-12-06T15:00:00Z");

    private Matching newMatching() {
        Matching m = new Matching(10L, 7L, 3L, new BigDecimal("2.9273"), new BigDecimal("-75.2819"), now);
        m.setId(1L);
        return m;
    }

    @Test
    void aNewMatchingIsSearchingAndDueRightAway() {
        Matching m = newMatching();

        assertThat(m.getStatus()).isEqualTo(MatchingStatus.SEARCHING);
        assertThat(m.getNextBatchAt()).isEqualTo(now);
        assertThat(m.getStartedAt()).isEqualTo(now);
        assertThat(m.getCurrentBatch()).isZero();
        assertThat(m.isClosed()).isFalse();
        assertThat(m.getRequestId()).isEqualTo(10L);
        assertThat(m.getServiceTypeId()).isEqualTo(7L);
        assertThat(m.getZoneId()).isEqualTo(3L);
        assertThat(m.getLatitude()).isEqualByComparingTo("2.9273");
        assertThat(m.getLongitude()).isEqualByComparingTo("-75.2819");
    }

    @Test
    void batchesAdvance() {
        Matching m = newMatching();

        assertThat(m.startNextBatch(now.plusSeconds(60))).isEqualTo(1);
        assertThat(m.startNextBatch(now.plusSeconds(120))).isEqualTo(2);
        assertThat(m.getNextBatchAt()).isEqualTo(now.plusSeconds(120));
    }

    @Test
    void assigningClosesTheMatching() {
        Matching m = newMatching();
        m.assign(101L, now);

        assertThat(m.getStatus()).isEqualTo(MatchingStatus.ASSIGNED);
        assertThat(m.getAssignedProviderId()).isEqualTo(101L);
        assertThat(m.getClosedAt()).isEqualTo(now);
        assertThat(m.getNextBatchAt()).isNull();
        assertThat(m.isClosed()).isTrue();
    }

    @Test
    void unansweredKeepsAcceptingUntilItExpires() {
        Matching m = newMatching();
        m.markUnanswered(now);

        assertThat(m.getStatus().acceptsOffers()).isTrue();
        assertThat(m.getUnansweredAt()).isEqualTo(now);
        assertThat(m.isClosed()).isFalse();

        m.expire(now.plusSeconds(3600));
        assertThat(m.getStatus()).isEqualTo(MatchingStatus.EXPIRED);
        assertThat(m.getStatus().acceptsOffers()).isFalse();
        assertThat(m.isClosed()).isTrue();
    }

    @Test
    void withdrawingClosesTheMatching() {
        Matching m = newMatching();
        m.withdraw(now);

        assertThat(m.getStatus()).isEqualTo(MatchingStatus.WITHDRAWN);
        assertThat(m.isClosed()).isTrue();
    }

    @Test
    void onlySearchingAndUnansweredAcceptOffers() {
        assertThat(MatchingStatus.SEARCHING.acceptsOffers()).isTrue();
        assertThat(MatchingStatus.UNANSWERED.acceptsOffers()).isTrue();
        assertThat(MatchingStatus.ASSIGNED.acceptsOffers()).isFalse();
        assertThat(MatchingStatus.EXPIRED.acceptsOffers()).isFalse();
        assertThat(MatchingStatus.WITHDRAWN.acceptsOffers()).isFalse();
    }

    @Test
    void offersCopyTheMatchingAndChangeStatus() {
        Matching m = newMatching();
        Offer offer = new Offer(m, 101L, 1, 360, now, now.plusSeconds(60));
        offer.setId(5L);

        assertThat(offer.getMatchingId()).isEqualTo(1L);
        assertThat(offer.getRequestId()).isEqualTo(10L);
        assertThat(offer.getBatchNumber()).isEqualTo(1);
        assertThat(offer.getDistanceMeters()).isEqualTo(360);
        assertThat(offer.getSentAt()).isEqualTo(now);
        assertThat(offer.getBatchExpiresAt()).isEqualTo(now.plusSeconds(60));
        assertThat(offer.isOpen()).isTrue();
        assertThat(offer.belongsTo(101L)).isTrue();
        assertThat(offer.belongsTo(102L)).isFalse();

        offer.accept(now);
        assertThat(offer.getStatus()).isEqualTo(OfferStatus.ACCEPTED);
        assertThat(offer.getRespondedAt()).isEqualTo(now);
        assertThat(offer.isOpen()).isFalse();

        Offer other = new Offer(m, 102L, 1, 900, now, now.plusSeconds(60));
        other.reject(now);
        assertThat(other.getStatus()).isEqualTo(OfferStatus.REJECTED);
    }

    @Test
    void lifecycleCallbacksFillTheTimestamps() {
        Matching m = newMatching();
        m.onCreate();
        assertThat(m.getCreatedAt()).isNotNull();
        assertThat(m.getUpdatedAt()).isEqualTo(m.getCreatedAt());
        m.onUpdate();
        assertThat(m.getUpdatedAt()).isNotNull();

        Offer offer = new Offer(m, 101L, 1, 360, now, now.plusSeconds(60));
        offer.onCreate();
        assertThat(offer.getUpdatedAt()).isNotNull();
        offer.onUpdate();
        assertThat(offer.getUpdatedAt()).isNotNull();
    }

    @Test
    void propertiesFallBackToTheSrsValues() {
        DispatchProperties defaults = DispatchProperties.defaults();

        assertThat(defaults.batchSize()).isEqualTo(5);
        assertThat(defaults.batchDuration()).isEqualTo(Duration.ofSeconds(60));
        assertThat(defaults.maxDistanceKm()).isEqualTo(15);
        assertThat(defaults.unansweredAfter()).isEqualTo(Duration.ofMinutes(10));
        assertThat(defaults.keepOpenAfterWarning()).isEqualTo(Duration.ofMinutes(60));
    }
}
