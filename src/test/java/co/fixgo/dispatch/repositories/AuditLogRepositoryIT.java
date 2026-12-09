package co.fixgo.dispatch.repositories;

import static org.assertj.core.api.Assertions.assertThat;

import co.fixgo.dispatch.models.AuditEntry;
import co.fixgo.dispatch.security.ActorRole;
import co.fixgo.dispatch.support.MySqlContainerConfig;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

/**
 * La tabla audit_log (V9) contra MySQL 8 real: filtros opcionales y orden.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MySqlContainerConfig.class)
class AuditLogRepositoryIT {

    @Autowired
    private AuditLogRepository auditLog;

    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    private AuditEntry entry(Long userId, String action, Instant at) {
        return new AuditEntry(userId, ActorRole.CLIENT, action, "requests", 10L, AuditEntry.Result.SUCCESS, null,
                "127.0.0.1", at);
    }

    @Test
    void searchesWithOptionalFiltersNewestFirst() {
        auditLog.save(entry(55L, "REQUEST_CREATED", now.minusSeconds(120)));
        auditLog.save(entry(55L, "STATUS_CANCELLED", now.minusSeconds(60)));
        auditLog.save(entry(56L, "REQUEST_CREATED", now));
        PageRequest page = PageRequest.of(0, 10);

        assertThat(auditLog.search(null, null, null, null, null, page))
                .extracting(AuditEntry::getAction).containsExactly("REQUEST_CREATED", "STATUS_CANCELLED", "REQUEST_CREATED");
        assertThat(auditLog.search(null, null, 55L, null, null, page)).hasSize(2);
        assertThat(auditLog.search(null, null, null, "REQUEST_CREATED", "requests", page)).hasSize(2);
        assertThat(auditLog.search(now.minusSeconds(90), now, null, null, null, page))
                .extracting(AuditEntry::getAction).containsExactly("STATUS_CANCELLED");
        assertThat(auditLog.search(null, null, null, null, null, PageRequest.of(0, 1))).hasSize(1);
    }
}
