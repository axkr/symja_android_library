package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The plots of wavelet data: <code>WaveletScalogram</code>, <code>WaveletListPlot</code>,
 * <code>WaveletMatrixPlot</code> and <code>WaveletImagePlot</code>. They arrange the coefficients
 * and draw them with <code>ArrayPlot</code>, <code>ListLinePlot</code> or
 * <code>MatrixPlot</code>.
 */
public final class WaveletPlots {

  /** The largest number of elements of a plotted matrix. */
  private static final long MAX_ELEMENTS = 2_000_000L;

  /** A coefficient array of the data with its wavelet index. */
  private static final class Coefficients {
    final IAST wind;
    final IExpr values;

    Coefficients(IAST wind, IExpr values) {
      this.wind = wind;
      this.values = values;
    }
  }

  /** The evaluation of <code>data(argument)</code>. */
  private static IExpr access(IExpr data, IExpr argument, EvalEngine engine) {
    return engine.evaluate(F.unaryAST1(data, argument));
  }

  private static boolean isDiscrete(IExpr data) {
    return data.isAST(S.DiscreteWaveletData, 5);
  }

  /**
   * The coefficients of a specification, the function <code>f</code> applied to them.
   *
   * @return <code>null</code> if the specification selects nothing
   */
  private static List<Coefficients> select(IExpr data, IExpr spec, IExpr f, EvalEngine engine) {
    IExpr rules = access(data, spec, engine);
    if (!rules.isList() || rules.argSize() == 0) {
      return null;
    }
    List<Coefficients> result = new ArrayList<>(rules.argSize());
    for (IExpr rule : (IAST) rules) {
      if (!rule.isRuleAST() || !rule.first().isList()) {
        return null;
      }
      IAST wind = (IAST) rule.first();
      IExpr values = rule.second();
      if (f != null) {
        values = engine.evaluate(F.binaryAST2(f, values, wind));
      }
      result.add(new Coefficients(wind, values));
    }
    return result;
  }

  /**
   * The machine numbers of a vector; the magnitudes if <code>absolute</code>.
   *
   * @return <code>null</code> if <code>expr</code> is no such vector
   */
  private static double[] vector(IExpr expr, boolean absolute, EvalEngine engine) {
    if (!expr.isList() || expr.argSize() == 0) {
      return null;
    }
    IAST list = (IAST) expr;
    double[] result = new double[list.argSize()];
    for (int i = 0; i < result.length; i++) {
      IExpr x = list.get(i + 1);
      if (absolute) {
        x = engine.evaluate(F.Abs(x));
      }
      x = engine.evalN(x);
      if (!x.isReal()) {
        return null;
      }
      result[i] = x.evalf();
    }
    return result;
  }

  private static IAST list(double[] values) {
    return F.mapRange(0, values.length, i -> F.num(values[i]));
  }

  /** Evaluate the plot of <code>data</code> with the options of the call. */
  private static IExpr plot(ISymbol head, IExpr data, List<IExpr> options, EvalEngine engine,
      IAST... defaults) {
    IASTAppendable plot = F.ast(head, 4 + options.size());
    plot.append(data);
    options.forEach(plot::append);
    for (IAST rule : defaults) {
      if (options.stream().noneMatch(o -> o.first() == rule.arg1())) {
        plot.append(rule);
      }
    }
    return engine.evaluate(plot);
  }

  /** The coefficients of the data of a vector of length <code>length</code>. */
  private static final class VectorData {
    final int length;
    final List<Coefficients> selected;

    private VectorData(int length, List<Coefficients> selected) {
      this.length = length;
      this.selected = selected;
    }

    /** @return <code>null</code> after a message, if there are no such coefficients */
    static VectorData of(ISymbol head, IExpr data, IExpr spec, IExpr f, EvalEngine engine) {
      IExpr dims = access(data, F.stringx("DataDimensions"), engine);
      if (!dims.isList1() || dims.first().toIntDefault() < 1) {
        Errors.printMessage(head, "vecdata", F.list(data), engine);
        return null;
      }
      List<Coefficients> selected = select(data, spec, f, engine);
      if (selected == null) {
        Errors.printMessage(head, "invwind", F.list(spec), engine);
        return null;
      }
      return new VectorData(dims.first().toIntDefault(), selected);
    }

    /** Order by the depth of the wavelet index, the finest details first. */
    void sortByDepth() {
      selected.sort(Comparator.<Coefficients>comparingInt(c -> c.wind.argSize())
          .thenComparing(c -> c.wind.toString()));
    }
  }

