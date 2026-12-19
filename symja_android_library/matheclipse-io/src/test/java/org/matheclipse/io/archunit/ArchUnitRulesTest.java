package org.matheclipse.io.archunit;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchIgnore;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@ArchTag("slow")
@AnalyzeClasses(packages = "org")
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

  // LogicNG library
  @ArchTest
  public static final ArchRule LogicNG = classes().that() //
      .resideInAPackage("org.logicng..") //
      .should().onlyBeAccessed().byAnyPackage("org.logicng..", //
          "..core.builtin..", //
          "..core.expression.data..");

  // JGraphT library
  // TODO reduce package dependencies
  @ArchTest
  public static final ArchRule jGraphT = classes().that().resideInAPackage("org.jgrapht..") //
      .should().onlyBeAccessed().byAnyPackage( //
          "org.biojava..", //
          "org.jgrapht..", //
          "org.chocosolver..", //
          "..io.builtin..", //
          "..graphtheory..", //
          "..core.reflection.system..");

  @ArchTest
  public static final ArchRule apfloatRule = classes().that().resideInAPackage("org.apfloat..") //
      .should().onlyBeAccessed().byAnyPackage( //
          "org.apfloat..", //
          "org.matheclipse.external.apfloat..", //
          "org.jgrapht..", //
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
          "..io.system");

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
