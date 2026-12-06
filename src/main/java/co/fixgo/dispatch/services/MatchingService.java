package co.fixgo.dispatch.services;

import co.fixgo.dispatch.dto.MatchingResponseDTO;
import co.fixgo.dispatch.dto.StartMatchingDTO;
import co.fixgo.dispatch.security.CurrentActor;
import java.util.List;

/**
 * Emparejamiento de las urgencias (RF3.5, RF3.6).
 */
public interface MatchingService {

    /**
     * Registra el emparejamiento y responde de una vez; las tandas salen después con el temporizador (RNF-12).
     * Si la urgencia ya tenía emparejamiento, lo devuelve sin crear otro.
     */
    StartResult start(StartMatchingDTO dto, CurrentActor actor);

    MatchingResponseDTO findByRequest(Long requestId, CurrentActor actor);

    /** Retira las ofertas abiertas (urgencia cancelada o convertida a programada). Repetirla no cambia nada. */
    void withdraw(Long requestId, CurrentActor actor);

    /** Ids de los emparejamientos con una tanda, un aviso o un cierre pendiente. */
    List<Long> findDueMatchingIds();

    /** Hace el trabajo pendiente de un emparejamiento; si otra instancia lo tiene bloqueado, no hace nada. */
    void processDue(Long matchingId);

    /**
     * @param matching el emparejamiento
     * @param created  true si se creó en esta llamada
     */
    record StartResult(MatchingResponseDTO matching, boolean created) {
    }
}
