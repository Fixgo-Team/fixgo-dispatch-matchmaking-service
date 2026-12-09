package co.fixgo.dispatch.clients;

import java.math.BigDecimal;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Implementación TEMPORAL mientras se integra Google Maps y el catálogo de zonas: si DEFAULT_ZONE_ID está
 * configurada, todo punto de Huila cae en esa zona; si no, la zona nunca se resuelve y la app pide municipio y barrio.
 * Se reemplaza por un cliente real sin tocar los servicios.
 */
@Component
public class FakeZoneResolver implements ZoneResolver {

    private static final Logger log = LoggerFactory.getLogger(FakeZoneResolver.class);

    // Rectángulo aproximado del departamento del Huila
    private static final double MIN_LAT = 1.5, MAX_LAT = 3.9, MIN_LON = -76.7, MAX_LON = -74.4;

    private final Long defaultZoneId;

    public FakeZoneResolver(@Value("${fixgo.zones.default-zone-id:#{null}}") Long defaultZoneId) {
        this.defaultZoneId = defaultZoneId;
    }

    @Override
    public Optional<Long> resolveZone(BigDecimal latitude, BigDecimal longitude) {
        double lat = latitude.doubleValue(), lon = longitude.doubleValue();
        boolean inHuila = lat >= MIN_LAT && lat <= MAX_LAT && lon >= MIN_LON && lon <= MAX_LON;
        Optional<Long> zone = inHuila ? Optional.ofNullable(defaultZoneId) : Optional.empty();
        log.warn("Zona simulada para ({}, {}): {}", latitude, longitude, zone.map(String::valueOf).orElse("sin resolver"));
        return zone;
    }
}
