package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Scoring answers: <code>AssessmentFunction(key)</code> applied to an answer gives an
 * <code>AssessmentResultObject(&lt;|...|&gt;)</code>, whose properties are read with
 * <code>result["name"]</code>.
 */
public final class AssessmentFunctions {

  private static class Initializer {

    private static void init() {
      S.AssessmentFunction.setEvaluator(new AssessmentFunction());
      S.AssessmentResultObject.setEvaluator(new AssessmentResultObject());
    }
  }

  /**
   * <code>AssessmentFunction(key)[answer]</code> - score <code>answer</code>:
   *
   * <ul>
   * <li>a key which isn't a list of rules is the one correct answer, with score <code>1</code>;
   * every other answer scores <code>0</code>.
   * <li><code>{answer1 -&gt; s1, answer2 -&gt; s2, ...}</code> gives each answer its score:
   * <code>True</code> counts <code>1</code>, <code>False</code> counts <code>0</code>, a number
   * counts itself. An answer which isn't listed scores <code>0</code>.
   * </ul>
   *
   * An answer with a positive score is correct. A numeric key is compared by value, so
   * <code>17.</code> and <code>34/2</code> match <code>17</code>; an answer which isn't numeric
   * prints <code>AssessmentFunction::invans</code> and scores <code>0</code>. Other keys are
   * compared structurally.
   */
  private static final class AssessmentFunction extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr head = ast.head();
      if (!head.isAST(S.AssessmentFunction, 2) || !ast.isAST1()) {
        return F.NIL;
      }
      IExpr key = head.first();
      IExpr answer = ast.arg1();
      IExpr score = F.C0;
      IExpr maxScore;
      boolean numeric;
      if (key.isListOfRules() && key.argSize() > 0) {
        IAST rules = (IAST) key;
        numeric = rules.forAll(rule -> rule.first().isNumericFunction(true));
        if (numeric && !answerIsNumber(answer, engine)) {
          return result(F.C0, maxScore(rules, engine), answer, numeric, engine);
        }
        maxScore = maxScore(rules, engine);
        if (!maxScore.isPresent()) {
          return F.NIL;
        }
        for (int i = 1; i < rules.size(); i++) {
          if (matches(rules.get(i).first(), answer, numeric, engine)) {
            score = scoreOf(rules.get(i).second());
            break;
          }
        }
      } else {
        maxScore = F.C1;
        numeric = key.isNumericFunction(true);
        if (numeric && !answerIsNumber(answer, engine)) {
          return result(F.C0, maxScore, answer, numeric, engine);
        }
        if (matches(key, answer, numeric, engine)) {
          score = F.C1;
        }
      }
      return result(score, maxScore, answer, numeric, engine);
    }

    /** Is the answer a number? Otherwise print <code>invans</code>. */
    private static boolean answerIsNumber(IExpr answer, EvalEngine engine) {
      if (answer.isNumericFunction(true)) {
        return true;
      }
      Errors.printMessage(S.AssessmentFunction, "invans", F.CEmptyList, engine);
      return false;
    }

    private static boolean matches(IExpr key, IExpr answer, boolean numeric, EvalEngine engine) {
      if (key.equals(answer)) {
        return true;
      }
      return numeric && engine.evalTrue(F.Equal(key, answer));
    }

    /** The largest score of the rules, or {@link F#NIL} if a right-hand side isn't a score. */
    private static @AllowNIL IExpr maxScore(IAST rules, EvalEngine engine) {
      IExpr maxScore = F.C0;
      for (int i = 1; i < rules.size(); i++) {
        IExpr value = scoreOf(rules.get(i).second());
        if (!value.isPresent()) {
          return F.NIL;
        }
        if (engine.evalTrue(F.Greater(value, maxScore))) {
          maxScore = value;
        }
      }
      return maxScore;
    }

    /** The score of a rule's right-hand side, or {@link F#NIL} if it isn't one. */
    private static @AllowNIL IExpr scoreOf(IExpr value) {
      if (value.isTrue()) {
        return F.C1;
      }
      if (value.isFalse()) {
        return F.C0;
      }
      if (value.isReal()) {
        return value;
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr result(IExpr score, IExpr maxScore, IExpr answer,
        boolean numeric, EvalEngine engine) {
      if (!maxScore.isPresent()) {
        return F.NIL;
      }
      IASTAppendable rules = F.ListAlloc(10);
      rules.append(F.Rule(F.stringx("Score"), score));
      rules.append(F.Rule(F.stringx("MaxScore"), maxScore));
      rules.append(F.Rule(F.stringx("MinScore"), F.C0));
      rules.append(F.Rule(F.stringx("AnswerCorrect"), F.booleSymbol(score.isPositive())));
      rules.append(F.Rule(F.stringx("GivenAnswer"), answer));
      rules.append(F.Rule(F.stringx("Explanation"), S.None));
      rules.append(F.Rule(F.stringx("Timestamp"), engine.evaluate(S.Now)));
      rules.append(F.Rule(F.stringx("AssessmentSettings"),
          F.list(F.Rule(F.stringx("ListAssessment"), F.stringx("WholeList")))));
      rules.append(F.Rule(S.MetaInformation, F.assoc()));
      rules.append(F.Rule(F.stringx("AnswerComparisonMethod"),
          F.stringx(numeric ? "Number" : "Expression")));
      return F.unaryAST1(S.AssessmentResultObject, F.assoc(rules));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the application to an answer is checked in evaluate()
      return ast.head().isAST() ? null : ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>AssessmentResultObject(&lt;|...|&gt;)["name"]</code> - a property of an assessment
   * result: a key of its association, or <code>"Properties"</code> for the list of the keys.
   */
  private static final class AssessmentResultObject extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr head = ast.head();
      if (!head.isAST(S.AssessmentResultObject, 2) || !head.first().isAssociation()
          || !ast.isAST1()) {
        return F.NIL;
      }
      IAssociation assoc = (IAssociation) head.first();
      IExpr property = ast.arg1();
      if (property.isString("Properties")) {
        return assoc.keys();
      }
      return assoc.getValue(property, () -> F.Missing(F.stringx("NotAvailable")));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the application to a property name is checked in evaluate()
      return ast.head().isAST() ? null : ARGS_1_1;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private AssessmentFunctions() {}
}
