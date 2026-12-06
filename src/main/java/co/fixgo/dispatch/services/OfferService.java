package co.fixgo.dispatch.services;

import co.fixgo.dispatch.dto.OfferResponseDTO;
import co.fixgo.dispatch.security.CurrentActor;
import java.util.List;

/**
 * Respuesta de los profesionales a las ofertas de urgencia (RF3.5).
 */
public interface OfferService {

    /** Ofertas abiertas del profesional que llama. */
    List<OfferResponseDTO> findMine(CurrentActor actor);

    /** El primero que acepta queda asignado y la oferta se retira a los demás (RF3.5). */
    OfferResponseDTO accept(Long offerId, CurrentActor actor);

    /** El profesional descarta la oferta. */
    OfferResponseDTO reject(Long offerId, CurrentActor actor);
}
