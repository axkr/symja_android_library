package org.matheclipse.io.archunit;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.builtin.ConstantDefinitions;
import org.matheclipse.core.builtin.EvaluationControlFunctions;
import org.matheclipse.core.builtin.JavaFunctions;
import org.matheclipse.core.builtin.RandomFunctions;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.numbertheory.Primality;
import org.matheclipse.core.reflection.system.CompiledFunctionForm;
import org.matheclipse.core.reflection.system.GoodnessOfFitTest;
import org.matheclipse.core.reflection.system.InterpolatingFunctionGridProperty;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.AccessTarget;
import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaFieldAccess;
import com.tngtech.archunit.core.domain.JavaFieldAccess.AccessType;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaStaticInitializer;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

/**
 * Rules for the evaluators of the built-in functions. One evaluator instance serves all engines and
 * threads.
 */
@ArchTag("slow")
@AnalyzeClasses(packages = "org.matheclipse", importOptions = ImportOption.DoNotIncludeTests.class)
public class EvaluatorArchTest {

  /**
   * The package also holds helper classes, so the rule is about evaluators only. The excluded ones
   * are the base class or the property evaluator of other built-ins.
   */
  @ArchTest
  public static final ArchRule evaluatorsAreNamedLikeTheirSymbol = classes().that() //
      .resideInAPackage("org.matheclipse.core.reflection.system") //
      .and().areTopLevelClasses() //
      .and().areAssignableTo(IEvaluator.class) //
      .and().doNotHaveModifier(JavaModifier.ABSTRACT) //
      .and(not(belongToAnyOf(CompiledFunctionForm.class, GoodnessOfFitTest.class,
          InterpolatingFunctionGridProperty.class))) //
      .should(new ArchCondition<JavaClass>("be named like a symbol in S") {
        @Override
        public void check(JavaClass javaClass, ConditionEvents events) {
          try {
            S.class.getField(javaClass.getSimpleName());
          } catch (NoSuchFieldException e) {
            events.add(SimpleConditionEvent.violated(javaClass,
                javaClass.getDescription() + " has no symbol S." + javaClass.getSimpleName()));
          }
        }
      }) //
      .because("the evaluator of a symbol is looked up by its name");

  /**
   * A field of an evaluator is final, or written only while the symbols are set up: in a
   * constructor, a static initializer, a <code>setUp</code> method, an <code>Initializer</code>, or
   * a method which is called only from these. State of one evaluation belongs into local variables
   * or the <code>EvalEngine</code>; a table built on first use belongs into a holder class.
   */
  @ArchTest
  public static final ArchRule evaluatorsHaveNoMutableFields = fields() //
      .that().areDeclaredInClassesThat().areAssignableTo(IEvaluator.class) //
      .and().doNotHaveModifier(JavaModifier.SYNTHETIC) //
      .and().doNotHaveModifier(JavaModifier.FINAL) //
      .should(new ArchCondition<JavaField>("be written only while the symbols are set up") {
        @Override
        public void check(JavaField field, ConditionEvents events) {
          for (JavaFieldAccess access : field.getAccessesToSelf()) {
            if (access.getAccessType() == AccessType.SET
                && !isSetUpPhase(access.getOrigin(), new HashSet<JavaCodeUnit>())) {
              events.add(SimpleConditionEvent.violated(access, access.getDescription()));
            }
          }
        }
      }) //
      .because("an evaluator is shared by all engines and threads");

  /**
   * Whether a code unit runs only while the symbols are set up, before an evaluation can see the
   * evaluator.
   */
  private static boolean isSetUpPhase(JavaCodeUnit codeUnit, Set<JavaCodeUnit> visiting) {
    if (codeUnit.isConstructor() || codeUnit instanceof JavaStaticInitializer
        || codeUnit.getName().equals("setUp")
        || codeUnit.getOwner().getSimpleName().endsWith("Initializer")) {
      return true;
    }
    if (!visiting.add(codeUnit)) {
      // a recursive call doesn't decide
      return true;
    }
    Set<? extends JavaAccess<?>> callers = codeUnit.getAccessesToSelf();
    if (callers.isEmpty() || codeUnit.getModifiers().contains(JavaModifier.PUBLIC)) {
      return false;
    }
    for (JavaAccess<?> caller : callers) {
      if (!isSetUpPhase(caller.getOrigin(), visiting)) {
        return false;
      }
    }
    return true;
  }

  @ArchTest
  public static final ArchRule coreDoesNotChangeTheConfiguration = noClasses().that() //
      .resideInAPackage("org.matheclipse.core..") //
      .and(not(belongToAnyOf(Config.class, //
          // sets VERSION
          ConstantDefinitions.class, //
          // sets URL_CLASS_LOADER
          JavaFunctions.class))) //
      .should().accessFieldWhere(new DescribedPredicate<JavaFieldAccess>("a Config field is set") {
        @Override
        public boolean test(JavaFieldAccess access) {
          return access.getAccessType() == AccessType.SET
              && access.getTargetOwner().isEquivalentTo(Config.class);
        }
      }) //
      .because("Config is global; only the front ends set it, before the first evaluation");

  /**
   * The random numbers a user sees come from <code>EvalEngine#getRandom()</code>, so that
   * <code>SeedRandom</code> reaches them. An algorithm which only needs arbitrary numbers uses a
   * generator with a fixed seed, or a seed taken from its input: the same input then gives the same
   * result in the same time.
   */
  @ArchTest
  public static final ArchRule randomNumbersAreReproducible = noClasses().that() //
      .resideInAPackage("org.matheclipse..") //
      .and(not(belongToAnyOf( //
          // own the generator of the engine
          EvalEngine.class, EvaluationControlFunctions.class, RandomFunctions.class, //
          // samples an expression at points which must not be predictable
          CompareUtil.class, //
          // start values of a factorization, the factors don't depend on them
          Primality.class, //
          // keys, salts and initialization vectors must not follow SeedRandom
          org.matheclipse.core.builtin.CryptographyFunctions.class, //
          // matheclipse-parser has no EvalEngine
          org.matheclipse.parser.client.eval.DoubleEvaluator.class,
          org.matheclipse.parser.trie.SuggestTree.class))) //
      .should().callCodeUnitWhere(new DescribedPredicate<JavaCall<?>>(
          "an unseeded random number generator is used") {
        @Override
        public boolean test(JavaCall<?> call) {
          AccessTarget.CodeUnitCallTarget target = call.getTarget();
          JavaClass owner = target.getOwner();
          boolean noArguments = target.getRawParameterTypes().isEmpty();
          if (target.getName().equals("<init>")) {
            return noArguments && (owner.isAssignableTo(java.util.Random.class) //
                || owner.isEquivalentTo(java.util.SplittableRandom.class) //
                || owner.getPackageName().equals("org.hipparchus.random"));
          }
          return owner.isEquivalentTo(ThreadLocalRandom.class) //
              || owner.isEquivalentTo(Math.class) && target.getName().equals("random") //
              || owner.isEquivalentTo(Collections.class) && target.getName().equals("shuffle")
                  && target.getRawParameterTypes().size() == 1;
        }
      }) //
      .because("SeedRandom has to make every result reproducible");
}
