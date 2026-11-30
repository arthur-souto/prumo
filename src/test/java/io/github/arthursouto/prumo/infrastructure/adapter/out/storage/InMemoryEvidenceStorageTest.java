package io.github.arthursouto.prumo.infrastructure.adapter.out.storage;

import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.usecase.InMemoryEvidenceStorage;

/** The fake used by the use case tests keeps the same promises as the real drivers. */
class InMemoryEvidenceStorageTest extends EvidenceStorageContractTest {

    @Override
    protected EvidenceStoragePort createStorage() {
        return new InMemoryEvidenceStorage();
    }
}
