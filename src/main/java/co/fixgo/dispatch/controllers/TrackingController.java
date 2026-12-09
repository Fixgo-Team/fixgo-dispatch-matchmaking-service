package co.fixgo.dispatch.controllers;

import co.fixgo.dispatch.dto.ApiResponse;
import co.fixgo.dispatch.dto.PositionDTO;
import co.fixgo.dispatch.dto.StartTrackingDTO;
import co.fixgo.dispatch.dto.TrackingViewDTO;
import co.fixgo.dispatch.security.CurrentActorProvider;
import co.fixgo.dispatch.services.TrackingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Posición en vivo del profesional y seguimiento de las solicitudes en camino (RF4.10 a RF4.12, IU-11, IU-12).
 */
@RestController
@Tag(name = "Tracking", description = "Posición en vivo y seguimiento (RF4.10 a RF4.12)")
public class TrackingController {

    private final TrackingService trackingService;
    private final CurrentActorProvider actorProvider;

    public TrackingController(TrackingService trackingService, CurrentActorProvider actorProvider) {
        this.trackingService = trackingService;
        this.actorProvider = actorProvider;
    }

    @PutMapping("/api/v1/positions/me")
    @Operation(summary = "Publicar mi posición",
            description = "RF4.10. Solo PROVIDER, cada 5 s mientras está disponible o tiene una solicitud en camino. "
                    + "Reemplaza la anterior; no se guarda historial (RNF-19).")
    public ResponseEntity<Void> publish(@Valid @RequestBody PositionDTO dto) {
        trackingService.publishPosition(dto, actorProvider.current());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/v1/positions/me")
    @Operation(summary = "Dejar de publicar mi posición", description = "RF4.10. Solo PROVIDER; la posición se borra.")
    public ResponseEntity<Void> clear() {
        trackingService.clearPosition(actorProvider.current());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/trackings")
    @Operation(summary = "Empezar el seguimiento de una solicitud en camino",
            description = "RF4.11. Solo SERVICE (work-order-service, al pasar a ON_THE_WAY). Repetirla reactiva el mismo.")
    public ResponseEntity<ApiResponse<TrackingViewDTO>> start(@Valid @RequestBody StartTrackingDTO dto) {
        return ResponseEntity.ok(new ApiResponse<>(trackingService.start(dto, actorProvider.current())));
    }

    @PostMapping("/api/v1/trackings/{requestId}/end")
    @Operation(summary = "Terminar el seguimiento", description = "RF4.11. Solo SERVICE. Repetirla no cambia nada.")
    public ResponseEntity<Void> end(@PathVariable Long requestId) {
        trackingService.end(requestId, actorProvider.current());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/trackings/{requestId}")
    @Operation(summary = "Ver el seguimiento",
            description = "RF4.11, RF4.12 y RNF-19. El cliente de la solicitud (solo mientras va en camino), el profesional "
                    + "asignado y el administrador. Incluye si la posición está desactualizada (>30 s) o es aproximada (>15 m), "
                    + "y la distancia; sin ruta de Maps, en línea recta y sin tiempo de llegada (RNF-14).")
    public ResponseEntity<ApiResponse<TrackingViewDTO>> view(@PathVariable Long requestId) {
        return ResponseEntity.ok(new ApiResponse<>(trackingService.view(requestId, actorProvider.current())));
    }
}
