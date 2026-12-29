package org.matheclipse.core.expression.data;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.DataExpr;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The trained function which <code>Predict(...)</code> returns.
 *
 * <ul>
 * <li><code>p(x)</code> - the value for the example <code>x</code> or the list of the values for a
 * list of examples
 * <li><code>p(x, prop)</code> - <code>"Decision"</code>, <code>"Distribution"</code>, the normal
 * distribution with the standard deviation of the errors of the training examples, or
 * <code>"Properties"</code>
 * </ul>
 *
 * The input form is <code>PredictorFunction(&lt;|"Method" -&gt; ..., "TrainingSet" -&gt;
 * {...}|&gt;)
 * </code>, which evaluates to the same function again.
 */
public class PredictorFunctionExpr extends DataExpr<PredictorModel> implements ITrainedFunction {

  private static final long serialVersionUID = -2189013671102754281L;

  private static final String[] PROPERTIES =
      {"ExampleNumber", "FeatureNumber", "Method", "MethodOption", "Properties"};

  public static PredictorFunctionExpr newInstance(PredictorModel model) {
    return new PredictorFunctionExpr(model);
  }

  protected PredictorFunctionExpr(PredictorModel model) {
    super(S.PredictorFunction, model);
  }

  public PredictorModel model() {
    return fData;
  }

  /**
   * @param example the numbers of one example
   * @return {@link F#NIL} if there is no such property
   */
  public @AllowNIL IExpr property(double[] example, String property) {
    switch (property) {
      case "Decision":
        return F.num(fData.predict(example));
      case "Distribution":
        return fData.deviation() > 0.0
            ? F.NormalDistribution(F.num(fData.predict(example)), F.num(fData.deviation()))
            : F.NIL;
      case "Properties":
        return F.list(F.stringx("Decision"), F.stringx("Distribution"), F.stringx("Properties"));
      default:
        return F.NIL;
    }
  }

  private IExpr methodSpecification() {
    final IExpr name = F.stringx(fData.method());
    return fData.neighbors() == 0 ? name
        : F.list(name, F.Rule(F.stringx("NeighborsNumber"), F.ZZ(fData.neighbors())));
  }

  @Override
  public @AllowNIL IExpr information(String name) {
    switch (name) {
      case "ExampleNumber":
        return F.ZZ(fData.exampleNumber());
      case "FeatureNumber":
        return F.ZZ(fData.featureNumber());
      case "Method":
        return F.stringx(fData.method());
      case "MethodOption":
        return F.Rule(S.Method, methodSpecification());
      case "Properties":
        return F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
      default:
        return F.NIL;
    }
  }

  @Override
  public IExpr copy() {
    return new PredictorFunctionExpr(fData);
  }

  @Override
  public boolean equals(final Object obj) {
    return this == obj || (obj instanceof PredictorFunctionExpr
        && fData.equals(((PredictorFunctionExpr) obj).fData));
  }

  @Override
  public int hashCode() {
    return 613 + fData.hashCode();
  }

  @Override
  public IAST fullForm() {
    final IASTAppendable examples = F.ListAlloc(fData.exampleNumber());
    for (int i = 0; i < fData.exampleNumber(); i++) {
      final double[] example = fData.example(i);
      final IExpr x = fData.isScalar() ? F.num(example[0])
          : F.mapRange(0, example.length, j -> F.num(example[j]));
      examples.append(F.Rule(x, F.num(fData.value(i))));
    }
    return F.unaryAST1(S.PredictorFunction,
        F.assoc(F.list(F.Rule(F.stringx("Method"), methodSpecification()),
            F.Rule(F.stringx("TrainingSet"), examples))));
  }

  @Override
  public IAST normal(boolean nilIfUnevaluated) {
    return fullForm();
  }

  /** A summary: the method and the numbers of the features and of the training examples. */
  @Override
  public String toString() {
    final boolean relaxed = EvalEngine.get().isRelaxedSyntax();
    final IAST summary = F.list(F.Rule(F.stringx("Method"), F.stringx(fData.method())),
        F.Rule(F.stringx("FeatureNumber"), F.ZZ(fData.featureNumber())),
        F.Rule(F.stringx("ExampleNumber"), F.ZZ(fData.exampleNumber())));
    return (relaxed ? "PredictorFunction(" : "PredictorFunction[") + F.assoc(summary).toString()
        + (relaxed ? ")" : "]");
  }
}
