package com.aifashion;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.INTERFACES;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "com.aifashion", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTests {

	@ArchTest
	static final ArchRule domainIsFrameworkFree = noClasses().that()
		.resideInAPackage("..domain..")
		.should()
		.dependOnClassesThat()
		.resideInAnyPackage("org.springframework..", "java.sql..", "javax.sql..", "com.fasterxml..", "tools.jackson..",
				"com.microsoft.playwright..")
		.because("AGENTS.md §5.3: domain code is plain Java");

	@ArchTest
	static final ArchRule domainDoesNotReachOutward = noClasses().that()
		.resideInAPackage("..domain..")
		.should()
		.dependOnClassesThat()
		.resideInAnyPackage("..application..", "..adapter..")
		.because("dependencies point inward: adapter → application → domain");

	@ArchTest
	static final ArchRule applicationDoesNotUseAdapters = noClasses().that()
		.resideInAPackage("..application..")
		.should()
		.dependOnClassesThat()
		.resideInAPackage("..adapter..");

	@ArchTest
	static final ArchRule noDirectClockReads = noClasses().should()
		.callMethod(java.time.Instant.class, "now")
		.because("AGENTS.md §6: inject Clock so time can be controlled in tests");

	@ArchTest
	static final ArchRule inboundAdaptersGoThroughApplication = noClasses().that()
		.resideInAPackage("..adapter.in..")
		.should()
		.dependOnClassesThat(INTERFACES.and(resideInAPackage("..application.port..")))
		.because("a controller or clock calls a use case; ports to the outside are the application's to call "
				+ "(review of 2026-11-30). Values and exceptions declared in a port may still be used");

	@ArchTest
	static final ArchRule portsAreImplementedByOutboundAdapters = classes().that()
		.implement(INTERFACES.and(resideInAPackage("..application.port..")))
		.should()
		.resideInAnyPackage("..adapter.out..", "..config..")
		.because("AGENTS.md §5.5: what sits behind a port is an outbound adapter");

	@ArchTest
	static final ArchRule controllersAreWebAdapters = classes().that()
		.areAnnotatedWith(org.springframework.web.bind.annotation.RestController.class)
		.should()
		.resideInAnyPackage("..adapter.in.web..", "com.aifashion.platform..")
		.because("HTTP is an inbound adapter");

}
