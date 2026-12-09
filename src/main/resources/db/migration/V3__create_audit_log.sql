-- V3: tabla de auditoría del servicio (BD-06, RNF-21, RF7.1).
-- Misma estructura en todos los servicios: usuario, acción, módulo, resultado, fecha y hora, e IP. auth-service
-- combina las de todos para el administrador (RF7.1). Solo admite inserciones; se conservan 12 meses (RNF-21).

CREATE TABLE audit_log (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NULL,
    user_role   ENUM('CLIENT', 'PROVIDER', 'ADMIN', 'SERVICE') NULL,
    action      VARCHAR(60)  NOT NULL,
    module      VARCHAR(40)  NOT NULL,
    entity_id   BIGINT       NULL,
    result      ENUM('SUCCESS', 'FAILURE') NOT NULL,
    detail      VARCHAR(255) NULL,
    ip          VARCHAR(45)  NULL,
    occurred_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_audit_log PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- RF7.1: filtros por fecha, usuario y acción
CREATE INDEX idx_audit_occurred ON audit_log (occurred_at);
CREATE INDEX idx_audit_user_occurred ON audit_log (user_id, occurred_at);
CREATE INDEX idx_audit_action_occurred ON audit_log (action, occurred_at);
