package org.matheclipse.io.archunit;

import static com.tngtech.archunit.lang.conditions.ArchConditions.be;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Rules for the test classes of this module.
 *
 * <p>
 * Surefire selects test classes by their name (see the <code>includes</code> in the parent POM) and
 * says nothing about a test class which it doesn't select.
 */
@ArchTag("slow")
@AnalyzeClasses(packages = "org.matheclipse", importOptions = ImportOption.OnlyIncludeTests.class)
public class TestNamingArchTest {

  private static final DescribedPredicate<JavaClass> HAS_TESTS =
      new DescribedPredicate<JavaClass>("have tests") {
        @Override
        public boolean test(JavaClass javaClass) {
          return javaClass.getAllMethods().stream().anyMatch(m -> isTest(m))
              || javaClass.getAllFields().stream().anyMatch(f -> f.isAnnotatedWith(ArchTest.class));
        }

        private boolean isTest(JavaMethod method) {
          return method.isAnnotatedWith(ArchTest.class) //
              || method.isAnnotatedWith("org.junit.Test")
              || method.isAnnotatedWith("org.junit.jupiter.api.Test")
              || method.isMetaAnnotatedWith("org.junit.jupiter.api.TestTemplate")
              || method.isAnnotatedWith("org.junit.jupiter.api.TestFactory");
        }
      };

  private static final DescribedPredicate<JavaClass> SELECTED_BY_SUREFIRE =
      new DescribedPredicate<JavaClass>("selected by Surefire") {
        @Override
        public boolean test(JavaClass javaClass) {
          String name = javaClass.getSimpleName();
          return name.startsWith("Test") || name.endsWith("Test") || name.endsWith("TestCase")
              || javaClass.getPackageName().startsWith("org.matheclipse.core.rubi");
        }
      };

  private static final DescribedPredicate<JavaClass> IN_THE_SLOW_TIER =
      new DescribedPredicate<JavaClass>("tagged \"slow\"") {
        @Override
        public boolean test(JavaClass javaClass) {
          return javaClass.tryGetAnnotationOfType(ArchTag.class)
              .map(tag -> tag.value().equals("slow")).orElse(false)
              || javaClass.tryGetAnnotationOfType(org.junit.jupiter.api.Tag.class)
                  .map(tag -> tag.value().equals("slow")).orElse(false);
        }
      };

  @ArchTest
  public static final ArchRule testClassesAreSelectedBySurefire = classes().that() //
      .areTopLevelClasses() //
      .and().doNotHaveModifier(JavaModifier.ABSTRACT) //
      .and(HAS_TESTS) //
      .should(be(SELECTED_BY_SUREFIRE)) //
      .because("a class with another name never runs, and nothing reports it");

  @ArchTest
  public static final ArchRule archUnitTestsAreInTheSlowTier = classes().that() //
      .areTopLevelClasses() //
      .and(HAS_TESTS) //
      .and(new DescribedPredicate<JavaClass>("use ArchUnit") {
        @Override
        public boolean test(JavaClass javaClass) {
          return javaClass.getDirectDependenciesFromSelf().stream().anyMatch(
              d -> d.getTargetClass().getPackageName().startsWith("com.tngtech.archunit"));
        }
      }) //
      .should(be(IN_THE_SLOW_TIER)) //
      .because("importing the whole classpath is too expensive for the fast tier");
}
