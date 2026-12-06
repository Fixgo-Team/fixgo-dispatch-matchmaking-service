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
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Oferta de una urgencia a un profesional, dentro de una tanda (RF3.5). Fechas en UTC.
 * La columna generada accepted_request_id (V1) la calcula MySQL y no se mapea: solo existe para el UNIQUE
 * que impide dos ofertas aceptadas para la misma urgencia.
 */
@Entity
@Table(name = "offers")
public class Offer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @Column(name = "matching_id", nullable = false, updatable = false)
    private Long matchingId;

    @Column(name = "request_id", nullable = false, updatable = false)
    private Long requestId;

    // Llave foránea lógica hacia provider-service (BD-03)
    @Column(name = "provider_id", nullable = false, updatable = false)
    private Long providerId;

    @Column(name = "batch_number", nullable = false, updatable = false)
    private int batchNumber;

    @Column(name = "distance_meters", nullable = false, updatable = false)
    private int distanceMeters;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    @Column(name = "batch_expires_at", nullable = false, updatable = false)
    private Instant batchExpiresAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private OfferStatus status = OfferStatus.OFFERED;

    @Column(name = "responded_at")
    private Instant respondedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Offer() {
    }

    public Offer(Matching matching, Long providerId, int batchNumber, int distanceMeters, Instant sentAt,
                 Instant batchExpiresAt) {
        this.matchingId = matching.getId();
        this.requestId = matching.getRequestId();
        this.providerId = providerId;
        this.batchNumber = batchNumber;
        this.distanceMeters = distanceMeters;
        this.sentAt = sentAt;
        this.batchExpiresAt = batchExpiresAt;
    }

    @PrePersist
    void onCreate() {
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }

    public boolean isOpen() {
        return status == OfferStatus.OFFERED;
    }

    public boolean belongsTo(Long provider) {
        return providerId.equals(provider);
    }

    public void accept(Instant now) {
        this.status = OfferStatus.ACCEPTED;
        this.respondedAt = now;
    }

    public void reject(Instant now) {
        this.status = OfferStatus.REJECTED;
        this.respondedAt = now;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getMatchingId() {
        return matchingId;
    }

    public Long getRequestId() {
        return requestId;
    }

    public Long getProviderId() {
        return providerId;
    }

    public int getBatchNumber() {
        return batchNumber;
    }

    public int getDistanceMeters() {
        return distanceMeters;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public Instant getBatchExpiresAt() {
        return batchExpiresAt;
    }

    public OfferStatus getStatus() {
        return status;
    }

    public void setStatus(OfferStatus status) {
        this.status = status;
    }

    public Instant getRespondedAt() {
        return respondedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
