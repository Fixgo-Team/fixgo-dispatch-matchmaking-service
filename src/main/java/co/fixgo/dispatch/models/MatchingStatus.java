package co.fixgo.dispatch.models;

/**
 * Estados del emparejamiento de una urgencia (RF3.5, RF3.6). Identificadores propuestos (Q-017).
 */
public enum MatchingStatus {

    /** Se envían tandas de ofertas. */
    SEARCHING,

    /** Un profesional aceptó y quedó asignado (RF3.5). */
    ASSIGNED,

    /** Nadie aceptó a tiempo o no hubo candidatos; se avisó al cliente y la oferta sigue abierta (RF3.6). */
    UNANSWERED,

    /** Pasó el tiempo extra después del aviso sin que nadie aceptara (RF3.6). */
    EXPIRED,

    /** work-order-service retiró las ofertas: urgencia cancelada o convertida a programada (RF3.4, RF3.6). */
    WITHDRAWN;

    /** true mientras un profesional todavía puede aceptar. */
    public boolean acceptsOffers() {
        return this == SEARCHING || this == UNANSWERED;
    }
}
