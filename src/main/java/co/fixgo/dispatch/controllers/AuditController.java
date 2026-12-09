package co.fixgo.dispatch.controllers;

import co.fixgo.dispatch.dto.ApiResponse;
import co.fixgo.dispatch.dto.AuditEntryDTO;
import co.fixgo.dispatch.security.CurrentActorProvider;
import co.fixgo.dispatch.services.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consulta de la auditoría del servicio (RF7.1, BD-06). auth-service la combina con la de los demás servicios.
 */
@RestController
@RequestMapping("/api/v1/audit")
@Tag(name = "Audit", description = "Auditoría del servicio (RF7.1, BD-06)")
public class AuditController {

    private final AuditService auditService;
    private final CurrentActorProvider actorProvider;

    public AuditController(AuditService auditService, CurrentActorProvider actorProvider) {
        this.auditService = auditService;
        this.actorProvider = actorProvider;
    }

    @GetMapping
    @Operation(summary = "Consultar la auditoría",
            description = "RF7.1. Solo ADMIN o SERVICE (auth-service). Filtros opcionales: from y to (aaaa-mm-dd, inclusive, "
                    + "hora de Colombia), userId, action y module. Del más reciente al más antiguo; limit entre 1 y 500.")
    public ResponseEntity<ApiResponse<List<AuditEntryDTO>>> search(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String module,
            @RequestParam(defaultValue = "100") int limit) {
        return ResponseEntity.ok(new ApiResponse<>(
                auditService.search(from, to, userId, action, module, limit, actorProvider.current())));
    }
}
