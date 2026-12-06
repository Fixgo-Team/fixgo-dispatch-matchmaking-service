package co.fixgo.dispatch.controllers;

import co.fixgo.dispatch.dto.ApiResponse;
import co.fixgo.dispatch.dto.MatchingResponseDTO;
import co.fixgo.dispatch.dto.StartMatchingDTO;
import co.fixgo.dispatch.security.CurrentActorProvider;
import co.fixgo.dispatch.services.MatchingService;
import co.fixgo.dispatch.services.MatchingService.StartResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Endpoints que llama work-order-service para emparejar urgencias (SRS tabla 24). Solo recibe DTO y responde ApiResponse.
 */
@RestController
@RequestMapping("/api/v1/matchings")
@Tag(name = "Matchings", description = "Emparejamiento de urgencias (RF3.5, RF3.6)")
public class MatchingController {

    private final MatchingService matchingService;
    private final CurrentActorProvider actorProvider;

    public MatchingController(MatchingService matchingService, CurrentActorProvider actorProvider) {
        this.matchingService = matchingService;
        this.actorProvider = actorProvider;
    }

    @PostMapping
    @Operation(summary = "Emparejar una urgencia",
            description = "RF3.5. Solo SERVICE. Responde 202 apenas lo registra; las tandas salen después (RNF-12). "
                    + "Si la urgencia ya tenía emparejamiento responde 200 con el mismo.")
    public ResponseEntity<ApiResponse<MatchingResponseDTO>> start(@Valid @RequestBody StartMatchingDTO dto) {
        StartResult result = matchingService.start(dto, actorProvider.current());
        if (!result.created()) {
            return ResponseEntity.ok(new ApiResponse<>(result.matching()));
        }
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{requestId}").buildAndExpand(result.matching().requestId()).toUri();
        return ResponseEntity.accepted().location(location).body(new ApiResponse<>(result.matching()));
    }

    @GetMapping("/{requestId}")
    @Operation(summary = "Consultar el emparejamiento de una urgencia", description = "Solo SERVICE o ADMIN.")
    public ResponseEntity<ApiResponse<MatchingResponseDTO>> find(@PathVariable Long requestId) {
        return ResponseEntity.ok(new ApiResponse<>(matchingService.findByRequest(requestId, actorProvider.current())));
    }

    @PostMapping("/{requestId}/withdraw")
    @Operation(summary = "Retirar las ofertas de una urgencia",
            description = "RF3.4, RF3.6. Solo SERVICE. Urgencia cancelada o convertida a programada; repetirla no cambia nada.")
    public ResponseEntity<Void> withdraw(@PathVariable Long requestId) {
        matchingService.withdraw(requestId, actorProvider.current());
        return ResponseEntity.noContent().build();
    }
}
