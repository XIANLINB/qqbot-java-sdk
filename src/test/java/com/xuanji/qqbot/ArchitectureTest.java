package com.xuanji.qqbot;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 架构边界守卫：门面不再反向依赖 Bot；底层 api 不反向依赖 Spring/WS。
 */
@AnalyzeClasses(packages = "com.xuanji.qqbot", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule facadesMustNotDependOnBot =
            noClasses().that().resideInAPackage("..facade..")
                    .should().dependOnClassesThat().haveSimpleName("Bot");

    @ArchTest
    static final ArchRule apiMustNotDependOnSpring =
            noClasses().that().resideInAPackage("..api..")
                    .should().dependOnClassesThat().resideInAPackage("..spring..");

    @ArchTest
    static final ArchRule httpMustNotDependOnEvent =
            noClasses().that().resideInAPackage("..http..")
                    .should().dependOnClassesThat().resideInAPackage("..event..");
}
