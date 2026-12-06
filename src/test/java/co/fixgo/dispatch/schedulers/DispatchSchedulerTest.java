package co.fixgo.dispatch.schedulers;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.fixgo.dispatch.services.MatchingService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Un emparejamiento con error no frena a los demás.
 */
@ExtendWith(MockitoExtension.class)
class DispatchSchedulerTest {

    @Mock
    private MatchingService matchingService;

    @Test
    void processesEveryDueMatchingEvenIfOneFails() {
        when(matchingService.findDueMatchingIds()).thenReturn(List.of(1L, 2L));
        doThrow(new IllegalStateException("falla")).when(matchingService).processDue(1L);

        new DispatchScheduler(matchingService).tick();

        verify(matchingService).processDue(1L);
        verify(matchingService).processDue(2L);
    }
}
