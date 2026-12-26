package org.matheclipse.io.archunit;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchIgnore;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Rules about the access between the packages of Symja, and from Symja to some libraries.
 *
 * <p>
 * Only Symja's own classes are imported. An import of all <code>org</code> packages would hold the
 * classes of every library in memory, which needs more heap than a JVM has by default on a smaller
 * machine. A rule about a library therefore starts from the Symja classes which access it, and not
 * from the classes of the library.
 */
@ArchTag("slow")
@AnalyzeClasses(packages = "org.matheclipse", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchUnitRulesTest {

  @ArchTest
  public static final ArchRule consoleMethods = methods().that() //
      .areDeclaredIn(org.matheclipse.io.eval.Console.class).and().doNotHaveName("main") //
      .should().notBePublic().andShould().notBeProtected();

  @ArchTest
  public static final ArchRule MMAConsoleMethods = methods().that() //
      .areDeclaredIn(org.matheclipse.io.eval.MMAConsole.class).and().doNotHaveName("main") //
      .should().notBePublic().andShould().notBeProtected();

  @ArchIgnore
  @ArchTest
  public static final ArchRule expression_data_access = classes().that() //
      .resideInAPackage("org.matheclipse.core.expression.data..") //
      .should().onlyBeAccessed().byAnyPackage("org.matheclipse.core.builtin..",
          "org.matheclipse.core.expression..", "org.matheclipse.core.interface..");

  @ArchTest
  public static final ArchRule expression_access =
      classes().that().resideInAPackage("org.matheclipse.core.expression..")
          .and(new DescribedPredicate<JavaClass>("") {

            @Override
            public boolean test(JavaClass arg0) {
              return arg0.getSimpleName().equals("AST") || arg0.getSimpleName().equals("ExprField")
                  || arg0.getSimpleName().equals("ExprID");
            }
          })
          // TODO change dependency from "org.matheclipse.core.convert"
          .should().onlyBeAccessed().byAnyPackage("org.matheclipse.core.expression..");

  @ArchTest
  public static final ArchRule AST0 = classes().that() //
      .resideInAPackage("org.matheclipse.core.expression..").and().haveSimpleName("AST0") //
      .should().onlyBeAccessed().byAnyPackage("org.matheclipse.core.expression..");

  @ArchTest
  public static final ArchRule AST1 = classes().that() //
      .resideInAPackage("org.matheclipse.core.expression..").and().haveSimpleName("AST1") //
      .should().onlyBeAccessed().byAnyPackage("org.matheclipse.core.expression..");

  @ArchTest
  public static final ArchRule AST2 = classes().that() //
      .resideInAPackage("org.matheclipse.core.expression..").and().haveSimpleName("AST2") //
      .should().onlyBeAccessed().byAnyPackage("org.matheclipse.core.expression..");

  @ArchTest
  public static final ArchRule AST3 = classes().that() //
      .resideInAPackage("org.matheclipse.core.expression..").and().haveSimpleName("AST3") //
      .should().onlyBeAccessed().byAnyPackage("org.matheclipse.core.expression..");

  @ArchTest
  public static final ArchRule LogicNG = noClasses().that() //
      .resideOutsideOfPackages( //
          "..core.builtin..", //
          "..core.expression.data..") //
      .should().accessClassesThat().resideInAPackage("org.logicng..");

  @ArchTest
  public static final ArchRule apfloatRule = noClasses().that() //
      .resideOutsideOfPackages( //
          "org.matheclipse.external.apfloat..", //
          "org.matheclipse.semantic..", //
          "..core.builtin..", //
          "..core.numerics..", //
          "..core.convert..", //
          "..core.eval..", //
          "..core.expression", //
          "..core.reflection..", //
          "..core.form..", //
          "..core.interfaces", //
          "..core.parser", //
          "..core.reduce", //
          "..core.visit", //
          "..graphtheory.eval", //
          "..io.form.mathml", //
          "..io.others", //
          "..io.system", //
          "..script.engine") //
      .should().accessClassesThat().resideInAPackage("org.apfloat..");

  /**
   * The modules after <code>matheclipse-core</code> may call the utility methods of its built-ins. In
   * core only the packages listed here may; see also <code>LayeringArchTest.builtInsAreOnTop</code>.
   */
  @ArchTest
  public static final ArchRule coreBuiltInRule =
      classes().that().resideInAPackage("org.matheclipse.core.builtin..") //
          .should().onlyBeAccessed().byAnyPackage( //
              "org.matheclipse.core.basic..", //
              "org.matheclipse.core.builtin..", //
              "org.matheclipse.core.eval..", //
              "org.matheclipse.core.expression..", //
              "org.matheclipse.core.generic..", //
              "org.matheclipse.core.graphics..", //
              "org.matheclipse.core.integrate..", //
              "org.matheclipse.core.io..", //
              "org.matheclipse.core.reflection.system..", //
              "org.matheclipse.core.sympy..", //
              "org.matheclipse.api..", //
              "org.matheclipse.astro..", //
              "org.matheclipse.compile..", //
              "org.matheclipse.dataset..", //
              "org.matheclipse.graphtheory..", //
              "org.matheclipse.image..", //
              "org.matheclipse.io..", //
              "org.matheclipse.jsgraphics..", //
              "org.matheclipse.nlp..");

  /**
   * Don't use a log4j Logger in Config startup methods
   * 
   */
  @ArchTest
  public static final ArchRule configClass = noClasses().that().haveSimpleName("Config") //
      .should().dependOnClassesThat().haveFullyQualifiedName("org.apache.logging.log4j.LogManager");


  // @ArchTest
  // // method added with API level 31
  // public static final ArchRule noLongValueExactMethodOnAndroid = noClasses().should()
  // .callMethod(java.math.BigInteger.class, "longValueExact", new Class<?>[0]);
  //
  // @ArchTest
  // // method added with API level 31
  // public static final ArchRule noIntValueExactMethodOnAndroid =
  // noClasses().should().callMethod(java.math.BigInteger.class, "intValueExact", new Class<?>[0]);

  @ArchTest
  public static final ArchRule noSystemLoggerOnAndroid = noClasses().should()
      .callMethod(java.lang.System.class, "getLogger", new Class<?>[] {java.lang.String.class});

  @ArchIgnore
  @ArchTest
  public static final ArchRule cycleDependency = slices().matching("..matheclipse.(*)..") //
      .should().beFreeOfCycles();
}
