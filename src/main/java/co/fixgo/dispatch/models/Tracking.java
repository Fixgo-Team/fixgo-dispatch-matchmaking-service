package co.fixgo.dispatch.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Seguimiento de una solicitud en camino (RF4.11): quién va, para qué cliente y hacia dónde.
 */
@Entity
@Table(name = "trackings")
public class Tracking {

    /** Estados del seguimiento. */
    public enum Status { ACTIVE, ENDED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @Column(name = "request_id", nullable = false, updatable = false)
    private Long requestId;

    @Column(name = "provider_id", nullable = false)
    private Long providerId;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "dest_latitude", precision = 9, scale = 6)
    private BigDecimal destLatitude;

    @Column(name = "dest_longitude", precision = 9, scale = 6)
    private BigDecimal destLongitude;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status = Status.ACTIVE;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    protected Tracking() {
    }

    public Tracking(Long requestId) {
        this.requestId = requestId;
    }

    /** Empieza (o vuelve a empezar) el seguimiento. */
    public void start(Long providerId, Long clientId, BigDecimal destLatitude, BigDecimal destLongitude, Instant now) {
        this.providerId = providerId;
        this.clientId = clientId;
        this.destLatitude = destLatitude;
        this.destLongitude = destLongitude;
        this.status = Status.ACTIVE;
        this.startedAt = now;
        this.endedAt = null;
    }

    public void end(Instant now) {
        this.status = Status.ENDED;
        this.endedAt = now;
    }

    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    public boolean hasDestination() {
        return destLatitude != null && destLongitude != null;
    }

    public Long getId() {
        return id;
    }

    public Long getRequestId() {
        return requestId;
    }

    public Long getProviderId() {
        return providerId;
    }

    public Long getClientId() {
        return clientId;
    }

    public BigDecimal getDestLatitude() {
        return destLatitude;
    }

    public BigDecimal getDestLongitude() {
        return destLongitude;
    }

    public Status getStatus() {
        return status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }
}
