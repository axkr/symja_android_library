package org.matheclipse.io.archunit;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import org.matheclipse.core.basic.AndroidLoggerFix;
import org.matheclipse.core.expression.KryoUtil;
import org.matheclipse.core.expression.data.BDDExpr;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Third-party libraries which only one place in Symja talks to. The libraries with a rule class of
 * their own (<code>JGraphTDependencyTest</code>, <code>TablesawDependencyTest</code>, ...) are not
 * repeated here. Hipparchus, JAS and apfloat are used throughout the engine.
 */
@ArchTag("slow")
@AnalyzeClasses(packages = "org.matheclipse", importOptions = ImportOption.DoNotIncludeTests.class)
public class LibraryDependencyTest {

  @ArchTest
  public static final ArchRule chocoSolver = noClasses().that() //
      .resideOutsideOfPackage("org.matheclipse.core.convert..") //
      .should().dependOnClassesThat().resideInAPackage("org.chocosolver..") //
      .because("org.matheclipse.core.convert translates equations for the choco-solver");

  @ArchTest
  public static final ArchRule kryo = noClasses().that() //
      .resideOutsideOfPackages("org.matheclipse.core.expression..",
          "org.matheclipse.core.integrate.rubi..") //
      .should().dependOnClassesThat().resideInAPackage("com.esotericsoftware..") //
      .because("Kryo is only used to load and store the serialized Rubi rules");

  @ArchTest
  public static final ArchRule orekit = noClasses().that() //
      .resideOutsideOfPackage("org.matheclipse.astro..") //
      .should().dependOnClassesThat().resideInAPackage("org.orekit..") //
      .because("Orekit is the private dependency of the matheclipse-astro module");

  @ArchTest
  public static final ArchRule chemistryDevelopmentKit = noClasses().that() //
      .resideOutsideOfPackage("org.matheclipse.chem..") //
      .should().dependOnClassesThat().resideInAPackage("org.openscience..") //
      .because("CDK is the private dependency of the matheclipse-chem module");

  @ArchTest
  public static final ArchRule noSetAccessible = noClasses() //
      .that(not(belongToAnyOf(AndroidLoggerFix.class, BDDExpr.class, KryoUtil.class))) //
      .should().callMethodWhere(
          new DescribedPredicate<JavaMethodCall>("setAccessible or trySetAccessible is called") {
            @Override
            public boolean test(JavaMethodCall call) {
              return call.getName().equals("setAccessible")
                  || call.getName().equals("trySetAccessible");
            }
          }) //
      .because("it fails for classes of other Java modules, "
          + "and a native image needs an entry in its configuration for each use");
}
