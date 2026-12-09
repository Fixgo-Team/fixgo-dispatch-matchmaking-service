package co.fixgo.dispatch.repositories;

import co.fixgo.dispatch.models.Tracking;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Seguimientos de las solicitudes en camino (RF4.11).
 */
public interface TrackingRepository extends JpaRepository<Tracking, Long> {

    Optional<Tracking> findByRequestId(Long requestId);
}
