package co.fixgo.dispatch.repositories;

import co.fixgo.dispatch.models.Matching;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

/**
 * Emparejamientos de las urgencias. Los bloqueos de fila evitan que dos instancias o dos profesionales
 * cambien el mismo emparejamiento a la vez (RNF-29).
 */
public interface MatchingRepository extends JpaRepository<Matching, Long> {

    Optional<Matching> findByRequestId(Long requestId);

    /** Bloquea el emparejamiento de una urgencia hasta terminar la transacción. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Matching m WHERE m.requestId = :requestId")
    Optional<Matching> lockByRequestId(@Param("requestId") Long requestId);

    /** Bloquea un emparejamiento por id, esperando si otra transacción lo tiene. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Matching m WHERE m.id = :id")
    Optional<Matching> lockById(@Param("id") Long id);

    /**
     * Bloquea un emparejamiento para el temporizador; si otra instancia ya lo tiene, lo salta (SKIP LOCKED)
     * y devuelve vacío.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("SELECT m FROM Matching m WHERE m.id = :id")
    Optional<Matching> lockForProcessing(@Param("id") Long id);

    /**
     * Emparejamientos con trabajo pendiente: una tanda vencida, el aviso de RF3.6 o el cierre después del aviso.
     *
     * @param now             instante actual
     * @param unansweredLimit los que empezaron antes de esto ya deben avisar al cliente
     * @param expireLimit     los avisados antes de esto ya deben cerrarse
     */
    @Query("SELECT m.id FROM Matching m WHERE "
            + "(m.status IN (co.fixgo.dispatch.models.MatchingStatus.SEARCHING, "
            + "co.fixgo.dispatch.models.MatchingStatus.UNANSWERED) AND m.nextBatchAt <= :now) "
            + "OR (m.status = co.fixgo.dispatch.models.MatchingStatus.SEARCHING AND m.startedAt <= :unansweredLimit) "
            + "OR (m.status = co.fixgo.dispatch.models.MatchingStatus.UNANSWERED AND m.unansweredAt <= :expireLimit) "
            + "ORDER BY m.id")
    List<Long> findDueIds(@Param("now") Instant now,
                          @Param("unansweredLimit") Instant unansweredLimit,
                          @Param("expireLimit") Instant expireLimit);
}
