-- V2: posición en vivo y seguimiento de las solicitudes en camino (RF4.10 a RF4.12).
-- El SRS ubica la posición en Firebase Realtime Database (BD-07); mientras se integra, vive aquí con las mismas
-- reglas: solo la última posición de cada profesional, sin historial (RNF-19), y se borra al dejar de publicar.

CREATE TABLE provider_positions (
    provider_id     BIGINT       NOT NULL,
    latitude        DECIMAL(9,6) NOT NULL,
    longitude       DECIMAL(9,6) NOT NULL,
    accuracy_meters DECIMAL(7,1) NOT NULL,
    recorded_at     TIMESTAMP    NOT NULL,

    -- Una sola fila por profesional: cada lectura reemplaza la anterior (RNF-19)
    CONSTRAINT pk_provider_positions PRIMARY KEY (provider_id),

    CONSTRAINT chk_pp_latitude CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_pp_longitude CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT chk_pp_accuracy CHECK (accuracy_meters >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE trackings (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    request_id       BIGINT       NOT NULL,
    provider_id      BIGINT       NOT NULL,
    client_id        BIGINT       NOT NULL,
    dest_latitude    DECIMAL(9,6) NULL,
    dest_longitude   DECIMAL(9,6) NULL,
    status           ENUM('ACTIVE', 'ENDED') NOT NULL DEFAULT 'ACTIVE',
    started_at       TIMESTAMP    NOT NULL,
    ended_at         TIMESTAMP    NULL,

    CONSTRAINT pk_trackings PRIMARY KEY (id),

    -- RF4.11: un seguimiento por solicitud
    CONSTRAINT uq_trackings_request UNIQUE (request_id),

    -- El destino va completo o no va
    CONSTRAINT chk_trackings_destination CHECK ((dest_latitude IS NULL) = (dest_longitude IS NULL)),

    CONSTRAINT chk_trackings_ended CHECK ((status = 'ENDED') = (ended_at IS NOT NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- RF4.10: seguimientos activos de un profesional
CREATE INDEX idx_trackings_provider_status ON trackings (provider_id, status);
