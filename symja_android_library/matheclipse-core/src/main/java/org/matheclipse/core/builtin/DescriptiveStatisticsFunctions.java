package org.matheclipse.core.builtin;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Comparator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IReal;

/**
 * Trimmed, winsorized and contraharmonic statistics, the rank based dependence measures
 * <code>HoeffdingD</code>, <code>BlomqvistBeta</code> and <code>GoodmanKruskalGamma</code>, and
 * the queueing formulas <code>ErlangB</code> and <code>ErlangC</code>.
 */
public final class DescriptiveStatisticsFunctions {

  private DescriptiveStatisticsFunctions() {}

  /** The largest number of servers of the Erlang recursion with exact numbers. */
  private static final int MAX_SERVERS = 10_000;

  // ---------------------------------------------------------------- trimmed statistics

  /**
   * <code>TrimmedMean(data, f)</code> and <code>TrimmedVariance</code> drop the
   * <code>Floor(f*n)</code> smallest and largest values; <code>WinsorizedMean</code> and
   * <code>WinsorizedVariance</code> replace them by the nearest value which is kept.
   * <code>{f1, f2}</code> are the fractions at the two ends, <code>f = 1/20</code> by default. A
   * matrix is reduced column by column.
   */
  private static final class Trimmed extends AbstractFunctionEvaluator {
    private final boolean winsorize;
    private final boolean variance;

