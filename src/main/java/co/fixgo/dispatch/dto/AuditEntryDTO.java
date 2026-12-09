package co.fixgo.dispatch.dto;

import co.fixgo.dispatch.models.AuditEntry;
import co.fixgo.dispatch.security.ActorRole;
import java.time.Instant;

/**
 * Registro de auditoría con la estructura común de todos los servicios (BD-06), para que auth-service los combine.
 */
public record AuditEntryDTO(Long id, String service, Long userId, ActorRole userRole, String action, String module,
                            Long entityId, AuditEntry.Result result, String detail, String ip, Instant occurredAt) {

    public static final String SERVICE = "dispatch-matchmaking";

    public static AuditEntryDTO from(AuditEntry e) {
        return new AuditEntryDTO(e.getId(), SERVICE, e.getUserId(), e.getUserRole(), e.getAction(), e.getModule(),
                e.getEntityId(), e.getResult(), e.getDetail(), e.getIp(), e.getOccurredAt());
    }
}
