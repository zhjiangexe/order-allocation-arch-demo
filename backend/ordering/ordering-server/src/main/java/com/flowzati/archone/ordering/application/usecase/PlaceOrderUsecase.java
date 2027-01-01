package com.flowzati.archone.ordering.application.usecase;

import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.ordering.application.enums.OrderApplicationErrorCode;
import com.flowzati.archone.ordering.application.event.OrderPlaced;
import com.flowzati.archone.ordering.application.invocation.PlaceOrderCommand;
import com.flowzati.archone.ordering.application.port.OrderPlacedPublisher;
import com.flowzati.archone.ordering.application.result.OrderProductSource;
import com.flowzati.archone.ordering.application.store.OrderCarrierSourceStore;
import com.flowzati.archone.ordering.application.store.OrderProductSourceStore;
import com.flowzati.archone.ordering.application.store.OrderRecordStore;
import com.flowzati.archone.ordering.application.store.OrderStore;
import com.flowzati.archone.ordering.domain.aggregate.Order;
import com.flowzati.archone.ordering.domain.entity.OrderLine;
import com.flowzati.archone.ordering.domain.valueobject.DeliveryTerms;
import com.flowzati.archone.ordering.domain.valueobject.OrderRecord;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlaceOrderUsecase {

    private final OrderStore orderStore;
    private final OrderRecordStore orderRecordStore;
    private final OrderCarrierSourceStore orderCarrierSourceStore;
    private final OrderProductSourceStore orderProductSourceStore;
    private final BusinessClock clock;
    private final OrderPlacedPublisher orderPlacedPublisher;

    public PlaceOrderUsecase(
            OrderStore orderStore,
            OrderRecordStore orderRecordStore,
            OrderCarrierSourceStore orderCarrierSourceStore,
            OrderProductSourceStore orderProductSourceStore,
            BusinessClock clock,
            OrderPlacedPublisher orderPlacedPublisher) {
        this.orderStore = orderStore;
        this.orderRecordStore = orderRecordStore;
        this.orderCarrierSourceStore = orderCarrierSourceStore;
        this.orderProductSourceStore = orderProductSourceStore;
        this.clock = clock;
        this.orderPlacedPublisher = orderPlacedPublisher;
    }

    /**
     * 回傳整個 {@link Order} 而不只是 id，讓 HTTP 邊界能用與單筆查詢相同的表示型別回應下單
     * 結果——客戶端因此只需要一個訂單模型，而不是「建立時拿到一種、查詢時拿到另一種」。
     *
     * <p>不預先查詢 SKU 是否存在於主檔：行的 {@code (owner_id, sku_code)} 有外鍵，儲存層會
     * 擋下不存在的組合。多一層應用層檢查只能換到更好的錯誤訊息，不改變正確性，卻多了一條
     * 「檢查通過但寫入時已被刪除」的競爭路徑。
     *
     * <p>物流商則要先查：外鍵只擋得住不存在的，擋不住已經停用的，而停用是人會遇到的情況，
     * 值得一個說得出原因的錯誤。檢查之後才被停用的單照樣收下——停用只管之後的新訂單。
     */
    @Transactional
    public Order placeOrder(PlaceOrderCommand command) {
        // 先確認怎麼送與物流商互相對得上，再查那一家能不能用：自相矛盾的指示不該得到「物流商無法使用」。
        DeliveryTerms deliveryTerms = command.toDeliveryTerms();
        if (deliveryTerms.carrierId() != null && !orderCarrierSourceStore.isAvailable(deliveryTerms.carrierId())) {
            throw new ApplicationRuleViolationException(
                    OrderApplicationErrorCode.CARRIER_NOT_AVAILABLE,
                    "Carrier does not exist or is disabled: " + deliveryTerms.carrierId());
        }
        UUID orderId = IdGenerator.nextId();
        // 收單時刻一律取自我們的時鐘，不接受呼叫端提供：訂單先後的排序靠它，讓外部決定就等於
        // 讓外部決定誰先被配到貨。上游的下單時刻則原樣收下，不做修正也不在缺漏時補值。
        Instant receivedAt = clock.instant();
        Order placedOrder = Order.place(
                orderId,
                command.ownerId(),
                command.externalOrderNo(),
                deliveryTerms,
                toLines(command),
                receivedAt,
                command.placedAt());
        orderStore.save(placedOrder);
        orderRecordStore.save(OrderRecord.placed(placedOrder.getId(), command.userId()));
        orderPlacedPublisher.publish(new OrderPlaced(
                placedOrder.getId(),
                placedOrder.getOwnerId(),
                placedOrder.getDeliveryTerms().facilityId(),
                receivedAt));
        return placedOrder;
    }

    /** 行號依提交順序產生，從 1 起算。 */
    private List<OrderLine> toLines(PlaceOrderCommand command) {
        if (command.lines() == null) {
            throw new IllegalArgumentException("Order must contain at least one line");
        }
        Map<String, OrderProductSource> products = orderProductSourceStore.findBySkuCode(
                command.ownerId(),
                command.lines().stream()
                        .map(PlaceOrderCommand.Line::skuCode)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()));
        List<OrderLine> lines = new ArrayList<>();
        int lineNo = 1;
        for (PlaceOrderCommand.Line line : command.lines()) {
            lines.add(OrderLine.create(
                    IdGenerator.nextId(),
                    lineNo++,
                    command.ownerId(),
                    line.skuCode(),
                    line.quantity(),
                    minRemainingDays(line, products.get(line.skuCode()))));
        }
        return List.copyOf(lines);
    }

    /** 這張單沒有指定就用商品現在的設定，並固定在訂單上。主檔沒有的規格由外鍵擋下。 */
    private static Integer minRemainingDays(PlaceOrderCommand.Line line, OrderProductSource product) {
        if (product == null) {
            return line.minRemainingDays();
        }
        if (product.hasExpiryDate()) {
            return line.minRemainingDays() == null ? product.minRemainingDays() : line.minRemainingDays();
        }
        if (line.minRemainingDays() != null) {
            throw new ApplicationRuleViolationException(
                    OrderApplicationErrorCode.PRODUCT_HAS_NO_EXPIRY_DATE,
                    "Product has no expiry date, so remaining days cannot be required: " + line.skuCode());
        }
        return null;
    }
}
