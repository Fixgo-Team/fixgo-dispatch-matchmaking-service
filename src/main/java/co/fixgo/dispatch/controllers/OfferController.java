package co.fixgo.dispatch.controllers;

import co.fixgo.dispatch.dto.ApiResponse;
import co.fixgo.dispatch.dto.OfferResponseDTO;
import co.fixgo.dispatch.security.CurrentActorProvider;
import co.fixgo.dispatch.services.OfferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints del profesional para responder a las ofertas de urgencia (RF3.5, IU-08).
 */
@RestController
@RequestMapping("/api/v1/offers")
@Tag(name = "Offers", description = "Ofertas de urgencia a los profesionales (RF3.5)")
public class OfferController {

    private final OfferService offerService;
    private final CurrentActorProvider actorProvider;

    public OfferController(OfferService offerService, CurrentActorProvider actorProvider) {
        this.offerService = offerService;
        this.actorProvider = actorProvider;
    }

    @GetMapping("/mine")
    @Operation(summary = "Mis ofertas abiertas", description = "Solo PROVIDER.")
    public ResponseEntity<ApiResponse<List<OfferResponseDTO>>> findMine() {
        return ResponseEntity.ok(new ApiResponse<>(offerService.findMine(actorProvider.current())));
    }

    @PostMapping("/{offerId}/accept")
    @Operation(summary = "Aceptar una oferta",
            description = "RF3.5. Solo el profesional de la oferta. El primero que acepta queda asignado; "
                    + "a los demás se les retira la oferta. Si alguien ganó antes, responde 409.")
    public ResponseEntity<ApiResponse<OfferResponseDTO>> accept(@PathVariable Long offerId) {
        return ResponseEntity.ok(new ApiResponse<>(offerService.accept(offerId, actorProvider.current())));
    }

    @PostMapping("/{offerId}/reject")
    @Operation(summary = "Descartar una oferta", description = "RF3.5. Solo el profesional de la oferta.")
    public ResponseEntity<ApiResponse<OfferResponseDTO>> reject(@PathVariable Long offerId) {
        return ResponseEntity.ok(new ApiResponse<>(offerService.reject(offerId, actorProvider.current())));
    }
}
