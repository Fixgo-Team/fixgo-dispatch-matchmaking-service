package co.fixgo.dispatch.services.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.fixgo.dispatch.dto.AuditEntryDTO;
import co.fixgo.dispatch.exceptions.ForbiddenOperationException;
import co.fixgo.dispatch.exceptions.InvalidRequestDataException;
import co.fixgo.dispatch.models.AuditEntry;
import co.fixgo.dispatch.repositories.AuditLogRepository;
import co.fixgo.dispatch.security.ActorRole;
import co.fixgo.dispatch.security.CurrentActor;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * BD-06: qué se guarda en cada registro y quién consulta la auditoría (RF7.1).
 */
class AuditServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:00:00.500Z");
    private static final CurrentActor CLIENT = new CurrentActor(55L, ActorRole.CLIENT);
    private static final CurrentActor ADMIN = new CurrentActor(1L, ActorRole.ADMIN);

    private final AuditLogRepository auditLog = mock(AuditLogRepository.class);
    private final AuditServiceImpl service = new AuditServiceImpl(auditLog, Clock.fixed(NOW, ZoneOffset.UTC));

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    private AuditEntry saved() {
        ArgumentCaptor<AuditEntry> captor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLog).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void recordsWhoWhatWhereAndTheIpOfTheRequest() {
        MockHttpServletRequest http = new MockHttpServletRequest();
        http.addHeader("X-Forwarded-For", "190.24.1.7, 10.0.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(http));

        service.record(CLIENT, "REQUEST_CREATED", "requests", 10L, "PENDING");

        AuditEntry entry = saved();
        assertThat(entry.getUserId()).isEqualTo(55L);
        assertThat(entry.getUserRole()).isEqualTo(ActorRole.CLIENT);
        assertThat(entry.getAction()).isEqualTo("REQUEST_CREATED");
        assertThat(entry.getModule()).isEqualTo("requests");
        assertThat(entry.getEntityId()).isEqualTo(10L);
        assertThat(entry.getResult()).isEqualTo(AuditEntry.Result.SUCCESS);
        assertThat(entry.getDetail()).isEqualTo("PENDING");
        assertThat(entry.getIp()).isEqualTo("190.24.1.7");
        assertThat(entry.getOccurredAt()).isEqualTo(Instant.parse("2026-12-09T15:00:00Z"));
    }

    @Test
    void withoutAnHttpRequestTheIpIsEmptyAndTheDetailFitsTheColumn() {
        service.record(new CurrentActor(null, ActorRole.SERVICE), "STATUS_EXPIRED", "requests", 10L, "x".repeat(300));

        AuditEntry entry = saved();
        assertThat(entry.getIp()).isNull();
        assertThat(entry.getDetail()).hasSize(255);
        assertThat(entry.getUserId()).isNull();
    }

    @Test
    void theRemoteAddressIsUsedWithoutAProxy() {
        MockHttpServletRequest http = new MockHttpServletRequest();
        http.setRemoteAddr("127.0.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(http));

        assertThat(AuditServiceImpl.clientIp()).isEqualTo("127.0.0.1");
    }

    @Test
    void theAdminSearchesWithFiltersInColombianDates() {
        AuditEntry entry = new AuditEntry(55L, ActorRole.CLIENT, "REQUEST_CREATED", "requests", 10L,
                AuditEntry.Result.SUCCESS, null, null, NOW);
        when(auditLog.search(any(), any(), eq(55L), eq("REQUEST_CREATED"), isNull(), any(Pageable.class)))
                .thenReturn(List.of(entry));

        List<AuditEntryDTO> found = service.search(LocalDate.parse("2026-12-09"), LocalDate.parse("2026-12-09"), 55L,
                " REQUEST_CREATED ", "  ", 9999, ADMIN);

        assertThat(found).singleElement().satisfies(dto -> {
            assertThat(dto.service()).isEqualTo("dispatch-matchmaking");
            assertThat(dto.action()).isEqualTo("REQUEST_CREATED");
        });
        ArgumentCaptor<Instant> from = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> to = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(auditLog).search(from.capture(), to.capture(), eq(55L), eq("REQUEST_CREATED"), isNull(), page.capture());
        assertThat(from.getValue()).isEqualTo(Instant.parse("2026-12-09T05:00:00Z"));
        assertThat(to.getValue()).isEqualTo(Instant.parse("2026-12-10T05:00:00Z"));
        assertThat(page.getValue().getPageSize()).isEqualTo(AuditServiceImpl.MAX_LIMIT);
    }

    @Test
    void onlyTheAdminAndTheSystemSearch() {
        assertThatThrownBy(() -> service.search(null, null, null, null, null, 10, CLIENT))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThat(service.search(null, null, null, null, null, 0, new CurrentActor(9L, ActorRole.SERVICE))).isEmpty();
        assertThatThrownBy(() -> service.search(LocalDate.parse("2026-12-09"), LocalDate.parse("2026-12-01"), null,
                null, null, 10, ADMIN)).isInstanceOf(InvalidRequestDataException.class);
    }
}
