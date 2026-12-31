package org.matheclipse.core.expression.data;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.DataExpr;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The trained function which <code>DimensionReduction(...)</code> returns: <code>r(x)</code> is the
 * reduced vector of the vector <code>x</code> or the list of the reduced vectors of a matrix, and
 * <code>r(x, "ReconstructedData")</code> the vector of the original dimension which belongs to it.
 *
 * <p>
 * The input form is <code>DimensionReducerFunction(&lt;|"Method" -&gt; ..., "Center" -&gt; {...},
 * "Scale" -&gt; {...}, "Matrix" -&gt; {{...}, ...}, "Scalar" -&gt; ...|&gt;)</code> with
 * <code>r(x) == ((x - center) / scale).matrix</code>. The scale is optional, and also
 * <code>"Scalar"</code>, which is <code>True</code> for numbers in place of vectors.
 */
public class DimensionReducerFunctionExpr extends DataExpr<DimensionReducerModel>
    implements ITrainedFunction {

  private static final long serialVersionUID = 8064711939852203647L;

  private static final String[] PROPERTIES =
      {"Dimension", "InputDimension", "Method", "Properties"};

  public static DimensionReducerFunctionExpr newInstance(DimensionReducerModel model) {
    return new DimensionReducerFunctionExpr(model);
  }

  protected DimensionReducerFunctionExpr(DimensionReducerModel model) {
    super(S.DimensionReducerFunction, model);
  }

  public DimensionReducerModel model() {
    return fData;
  }

  @Override
  public @AllowNIL IExpr information(String name) {
    switch (name) {
      case "Dimension":
        return F.ZZ(fData.outputDimension());
      case "InputDimension":
        return F.ZZ(fData.inputDimension());
      case "Method":
        return F.stringx(fData.method);
      case "Properties":
        return F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
      default:
        return F.NIL;
    }
  }

  @Override
  public IExpr copy() {
    return new DimensionReducerFunctionExpr(fData);
  }

  @Override
  public boolean equals(final Object obj) {
    return this == obj || (obj instanceof DimensionReducerFunctionExpr
        && fData.equals(((DimensionReducerFunctionExpr) obj).fData));
  }

  @Override
  public int hashCode() {
    return 617 + fData.hashCode();
  }

  private static IAST vector(double[] row) {
    return F.mapRange(0, row.length, j -> F.num(row[j]));
  }

  @Override
  public IAST fullForm() {
    return F.unaryAST1(S.DimensionReducerFunction,
        F.assoc(F.List(F.Rule(F.stringx("Method"), F.stringx(fData.method)),
            F.Rule(F.stringx("Center"), vector(fData.center)),
            F.Rule(F.stringx("Scale"), vector(fData.scale)),
            F.Rule(F.stringx("Matrix"),
                F.mapRange(0, fData.matrix.length, i -> vector(fData.matrix[i]))),
            F.Rule(F.stringx("Scalar"), F.booleSymbol(fData.scalar)))));
  }

  @Override
  public IAST normal(boolean nilIfUnevaluated) {
    return fullForm();
  }

  /** A summary: the method and the dimensions. */
  @Override
  public String toString() {
    final boolean relaxed = EvalEngine.get().isRelaxedSyntax();
    final IAST summary = F.list(F.Rule(F.stringx("Method"), F.stringx(fData.method)),
        F.Rule(F.stringx("InputDimension"), F.ZZ(fData.inputDimension())),
        F.Rule(F.stringx("Dimension"), F.ZZ(fData.outputDimension())));
    return (relaxed ? "DimensionReducerFunction(" : "DimensionReducerFunction[")
        + F.assoc(summary).toString() + (relaxed ? ")" : "]");
  }
}
