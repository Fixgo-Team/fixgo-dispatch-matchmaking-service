package co.fixgo.dispatch.models;

import co.fixgo.dispatch.security.ActorRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Registro de auditoría (BD-06, RNF-21). Inmutable: todas las columnas son updatable = false.
 */
@Entity
@Table(name = "audit_log")
public class AuditEntry {

    /** Resultado de la operación auditada. */
    public enum Result { SUCCESS, FAILURE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @Column(name = "user_id", updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "user_role", updatable = false)
    private ActorRole userRole;

    @Column(name = "action", nullable = false, length = 60, updatable = false)
    private String action;

    @Column(name = "module", nullable = false, length = 40, updatable = false)
    private String module;

    @Column(name = "entity_id", updatable = false)
    private Long entityId;

    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false, updatable = false)
    private Result result;

    @Column(name = "detail", length = 255, updatable = false)
    private String detail;

    @Column(name = "ip", length = 45, updatable = false)
    private String ip;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected AuditEntry() {
    }

    public AuditEntry(Long userId, ActorRole userRole, String action, String module, Long entityId, Result result,
                      String detail, String ip, Instant occurredAt) {
        this.userId = userId;
        this.userRole = userRole;
        this.action = action;
        this.module = module;
        this.entityId = entityId;
        this.result = result;
        this.detail = detail;
        this.ip = ip;
        this.occurredAt = occurredAt;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public ActorRole getUserRole() {
        return userRole;
    }

    public String getAction() {
        return action;
    }

    public String getModule() {
        return module;
    }

    public Long getEntityId() {
        return entityId;
    }

    public Result getResult() {
        return result;
    }

    public String getDetail() {
        return detail;
    }

    public String getIp() {
        return ip;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
