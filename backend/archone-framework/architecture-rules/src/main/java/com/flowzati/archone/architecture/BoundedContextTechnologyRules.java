package com.flowzati.archone.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnitAccess;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * 技術機制只能出現在負責它的套件：持久化、HTTP、排程、Temporal、交易宣告，以及 Integration Event consumer 的條件組裝。
 *
 * <p>每條都只列 repo 實際使用的機制與實際使用的位置；需要新的位置時先改規則與 README，不在程式裡繞過。
 */
final class BoundedContextTechnologyRules {

    static final String SPRING_SCHEDULED = "org.springframework.scheduling.annotation.Scheduled";
    static final String SPRING_CONFIGURATION = "org.springframework.context.annotation.Configuration";
    static final String SPRING_BEAN = "org.springframework.context.annotation.Bean";
    static final String CONDITIONAL_ON_CONSUMPTION =
            "com.flowzati.archone.messaging.autoconfigure.ConditionalOnIntegrationEventConsumption";

    static final String ORCHESTRATION_MODE =
            "com.flowzati.archone.foundation.configuration.FulfillmentOrchestrationMode";

    private final String basePackage;
    private final String contextName;
    private final String context;

    BoundedContextTechnologyRules(String basePackage) {
        this.basePackage = basePackage;
        contextName = basePackage.substring(basePackage.lastIndexOf('.') + 1);
        context = basePackage + "..";
    }

    private String layerRole(String layer, String role) {
        return basePackage + ".." + layer + "." + role + "..";
    }

    private String describe(String id, String text) {
        return "[" + id + "] " + contextName + "｜" + text;
    }

