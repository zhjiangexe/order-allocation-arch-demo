package com.flowzati.archone.outbound.process.application.usecase;

import com.flowzati.archone.outbound.process.application.invocation.ListPutbackWorksQuery;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import com.flowzati.archone.outbound.process.application.store.PutbackWorkViewStore;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListPutbackWorksUsecase {

    private static final int LIMIT = 200;

    private final PutbackWorkViewStore putbackWorkViewStore;

    public ListPutbackWorksUsecase(PutbackWorkViewStore putbackWorkViewStore) {
        this.putbackWorkViewStore = putbackWorkViewStore;
    }

    @Transactional(readOnly = true)
    public List<PutbackWorkView> list(ListPutbackWorksQuery query) {
        return putbackWorkViewStore.findUnfinished(query.facilityId(), query.owners(), LIMIT);
    }
}
