package com.flowzati.archone.inbound.infrastructure.configuration;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.application.usecase.MarkOverduePutawaysInteractor;
import com.flowzati.archone.inbound.application.usecase.MarkPutawayNeedsAttentionUsecase;
import com.flowzati.archone.inbound.application.usecase.ResendPendingPutawaysInteractor;
import com.flowzati.archone.inbound.application.usecase.ResendPutawayUsecase;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 組裝等待庫存增加時的重送與期限檢查。 */
@Configuration(proxyBeanMethods = false)
public class StockUpdateConfiguration {

    @Bean
    ResendPendingPutawaysInteractor resendPendingPutawaysInteractor(
            InboundOrderStore inboundOrderStore,
            ResendPutawayUsecase resendPutawayUsecase,
            BusinessClock clock,
            @Value("${archone.inbound.stock-update.resend-interval:10m}") Duration resendInterval) {
        return new ResendPendingPutawaysInteractor(inboundOrderStore, resendPutawayUsecase, clock, resendInterval);
    }

    @Bean
    MarkOverduePutawaysInteractor markOverduePutawaysInteractor(
            InboundOrderStore inboundOrderStore,
            MarkPutawayNeedsAttentionUsecase markPutawayNeedsAttentionUsecase,
            BusinessClock clock,
            @Value("${archone.inbound.stock-update.attention-after:30m}") Duration attentionAfter) {
        return new MarkOverduePutawaysInteractor(
                inboundOrderStore, markPutawayNeedsAttentionUsecase, clock, attentionAfter);
    }
}
