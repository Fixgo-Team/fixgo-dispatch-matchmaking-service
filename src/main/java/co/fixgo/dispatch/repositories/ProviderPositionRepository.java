package co.fixgo.dispatch.repositories;

import co.fixgo.dispatch.models.ProviderPosition;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Última posición de cada profesional (RF4.10).
 */
public interface ProviderPositionRepository extends JpaRepository<ProviderPosition, Long> {
}
