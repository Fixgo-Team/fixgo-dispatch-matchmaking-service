package co.fixgo.dispatch.repositories;

import co.fixgo.dispatch.models.AuditEntry;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Auditoría (BD-06). A propósito no extiende JpaRepository: solo se puede guardar y consultar, nunca editar ni borrar.
 */
public interface AuditLogRepository extends Repository<AuditEntry, Long> {

    AuditEntry save(AuditEntry entry);

    /** RF7.1: filtros opcionales (null = sin filtro), del más reciente al más antiguo. */
    @Query("SELECT a FROM AuditEntry a WHERE (:from IS NULL OR a.occurredAt >= :from) "
            + "AND (:to IS NULL OR a.occurredAt < :to) AND (:userId IS NULL OR a.userId = :userId) "
            + "AND (:action IS NULL OR a.action = :action) AND (:module IS NULL OR a.module = :module) "
            + "ORDER BY a.occurredAt DESC, a.id DESC")
    List<AuditEntry> search(@Param("from") Instant from, @Param("to") Instant to, @Param("userId") Long userId,
                            @Param("action") String action, @Param("module") String module, Pageable page);
}
