package org.matheclipse.io.archunit;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import org.matheclipse.core.eval.exception.SymjaMathException;
import org.matheclipse.core.expression.BuiltInDummy;
import org.matheclipse.core.expression.BuiltInRubi;
import org.matheclipse.core.expression.BuiltInSymbol;
import org.matheclipse.core.expression.ContextBuiltInSymbol;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.integrate.rubi.UtilityFunctionCtors;
import org.matheclipse.core.interfaces.Function4;
import org.matheclipse.core.interfaces.Function5;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.sympy.series.Sequences;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaConstructorCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Where the expression classes live, who creates built-in symbols, and how the types are named. */
@ArchTag("slow")
@AnalyzeClasses(packages = "org.matheclipse", importOptions = ImportOption.DoNotIncludeTests.class)
public class ExpressionHierarchyArchTest {

  @ArchTest
  public static final ArchRule builtInSymbolsAreCreatedInOnePlace = noClasses() //
      .that(not(belongToAnyOf(S.class, F.class, BuiltInRubi.class, BuiltInSymbol.class,
          ContextBuiltInSymbol.class, //
          // placeholders of the sympy port
          Sequences.class))) //
      .should().callConstructorWhere(
          new DescribedPredicate<JavaConstructorCall>("a built-in symbol is created") {
            @Override
            public boolean test(JavaConstructorCall call) {
              JavaClass owner = call.getTargetOwner();
              return owner.isEquivalentTo(BuiltInDummy.class)
                  || owner.isEquivalentTo(BuiltInSymbol.class)
                  || owner.isEquivalentTo(BuiltInRubi.class);
            }
          }) //
      .because("the ordinal of a built-in symbol is an index into the tables of S and ID; "
          + "a symbol outside of System` is a ContextBuiltInSymbol");

  @ArchTest
  public static final ArchRule astClassesAreExpressions = classes().that() //
      .areAssignableTo(IAST.class).and().areNotInterfaces() //
      // short forms of the Rubi utility functions
      .and(not(belongToAnyOf(UtilityFunctionCtors.class))) //
      .should().resideInAPackage("org.matheclipse.*.expression..") //
      .because("IAST has hundreds of methods whose contracts the AST classes keep together");

  @ArchTest
  public static final ArchRule patternsAreExpressions = classes().that() //
      .areAssignableTo(IPatternObject.class).and().areNotInterfaces() //
      .should().resideInAPackage("org.matheclipse.core.expression..") //
      .because("a pattern is an expression; org.matheclipse.core.patternmatching matches it");

  /**
   * Control flow exceptions which are thrown and caught inside of one class are not meant here.
   */
  @ArchTest
  public static final ArchRule engineExceptionsHaveOneRoot = classes().that() //
      .resideInAPackage("org.matheclipse.core.eval.exception") //
      .and().areAssignableTo(Throwable.class) //
      .should().beAssignableTo(SymjaMathException.class) //
      .because("the front ends catch SymjaMathException");

  @ArchTest
  public static final ArchRule interfaceNamesStartWithI = classes().that() //
      .resideInAPackage("org.matheclipse.core.interfaces..") //
      .and().areInterfaces() //
      // named like java.util.function.Function
      .and(not(belongToAnyOf(Function4.class, Function5.class))) //
      .should().haveSimpleNameStartingWith("I");

  @ArchTest
  public static final ArchRule abstractEvaluatorNamesStartWithAbstract = classes().that() //
      .resideInAPackage("org.matheclipse.core.eval.interfaces") //
      .and().areTopLevelClasses().and().areNotInterfaces() //
      .and().haveModifier(JavaModifier.ABSTRACT) //
      .should().haveSimpleNameStartingWith("Abstract");

  @ArchTest
  public static final ArchRule symbolIdsAreConstants = fields().that() //
      .areDeclaredIn(ID.class).and().haveRawType(int.class) //
      .should().bePublic().andShould().beStatic().andShould().beFinal() //
      .because("the ids are used as case labels");

  @ArchTest
  public static final ArchRule symbolsAreConstants = fields().that() //
      .areDeclaredIn(S.class).and().haveRawType(assignableTo(ISymbol.class)) //
      .should().bePublic().andShould().beStatic().andShould().beFinal();
}
