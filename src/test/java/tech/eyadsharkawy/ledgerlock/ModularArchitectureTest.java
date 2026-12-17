package tech.eyadsharkawy.ledgerlock;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import org.springframework.data.jpa.repository.JpaRepository;

@AnalyzeClasses(
    packages = "tech.eyadsharkawy.ledgerlock",
    importOptions = ImportOption.DoNotIncludeTests.class)
class ModularArchitectureTest {

  @ArchTest
  static final ArchRule MODULES_MUST_BE_FREE_OF_CYCLES =
      slices().matching("tech.eyadsharkawy.ledgerlock.(*)..").should().beFreeOfCycles();

  @ArchTest
  static final ArchRule INTEGRATION_MUST_NOT_DEPEND_ON_DOWNSTREAM_BUSINESS_MODULES =
      noClasses()
          .that()
          .resideInAPackage("..integration..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "..payment..", "..accounts..", "..notifications..", "..reconciliation..");

  @ArchTest
  static final ArchRule ACCOUNTS_MUST_REMAIN_INDEPENDENT_OF_HIGHER_LEVEL_MODULES =
      noClasses()
          .that()
          .resideInAPackage("..accounts..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "..payment..", "..integration..", "..notifications..", "..reconciliation..");

  @ArchTest
  static final ArchRule
      NOTIFICATIONS_MUST_STAY_DECOUPLED_FROM_INTEGRATION_RECONCILIATION_AND_ACCOUNTS =
          noClasses()
              .that()
              .resideInAPackage("..notifications..")
              .should()
              .dependOnClassesThat()
              .resideInAnyPackage("..integration..", "..reconciliation..", "..accounts..");

  @ArchTest
  static final ArchRule RECONCILIATION_MUST_NOT_DEPEND_ON_INTEGRATION_NOTIFICATIONS_OR_ACCOUNTS =
      noClasses()
          .that()
          .resideInAPackage("..reconciliation..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..integration..", "..notifications..", "..accounts..");

  @ArchTest
  static final ArchRule ENTITIES_AND_REPOSITORIES_MUST_BE_PACKAGE_PRIVATE =
      classes()
          .that()
          .areAnnotatedWith(Entity.class)
          .or()
          .areAssignableTo(JpaRepository.class)
          .should()
          .notBePublic();

  @ArchTest
  static final ArchRule MONEY_MODULES_MUST_NEVER_USE_FLOATING_POINT_FIELDS =
      fields()
          .that()
          .areDeclaredInClassesThat()
          .resideInAnyPackage("..accounts..", "..fees..", "..payment..", "..reconciliation..")
          .should()
          .notHaveRawType(double.class)
          .andShould()
          .notHaveRawType(Double.class)
          .andShould()
          .notHaveRawType(float.class)
          .andShould()
          .notHaveRawType(Float.class);
}
