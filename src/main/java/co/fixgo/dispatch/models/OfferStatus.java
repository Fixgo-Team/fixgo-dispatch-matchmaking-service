package co.fixgo.dispatch.models;

/**
 * Estados de una oferta (fixgo-docs, 06-data/models.md). REJECTED se agrega para registrar que el
 * profesional la descartó; los identificadores siguen pendientes (Q-017).
 */
public enum OfferStatus {

    OFFERED,

    ACCEPTED,

    REJECTED,

    WITHDRAWN
}
