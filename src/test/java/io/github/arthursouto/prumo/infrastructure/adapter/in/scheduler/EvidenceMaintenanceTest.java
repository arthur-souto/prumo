package io.github.arthursouto.prumo.infrastructure.adapter.in.scheduler;

import io.github.arthursouto.prumo.application.port.in.CleanOrphanEvidenceFilesUseCase;
import io.github.arthursouto.prumo.application.port.in.OptimizeStoredEvidencesUseCase;
import io.github.arthursouto.prumo.application.port.in.result.OrphanCleanup;
import io.github.arthursouto.prumo.application.port.in.result.StoredOptimization;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EvidenceMaintenanceTest {

    private final OptimizeStoredEvidencesUseCase optimize = mock(OptimizeStoredEvidencesUseCase.class);
    private final CleanOrphanEvidenceFilesUseCase clean = mock(CleanOrphanEvidenceFilesUseCase.class);

    {
        when(optimize.execute()).thenReturn(new StoredOptimization(0, 0, 0, 0));
        when(clean.execute()).thenReturn(new OrphanCleanup(0, 0, 0, false));
    }

    @Test
    void convertsTheStoredFilesFirstAndThenCleansUp() {
        new EvidenceMaintenance(optimize, clean, true, true, true).run();

        InOrder order = inOrder(optimize, clean);
        order.verify(optimize).execute();
        order.verify(clean).execute();
    }

    @Test
    void withTheWebpConversionOffTheStoredFilesAreNotTouched() {
        new EvidenceMaintenance(optimize, clean, false, true, true).run();

        verify(optimize, never()).execute();
        verify(clean).execute();
    }

    @Test
    void eachPartCanBeTurnedOffOnItsOwn() {
        new EvidenceMaintenance(optimize, clean, true, false, true).run();
        verify(optimize, never()).execute();

        new EvidenceMaintenance(optimize, clean, true, true, false).run();
        verify(optimize).execute();
        verify(clean).execute();
    }
}