    Trimmed(boolean winsorize, boolean variance) {
      this.winsorize = winsorize;
      this.variance = variance;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr data = ast.arg1();
      if (data.isAssociation()) {
        data = ((IAssociation) data).values();
      } else {
        data = data.normal(false);
      }
      if (!data.isList() || data.argSize() == 0) {
        return F.NIL;
      }
      IExpr low = F.QQ(1, 20);
      IExpr high = low;
      if (ast.isAST2()) {
        IExpr spec = ast.arg2();
        boolean pair = spec.isList2();
        low = pair ? spec.first() : spec;
        high = pair ? spec.second() : spec;
        double a = low.evalfNaN();
        double b = high.evalfNaN();
        if (!(a >= 0.0 && b >= 0.0 && (pair ? a + b < 1.0 : a < 0.5))) {
          // The second argument `1` is expected to be a non-negative number less than 0.5 or ...
          return Errors.printMessage(ast.topHead(), "arg2frac", F.list(spec), engine);
        }
      }
      int[] dimensions = data.isMatrix(false);
      if (dimensions != null && data.first().isList()) {
        IExpr result = data.mapMatrixColumns(dimensions, x -> ast.setAtCopy(1, x));
        return result.normal(false);
      }
      IAST values = (IAST) data;
      int n = values.argSize();
      Integer[] order = order(values);
      if (order == null) {
        // The first argument `1` is expected to be `2`.
        return Errors.printMessage(ast.topHead(), "arg1",
            F.list(values, F.stringx("a real numeric vector or matrix")), engine);
      }
      int below = engine.evaluate(F.Floor(F.Times(low, F.ZZ(n)))).toIntDefault(-1);
      int above = engine.evaluate(F.Floor(F.Times(high, F.ZZ(n)))).toIntDefault(-1);
      if (below < 0 || above < 0 || below + above >= n) {
        return F.NIL;
      }
      int kept = n - below - above;
      IASTAppendable sample = F.ListAlloc(winsorize ? n : kept);
      for (int i = winsorize ? 0 : below; i < (winsorize ? n : n - above); i++) {
        int index = Math.min(Math.max(i, below), n - above - 1);
        sample.append(values.get(order[index] + 1));
      }
      if (variance && sample.argSize() < 2) {
        // There is insufficient data to proceed with the computation.
        return Errors.printMessage(ast.topHead(), "insffnt", F.CEmptyList, engine);
      }
      return variance ? F.Variance(sample) : F.Mean(sample);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /** The positions of the real numeric values in ascending order, or {@code null}. */
  private static Integer[] order(IAST values) {
    int n = values.argSize();
    double[] d = new double[n];
    Integer[] order = new Integer[n];
    for (int i = 0; i < n; i++) {
      d[i] = values.get(i + 1).evalfNaN();
      if (Double.isNaN(d[i])) {
        return null;
      }
      order[i] = i;
    }
    Arrays.sort(order, comparator(values, d));
    return order;
  }

  /** Exact comparisons of two real numbers, machine numbers for other numeric values. */
  private static Comparator<Integer> comparator(IAST values, double[] d) {
    return (a, b) -> compare(values.get(a + 1), d[a], values.get(b + 1), d[b]);
  }

  private static int compare(IExpr x, double dx, IExpr y, double dy) {
    return x.isReal() && y.isReal() ? ((IReal) x).compareTo((IReal) y) : Double.compare(dx, dy);
  }

  /**
   * <code>ContraharmonicMean(data, p)</code>: <code>Total(data^p)/Total(data^(p-1))</code>,
   * <code>p = 2</code> by default.
   */
  private static final class ContraharmonicMean extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr data = ast.arg1().normal(false);
      IExpr p = ast.isAST2() ? ast.arg2() : F.C2;
      if (!data.isList() || data.argSize() == 0 || p.isList()
          || (((IAST) data).exists(e -> e.isList()) && data.isMatrix(false) == null)) {
        return F.NIL;
      }
      if (p.isOne()) {
        return F.Mean(data);
      }
      return F.Divide(F.Total(F.Power(data, p)),
          F.Total(F.Power(data, engine.evaluate(F.Plus(p, F.CN1)))));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  // ---------------------------------------------------------------- dependence measures

  /**
   * A measure of the dependence of two vectors of real numbers. A matrix gives the matrix of the
   * measures of its columns, two matrices those of the columns of the first and of the second.
   */
  /**
   * The dependence of a vector of real numbers on itself: <code>1</code>, a machine number if the
   * vector has one.
   */
  public static IExpr unitDependence(IAST vector) {
    return vector.exists(x -> x.isInexactNumber()) ? F.CD1 : F.C1;
  }

  private abstract static class Dependence extends AbstractFunctionEvaluator {

    /** The smallest number of values. */
    abstract int minimumLength();

    abstract IExpr measure(IAST x, IAST y, EvalEngine engine);

    /** Whether the measure of a column of a matrix with itself is 1 by definition. */
    boolean unitDiagonal() {
      return false;
    }

    /** A message for arguments which are no pair of vectors or matrices of a sufficient length. */
    private @AllowNIL IExpr invalid(IAST ast, EvalEngine engine) {
      for (int i = 1; i <= ast.argSize(); i++) {
        IExpr argument = ast.get(i);
        if (minimumLength() > 2 && argument.isList() && argument.argSize() < minimumLength()) {
          // The argument `1` at position `2` is expected to have length at least `3`.
          return Errors.printMessage(ast.topHead(), "dtlnth",
              F.list(argument, F.ZZ(i), F.ZZ(minimumLength())), engine);
        }
      }
      // The arguments to `1` are not a pair of vectors or matrices of equal length.
      return Errors.printMessage(ast.topHead(), "rctneqln", F.list(ast.head()), engine);
    }

    private static boolean isRealVector(IExpr v) {
      return v.isList() && ((IAST) v).forAll(e -> !Double.isNaN(e.evalfNaN()));
    }

    /** The columns of a matrix of real numbers, or {@code null}. */
    private IAST columns(IExpr matrix, EvalEngine engine) {
      int[] dimensions = matrix.isMatrix(false);
      if (dimensions == null || dimensions[0] < minimumLength() || dimensions[1] == 0
          || !matrix.first().isList()) {
        return null;
      }
      IExpr columns = engine.evaluate(F.Transpose(matrix));
      if (!columns.isList() || !((IAST) columns).forAll(c -> isRealVector(c))) {
        return null;
      }
      return (IAST) columns;
    }

    private IExpr value(IAST x, IAST y, EvalEngine engine) {
      IExpr result = measure(x, y, engine);
      boolean inexact = x.exists(e -> e.isInexactNumber()) || y.exists(e -> e.isInexactNumber());
      return inexact && result != S.Indeterminate ? engine.evaluate(F.N(result)) : result;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr first = ast.arg1().normal(false);
      IExpr second = ast.isAST2() ? ast.arg2().normal(false) : first;
      if (ast.isAST2() && isRealVector(first) && isRealVector(second)) {
        return first.argSize() == second.argSize() && first.argSize() >= minimumLength()
            ? value((IAST) first, (IAST) second, engine)
            : invalid(ast, engine);
      }
      if (ast.isAST1() && isRealVector(first) && first.argSize() >= minimumLength()) {
        return unitDependence((IAST) first);
      }
      IAST x = columns(first, engine);
      IAST y = x == null ? null : columns(second, engine);
      if (y == null || x.arg1().argSize() != y.arg1().argSize()) {
        return invalid(ast, engine);
      }
      IASTAppendable matrix = F.ListAlloc(x.argSize());
      for (int i = 1; i <= x.argSize(); i++) {
        IASTAppendable row = F.ListAlloc(y.argSize());
        for (int j = 1; j <= y.argSize(); j++) {
          if (i == j && ast.isAST1() && unitDiagonal()) {
            boolean inexact = ((IAST) x.get(i)).exists(e -> e.isInexactNumber());
            row.append(inexact ? F.CD1 : F.C1);
          } else {
            row.append(value((IAST) x.get(i), (IAST) y.get(j), engine));
          }
        }
        matrix.append(row);
      }
      return matrix;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * The values replaced by integers in the same order, equal values by the same integer: the sign
   * of a difference of values is that of the integers.
   */
  private static int[] keys(IAST v) {
    int n = v.argSize();
    Integer[] order = order(v);
    int[] keys = new int[n];
    for (int i = 1; i < n; i++) {
      IExpr previous = v.get(order[i - 1] + 1);
      IExpr value = v.get(order[i] + 1);
      boolean equal = compare(previous, previous.evalfNaN(), value, value.evalfNaN()) == 0;
      keys[order[i]] = keys[order[i - 1]] + (equal ? 0 : 1);
    }
    return keys;
  }

  /**
   * <code>GoodmanKruskalGamma(x, y)</code>: <code>(c - d)/(c + d)</code> of the numbers of
   * concordant and discordant pairs; pairs with a tie are left out.
   */
  private static final class GoodmanKruskalGamma extends Dependence {
    @Override
    int minimumLength() {
      return 2;
    }

    @Override
    IExpr measure(IAST x, IAST y, EvalEngine engine) {
      int[] a = keys(x);
      int[] b = keys(y);
      long concordant = 0;
      long discordant = 0;
      for (int i = 0; i < a.length; i++) {
        engine.checkTimeLimit();
        for (int j = 0; j < i; j++) {
          int product = Integer.compare(a[i], a[j]) * Integer.compare(b[i], b[j]);
          concordant += product > 0 ? 1 : 0;
          discordant += product < 0 ? 1 : 0;
        }
      }
      if (concordant + discordant == 0) {
        // The input data has zero variance. The statistic cannot be computed.
        Errors.printMessage(S.GoodmanKruskalGamma, "zrvr", F.CEmptyList, engine);
        return S.Indeterminate;
      }
      return F.QQ(concordant - discordant, concordant + discordant);
    }
  }

  /**
   * <code>BlomqvistBeta(x, y)</code>, the medial correlation coefficient: the sum of the products
   * <code>Sign(x_i - Median(x))*Sign(y_i - Median(y))</code> divided by the geometric mean of the
   * numbers of values which differ from their median.
   */
  private static final class BlomqvistBeta extends Dependence {
    @Override
    int minimumLength() {
      return 2;
    }

    private static int[] medianSigns(IAST v, EvalEngine engine) {
      Integer[] order = order(v);
      int n = v.argSize();
      // twice the median
      IExpr sum = F.Plus(v.get(order[(n - 1) / 2] + 1), v.get(order[n / 2] + 1));
      IExpr median = engine.evaluate(sum);
      int[] signs = new int[n];
      for (int i = 0; i < n; i++) {
        signs[i] = engine
            .evaluate(F.Sign(F.Subtract(F.Times(F.C2, v.get(i + 1)), median))).toIntDefault(0);
        engine.checkTimeLimit();
      }
      return signs;
    }

    @Override
    IExpr measure(IAST x, IAST y, EvalEngine engine) {
      int[] a = medianSigns(x, engine);
      int[] b = medianSigns(y, engine);
      long sum = 0;
      long countX = 0;
      long countY = 0;
      for (int i = 0; i < a.length; i++) {
        sum += a[i] * b[i];
        countX += Math.abs(a[i]);
        countY += Math.abs(b[i]);
      }
      return countX == 0 || countY == 0 ? S.Indeterminate
          : engine.evaluate(F.Times(F.ZZ(sum), F.Power(F.ZZ(countX * countY), F.CN1D2)));
    }
  }

  /**
   * <code>HoeffdingD(x, y)</code>, Hoeffding's dependence statistic of at least 5 values, scaled to
   * <code>1</code> for a monotone relation without ties. With the ranks <code>r, s</code> (ties
   * share their mean rank) and the bivariate rank <code>q</code> (1 plus the number of points below
   * in both coordinates, a tie counting one half):
   * <code>30*((n-2)*(n-3)*d1 + d2 - 2*(n-2)*d3)/(n*(n-1)*(n-2)*(n-3)*(n-4))</code> with
   * <code>d1 = Sum((q-1)*(q-2))</code>, <code>d2 = Sum((r-1)*(r-2)*(s-1)*(s-2))</code> and
   * <code>d3 = Sum((r-2)*(s-2)*(q-1))</code>.
   */
  private static final class HoeffdingD extends Dependence {
    @Override
    int minimumLength() {
      return 5;
    }

    @Override
    boolean unitDiagonal() {
      return true;
    }

    @Override
    IExpr measure(IAST x, IAST y, EvalEngine engine) {
      int[] a = keys(x);
      int[] b = keys(y);
      int n = a.length;
      BigInteger d1 = BigInteger.ZERO;
      BigInteger d2 = BigInteger.ZERO;
      BigInteger d3 = BigInteger.ZERO;
      for (int i = 0; i < n; i++) {
        engine.checkTimeLimit();
        // twice the ranks and four times the bivariate rank, all integers
        long r = 2;
        long s = 2;
        long q = 4;
        for (int j = 0; j < n; j++) {
          if (j != i) {
            int below = Integer.compare(a[i], a[j]) + 1;
            int under = Integer.compare(b[i], b[j]) + 1;
            r += below;
            s += under;
            q += (long) below * under;
          }
        }
        // each of d1, d2 and d3 is multiplied by 16
        d1 = d1.add(BigInteger.valueOf(q - 4).multiply(BigInteger.valueOf(q - 8)));
        d2 = d2.add(BigInteger.valueOf((r - 2) * (r - 4))
            .multiply(BigInteger.valueOf((s - 2) * (s - 4))));
        d3 = d3.add(BigInteger.valueOf((r - 4) * (s - 4)).multiply(BigInteger.valueOf(q - 4)));
      }
      BigInteger m = BigInteger.valueOf(n);
      BigInteger m2 = BigInteger.valueOf(n - 2L);
      BigInteger m3 = BigInteger.valueOf(n - 3L);
      BigInteger numerator = m2.multiply(m3).multiply(d1).add(d2)
          .subtract(m2.multiply(d3).multiply(BigInteger.TWO))
          .multiply(BigInteger.valueOf(30));
      BigInteger denominator = m.multiply(BigInteger.valueOf(n - 1L)).multiply(m2).multiply(m3)
          .multiply(BigInteger.valueOf(n - 4L)).multiply(BigInteger.valueOf(16));
      return F.QQ(F.ZZ(numerator), F.ZZ(denominator));
    }
  }

  // ---------------------------------------------------------------- Erlang formulas

  /**
   * <code>ErlangB(c, a)</code>: the probability that all <code>c</code> servers are busy in a loss
   * system with the offered load <code>a</code>, <code>(a^c/c!)/Sum(a^k/k!, {k, 0, c})</code>.
   * <code>ErlangC(c, a)</code>: the probability to wait in a queue with <code>c</code> servers,
   * <code>1</code> for <code>a &gt;= c</code>.
   */
  private static final class Erlang extends AbstractFunctionEvaluator {
    private final boolean waiting;

    Erlang(boolean waiting) {
      this.waiting = waiting;
    }

    /** <code>B(k) = a*B(k-1)/(k + a*B(k-1))</code>, <code>B(0) = 1</code>. */
    private static IExpr blocking(int c, IExpr a, EvalEngine engine) {
      if (a.isRational()) {
        IExpr b = F.C1;
        for (int k = 1; k <= c; k++) {
          IExpr ab = engine.evaluate(F.Times(a, b));
          b = engine.evaluate(F.Divide(ab, F.Plus(F.ZZ(k), ab)));
          engine.checkTimeLimit();
        }
        return b;
      }
      double load = ((IReal) a).doubleValue();
      double b = 1.0;
      for (int k = 1; k <= c; k++) {
        b = load * b / (k + load * b);
      }
      return F.num(b);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr servers = ast.arg1();
      IExpr a = ast.arg2();
      int c = servers.toIntDefault(-1);
      if (servers.isNumber() && (!servers.isInteger() || (servers.isInteger() && !servers.isPositive()))) {
        // Positive integer expected at position `2` in `1`.
        return Errors.printPositionMessage(ast.topHead(), "intp", ast, 1, engine);
      }
      if (servers.isInteger() && (c <= 0 || c > MAX_SERVERS)) {
        return F.NIL;
      }
      // the load of a loss system is positive, of a queue non-negative
      if (a.isNumber() && (!a.isReal() || (waiting ? a.isNegative() : !a.isPositive()))) {
        // Parameter `1` at position `2` in `3` is expected to be positive.
        return Errors.printMessage(ast.topHead(), "posprm", F.list(a, F.C2, ast), engine);
      }
      if (servers.isInteger() && a.isReal()) {
        IReal load = (IReal) a;
        if (waiting) {
          if (load.isZero()) {
            return a.isRational() ? F.C0 : F.CD0;
          }
          if (load.doubleValue() >= c) {
            return a.isRational() ? F.C1 : F.CD1;
          }
          IExpr b = blocking(c, a, engine);
          // c*B/(c - a*(1-B))
          return F.Divide(F.Times(servers, b),
              F.Subtract(servers, F.Times(a, F.Subtract(F.C1, b))));
        }
        return blocking(c, a, engine);
      }
      if (waiting) {
        return symbolicWaiting(servers, a);
      }
      // B = a^c*E^(-a)/Gamma(c+1, a)
      IASTAppendable condition = F.ast(S.And, 4);
      if (!servers.isInteger()) {
        condition.append(F.Element(servers, S.Integers));
      }
      if (!a.isNumber()) {
        condition.append(F.Element(a, S.Reals));
        condition.append(F.Greater(a, F.C0));
      }
      if (!servers.isInteger()) {
        condition.append(F.Greater(servers, F.C0));
      }
      if (condition.argSize() == 0) {
        return F.NIL;
      }
      IExpr value = F.Divide(F.Power(a, servers),
          F.Times(F.Exp(a), F.binaryAST2(S.Gamma, F.Plus(servers, F.C1), a)));
      return F.Piecewise(F.list(F.list(value, condition.oneIdentity1())), S.Indeterminate);
    }

    /**
     * <code>C = 1/(1 + (c-a)*E^a*Gamma(c, a)/a^c)</code> for <code>a &lt; c</code> and 1 otherwise,
     * as a Piecewise expression in a symbolic <code>c</code> or <code>a</code>.
     */
    private static @AllowNIL IExpr symbolicWaiting(IExpr c, IExpr a) {
      if (a.isZero() || (c.isInteger() && a.isNumber())) {
        return F.NIL;
      }
      IExpr value = F.Power(F.Plus(F.C1, F.Times(F.Subtract(c, a), F.Exp(a),
          F.binaryAST2(S.Gamma, c, a), F.Power(a, F.Times(F.CN1, c)))), F.CN1);
      IASTAppendable below = F.ast(S.And, 3);
      IASTAppendable above = F.ast(S.And, 3);
      if (!c.isInteger()) {
        below.append(F.Element(c, S.Integers));
        above.append(F.Element(c, S.Integers));
      }
      if (a.isNumber()) {
        below.append(F.Less(a, c));
        above.append(F.Inequality(F.C0, S.Less, c, S.LessEqual, a));
      } else {
        below.append(F.Element(a, S.Reals));
        below.append(F.Inequality(F.C0, S.Less, a, S.Less, c));
        above.append(F.Element(a, S.Reals));
        above.append(c.isInteger() ? F.LessEqual(c, a)
            : F.Inequality(F.C0, S.Less, c, S.LessEqual, a));
      }
      IASTAppendable cases = F.ListAlloc(3);
      if (!a.isNumber()) {
        cases.append(F.list(F.C0, F.Equal(a, F.C0)));
      }
      cases.append(F.list(value, below.oneIdentity1()));
      cases.append(F.list(F.C1, above.oneIdentity1()));
      return F.Piecewise(cases, S.Indeterminate);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  private static class Initializer {
    private static void init() {
      S.TrimmedMean.setEvaluator(new Trimmed(false, false));
      S.TrimmedVariance.setEvaluator(new Trimmed(false, true));
      S.WinsorizedMean.setEvaluator(new Trimmed(true, false));
      S.WinsorizedVariance.setEvaluator(new Trimmed(true, true));
      S.ContraharmonicMean.setEvaluator(new ContraharmonicMean());
      S.GoodmanKruskalGamma.setEvaluator(new GoodmanKruskalGamma());
      S.BlomqvistBeta.setEvaluator(new BlomqvistBeta());
      S.HoeffdingD.setEvaluator(new HoeffdingD());
      S.ErlangB.setEvaluator(new Erlang(false));
      S.ErlangC.setEvaluator(new Erlang(true));
    }
  }

  public static void initialize() {
    Initializer.init();
  }
}
