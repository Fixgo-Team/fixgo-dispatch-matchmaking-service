package co.fixgo.dispatch.repositories;

import co.fixgo.dispatch.models.Offer;
import co.fixgo.dispatch.models.OfferStatus;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Ofertas de las urgencias. Toda escritura se hace con el emparejamiento bloqueado.
 */
public interface OfferRepository extends JpaRepository<Offer, Long> {

    List<Offer> findByProviderIdAndStatusOrderBySentAtDesc(Long providerId, OfferStatus status);

    List<Offer> findByMatchingIdOrderByIdAsc(Long matchingId);

    long countByMatchingIdAndStatus(Long matchingId, OfferStatus status);

    /** Emparejamiento de una oferta, sin cargarla (se carga después de bloquear el emparejamiento). */
    @Query("SELECT o.matchingId FROM Offer o WHERE o.id = :id")
    Optional<Long> findMatchingIdById(@Param("id") Long id);

    /** Profesionales a quienes ya se les ofreció la urgencia (RF3.5: una vez por profesional). */
    @Query("SELECT o.providerId FROM Offer o WHERE o.matchingId = :matchingId")
    Set<Long> findProviderIdsByMatchingId(@Param("matchingId") Long matchingId);

    /**
     * Retira las ofertas abiertas de un emparejamiento, excepto una (RF3.5: se retiran a los demás al aceptar).
     *
     * @param exceptId id que no se toca; null para retirarlas todas
     * @return cuántas retiró
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Offer o SET o.status = co.fixgo.dispatch.models.OfferStatus.WITHDRAWN, "
            + "o.updatedAt = CURRENT_TIMESTAMP "
            + "WHERE o.matchingId = :matchingId AND o.status = co.fixgo.dispatch.models.OfferStatus.OFFERED "
            + "AND (:exceptId IS NULL OR o.id <> :exceptId)")
    int withdrawOpen(@Param("matchingId") Long matchingId, @Param("exceptId") Long exceptId);
}
