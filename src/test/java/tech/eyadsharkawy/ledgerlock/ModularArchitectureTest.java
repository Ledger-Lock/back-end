package tech.eyadsharkawy.ledgerlock;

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
  static final ArchRule modulesMustBeFreeOfCycles =
      slices().matching("tech.eyadsharkawy.ledgerlock.(*)..").should().beFreeOfCycles();

  @ArchTest
  static final ArchRule integrationMustNotDependOnDownstreamBusinessModules =
      noClasses()
          .that()
          .resideInAPackage("..integration..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "..payment..", "..accounts..", "..notifications..", "..reconciliation..");

  @ArchTest
  static final ArchRule accountsMustRemainIndependentOfHigherLevelModules =
      noClasses()
          .that()
          .resideInAPackage("..accounts..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "..payment..", "..integration..", "..notifications..", "..reconciliation..");

  @ArchTest
  static final ArchRule notificationsMustStayDecoupledFromIntegrationReconciliationAndAccounts =
      noClasses()
          .that()
          .resideInAPackage("..notifications..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..integration..", "..reconciliation..", "..accounts..");

  @ArchTest
  static final ArchRule reconciliationMustNotDependOnIntegrationNotificationsOrAccounts =
      noClasses()
          .that()
          .resideInAPackage("..reconciliation..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("..integration..", "..notifications..", "..accounts..");

  @ArchTest
  static final ArchRule entitiesAndRepositoriesMustBePackagePrivate =
      com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes()
          .that()
          .areAnnotatedWith(Entity.class)
          .or()
          .areAssignableTo(JpaRepository.class)
          .should()
          .notBePublic();

  @ArchTest
  static final ArchRule moneyModulesMustNeverUseFloatingPointFields =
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
