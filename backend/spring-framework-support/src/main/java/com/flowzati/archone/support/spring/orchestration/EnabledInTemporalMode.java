package com.flowzati.archone.support.spring.orchestration;

import com.flowzati.archone.foundation.configuration.FulfillmentOrchestrationMode;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** 只在 Temporal 模式啟用；入口與組裝類別的名稱以 {@code Temporal} 開頭。兩種模式都要執行的類別不標。 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ConditionalOnProperty(
        name = FulfillmentOrchestrationMode.ORCHESTRATION_MODE,
        havingValue = FulfillmentOrchestrationMode.TEMPORAL)
public @interface EnabledInTemporalMode {}
