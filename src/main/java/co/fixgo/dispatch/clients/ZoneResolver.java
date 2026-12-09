package co.fixgo.dispatch.clients;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Resuelve la zona de un punto (RF2.9): geocodificación inversa con Google Maps y comparación con el catálogo de
 * zonas de service-catalog. Si no hay barrio que coincida se usa el municipio.
 */
public interface ZoneResolver {

    /**
     * @return id de la zona del catálogo; vacío si el punto no cae en ninguna zona conocida
     * @throws co.fixgo.dispatch.exceptions.DependencyUnavailableException si Maps o el catálogo no responden
     */
    Optional<Long> resolveZone(BigDecimal latitude, BigDecimal longitude);
}
