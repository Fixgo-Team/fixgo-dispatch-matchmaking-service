-- V1: emparejamiento de urgencias y sus ofertas (RF3.5, RF3.6; fixgo-docs, 05-dispatch-matchmaking/data-model.md).
-- request_id, service_type_id, zone_id y provider_id son llaves foráneas LÓGICAS (BD-03): viven en otros servicios.
-- Los plazos de las tandas se guardan aquí (RNF-29) para que el temporizador no dependa de la memoria de una instancia.

CREATE TABLE matchings (
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    request_id           BIGINT       NOT NULL,
    service_type_id      BIGINT       NOT NULL,
    zone_id              BIGINT       NOT NULL,
    latitude             DECIMAL(9,6) NOT NULL,
    longitude            DECIMAL(9,6) NOT NULL,
    status               ENUM('SEARCHING', 'ASSIGNED', 'UNANSWERED', 'EXPIRED', 'WITHDRAWN') NOT NULL DEFAULT 'SEARCHING',
    current_batch        INT          NOT NULL DEFAULT 0,
    next_batch_at        TIMESTAMP    NULL,
    started_at           TIMESTAMP    NOT NULL,
    unanswered_at        TIMESTAMP    NULL,
    closed_at            TIMESTAMP    NULL,
    assigned_provider_id BIGINT       NULL,
    created_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT pk_matchings PRIMARY KEY (id),

    -- RF3.5: un solo emparejamiento por urgencia (la llamada repetida devuelve el mismo)
    CONSTRAINT uq_matchings_request UNIQUE (request_id),

    CONSTRAINT chk_matchings_latitude CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_matchings_longitude CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT chk_matchings_batch CHECK (current_batch >= 0),

    -- RF3.5: solo una urgencia asignada tiene profesional
    CONSTRAINT chk_matchings_assigned CHECK ((status = 'ASSIGNED') = (assigned_provider_id IS NOT NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- Temporizador: emparejamientos con una tanda o un aviso pendiente
CREATE INDEX idx_matchings_status_next_batch ON matchings (status, next_batch_at);

CREATE TABLE offers (
    id                  BIGINT    NOT NULL AUTO_INCREMENT,
    matching_id         BIGINT    NOT NULL,
    request_id          BIGINT    NOT NULL,
    provider_id         BIGINT    NOT NULL,
    batch_number        INT       NOT NULL,
    distance_meters     INT       NOT NULL,
    sent_at             TIMESTAMP NOT NULL,
    batch_expires_at    TIMESTAMP NOT NULL,
    status              ENUM('OFFERED', 'ACCEPTED', 'REJECTED', 'WITHDRAWN') NOT NULL DEFAULT 'OFFERED',
    responded_at        TIMESTAMP NULL,
    accepted_request_id BIGINT GENERATED ALWAYS AS (CASE WHEN status = 'ACCEPTED' THEN request_id END) STORED,
    updated_at          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT pk_offers PRIMARY KEY (id),

    -- RF3.5: a cada profesional se le ofrece una urgencia una sola vez
    CONSTRAINT uq_offers_request_provider UNIQUE (request_id, provider_id),

    -- RF3.5: el primero que acepta queda asignado; nunca dos ofertas aceptadas para la misma urgencia
    CONSTRAINT uq_offers_accepted_request UNIQUE (accepted_request_id),

    CONSTRAINT chk_offers_batch CHECK (batch_number >= 1),

    -- RF3.5: el límite de 15 km se valida en la aplicación porque es configurable
    CONSTRAINT chk_offers_distance CHECK (distance_meters >= 0),

    CONSTRAINT chk_offers_expiry CHECK (batch_expires_at > sent_at),

    CONSTRAINT fk_offers_matchings
        FOREIGN KEY (matching_id) REFERENCES matchings (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- Ofertas abiertas de un profesional (su bandeja de urgencias)
CREATE INDEX idx_offers_provider_status ON offers (provider_id, status);

-- Ofertas de un emparejamiento por estado (retirar las abiertas al asignar o cerrar)
CREATE INDEX idx_offers_matching_status ON offers (matching_id, status);
