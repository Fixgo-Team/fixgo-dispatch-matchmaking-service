package co.fixgo.dispatch.services;

import co.fixgo.dispatch.dto.PositionDTO;
import co.fixgo.dispatch.dto.StartTrackingDTO;
import co.fixgo.dispatch.dto.TrackingViewDTO;
import co.fixgo.dispatch.security.CurrentActor;

/**
 * Posición en vivo y seguimiento de las solicitudes en camino (RF4.10 a RF4.12).
 */
public interface TrackingService {

    /** RF4.10: el profesional publica su posición; reemplaza la anterior. */
    void publishPosition(PositionDTO dto, CurrentActor actor);

    /** RF4.10: el profesional deja de publicar (no disponible y sin solicitud en camino); su posición se borra. */
    void clearPosition(CurrentActor actor);

    /** RF4.11: work-order-service avisa que la solicitud va en camino. Repetirla vuelve a activar el mismo seguimiento. */
    TrackingViewDTO start(StartTrackingDTO dto, CurrentActor actor);

    /** RF4.11: la solicitud dejó de ir en camino (llegó, se canceló). Repetirla no cambia nada. */
    void end(Long requestId, CurrentActor actor);

    /**
     * RF4.11, RF4.12 y RNF-19: solo el cliente de la solicitud, mientras el seguimiento está activo, el profesional
     * asignado y el administrador.
     */
    TrackingViewDTO view(Long requestId, CurrentActor actor);
}
