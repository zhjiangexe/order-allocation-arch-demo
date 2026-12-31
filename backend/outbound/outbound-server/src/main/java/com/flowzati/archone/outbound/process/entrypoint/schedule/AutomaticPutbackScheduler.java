package com.flowzati.archone.outbound.process.entrypoint.schedule;

import com.flowzati.archone.outbound.process.application.usecase.ProcessCancellingShipmentsInteractor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 已開始揀貨的出貨單取消後，由系統代替現場確認「找到貨、放回儲位」，讓取消能夠完成。
 *
 * <p>放回還沒有人員畫面，所以預設開啟，而且不跟著倉庫模擬的開關：關閉模擬、由人員揀貨時，取消的單一樣要能結束。
 * 放回畫面完成後，這個排程就會移除。
 */
@Component
@ConditionalOnProperty(name = "archone.outbound.automatic-putback.enabled", havingValue = "true", matchIfMissing = true)
public class AutomaticPutbackScheduler {

    private final ProcessCancellingShipmentsInteractor processCancellingShipmentsInteractor;

    public AutomaticPutbackScheduler(ProcessCancellingShipmentsInteractor processCancellingShipmentsInteractor) {
        this.processCancellingShipmentsInteractor = processCancellingShipmentsInteractor;
    }

    @Scheduled(
            initialDelayString = "${archone.outbound.automatic-putback.scheduler-initial-delay-ms:1000}",
            fixedDelayString = "${archone.outbound.automatic-putback.scheduler-delay-ms:1000}")
    public void putBackCancelledShipments() {
        processCancellingShipmentsInteractor.execute();
    }
}
