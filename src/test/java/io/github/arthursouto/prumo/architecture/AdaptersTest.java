package io.github.arthursouto.prumo.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "io.github.arthursouto.prumo", importOptions = ImportOption.DoNotIncludeTests.class)
class AdaptersTest {

    private static final String CONTROLLER = "org.springframework.stereotype.Controller";
    private static final String REST_CONTROLLER = "org.springframework.web.bind.annotation.RestController";
    private static final String SPRING_DATA_REPOSITORY = "org.springframework.data.repository.Repository";
    private static final String PERMISSION = "io.github.arthursouto.prumo.domain.model.workspace.Permission";
    private static final String WORKSPACE_ROLE = "io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole";
    private static final String CALLER_SCOPE_PORT = "io.github.arthursouto.prumo.application.port.out.CallerScopePort";

    @ArchTest
    static final ArchRule FF_ADP_01 = noClasses()
            .that().resideInAPackage("..adapter.in..")
            .should().dependOnClassesThat().resideInAPackage("..adapter.out..")
            .as("FF-ADP-01: input adapters do not depend on output adapters");

    @ArchTest
    static final ArchRule FF_ADP_02 = classes()
            .that().areAnnotatedWith(REST_CONTROLLER)
            .or().areAnnotatedWith(CONTROLLER)
            .should().resideInAPackage("..adapter.in..")
            .as("FF-ADP-02: controllers live only in adapter.in");

    @ArchTest
    static final ArchRule FF_ADP_03 = noClasses()
            .that().areAnnotatedWith(REST_CONTROLLER)
            .or().areAnnotatedWith(CONTROLLER)
            .should().dependOnClassesThat().resideInAPackage("..application.usecase..")
            .orShould().dependOnClassesThat().areAssignableTo(SPRING_DATA_REPOSITORY)
            .as("FF-ADP-03: controllers talk to port.in, never to use cases or Spring Data repositories");

    @ArchTest
    static final ArchRule FF_ADP_04 = noClasses()
            .that().resideInAPackage("..adapter.in.web.controller..")
            .should().dependOnClassesThat().haveFullyQualifiedName(PERMISSION)
            .orShould().dependOnClassesThat().haveFullyQualifiedName(WORKSPACE_ROLE)
            .as("FF-ADP-04: controllers do not decide permissions; authorization lives in the use cases (WorkspaceAccess)");

    @ArchTest
    static final ArchRule FF_ADP_05 = noClasses()
            .that().resideInAPackage("..adapter.in.mcp..")
            .should().dependOnClassesThat().resideInAPackage("..application.usecase..")
            .orShould().dependOnClassesThat().haveFullyQualifiedName(PERMISSION)
            .orShould().dependOnClassesThat().haveFullyQualifiedName(WORKSPACE_ROLE)
            .as("FF-ADP-05: MCP tools talk to port.in and never decide permissions; authorization lives in the use cases");

    @ArchTest
    static final ArchRule FF_ADP_06 = noClasses()
            .that().resideInAPackage("..adapter.in.mcp..")
            .and().doNotImplement(CALLER_SCOPE_PORT)
            .should().dependOnClassesThat().haveFullyQualifiedName(CALLER_SCOPE_PORT)
            .as("FF-ADP-06: MCP tools never read the token scope; it reaches the use cases through McpCaller.call and the"
                    + " one CallerScopePort that adapter.in.mcp implements");
}