    ArchRule persistenceFrameworksStayInPersistence() {
        return noClasses()
                .that()
                .resideInAPackage(context)
                .and()
                .resideOutsideOfPackage(basePackage + "..infrastructure.persistence..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage("jakarta.persistence..", "org.springframework.jdbc..", "org.springframework.data..")
                .allowEmptyShould(true)
                .as(describe("BC-51", "只有 infrastructure.persistence 可以使用 JPA、JDBC 與 Spring Data"));
    }

    ArchRule webFrameworkStaysInRestAndApi() {
        return noClasses()
                .that()
                .resideInAPackage(context)
                .and()
                .resideOutsideOfPackages(layerRole("entrypoint", "rest"), basePackage + ".api..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage("org.springframework.web..", "org.springframework.http..")
                .allowEmptyShould(true)
                .as(describe("BC-52", "只有 entrypoint.rest 與 context 對外的 api 可以使用 Spring Web／HTTP"));
    }

    ArchRule loginMechanismStaysInDeployment() {
        return noClasses()
                .that()
                .resideInAPackage(context)
                .should()
                .dependOnClassesThat()
                .resideInAPackage("org.springframework.security..")
                .allowEmptyShould(true)
                .as(describe("BC-66", "只有部署的 bootstrap 可以使用 Spring Security"));
    }

    /**
     * 模式名稱是編譯期常數，會直接寫進 class 檔而看不出依賴，因此連同 Spring 的條件 annotation 一起檢查。
     */
    ArchRule orchestrationModeIsChosenByEntrypointsAndConfiguration() {
        return noClasses()
                .that()
                .resideInAPackage(context)
                .and()
                .resideOutsideOfPackages(basePackage + "..entrypoint..", layerRole("infrastructure", "configuration"))
                .should()
                .dependOnClassesThat()
                .resideInAPackage("org.springframework.boot.autoconfigure.condition..")
                .orShould()
                .dependOnClassesThat()
                .haveNameMatching(Pattern.quote(ORCHESTRATION_MODE) + "(\\$.*)?")
                .allowEmptyShould(true)
                .as(describe("BC-67", "只有 entrypoint 與 infrastructure.configuration 可以依 Events／Temporal 模式或設定決定是否啟用"));
    }

    ArchRule schedulingStaysInScheduleEntrypoints() {
        return methods()
                .that()
                .areDeclaredInClassesThat()
                .resideInAPackage(context)
                .and()
                .areMetaAnnotatedWith(SPRING_SCHEDULED)
                .should()
                .beDeclaredInClassesThat()
                .resideInAPackage(layerRole("entrypoint", "schedule"))
                .allowEmptyShould(true)
                .as(describe("BC-53", "只有 entrypoint.schedule 可以宣告 @Scheduled"));
    }

    ArchRule temporalStaysInTemporalPackagesAndConfiguration() {
        return noClasses()
                .that()
                .resideInAPackage(context)
                .and()
                .resideOutsideOfPackages(
                        layerRole("entrypoint", "temporal"),
                        layerRole("infrastructure", "temporal"),
                        layerRole("infrastructure", "configuration"))
                .should()
                .dependOnClassesThat()
                .resideInAPackage("io.temporal..")
                .allowEmptyShould(true)
                .as(
                        describe(
                                "BC-54",
                                "只有 entrypoint.temporal、infrastructure.temporal 與 infrastructure.configuration 可以使用 Temporal SDK"));
    }

    ArchRule transactionsAreDeclaredByUsecasesServicesAndPersistence() {
        ArchRule springTransactionsInPlace = noClasses()
                .that()
                .resideInAPackage(context)
                .and()
                .resideOutsideOfPackages(
                        layerRole("application", "usecase"),
                        layerRole("application", "service"),
                        basePackage + "..infrastructure.persistence..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("org.springframework.transaction..")
                .allowEmptyShould(true);
        ArchRule oneTransactionAnnotation = noClasses()
                .that()
                .resideInAPackage(context)
                .should()
                .dependOnClassesThat()
                .resideInAPackage("jakarta.transaction..")
                .allowEmptyShould(true);
        return CompositeArchRule.of(springTransactionsInPlace)
                .and(oneTransactionAnnotation)
                .as(describe(
                        "BC-55",
                        "交易只能在 application.usecase、application.service 與 infrastructure.persistence 宣告，"
                                + "且一律使用 Spring 的 @Transactional（不用 jakarta.transaction）"));
    }

    ArchRule eventConsumersAreConditionalConfigurations() {
        return classes()
                .that()
                .resideInAPackage(layerRole("entrypoint", "messaging"))
                .and()
                .areTopLevelClasses()
                .and()
                .haveSimpleNameEndingWith("EventConsumer")
                .should()
                .beAnnotatedWith(SPRING_CONFIGURATION)
                .andShould()
                .beAnnotatedWith(CONDITIONAL_ON_CONSUMPTION)
                .allowEmptyShould(true)
                .as(describe(
                        "BC-56",
                        "*EventConsumer 必須是 @Configuration，並標註 @ConditionalOnIntegrationEventConsumption，"
                                + "不消費訊息的部署才不會建立訂閱"));
    }

    ArchRule businessTimeComesFromBusinessClockOrEvents() {
        return classes()
                .that()
                .resideInAPackage(context)
                .should(notAccess(
                        "java.time 的 now()",
                        access -> access.getTargetOwner().getPackageName().equals("java.time")
                                && access.getName().equals("now")))
                .allowEmptyShould(true)
                .as(describe("BC-62", "不得呼叫 java.time 的 now()：現在時間由 BusinessClock 提供，發布事件時用事件本身的業務時間"));
    }

    ArchRule identifiersComeFromIdGenerator() {
        return classes()
                .that()
                .resideInAPackage(context)
                .should(notAccess(
                        "UUID.randomUUID()",
                        access -> access.getTargetOwner().getName().equals("java.util.UUID")
                                && access.getName().equals("randomUUID")))
                .allowEmptyShould(true)
                .as(describe("BC-63", "新 ID 一律由 IdGenerator 產生（時間有序的 UUIDv7），不呼叫 UUID.randomUUID()"));
    }

    ArchRule beansAreAssembledInConfiguration() {
        ArchRule configurationClassesInPlace = classes()
                .that()
                .resideInAPackage(context)
                .and()
                .areAnnotatedWith(SPRING_CONFIGURATION)
                .should()
                .resideInAPackage(layerRole("infrastructure", "configuration"))
                .orShould()
                .haveSimpleNameEndingWith("EventConsumer")
                .allowEmptyShould(true);
        ArchRule beanMethodsInConfiguration = methods()
                .that()
                .areDeclaredInClassesThat()
                .resideInAPackage(context)
                .and()
                .areAnnotatedWith(SPRING_BEAN)
                .should()
                .beDeclaredInClassesThat()
                .areAnnotatedWith(SPRING_CONFIGURATION)
                .allowEmptyShould(true);
        return CompositeArchRule.of(configurationClassesInPlace)
                .and(beanMethodsInConfiguration)
                .as(describe(
                        "BC-65",
                        "@Configuration 只能是 infrastructure.configuration 的類別或 *EventConsumer；"
                                + "@Bean 只能宣告在 @Configuration 類別裡"));
    }

    /** 呼叫與 method reference（{@code Instant::now}）都算。 */
    private static ArchCondition<JavaClass> notAccess(String target, Predicate<JavaCodeUnitAccess<?>> forbidden) {
        return new ArchCondition<>("not access " + target) {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                for (JavaCodeUnitAccess<?> access : javaClass.getCodeUnitAccessesFromSelf()) {
                    if (forbidden.test(access)) {
                        events.add(SimpleConditionEvent.violated(
                                access,
                                javaClass.getName() + " accesses " + target + " in " + access.getDescription()));
                    }
                }
            }
        };
    }
}
