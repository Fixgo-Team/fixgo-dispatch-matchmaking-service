package co.fixgo.dispatch.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Emparejamiento de una urgencia: dónde está, en qué tanda va y cuándo toca la siguiente (RF3.5, RF3.6).
 * Los plazos se guardan aquí (RNF-29) para que cualquier instancia pueda continuar el trabajo. Fechas en UTC.
 */
@Entity
@Table(name = "matchings")
public class Matching {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    // Llave foránea lógica hacia work-order-service (BD-03)
    @Column(name = "request_id", nullable = false, updatable = false)
    private Long requestId;

    @Column(name = "service_type_id", nullable = false, updatable = false)
    private Long serviceTypeId;

    @Column(name = "zone_id", nullable = false, updatable = false)
    private Long zoneId;

    @Column(name = "latitude", nullable = false, updatable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, updatable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private MatchingStatus status = MatchingStatus.SEARCHING;

    @Column(name = "current_batch", nullable = false)
    private int currentBatch;

    @Column(name = "next_batch_at")
    private Instant nextBatchAt;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "unanswered_at")
    private Instant unansweredAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "assigned_provider_id")
    private Long assignedProviderId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Matching() {
    }

    /** Emparejamiento nuevo: la primera tanda se envía apenas pase el temporizador (RNF-12). */
    public Matching(Long requestId, Long serviceTypeId, Long zoneId, BigDecimal latitude, BigDecimal longitude,
                    Instant now) {
        this.requestId = requestId;
        this.serviceTypeId = serviceTypeId;
        this.zoneId = zoneId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.startedAt = now;
        this.nextBatchAt = now;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    /** Pasa a la tanda siguiente y fija cuándo vence. */
    public int startNextBatch(Instant nextBatchAt) {
        this.currentBatch++;
        this.nextBatchAt = nextBatchAt;
        return currentBatch;
    }

    /** Un profesional aceptó (RF3.5). */
    public void assign(Long providerId, Instant now) {
        this.status = MatchingStatus.ASSIGNED;
        this.assignedProviderId = providerId;
        close(now);
    }

    /** Nadie aceptó a tiempo o no hubo candidatos: se avisó al cliente (RF3.6). */
    public void markUnanswered(Instant now) {
        this.status = MatchingStatus.UNANSWERED;
        this.unansweredAt = now;
    }

    /** Terminó el tiempo extra después del aviso (RF3.6). */
    public void expire(Instant now) {
        this.status = MatchingStatus.EXPIRED;
        close(now);
    }

    /** Urgencia cancelada o convertida a programada (RF3.4, RF3.6). */
    public void withdraw(Instant now) {
        this.status = MatchingStatus.WITHDRAWN;
        close(now);
    }

    private void close(Instant now) {
        this.closedAt = now;
        this.nextBatchAt = null;
    }

    public boolean isClosed() {
        return closedAt != null;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getRequestId() {
        return requestId;
    }

    public Long getServiceTypeId() {
        return serviceTypeId;
    }

    public Long getZoneId() {
        return zoneId;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public MatchingStatus getStatus() {
        return status;
    }

    public void setStatus(MatchingStatus status) {
        this.status = status;
    }

    public int getCurrentBatch() {
        return currentBatch;
    }

    public Instant getNextBatchAt() {
        return nextBatchAt;
    }

    public void setNextBatchAt(Instant nextBatchAt) {
        this.nextBatchAt = nextBatchAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getUnansweredAt() {
        return unansweredAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public Long getAssignedProviderId() {
        return assignedProviderId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
