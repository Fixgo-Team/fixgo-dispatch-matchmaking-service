package co.fixgo.dispatch.services;

import co.fixgo.dispatch.dto.AuditEntryDTO;
import co.fixgo.dispatch.security.CurrentActor;
import java.time.LocalDate;
import java.util.List;

/**
 * Auditoría del servicio (BD-06, RNF-21, RF7.1).
 */
public interface AuditService {

    /** Registra una operación exitosa de quien llama. */
    void record(CurrentActor actor, String action, String module, Long entityId, String detail);

    /**
     * RF7.1: consulta con filtros opcionales, del más reciente al más antiguo, con un máximo de registros.
     * Solo el administrador y el sistema (auth-service combina la auditoría de todos los servicios).
     */
    List<AuditEntryDTO> search(LocalDate from, LocalDate to, Long userId, String action, String module, int limit,
                               CurrentActor actor);
}
