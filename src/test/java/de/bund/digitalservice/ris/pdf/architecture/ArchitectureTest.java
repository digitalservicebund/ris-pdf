package de.bund.digitalservice.ris.pdf.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.library.GeneralCodingRules;
import io.qameta.allure.Epic;
import io.qameta.allure.Issue;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;

@Epic("RISDEV-9854")
class ArchitectureTest {

  private static final String ROOT = "de.bund.digitalservice.ris.pdf";

  private static JavaClasses importedClasses;

  @BeforeAll
  static void setUp() {
    importedClasses =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages(ROOT);
  }

  // --- Guidelines ---
  @Test
  @Issue("RISDEV-13410")
  void testWhenClassesThrowNoGenericExceptionsGivenAllClassesThenPasses() {
    GeneralCodingRules.NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS
        .because(
            "Error Handling Guideline: Classify, don't just report. A thrown exception should tell the catcher what kind of problem occurred.")
        .check(importedClasses);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenClassesAvoidStandardStreamsGivenAllClassesThenPasses() {
    GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS
        .because(
            "Logging Guideline: Use structured application logs via SLF4J, not System.out or System.err.")
        .check(importedClasses);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenClassesAvoidJavaUtilLoggingGivenAllClassesThenPasses() {
    GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING
        .because(
            "Logging Guideline: Use RisLogger via Lombok's @CustomLog, do not use java.util.logging.")
        .check(importedClasses);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenTestClassesHaveEpicAnnotationsGivenAllClassesThenPasses() {
    JavaClasses allClassesIncludingTests = new ClassFileImporter().importPackages(ROOT);

    classes()
        .that()
        .haveNameMatching(".*Test")
        .should()
        .beAnnotatedWith(Epic.class)
        .because("Tests must be linkable to a Jira epic for better traceability.")
        .check(allClassesIncludingTests);
  }

  @Test
  @Issue("RISDEV-13410")
  void testWhenTestMethodsHaveIssueAnnotationsGivenAllClassesThenPasses() {
    JavaClasses allClassesIncludingTests = new ClassFileImporter().importPackages(ROOT);

    methods()
        .that()
        .areAnnotatedWith(Test.class)
        .or()
        .areAnnotatedWith(ParameterizedTest.class)
        .should()
        .beAnnotatedWith(Issue.class)
        .because("Test methods must be linkable to a Jira story for better traceability.")
        .check(allClassesIncludingTests);
  }
}
