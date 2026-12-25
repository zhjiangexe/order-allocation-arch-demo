package com.flowzati.archone.ordering.application.usecase;

import com.flowzati.archone.ordering.application.invocation.ListRecentOrdersQuery;
import com.flowzati.archone.ordering.application.store.OrderStore;
import com.flowzati.archone.ordering.domain.aggregate.Order;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ListRecentOrdersUsecase {

    private final OrderStore orderStore;

    public ListRecentOrdersUsecase(OrderStore orderStore) {
        this.orderStore = orderStore;
    }

    /** 依下單時間遞減取最近 N 筆；`limit` 的有效範圍是 HTTP 契約，由邊界層決定。 */
    public List<Order> listRecent(ListRecentOrdersQuery query) {
        return query.owners().unrestricted()
                ? orderStore.findRecent(query.limit())
                : orderStore.findRecent(query.owners().ownerIds(), query.limit());
    }
}
