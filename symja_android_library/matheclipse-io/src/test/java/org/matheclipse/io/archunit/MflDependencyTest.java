package org.matheclipse.io.archunit;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * The MATLAB file library <code>us.hebi.matlab.mat:mfl-core</code> belongs to
 * <code>matheclipse-io</code>, which reads <code>.mat</code> files for
 * <code>Import[..., "MAT"]</code> in <code>org.matheclipse.io.convert.matlab</code>.
 * <code>matheclipse-core</code> must stay free of it.
 */
@ArchTag("slow")
@AnalyzeClasses(packages = "org.matheclipse", importOptions = ImportOption.DoNotIncludeTests.class)
public class MflDependencyTest {

  @ArchTest
  public static final ArchRule noMatlabFileLibraryOutsideIO = noClasses().that() //
      .resideOutsideOfPackage("org.matheclipse.io..") //
      .should().dependOnClassesThat().resideInAPackage("us.hebi.matlab..") //
      .because("the MATLAB file library is a private dependency of the matheclipse-io module");

  /**
   * Self-check for the rule above: a <code>noClasses()</code> rule also passes when the module it
   * exempts isn't on the analyzed classpath at all. This asserts that the reader is in scope and
   * still uses the library.
   */
  @ArchTest
  public static final ArchRule ioModuleIsInScopeAndUsesMfl = classes().that() //
      .haveFullyQualifiedName("org.matheclipse.io.convert.matlab.Mat5Symja") //
      .should().dependOnClassesThat().resideInAPackage("us.hebi.matlab..") //
      .because("matheclipse-io has to be on the analyzed classpath for the rule above to "
          + "mean anything");
}
