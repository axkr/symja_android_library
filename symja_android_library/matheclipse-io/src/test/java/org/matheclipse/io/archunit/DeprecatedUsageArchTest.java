package org.matheclipse.io.archunit;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import java.util.Optional;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMember;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Symja code doesn't use the deprecated methods, constructors and fields of Symja. */
@ArchTag("slow")
@AnalyzeClasses(packages = "org.matheclipse", importOptions = ImportOption.DoNotIncludeTests.class)
public class DeprecatedUsageArchTest {

  /**
   * Deliberate uses, as the class of the code and the deprecated class it uses, and why. The source
   * marks them with <code>@SuppressWarnings("deprecation")</code>, which isn't in the class files.
   */
  private static final String[][] DELIBERATE_USES = { //
      // the deprecated Horner function stays available next to HornerForm
      {"org.matheclipse.core.builtin.FunctionDefinitions$Initializer",
          "org.matheclipse.core.reflection.system.Horner"}};

  /**
   * A deprecated member may be used inside its own top-level class, as javac doesn't warn there
   * either, and by another deprecated member, which may delegate to it.
   */
  @ArchTest
  public static final ArchRule noDeprecatedSymjaMethods = noClasses().that() //
      .resideInAPackage("org.matheclipse..") //
      .should().accessTargetWhere(
          new DescribedPredicate<JavaAccess<?>>("a deprecated Symja method or field is used") {
            @Override
            public boolean test(JavaAccess<?> access) {
              Optional<? extends JavaMember> target = access.getTarget().resolveMember();
              if (target.isEmpty()) {
                return false;
              }
              JavaClass targetOwner = target.get().getOwner();
              return targetOwner.getPackageName().startsWith("org.matheclipse.")
                  && target.get().isAnnotatedWith(Deprecated.class)
                  && !access.getOrigin().isAnnotatedWith(Deprecated.class)
                  && !topLevel(access.getOriginOwner()).equals(topLevel(targetOwner))
                  && !isDeliberate(access.getOriginOwner(), targetOwner);
            }
          });

  private static JavaClass topLevel(JavaClass javaClass) {
    JavaClass result = javaClass;
    while (result.getEnclosingClass().isPresent()) {
      result = result.getEnclosingClass().get();
    }
    return result;
  }

  private static boolean isDeliberate(JavaClass origin, JavaClass target) {
    for (String[] use : DELIBERATE_USES) {
      if (origin.getName().equals(use[0]) && target.getName().equals(use[1])) {
        return true;
      }
    }
    return false;
  }
}
