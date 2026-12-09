package co.fixgo.dispatch.services.impl;

import co.fixgo.dispatch.dto.AuditEntryDTO;
import co.fixgo.dispatch.exceptions.ForbiddenOperationException;
import co.fixgo.dispatch.exceptions.InvalidRequestDataException;
import co.fixgo.dispatch.models.AuditEntry;
import co.fixgo.dispatch.repositories.AuditLogRepository;
import co.fixgo.dispatch.security.ActorRole;
import co.fixgo.dispatch.security.CurrentActor;
import co.fixgo.dispatch.services.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * BD-06 y RNF-21: cada operación crítica deja un registro con quién, qué, dónde, resultado, cuándo e IP.
 * El registro va en la misma transacción de la operación: si esta se deshace, el registro también.
 */
@Service
public class AuditServiceImpl implements AuditService {

    static final int MAX_LIMIT = 500;
    private static final ZoneId COLOMBIA = ZoneId.of("America/Bogota");

    private final AuditLogRepository auditLog;
    private final Clock clock;

    public AuditServiceImpl(AuditLogRepository auditLog, Clock clock) {
        this.auditLog = auditLog;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void record(CurrentActor actor, String action, String module, Long entityId, String detail) {
        String cleanDetail = detail == null ? null : detail.length() > 255 ? detail.substring(0, 255) : detail;
        auditLog.save(new AuditEntry(actor.userId(), actor.role(), action, module, entityId, AuditEntry.Result.SUCCESS,
                cleanDetail, clientIp(), Instant.now(clock).truncatedTo(ChronoUnit.SECONDS)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEntryDTO> search(LocalDate from, LocalDate to, Long userId, String action, String module,
                                      int limit, CurrentActor actor) {
        if (!actor.is(ActorRole.ADMIN) && !actor.is(ActorRole.SERVICE)) {
            throw new ForbiddenOperationException("Solo el administrador consulta la auditoría.");
        }
        if (from != null && to != null && to.isBefore(from)) {
            throw new InvalidRequestDataException("to", "La fecha final no puede ser anterior a la inicial.");
        }
        int size = Math.max(1, Math.min(limit, MAX_LIMIT));
        Instant start = from == null ? null : from.atStartOfDay(COLOMBIA).toInstant();
        Instant end = to == null ? null : to.plusDays(1).atStartOfDay(COLOMBIA).toInstant();
        return auditLog.search(start, end, userId, blankToNull(action), blankToNull(module), PageRequest.of(0, size))
                .stream().map(AuditEntryDTO::from).toList();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** IP de quien hizo la petición; null si la operación no viene de una petición HTTP (por ejemplo, un temporizador). */
    static String clientIp() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        HttpServletRequest request = attributes.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        String ip = forwarded != null && !forwarded.isBlank() ? forwarded.split(",")[0].trim() : request.getRemoteAddr();
        return ip == null ? null : ip.length() > 45 ? ip.substring(0, 45) : ip;
    }
}
