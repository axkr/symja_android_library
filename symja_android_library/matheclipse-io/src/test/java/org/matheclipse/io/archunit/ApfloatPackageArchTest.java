package org.matheclipse.io.archunit;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.matheclipse.core.eval.SignificanceArithmetic;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

/**
 * <code>org.matheclipse.external.apfloat</code> collects the code which uses the apfloat library and
 * nothing else of Symja: the package depends on no other package of Symja, and no other package has
 * a class or a static method which could live there.
 */
@ArchTag("slow")
@AnalyzeClasses(packages = "org.matheclipse", importOptions = ImportOption.DoNotIncludeTests.class)
public class ApfloatPackageArchTest {

  private static final String APFLOAT_PACKAGE = "org.matheclipse.external.apfloat..";

  @ArchTest
  public static final ArchRule apfloatPackageIsIndependentOfSymja = noClasses().that() //
      .resideInAPackage(APFLOAT_PACKAGE) //
      .should().dependOnClassesThat(resideInAPackage("org.matheclipse..") //
          .and(resideOutsideOfPackage(APFLOAT_PACKAGE))) //
      .because("code which needs an IExpr or the EvalEngine stays in matheclipse-core");

  @ArchTest
  public static final ArchRule apfloatCodeIsInTheApfloatPackage = classes().that() //
      .areTopLevelClasses() //
      .and().resideOutsideOfPackage(APFLOAT_PACKAGE) //
      .should(new ArchCondition<JavaClass>("use another part of Symja, if they use apfloat") {
        @Override
        public void check(JavaClass javaClass, ConditionEvents events) {
          List<JavaClass> dependencies = javaClass.getPackage().getClasses().stream() //
              .filter(c -> isPartOf(c, javaClass)) //
              .flatMap(c -> c.getDirectDependenciesFromSelf().stream()) //
              .map(d -> d.getTargetClass().getBaseComponentType()) //
              .filter(c -> !isPartOf(c, javaClass)) //
              .collect(Collectors.toList());
          if (dependencies.stream().anyMatch(c -> resideInAPackage("org.apfloat..").test(c))
              && dependencies.stream().allMatch(c -> !resideInAPackage("org.matheclipse..").test(c)
                  || resideInAPackage(APFLOAT_PACKAGE).test(c))) {
            events.add(SimpleConditionEvent.violated(javaClass, javaClass.getDescription()
                + " uses apfloat and no other part of Symja: move it to " + APFLOAT_PACKAGE));
          }
        }

        /** <code>javaClass</code> is <code>topLevel</code> or nested in it. */
        private boolean isPartOf(JavaClass javaClass, JavaClass topLevel) {
          return javaClass.getName().equals(topLevel.getName())
              || javaClass.getName().startsWith(topLevel.getName() + "$");
        }
      });

  /**
   * A static method which uses only apfloat, the JDK and other methods of this kind is
   * <em>apfloat-only</em>. A method which reads a field of its class, or which uses another library,
   * is not.
   */
  @ArchTest
  public static final ArchRule apfloatMethodsAreInTheApfloatPackage =
      methods().that() //
          .areStatic() //
          .and().doNotHaveModifier(JavaModifier.SYNTHETIC) //
          .and().areDeclaredInClassesThat().resideOutsideOfPackage(APFLOAT_PACKAGE) //
          // maps the ids of built-in symbols: the compiler inlines the constants of the class ID
          .and(describe("are not SignificanceArithmetic.functionOf",
              method -> !(method.getOwner().isEquivalentTo(SignificanceArithmetic.class)
                  && method.getName().equals("functionOf")))) //
          .should(new NotBeApfloatOnly()) //
          .because(APFLOAT_PACKAGE + " collects the apfloat code");

  private static final class NotBeApfloatOnly extends ArchCondition<JavaMethod> {

    private final Set<JavaMethod> apfloatOnly = new HashSet<>();

    NotBeApfloatOnly() {
      super("not be apfloat-only");
    }

    @Override
    public void init(Collection<JavaMethod> staticMethods) {
      apfloatOnly.clear();
      staticMethods.stream()
          .filter(m -> types(m).allMatch(t -> isApfloat(t) || isJdk(t)))
          .forEach(apfloatOnly::add);
      // a method which calls a method that is not apfloat-only isn't either
      while (apfloatOnly.removeIf(
          m -> !m.getAccessesFromSelf().stream().allMatch(access -> isApfloatOnly(access)))) {
      }
    }

    @Override
    public void check(JavaMethod method, ConditionEvents events) {
      if (apfloatOnly.contains(method) && (types(method).anyMatch(t -> isApfloat(t)) //
          || method.getAccessesFromSelf().stream().anyMatch(a -> isApfloat(a.getTargetOwner())))) {
        events.add(SimpleConditionEvent.violated(method,
            method.getDescription() + " is apfloat-only: move it to " + APFLOAT_PACKAGE));
      }
    }

    private boolean isApfloatOnly(JavaAccess<?> access) {
      return isApfloat(access.getTargetOwner()) || isJdk(access.getTargetOwner()) //
          || access.getTarget().resolveMember().filter(apfloatOnly::contains).isPresent();
    }

    private static Stream<JavaClass> types(JavaMethod method) {
      return Stream.of( //
          Stream.of(method.getRawReturnType()), //
          method.getRawParameterTypes().stream(), //
          method.getExceptionTypes().stream(), //
          method.getInstanceofChecks().stream().map(check -> check.getRawType()), //
          method.getReferencedClassObjects().stream().map(object -> object.getRawType())) //
          .flatMap(types -> types).map(JavaClass::getBaseComponentType);
    }

    private static boolean isApfloat(JavaClass javaClass) {
      return resideInAnyPackage("org.apfloat..", APFLOAT_PACKAGE).test(javaClass);
    }

    private static boolean isJdk(JavaClass javaClass) {
      return javaClass.isPrimitive() || javaClass.isArray()
          || resideInAPackage("java..").test(javaClass);
    }
  }
}
