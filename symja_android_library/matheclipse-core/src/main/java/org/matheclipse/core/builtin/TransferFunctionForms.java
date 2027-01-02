package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;
import java.util.function.UnaryOperator;
import org.hipparchus.complex.Complex;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.SingularValueDecomposition;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.ControlDesign.Design;
import org.matheclipse.core.builtin.ControlDesign.Failure;
import org.matheclipse.core.builtin.ControlSystems.Model;
import org.matheclipse.core.builtin.ControlSystems.NumericElement;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Transfer-function models in other forms ({@link S#TransferFunctionExpand},
 * {@link S#TransferFunctionFactor}, {@link S#TransferFunctionCancel}) and the plot of the singular
 * values of their matrix ({@link S#SingularValuePlot}).
 */
final class TransferFunctionForms {

  static void initialize() {
    S.TransferFunctionExpand.setEvaluator(new Rewrite(x -> F.Expand(x)));
    S.TransferFunctionFactor.setEvaluator(new Rewrite(x -> F.Factor(x)));
    S.TransferFunctionCancel.setEvaluator(new TransferFunctionCancel());
    S.SingularValuePlot.setEvaluator(new SingularValuePlot());
  }

  private static Model model(IExpr expr, EvalEngine engine) throws Failure {
    Model model = Model.of(expr, engine);
    if (model == null) {
      throw new Failure("not a transfer function model: " + expr);
    }
    return model;
  }

  /** <code>{0, inputs, outputs}</code>, <code>null</code> if it isn't a model. */
  static int[] dimensions(IExpr expr, EvalEngine engine) {
    Model model = Model.of(expr, engine);
    return model == null ? null : new int[] {0, model.cols(), model.rows()};
  }

  /** The model with the rows and columns with these numbers, which start at 1. */
  static IExpr part(IExpr expr, int[] rows, int[] columns, EvalEngine engine) throws Failure {
    Model model = model(expr, engine);
    Model result = new Model(rows.length, columns.length, model.var, model.template);
    for (int i = 0; i < rows.length; i++) {
      for (int j = 0; j < columns.length; j++) {
        copyElement(model, rows[i] - 1, columns[j] - 1, result, i, j);
      }
    }
    return result.toExpr(engine);
  }

  private static void copyElement(Model from, int row, int column, Model to, int i, int j) {
    to.num[i][j] = from.num[row][column];
    to.den[i][j] = from.den[row][column];
    to.delay[i][j] = from.delay[row][column];
    to.delayMarked[i][j] = from.delayMarked[row][column];
  }

  /** Each numerator and denominator expanded or factored. */
  private static final class Rewrite extends Design {
    private final UnaryOperator<IExpr> form;

    Rewrite(UnaryOperator<IExpr> form) {
      this.form = form;
    }

    @Override
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      Model model = model(ast.arg1(), engine);
      for (int i = 0; i < model.rows(); i++) {
        for (int j = 0; j < model.cols(); j++) {
          model.num[i][j] = engine.evaluate(form.apply(model.num[i][j]));
          model.den[i][j] = engine.evaluate(form.apply(model.den[i][j]));
        }
      }
      return model.toExpr(engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>TransferFunctionCancel(model)</code> - each element without its common poles and zeros;
   * <code>TransferFunctionCancel(model, crit)</code> - only without the poles for which
   * <code>crit</code> gives <code>True</code>. With the option <code>Tolerance->eps</code> a pole and
   * a zero whose distance isn't larger than <code>eps</code> cancel, too.
   */
  private static final class TransferFunctionCancel extends Design {
    /** The size of the rounding errors of a coefficient compared with its terms. */
    private static final double ROUNDING = 1.0e-10;

    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      Model model = model(ast.arg1(), engine);
      IExpr criterion = F.NIL;
      IExpr tolerance = F.C0;
      for (int i = 2; i < ast.size(); i++) {
        IExpr argument = ast.get(i);
        if (argument.isRuleAST() && argument.first().equals(S.Tolerance)) {
          tolerance = argument.second().equals(S.Automatic) ? F.C0 : argument.second();
          if (!tolerance.isNumericFunction(true) || tolerance.isNegativeResult()) {
            throw new Failure("not a tolerance: " + tolerance);
          }
        } else if (i == 2 && !argument.isRuleAST()) {
          criterion = argument;
        } else {
          throw new Failure("not an option of TransferFunctionCancel: " + argument);
        }
      }
      for (int i = 0; i < model.rows(); i++) {
        for (int j = 0; j < model.cols(); j++) {
          IExpr[] element = criterion.isNIL() && tolerance.isZero()
              && model.num[i][j].isFree(IExpr::isInexactNumber, true)
              && model.den[i][j].isFree(IExpr::isInexactNumber, true)
                  ? withoutDivisor(model.num[i][j], model.den[i][j], model.var, engine)
                  : withoutRoots(model.num[i][j], model.den[i][j], model.var, criterion, tolerance,
                      engine);
          model.num[i][j] = element[0];
          model.den[i][j] = element[1];
        }
      }
      return model.toExpr(engine);
    }

    private static IExpr[] withoutDivisor(IExpr num, IExpr den, IExpr s, EvalEngine engine) {
      if (num.isPossibleZero(false)) {
        return new IExpr[] {F.C0, F.C1};
      }
      IExpr divisor = engine.evaluate(F.PolynomialGCD(num, den));
      if (divisor.isFree(s)) {
        return new IExpr[] {num, den};
      }
      return new IExpr[] {engine.evaluate(F.PolynomialQuotient(num, divisor, s)),
          engine.evaluate(F.PolynomialQuotient(den, divisor, s))};
    }

    private static IExpr[] withoutRoots(IExpr num, IExpr den, IExpr s, IExpr criterion,
        IExpr tolerance, EvalEngine engine) throws Failure {
      if (num.isPossibleZero(false)) {
        return new IExpr[] {F.C0, F.C1};
      }
      IAST zeros = num.isFree(s) ? F.CEmptyList : ControlSystems.roots(num, s, engine);
      IAST poles = den.isFree(s) ? F.CEmptyList : ControlSystems.roots(den, s, engine);
      if (zeros == null || poles == null) {
        throw new Failure("the poles and zeros of the model aren't known");
      }
      List<IExpr> remaining = new ArrayList<>(zeros.copyTo());
      for (IExpr pole : poles) {
        engine.checkTimeLimit();
        if (criterion.isPresent()
            && !engine.evaluate(F.unaryAST1(criterion, pole)).isTrue()) {
          continue;
        }
        int k = nearest(pole, remaining, tolerance, engine);
        if (k >= 0) {
          IExpr zero = remaining.remove(k);
          num = quotient(num, zero, s, engine);
          den = quotient(den, pole, s, engine);
        }
      }
      return new IExpr[] {num, den};
    }

    /** The number of the zero which cancels a pole, <code>-1</code> without one. */
    private static int nearest(IExpr pole, List<IExpr> zeros, IExpr tolerance,
        EvalEngine engine) {
      int best = -1;
      double distance = Double.POSITIVE_INFINITY;
      for (int i = 0; i < zeros.size(); i++) {
        IExpr difference = engine.evaluate(F.Subtract(pole, zeros.get(i)));
        if (difference.isPossibleZero(false)) {
          return i;
        }
        IExpr size = engine.evaluate(F.Abs(difference));
        if (engine.evaluate(F.LessEqual(size, tolerance)).isTrue()
            && size.evalfNaN() < distance) {
          distance = size.evalfNaN();
          best = i;
        }
      }
      return best;
    }

    /** The polynomial <code>p</code> without the factor <code>s - root</code>. */
    private static IExpr quotient(IExpr p, IExpr root, IExpr s, EvalEngine engine) {
      IExpr result = engine.evaluate(F.PolynomialQuotient(p, F.Subtract(s, root), s));
      if (result.isFree(IExpr::isInexactNumber, true)) {
        return result;
      }
      IExpr list = engine.evaluate(F.CoefficientList(p, s));
      if (!list.isList() || !root.isNumericFunction(true)
          || !((IAST) list).forAll(x -> x.isNumericFunction(true))) {
        return result;
      }
      return inexactQuotient((IAST) list, root, s, engine);
    }

    /**
     * The division starts at the highest and at the lowest power; for each coefficient the result with
     * the smaller terms is used. So a small coefficient isn't lost in the rounding errors of large
     * ones, and a number which is small compared with its terms is 0.
     */
    private static IExpr inexactQuotient(IAST p, IExpr root, IExpr s, EvalEngine engine) {
      final int n = p.argSize() - 1;
      final double size = root.evalfc().norm();
      IExpr[] down = new IExpr[n];
      double[] terms = new double[n];
      for (int k = n - 1; k >= 0; k--) {
        IExpr coefficient = p.get(k + 2);
        down[k] = k == n - 1 ? coefficient
            : engine.evaluate(F.Plus(coefficient, F.Times(root, down[k + 1])));
        terms[k] = coefficient.evalfc().norm() + (k == n - 1 ? 0.0 : size * terms[k + 1]);
      }
      IExpr up = F.C0;
      double upTerms = 0.0;
      for (int k = 0; k < n && size > 0.0; k++) {
        up = engine.evaluate(F.Divide(F.Subtract(up, p.get(k + 1)), root));
        upTerms = (upTerms + p.get(k + 1).evalfc().norm()) / size;
        if (upTerms < terms[k]) {
          down[k] = up;
          terms[k] = upTerms;
        }
      }
      IASTAppendable sum = F.PlusAlloc(n);
      for (int k = 0; k < n; k++) {
        sum.append(F.Times(withoutRoundingErrors(down[k], terms[k]), F.Power(s, F.ZZ(k))));
      }
      return engine.evaluate(sum);
    }

    private static IExpr withoutRoundingErrors(IExpr x, double terms) {
      if (!x.isInexactNumber()) {
        return x;
      }
      Complex z = x.evalfc();
      final double limit = ROUNDING * terms;
      if (z.norm() <= limit) {
        return F.C0;
      }
      return !x.isReal() && Math.abs(z.getImaginary()) <= limit ? F.num(z.getReal()) : x;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  /**
   * <code>SingularValuePlot(model)</code>, <code>SingularValuePlot(model, {min, max})</code> - the
   * singular values of the transfer matrix at <code>I*w</code>, or <code>E^(I*w*T)</code> for a
   * sampled model, over the frequency <code>w</code>;
   * <code>SingularValuePlot(expr, {w, min, max})</code> those of an expression in <code>w</code>.
   */
  private static final class SingularValuePlot extends Design {
    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      IExpr system = ast.arg1();
      IExpr range = ast.size() > 2 && ast.arg2().isList() ? ast.arg2() : F.NIL;
      DoubleFunction<Complex[][]> matrix;
      double[] limits;
      if (range.isList3()) {
        if (!range.first().isVariable()) {
          return F.NIL;
        }
        final IExpr expr = system;
        final IExpr omega = range.first();
        limits = new double[] {range.second().evalfNaN(), ((IAST) range).arg3().evalfNaN()};
        matrix = w -> values(engine.evaluate(F.subst(expr, omega, F.num(w))));
      } else {
        if (system.isAST(S.StateSpaceModel)) {
          system = engine.evaluate(F.unaryAST1(S.TransferFunctionModel, system));
        }
        final Model model = model(system, engine);
        final List<NumericElement> elements = new ArrayList<>();
        if (!ControlSystems.addElements(system, elements, engine)) {
          throw new Failure("the coefficients of the model aren't numbers");
        }
        limits = range.isList2()
            ? new double[] {range.first().evalfNaN(), range.second().evalfNaN()}
            : ControlSystems.automaticRange(elements);
        matrix = w -> {
          Complex[][] result = new Complex[model.rows()][model.cols()];
          for (int k = 0; k < elements.size(); k++) {
            result[k / model.cols()][k % model.cols()] = elements.get(k).at(w);
          }
          return result;
        };
      }
      boolean isLogarithmic = true;
      boolean isDecibel = true;
      IASTAppendable options = F.ListAlloc();
      for (int i = range.isPresent() ? 3 : 2; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        if (!option.isRuleAST()) {
          return F.NIL;
        }
        if (option.first().equals(S.ScalingFunctions)) {
          IExpr value = option.second();
          IExpr x = value.isList2() ? value.first() : S.Automatic;
          IExpr y = value.isList2() ? value.second() : value;
          isLogarithmic = !x.toString().equals("Linear");
          isDecibel = !y.toString().equals("Absolute") && !y.toString().equals("Linear");
        } else {
          options.append(option);
        }
      }
      if (!(limits[1] > limits[0]) || isLogarithmic && !(limits[0] > 0)) {
        throw new Failure("not a range of frequencies: " + ast.arg2());
      }
      return ControlSystems.FrequencyResponsePlot.listPlot(
          isLogarithmic ? S.ListLogLinearPlot : (ISymbol) S.ListLinePlot,
          curves(matrix, limits, isLogarithmic, isDecibel, engine), options, engine);
    }

    private static IAST curves(DoubleFunction<Complex[][]> matrix, double[] limits,
        boolean isLogarithmic, boolean isDecibel, EvalEngine engine) throws Failure {
      final int points = ControlSystems.FREQUENCY_POINTS;
      List<IASTAppendable> curves = new ArrayList<>();
      for (int k = 0; k < points; k++) {
        engine.checkTimeLimit();
        double part = k / (double) (points - 1);
        double omega = isLogarithmic ? limits[0] * Math.pow(limits[1] / limits[0], part)
            : limits[0] + (limits[1] - limits[0]) * part;
        double[] values = singularValues(matrix.apply(omega));
        for (int i = 0; i < values.length; i++) {
          if (curves.size() == i) {
            curves.add(F.ListAlloc(points));
          }
          double value = isDecibel ? 20 * Math.log10(values[i]) : values[i];
          if (Double.isFinite(value)) {
            curves.get(i).append(F.List(F.num(omega), F.num(value)));
          }
        }
      }
      if (curves.stream().allMatch(IExpr::isEmptyList)) {
        throw new Failure("there are no singular values in this range");
      }
      return F.mapRange(0, curves.size(), i -> curves.get(i));
    }

    /**
     * The singular values of a complex matrix, which the real matrix
     * <code>{{re, -im}, {im, re}}</code> has twice. Without values where an element isn't finite.
     */
    private static double[] singularValues(Complex[][] m) {
      if (m == null) {
        return new double[0];
      }
      final int rows = m.length;
      final int cols = m[0].length;
      double[][] real = new double[2 * rows][2 * cols];
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < cols; j++) {
          Complex z = m[i][j];
          if (!Double.isFinite(z.getReal()) || !Double.isFinite(z.getImaginary())) {
            return new double[0];
          }
          real[i][j] = z.getReal();
          real[i][cols + j] = -z.getImaginary();
          real[rows + i][j] = z.getImaginary();
          real[rows + i][cols + j] = z.getReal();
        }
      }
      try {
        double[] twice =
            new SingularValueDecomposition(new Array2DRowRealMatrix(real)).getSingularValues();
        double[] result = new double[Math.min(rows, cols)];
        for (int i = 0; i < result.length; i++) {
          result[i] = twice[2 * i];
        }
        return result;
      } catch (MathRuntimeException noDecomposition) {
        return new double[0];
      }
    }

    /** The numbers of a matrix, or of an expression as its only element. */
    private static Complex[][] values(IExpr expr) {
      IAST list = expr.isMatrix(false) != null ? (IAST) expr.normal(false) : F.List(F.List(expr));
      Complex[][] result = new Complex[list.argSize()][];
      for (int i = 0; i < result.length; i++) {
        IAST row = list.getAST(i + 1);
        result[i] = new Complex[row.argSize()];
        for (int j = 0; j < result[i].length; j++) {
          try {
            result[i][j] = row.get(j + 1).evalfc();
          } catch (RuntimeException notNumeric) {
            return null;
          }
          if (result[i][j] == null) {
            return null;
          }
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  private TransferFunctionForms() {}
}
