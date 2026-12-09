package co.fixgo.dispatch.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

/**
 * Última posición de un profesional (RF4.10). Sin historial: cada lectura reemplaza la anterior (RNF-19).
 */
@Entity
@Table(name = "provider_positions")
public class ProviderPosition {

    @Id
    @Column(name = "provider_id", nullable = false, updatable = false)
    private Long providerId;

    @Column(name = "latitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "accuracy_meters", nullable = false, precision = 7, scale = 1)
    private BigDecimal accuracyMeters;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    protected ProviderPosition() {
    }

    public ProviderPosition(Long providerId) {
        this.providerId = providerId;
    }

    /** Reemplaza la lectura anterior. */
    public void update(BigDecimal latitude, BigDecimal longitude, BigDecimal accuracyMeters, Instant recordedAt) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.accuracyMeters = accuracyMeters;
        this.recordedAt = recordedAt;
    }

    /** IU-11: la posición está desactualizada si la última lectura es más vieja que el límite. */
    public boolean isStaleAt(Instant now, Duration limit) {
        return recordedAt.plus(limit).isBefore(now);
    }

    /** RNF-08: una lectura de más de 15 m es aproximada. */
    public boolean isApproximate(double maxAccuracyMeters) {
        return accuracyMeters.doubleValue() > maxAccuracyMeters;
    }

    public Long getProviderId() {
        return providerId;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public BigDecimal getAccuracyMeters() {
        return accuracyMeters;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}