  private abstract static class AbstractWaveletPlot extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      List<IExpr> arguments = new ArrayList<>(3);
      List<IExpr> options = new ArrayList<>(2);
      for (int i = 1; i < ast.size(); i++) {
        IExpr argument = ast.get(i);
        if (i > 1 && argument.isRuleAST()) {
          options.add(argument);
        } else {
          arguments.add(argument);
        }
      }
      if (arguments.size() > 3) {
        return F.NIL;
      }
      IExpr spec = arguments.size() > 1 ? arguments.get(1) : S.Automatic;
      IExpr f = arguments.size() > 2 ? arguments.get(2) : null;
      return evaluate((ISymbol) ast.head(), arguments.get(0), spec, f, options, engine);
    }

    @org.matheclipse.core.annotation.AllowNIL
    abstract IExpr evaluate(ISymbol head, IExpr data, IExpr spec, IExpr f, List<IExpr> options,
        EvalEngine engine);

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>WaveletScalogram(data, spec, f)</code> - a row of coefficients for every wavelet index
   * of discrete data, or for every octave and voice of continuous data. Without <code>f</code> the
   * magnitudes are drawn.
   */
  public static final class WaveletScalogram extends AbstractWaveletPlot {
    @Override
    @org.matheclipse.core.annotation.AllowNIL
    IExpr evaluate(ISymbol head, IExpr data, IExpr spec, IExpr f, List<IExpr> options,
        EvalEngine engine) {
      boolean discrete = isDiscrete(data);
      if (!discrete && !data.isAST(S.ContinuousWaveletData, 5)) {
        return Errors.printMessage(head, "invdwd", F.list(data), engine);
      }
      VectorData vectorData = VectorData.of(head, data, spec, f, engine);
      if (vectorData == null) {
        return F.NIL;
      }
      if (discrete) {
        // the finest details on top
        vectorData.sortByDepth();
      }
      int n = vectorData.length;
      List<Coefficients> selected = vectorData.selected;
      if ((long) n * selected.size() > MAX_ELEMENTS) {
        return F.NIL;
      }
      IASTAppendable rows = F.ListAlloc(selected.size());
      for (Coefficients coefficients : selected) {
        engine.checkTimeLimit();
        double[] values = vector(coefficients.values, f == null, engine);
        if (values == null) {
          return F.NIL;
        }
        // stretched to the length of the data
        rows.append(F.mapRange(0, n,
            i -> F.num(values[(int) ((long) i * values.length / n)])));
      }
      return plot(S.ArrayPlot, rows, options, engine,
          (IAST) F.Rule(S.AspectRatio, F.Power(S.GoldenRatio, F.CN1)),
          (IAST) F.Rule(S.Frame, S.True));
    }
  }

  /**
   * <code>WaveletListPlot(dwd, spec, f)</code> - the coefficients of every wavelet index of a
   * vector in their own band over a common axis.
   */
  public static final class WaveletListPlot extends AbstractWaveletPlot {
    @Override
    @org.matheclipse.core.annotation.AllowNIL
    IExpr evaluate(ISymbol head, IExpr data, IExpr spec, IExpr f, List<IExpr> options,
        EvalEngine engine) {
      if (!isDiscrete(data)) {
        return Errors.printMessage(head, "invdwd", F.list(data), engine);
      }
      VectorData vectorData = VectorData.of(head, data, spec, f, engine);
      if (vectorData == null) {
        return F.NIL;
      }
      vectorData.sortByDepth();
      int n = vectorData.length;
      List<Coefficients> selected = vectorData.selected;
      IASTAppendable series = F.ListAlloc(selected.size());
      for (int row = 0; row < selected.size(); row++) {
        engine.checkTimeLimit();
        double[] values = vector(selected.get(row).values, false, engine);
        if (values == null) {
          return F.NIL;
        }
        double largest = 1.0e-300;
        for (double value : values) {
          largest = Math.max(largest, Math.abs(value));
        }
        double scale = 2.2 * largest;
        double middle = selected.size() - 1 - row + 0.5;
        double step = n / (double) values.length;
        series.append(F.mapRange(0, values.length,
            j -> F.list(F.num((j + 1) * step), F.num(middle + values[j] / scale))));
      }
      return plot(S.ListLinePlot, series, options, engine);
    }
  }

  /** The plots of the coefficients of a matrix in the pyramid layout. */
  private abstract static class AbstractPyramidPlot extends AbstractWaveletPlot {

    /** Whether every block is scaled to its largest magnitude. */
    abstract boolean isNormalized();

    @Override
    @org.matheclipse.core.annotation.AllowNIL
    IExpr evaluate(ISymbol head, IExpr data, IExpr spec, IExpr f, List<IExpr> options,
        EvalEngine engine) {
      if (!isDiscrete(data)) {
        return Errors.printMessage(head, "invdwd", F.list(data), engine);
      }
      IExpr dims = access(data, F.stringx("DataDimensions"), engine);
      IExpr refinement = access(data, F.stringx("Refinement"), engine);
      if (!dims.isList2() || !refinement.isInteger()) {
        return Errors.printMessage(head, "mrank", F.list(data), engine);
      }
      int levels = refinement.toIntDefault();
      if (spec != S.Automatic) {
        int requested = spec.toIntDefault();
        if (requested < 1) {
          return Errors.printMessage(head, "refine", F.list(spec), engine);
        }
        levels = Math.min(levels, requested);
      }
      double[][] matrix = block(data, F.CEmptyList, levels, f, engine);
      if (matrix == null) {
        return F.NIL;
      }
      IASTAppendable rows = F.ListAlloc(matrix.length);
      for (double[] row : matrix) {
        rows.append(list(row));
      }
      return plot(isNormalized() ? S.ArrayPlot : S.MatrixPlot, rows, options, engine);
    }

    /**
     * The block of the node <code>wind</code>: its four children, the first of which is the block
     * of the next level.
     *
     * @return <code>null</code> if a child has no matrix of numbers
     */
    private double[][] block(IExpr data, IAST wind, int levels, IExpr f, EvalEngine engine) {
      if (levels == 0) {
        return leaf(data, wind, f, engine);
      }
      engine.checkTimeLimit();
      double[][][] children = new double[4][][];
      for (int digit = 0; digit < 4; digit++) {
        IAST child = wind.appendClone(F.ZZ(digit));
        children[digit] = digit == 0 && levels > 1 ? block(data, child, levels - 1, f, engine)
            : leaf(data, child, f, engine);
        if (children[digit] == null) {
          return null;
        }
      }
      int top = Math.max(children[0].length, children[1].length);
      int bottom = Math.max(children[2].length, children[3].length);
      int left = Math.max(children[0][0].length, children[2][0].length);
      int right = Math.max(children[1][0].length, children[3][0].length);
      if ((long) (top + bottom) * (left + right) > MAX_ELEMENTS) {
        return null;
      }
      double[][] result = new double[top + bottom][left + right];
      for (int digit = 0; digit < 4; digit++) {
        int row = digit / 2 * top;
        int column = digit % 2 * left;
        for (int i = 0; i < children[digit].length; i++) {
          System.arraycopy(children[digit][i], 0, result[row + i], column,
              children[digit][i].length);
        }
      }
      return result;
    }

    private double[][] leaf(IExpr data, IAST wind, IExpr f, EvalEngine engine) {
      List<Coefficients> selected = select(data, wind, f, engine);
      if (selected == null || selected.size() != 1) {
        return null;
      }
      IExpr values = selected.get(0).values;
      if (!values.isList() || values.argSize() == 0) {
        return null;
      }
      double[][] result = new double[values.argSize()][];
      double largest = 0.0;
      for (int i = 0; i < result.length; i++) {
        result[i] = vector(((IAST) values).get(i + 1), f == null, engine);
        if (result[i] == null || result[i].length != result[0].length) {
          return null;
        }
        for (double value : result[i]) {
          largest = Math.max(largest, Math.abs(value));
        }
      }
      if (isNormalized() && largest > 0.0) {
        for (double[] row : result) {
          for (int j = 0; j < row.length; j++) {
            row[j] /= largest;
          }
        }
      }
      return result;
    }
  }

  /** <code>WaveletMatrixPlot(dwd, r, f)</code> */
  public static final class WaveletMatrixPlot extends AbstractPyramidPlot {
    @Override
    boolean isNormalized() {
      return false;
    }
  }

  /** <code>WaveletImagePlot(dwd, r, f)</code>, every block with its own gray scale. */
  public static final class WaveletImagePlot extends AbstractPyramidPlot {
    @Override
    boolean isNormalized() {
      return true;
    }
  }

  private WaveletPlots() {}
}
