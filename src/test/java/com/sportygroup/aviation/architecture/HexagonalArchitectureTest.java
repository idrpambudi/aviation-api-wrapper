package com.sportygroup.aviation.architecture;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.domain.JavaClasses;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class HexagonalArchitectureTest {

    private static JavaClasses classes;

    @BeforeAll
    static void setUp() {
        classes = new ClassFileImporter()
                .importPackages("com.sportygroup.aviation");
    }

    @Test
    void domainShouldNotDependOnAdapters() {
        noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAPackage("..adapter..")
                .because("Domain layer must not depend on adapters (hexagonal architecture)")
                .check(classes);
    }

    @Test
    void domainShouldNotDependOnInfrastructure() {
        noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAPackage("..infrastructure..")
                .because("Domain layer must not depend on infrastructure (hexagonal architecture)")
                .check(classes);
    }

    @Test
    void outboundAdaptersShouldNotDependOnInboundAdapters() {
        noClasses()
                .that().resideInAPackage("..adapter.outbound..")
                .should().dependOnClassesThat().resideInAPackage("..adapter.inbound..")
                .because("Outbound adapters must not depend on inbound adapters")
                .check(classes);
    }
}
