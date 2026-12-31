package org.matheclipse.core.reflection.system;

import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.PredictorFunctionExpr;
import org.matheclipse.core.expression.data.PredictorModel;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * <code>Predict({x1 -> y1, x2 -> y2, ...})</code> - train a <code>PredictorFunction</code> with the
 * values <code>yi</code> for the examples <code>xi</code>, which are numbers or vectors of numbers.
 * The other forms of the data are <code>{x1, x2, ...} -> {y1, y2, ...}</code> and
 * <code>matrix -> n</code> for the values in the column <code>n</code>.
 * <code>Predict(data, x)</code> and <code>Predict(data, x, prop)</code> apply the function to
 * <code>x</code>.
 *
 * <p>
 * The option <code>Method</code> is <code>"LinearRegression"</code>,
 * <code>"NearestNeighbors"</code>, also as <code>{"NearestNeighbors", "NeighborsNumber" ->
 * k}</code>, or <code>Automatic</code>: the linear regression if the examples determine it.
 */
public class Predict extends AbstractEvaluator {

  private static final List<String> KNOWN_METHODS =
      TrainingMethod.names("DecisionTree", "GaussianProcess", "GradientBoostedTrees",
          "LinearRegression", "NearestNeighbors", "NeuralNetwork", "RandomForest");

  private static final List<String> METHODS =
      TrainingMethod.names(PredictorModel.LINEAR_REGRESSION, PredictorModel.NEAREST_NEIGHBORS);

  public Predict() {}

  @Override
  public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
    if (ast.head() != S.Predict || ast.argSize() < 1) {
      return F.NIL;
    }
    ast = ast.setAtCopy(1, TrainingMethod.dense(ast.arg1()));
    final TrainingMethod method = TrainingMethod.of(ast, KNOWN_METHODS, METHODS, engine);
    if (method == null || method.argSize > 3) {
      return F.NIL;
    }
    final int neighbors = method.positiveInteger(S.Predict,
        PredictorModel.NEAREST_NEIGHBORS.equals(method.name) ? "NeighborsNumber" : "", engine);
    if (neighbors < 0) {
      return F.NIL;
    }
    if (ast.arg1().isAssociation()) {
      // whether the keys are the examples or their values isn't determined
      return Errors.printMessage(S.Predict, "exnum", F.list(ast.arg1()), engine);
    }
    final IAST examples = trainingSet(ast.arg1());
    if (examples.isNIL()) {
      return F.NIL;
    }
    final double[][] x =
        TrainingMethod.rows(F.mapRange(1, examples.size(), i -> examples.get(i).first()));
    final double[][] y =
        TrainingMethod.rows(F.mapRange(1, examples.size(), i -> examples.get(i).second()));
    if (x == null || y == null || examples.arg1().second().isList()) {
      // The examples `1` should be numbers or vectors of numbers with numbers as their values.
      return Errors.printMessage(S.Predict, "exnum", F.list(ast.arg1()), engine);
    }
    final double[] values = new double[y.length];
    for (int i = 0; i < values.length; i++) {
      values[i] = y[i][0];
    }
    final PredictorModel model = PredictorModel.train(method.name, x, values,
        !examples.arg1().first().isList(), neighbors, engine);
    if (model == null) {
      // The examples don't determine the linear function.
      return Errors.printMessage(S.Predict, "sing", F.CEmptyList, engine);
    }
    final PredictorFunctionExpr predictor = PredictorFunctionExpr.newInstance(model);
    if (method.argSize == 1) {
      return predictor;
    }
    final IASTAppendable call = F.ast(predictor, method.argSize - 1);
    for (int i = 2; i <= method.argSize; i++) {
      call.append(ast.get(i));
    }
    return engine.evaluate(call);
  }

  /** The examples as a list of rules, or {@link F#NIL} if the data have another form. */
  private static @AllowNIL IAST trainingSet(IExpr data) {
    if (data.isRuleAST() && data.first().isList()) {
      final IAST rows = (IAST) data.first();
      final int column = data.second().toIntDefault();
      if (!data.second().isList() && column > 0) {
        if (rows.isEmpty() || !rows.forAll(row -> row.isList() && row.argSize() > 1
            && column <= row.argSize())) {
          return F.NIL;
        }
        return F.mapRange(1, rows.size(), i -> F.Rule(((IAST) rows.get(i)).removeAtCopy(column),
            rows.get(i).getAt(column)));
      }
    }
    return Classify.trainingSet(data);
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    TrainingMethod.putMessages(newSymbol);
    newSymbol.putMessage(IPatternMatcher.SET, "exnum", F.stringx(
        "The examples `1` should be numbers or vectors of numbers with numbers as their values."));
    newSymbol.putMessage(IPatternMatcher.SET, "sing",
        F.stringx("The examples don't determine the linear function."));
  }
}
