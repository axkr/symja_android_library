package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.PredictorFunctionExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * Applies a trained predictor, <code>p(x)</code> and <code>p(x, prop)</code>, see
 * {@link PredictorFunctionExpr}. The input form
 * <code>PredictorFunction(&lt;|"Method" -&gt; method, "TrainingSet" -&gt; {...}|&gt;)</code> trains
 * the same predictor again.
 */
public class PredictorFunction extends AbstractEvaluator {

  public PredictorFunction() {}

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
    final IExpr head = ast.head();
    if (head instanceof PredictorFunctionExpr) {
      final IExpr property = ast.isAST2() ? ast.arg2() : F.stringx("Decision");
      if (ast.argSize() < 1 || ast.argSize() > 2 || !property.isString()) {
        return F.NIL;
      }
      return apply((PredictorFunctionExpr) head, TrainingMethod.dense(ast.arg1()), property.toString(), engine);
    }
    if (head == S.PredictorFunction && ast.isAST1() && ast.arg1().isAssociation()) {
      final IAssociation definition = (IAssociation) ast.arg1();
      final IExpr method = definition.getValue(F.stringx("Method"));
      final IExpr trainingSet = definition.getValue(F.stringx("TrainingSet"));
      if ((method.isString() || method.isList()) && trainingSet.isList()) {
        final IExpr predictor = engine
            .evaluate(F.binaryAST2(S.Predict, trainingSet, F.Rule(S.Method, method)));
        return predictor instanceof PredictorFunctionExpr ? predictor : F.NIL;
      }
    }
    return F.NIL;
  }

  private static @AllowNIL IExpr apply(PredictorFunctionExpr predictor, IExpr x, String property,
      EvalEngine engine) {
    if (property.equals("Distribution") && Double.isNaN(predictor.model().deviation())) {
      // The predictor has too few examples to determine a distribution.
      return Errors.printMessage(S.PredictorFunction, "few", F.CEmptyList, engine);
    }
    final int features = predictor.model().featureNumber();
    if (predictor.model().isScalar() != x.isList()) {
      final double[] example = TrainingMethod.row(x);
      if (example != null && example.length == features) {
        return predictor.property(example, property);
      }
    }
    if (x.isList()) {
      final double[][] examples = TrainingMethod.rows(x);
      if (examples != null && examples[0].length == features
          && x.first().isList() != predictor.model().isScalar()) {
        final IASTAppendable result = F.ListAlloc(examples.length);
        for (double[] example : examples) {
          final IExpr value = predictor.property(example, property);
          if (value.isNIL()) {
            return F.NIL;
          }
          result.append(value);
        }
        return result;
      }
      if (x.isEmptyList()) {
        return x;
      }
    }
    // The data being evaluated is not formatted correctly.
    return Errors.printMessage(S.PredictorFunction, "mlbddataev", F.CEmptyList, engine);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return null;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.putMessage(IPatternMatcher.SET, "mlbddataev",
        F.stringx("The data being evaluated is not formatted correctly."));
    newSymbol.putMessage(IPatternMatcher.SET, "few",
        F.stringx("The predictor has too few examples to determine a distribution."));
  }
}
