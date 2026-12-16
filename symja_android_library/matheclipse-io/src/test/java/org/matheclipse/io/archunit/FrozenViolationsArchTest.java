package org.matheclipse.io.archunit;

import static com.tngtech.archunit.library.GeneralCodingRules.ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import java.util.Optional;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.AccessTarget;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaMember;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.freeze.FreezingArchRule;

/**
 * Rules which the existing code breaks in places. The known violations are listed in
 * <code>src/test/resources/archunit/frozen</code>, only new ones fail. ArchUnit removes a fixed
 * violation from its file; commit the shortened file.
 *
 * <p>
 * The description of a rule is the key of its file. After changing it, run the class once with
 * <code>-Darchunit.freeze.store.default.allowStoreCreation=true</code>. To accept the current
 * violations of all frozen rules, run it with <code>-Darchunit.freeze.refreeze=true</code>.
 * <code>ApfloatPackageArchTest</code> and <code>EvaluatorArchTest</code> have a frozen rule, too.
 */
@ArchTag("slow")
@AnalyzeClasses(packages = "org.matheclipse", importOptions = ImportOption.DoNotIncludeTests.class)
public class FrozenViolationsArchTest {

  @ArchTest
  public static final ArchRule coreDoesNotWriteToTheConsole =
      FreezingArchRule.freeze(noClasses().that() //
          .resideInAPackage("org.matheclipse.core..") //
          .should(ACCESS_STANDARD_STREAMS) //
          .because("output belongs to the streams of the EvalEngine, and errors to Errors"));

  @ArchTest
  public static final ArchRule noDeprecatedSymjaMethods =
      FreezingArchRule.freeze(noClasses().that() //
          .resideInAPackage("org.matheclipse..") //
          .should().accessTargetWhere(
              new DescribedPredicate<JavaAccess<?>>("a deprecated Symja method or field is used") {
                @Override
                public boolean test(JavaAccess<?> access) {
                  Optional<? extends JavaMember> target = resolve(access.getTarget());
                  return target.isPresent() //
                      && target.get().getOwner().getPackageName().startsWith("org.matheclipse.")
                      && target.get().isAnnotatedWith(Deprecated.class)
                      // a deprecated method may delegate to another one
                      && !access.getOrigin().isAnnotatedWith(Deprecated.class);
                }
              }));

  private static Optional<? extends JavaMember> resolve(AccessTarget target) {
    return target.resolveMember();
  }
}
