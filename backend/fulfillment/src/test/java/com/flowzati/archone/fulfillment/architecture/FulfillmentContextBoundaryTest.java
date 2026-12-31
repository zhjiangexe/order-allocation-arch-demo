package com.flowzati.archone.fulfillment.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "com.flowzati.archone.fulfillment")
class FulfillmentContextBoundaryTest {

    @ArchTest
    static final ArchRule fulfillmentDependsOnlyOnPublicContextApis = noClasses()
            .that()
            .resideInAPackage("com.flowzati.archone.fulfillment..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "com.flowzati.archone.ordering.application..",
                    "com.flowzati.archone.ordering.domain..",
                    "com.flowzati.archone.ordering.entrypoint..",
                    "com.flowzati.archone.ordering.infrastructure..",
                    "com.flowzati.archone.inventory.allocation..",
                    "com.flowzati.archone.inventory.balance..",
                    "com.flowzati.archone.inventory.bootstrap..",
                    "com.flowzati.archone.inventory.location..",
                    "com.flowzati.archone.inventory.movement..",
                    "com.flowzati.archone.outbound.configuration..",
                    "com.flowzati.archone.outbound.loading..",
                    "com.flowzati.archone.outbound.packing..",
                    "com.flowzati.archone.outbound.picking..",
                    "com.flowzati.archone.outbound.shipment..",
                    "com.flowzati.archone.outbound.process..",
                    "com.flowzati.archone.outbound.infrastructure..",
                    "com.flowzati.archone.outbound.wave..",
                    "com.flowzati.archone.inbound..");
}
