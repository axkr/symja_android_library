package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import org.hipparchus.util.ArithmeticUtils;
import org.matheclipse.core.basic.ToggleFeature;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.Matcher;
import org.matheclipse.core.polynomials.TruncatedPowerSeries;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;
import org.matheclipse.core.reflection.system.rulesets.SeriesCoefficientRules;
import org.matheclipse.core.series.BesselSeriesAtInfinity;
import org.matheclipse.core.series.IndexedSumSeries;
import org.matheclipse.core.series.LeadTerm;
import com.google.common.base.Suppliers;
import com.google.common.math.LongMath;
import edu.jas.arith.BigRational;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.Monomial;
import edu.jas.ps.PolynomialTaylorFunction;
import edu.jas.ps.TaylorFunction;
import edu.jas.ps.UnivPowerSeriesRing;
import edu.jas.structure.NotInvertibleException;
import edu.jas.ufd.PolyUfdUtil;
import edu.jas.ufd.Quotient;
import edu.jas.ufd.QuotientRing;
import edu.jas.ufd.QuotientTaylorFunction;

public class SeriesFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {

      if (ToggleFeature.SERIES) {
        S.O.setEvaluator(new O());
        S.ComposeSeries.setEvaluator(new ComposeSeries());
        S.InverseSeries.setEvaluator(new InverseSeries());
        S.PadeApproximant.setEvaluator(new PadeApproximant());
        S.Residue.setEvaluator(new Residue());
        S.Series.setEvaluator(new Series());
        S.SeriesCoefficient.setEvaluator(new SeriesCoefficient());
        S.SeriesData.setEvaluator(new SeriesData());
      }
    }
  }

  private static final class PadeApproximant extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg2().isList3()) {
        IExpr function = ast.arg1();
        IAST list = (IAST) ast.arg2();
        IExpr x = list.arg1();
        // Add validation to ensure x is a valid variable
        if (!x.isVariable()) {
          // `1` is not a valid variable.
          return Errors.printMessage(S.PadeApproximant, "ivar", F.List(x), engine);
        }
        IExpr x0 = list.arg2();
        IExpr orderArg = list.arg3();

        int m = -1;
        int n = -1;

        if (orderArg.isList2()) {
          m = ((IAST) orderArg).arg1().toMachineInt();
          n = ((IAST) orderArg).arg2().toMachineInt();
        } else if (orderArg.isInteger()) {
          // If only a single order `m` is given, default to {m, m}
          m = orderArg.toIntDefault();
          n = m;
        }

        if (F.isNotPresent(m) || F.isNotPresent(n) || m < 0 || n < 0) {
          return F.NIL;
        }
        if (function.isFree(x, true)) {
          return function;
        }
        final ISymbol t = F.Dummy("t");
        final boolean atInfinity = x0.isInfinity() || x0.isNegativeInfinity();
        // the approximant at Infinity is one in 1/x
        final IExpr f =
            atInfinity ? engine.evaluate(F.subst(function, x, F.Power(t, F.CN1))) : function;
        final IExpr variable = atInfinity ? t : x;
        final IExpr point = atInfinity ? F.C0 : x0;
        final IExpr zeroOrder = zeroOrder(f, variable, point, m, engine);
        if (zeroOrder.greater(F.ZZ(m)).isTrue()) {
          // The function `1` has a zero of order `2` at `3` that is greater than the requested
          // degree of the numerator.
          return Errors.printMessage(S.PadeApproximant, "degnum",
              F.List(function, zeroOrder, x0), engine);
        }
        IExpr approximant = approximant(f, variable, point, m, n, engine);
        if (atInfinity) {
          if (approximant.isNIL()) {
            // the expansion depends on the direction: ArcTan(x) is -Pi/2-1/x at -Infinity
            approximant = seriesPade(
                engine.evaluate(F.Series(function, F.List(x, x0, F.ZZ(m + n)))), function, x, x0,
                t, m, n, engine);
          }
          approximant =
              approximant.isPresent() ? F.subst(approximant, t, F.Power(x, F.CN1)) : F.NIL;
        }
        if (approximant.isNIL()) {
          final int poleOrder = poleOrder(f, variable, point, engine);
          if (poleOrder > n) {
            // The function `1` has a pole of order `2` at `3` that is greater than the requested
            // degree of the denominator.
            return Errors.printMessage(S.PadeApproximant, "degden",
                F.List(function, F.ZZ(poleOrder), x0), engine);
          }
          // A simple series expansion for `1` could not be found.
          return Errors.printMessage(S.PadeApproximant, "nser", F.List(function), engine);
        }
        return approximant;
      }
      return F.NIL;
    }

    private static @AllowNIL IExpr approximant(IExpr function, IExpr x, IExpr x0, int m, int n,
        EvalEngine engine) {
      try {
        // Exact fast path with rational arithmetic for polynomials and rational functions.
        // Broaden fractional check beyond just `function.isTimes()`
        Optional<IExpr[]> numeratorDenominatorParts =
            AlgebraUtil.fractionalParts(function, false);

        if (numeratorDenominatorParts.isPresent()) {
          IExpr[] parts = numeratorDenominatorParts.get();
          // Route to quotientTaylorFunction if a distinct denominator exists
          if (!parts[1].isOne()) {
            return quotientTaylorFunction(parts, x, x0, m, n, engine);
          }
        }

        return taylorFunction(function, x, x0, m, n, engine);
      } catch (JASConversionException | ArithmeticException | IllegalArgumentException
          | NotInvertibleException ex) {
        // `function` isn't a rational function with rational coefficients, it has a pole at
        // `x0`, or its Taylor polynomial of degree m+n is 0. Fall back to the series expansion,
        // which also copes with symbolic coefficients.
        return seriesPade(function, x, x0, m, n, engine);
      }
    }

    /** How far beyond <code>m</code> the order of a zero is searched. */
    private static final int ZERO_ORDER_SEARCH = 8;

    /**
     * The order of the zero of <code>function</code> at <code>x0</code>, if it is greater than
     * <code>m</code>: then no numerator of degree <code>m</code> can match it.
     *
     * @return the order, which is a fraction for a series in fractional powers, or <code>-1</code>
     *         if the function isn't 0 at <code>x0</code>, the order is at most <code>m</code> or it
     *         can't be determined
     */
    private static IExpr zeroOrder(IExpr function, IExpr x, IExpr x0, int m, EvalEngine engine) {
      IExpr value = engine.evalQuiet(F.ReplaceAll(function, F.Rule(x, x0)));
      if (value.isNumericFunction(true)) {
        IExpr numericValue = engine.evalQuiet(F.N(value));
        if (numericValue.isNumber() && !numericValue.isZero()) {
          return F.CN1;
        }
      }
      // search up to m+8 first; while the expansion is 0, double the order
      for (int order = m + ZERO_ORDER_SEARCH; order <= MAX_ZERO_ORDER; order *= 2) {
        engine.checkTimeLimit();
        IExpr seriesExpr = engine.evaluate(F.Series(function, F.List(x, x0, F.ZZ(order))));
        if (!(seriesExpr instanceof ASTSeriesData)) {
          return F.CN1;
        }
        ASTSeriesData series = (ASTSeriesData) seriesExpr;
        final int d = series.puiseuxDenominator();
        final int last = Math.min(d * order, series.truncateOrder() - 1);
        for (int k = series.minExponent(); k <= last; k++) {
          if (!series.coefficient(k).isZero()) {
            return F.QQ(k, d).normalize();
          }
        }
      }
      // the expansion is 0 up to MAX_ZERO_ORDER: an expression of 0 which isn't simplified
      return F.CN1;
    }

    /**
     * The order of the pole of <code>function</code> at <code>x0</code>, or <code>0</code> if there
     * is none or its series isn't one in integer powers.
     */
    private static int poleOrder(IExpr function, IExpr x, IExpr x0, EvalEngine engine) {
      IExpr seriesExpr = engine.evaluate(F.Series(function, F.List(x, x0, F.C0)));
      if (seriesExpr instanceof ASTSeriesData) {
        ASTSeriesData series = (ASTSeriesData) seriesExpr;
        if (series.puiseuxDenominator() == 1) {
          for (int k = series.minExponent(); k < 0; k++) {
            if (!series.coefficient(k).isZero()) {
              return -k;
            }
          }
        }
      }
      return 0;
    }

    /** The largest order of the expansion which searches the order of a zero. */
    private static final int MAX_ZERO_ORDER = 256;

    /**
     * Compute the Pade approximant of order <code>{m, n}</code> from the series expansion of
     * <code>function</code> at <code>x0</code>.
     *
     * <p>
     * The Taylor coefficients are used as symbolic {@link IExpr} coefficients, so this also works
     * for a function with unknown coefficients like <code>f(x)</code>, whose Taylor coefficients
     * are the derivatives <code>f(x0), f'(x0), f''(x0)/2, ...</code>
     *
     * <p>
     * If the series has a pole of order <code>p</code> at <code>x0</code>, the approximant of the
     * regular function <code>(x-x0)^p*function</code> of order <code>{m, n-p}</code> is computed
     * and the pole is factored back into the denominator. The numerator degree therefore stays
     * <code>&lt;= m</code> and the denominator degree stays <code>&lt;= n</code>.
     *
     * <p>
     * A series in powers of <code>s = (x-x0)^(1/d)</code> has the approximant of order
     * <code>{d*m, d*n}</code> in <code>s</code>: <code>Sqrt(x)/(1-x)</code> of order
     * <code>{1, 1}</code> for <code>Sqrt(x)*E^x</code>.
     *
     * @return {@link F#NIL} if no approximant could be computed
     */
    private static @AllowNIL IExpr seriesPade(IExpr function, IExpr x, IExpr x0, int m, int n,
        EvalEngine engine) {
      IExpr seriesExpr = engine.evaluate(F.Series(function, F.List(x, x0, F.ZZ(m + n))));
      if (seriesExpr instanceof ASTSeriesData
          && ((ASTSeriesData) seriesExpr).puiseuxDenominator() != 1) {
        // The series is flagged Puiseux (e.g. because of a Sqrt), but functions such as
        // Sqrt(1+x) or Cos(Sqrt(x)) still expand into integer powers of x. When the normal
        // form is an ordinary polynomial in x, the rational approximant is well defined, so
        // compute it from that truncated Taylor polynomial (whose coefficients are exactly the
        // ones a Pade approximant of order {m, n} consumes).
        IExpr normal = engine.evaluate(F.Normal(seriesExpr));
        if (!normal.equals(function) && engine.evaluate(F.PolynomialQ(normal, x)).isTrue()) {
          return engine
              .evaluate(F.PadeApproximant(normal, F.List(x, x0, F.List(F.ZZ(m), F.ZZ(n)))));
        }
      }
      return seriesPade(seriesExpr, function, x, x0, x0.isZero() ? x : F.Subtract(x, x0), m, n,
          engine);
    }

    /** The largest number of coefficients of a series in fractional powers. */
    private static final int MAX_PUISEUX_TERMS = 200;

    /**
     * {@link #seriesPade(IExpr, IExpr, IExpr, int, int, EvalEngine)} from the series expansion
     * <code>seriesExpr</code>.
     *
     * @param t the expansion variable: <code>x-x0</code> or <code>1/x</code>
     */
    private static @AllowNIL IExpr seriesPade(IExpr seriesExpr, IExpr function, IExpr x, IExpr x0,
        IExpr t, int m, int n, EvalEngine engine) {
      if (!(seriesExpr instanceof ASTSeriesData)) {
        return F.NIL;
      }
      final ASTSeriesData series = (ASTSeriesData) seriesExpr;
      final int d = series.puiseuxDenominator();
      if (d != 1) {
        if ((long) d * (m + n) > MAX_PUISEUX_TERMS || series.truncateOrder() <= d * (m + n)) {
          return F.NIL;
        }
        m *= d;
        n *= d;
      }
      // the coefficients don't depend on `s`, so that the approximant keeps the powers of x-x0
      final ISymbol s = F.Dummy("s");
      final int minExponent = Math.min(0, series.minExponent());
      final IExpr[] coefficients = new IExpr[m + n + 1 - minExponent];
      final ISymbol logarithm = F.Dummy("log");
      final IExpr logOfInverse = engine.evaluate(F.Log(F.Power(t, F.CN1)));
      // the function has the logarithm of 1/x, if it is an expansion at Infinity
      final IExpr log = series.isFree(logOfInverse, true) && function.isFree(logOfInverse, true)
          ? engine.evaluate(F.Log(t))
          : logOfInverse;
      int logarithms = 0;
      boolean isZeroSeries = true;
      for (int k = 0; k < coefficients.length; k++) {
        coefficients[k] =
            F.subst(series.coefficient(k + minExponent), log, logarithm);
        if (!coefficients[k].isFree(x, true)
            || !coefficients[k].isPolynomial(logarithm)) {
          return F.NIL;
        }
        isZeroSeries &= coefficients[k].isZero();
        if (!coefficients[k].isFree(logarithm, true)) {
          logarithms = Math.max(logarithms,
              engine.evaluate(F.Exponent(coefficients[k], logarithm)).toIntDefault(0));
        }
      }
      if (isZeroSeries) {
        // the first term is beyond the order m+n
        return F.NIL;
      }
      final IExpr root = d == 1 ? t : F.Power(t, F.QQ(1, d));
      if (logarithms == 0) {
        final IExpr approximant = seriesPade(coefficients, minExponent, s, m, n, engine);
        return approximant.isPresent() ? F.subst(approximant, s, root) : F.NIL;
      }
      // the series beside each power of the logarithm has an approximant of its own
      final IASTAppendable sum = F.PlusAlloc(logarithms + 1);
      for (int j = 0; j <= logarithms; j++) {
        final IExpr power = F.ZZ(j);
        final IExpr[] part = new IExpr[coefficients.length];
        boolean isZero = true;
        for (int k = 0; k < part.length; k++) {
          part[k] = engine.evaluate(F.Coefficient(coefficients[k], logarithm, power));
          isZero &= part[k].isZero();
        }
        if (!isZero) {
          final IExpr approximant = seriesPade(part, minExponent, s, m, n, engine);
          if (approximant.isNIL()) {
            return F.NIL;
          }
          sum.append(F.Times(F.subst(approximant, s, root), F.Power(log, power)));
        }
      }
      return sum.oneIdentity0();
    }

    /**
     * Compute the approximant of <code>Sum(c[k]*t^(k+minExponent), {k, 0, ...})</code>, see
     * {@link #seriesPade(IExpr, IExpr, IExpr, int, int, EvalEngine)}.
     *
     * @param t a symbol which isn't in the coefficients
     *
     * @param c the coefficients up to the order <code>m+n</code>
     */
    private static @AllowNIL IExpr seriesPade(IExpr[] c, int minExponent, IExpr t, int m, int n,
        EvalEngine engine) {
      int first = 0;
      while (first < -minExponent && c[first].isZero()) {
        first++;
      }
      final int poleOrder = -minExponent - first;
      if (n < poleOrder) {
        // the requested denominator degree is too small to cover the pole
        return F.NIL;
      }

      // Taylor coefficients a[k] of the regular function `(x-x0)^poleOrder * function`
      final int denominatorDegree = n - poleOrder;
      IExpr[] a = new IExpr[m + denominatorDegree + 1];
      for (int k = 0; k < a.length; k++) {
        a[k] = c[first + k];
      }

      IExpr[] q = padeDenominatorCoefficients(a, m, denominatorDegree, engine);
      if (q == null) {
        // q[0] == 1 has no solution: a nonzero solution of the homogeneous system with a
        // denominator which vanishes at x0, cancelled against the numerator
        IExpr reduced = degeneratePade(a, m, denominatorDegree, t, engine);
        if (reduced.isNIL()) {
          return F.NIL;
        }
        IExpr num = engine.evaluate(F.Numerator(reduced));
        IExpr den = engine.evaluate(F.Denominator(reduced));
        if (poleOrder > 0) {
          den = engine.evaluate(F.Times(F.Power(t, F.ZZ(poleOrder)), den));
        }
        return normalizePade(num, den, t, F.C0, engine);
      }

      // numerator: Sum(p[k]*t^k, {k, 0, m}) with p[k] = Sum(a[k-j]*q[j], {j, 0, Min(k, n)})
      IASTAppendable numerator = F.PlusAlloc(m + 1);
      for (int k = 0; k <= m; k++) {
        int last = Math.min(k, denominatorDegree);
        IASTAppendable p = F.PlusAlloc(last + 1);
        for (int j = 0; j <= last; j++) {
          p.append(F.Times(coefficient(a, k - j), q[j]));
        }
        numerator.append(F.Times(engine.evaluate(p), F.Power(t, F.ZZ(k))));
      }

      // denominator: 1 + Sum(q[j]*t^j, {j, 1, n})
      IASTAppendable denominator = F.PlusAlloc(denominatorDegree + 1);
      for (int j = 0; j <= denominatorDegree; j++) {
        denominator.append(F.Times(q[j], F.Power(t, F.ZZ(j))));
      }

      IExpr num = collectCoefficients(engine.evaluate(numerator), t, engine);
      IExpr den = collectCoefficients(engine.evaluate(denominator), t, engine);
      if (poleOrder > 0) {
        den = F.Times(F.Power(t, F.ZZ(poleOrder)), den);
      }
      return F.Divide(num, den);
    }

    /**
     * Solve the linear system for the denominator coefficients of the Pade approximant, normalized
     * to <code>q[0] == 1</code>:
     *
     * <pre>
     * Sum(a[k-j]*q[j], {j, 0, n}) == 0   for k = m+1, ..., m+n
     * </pre>
     *
     * @param a the Taylor coefficients <code>a[0], ..., a[m+n]</code>
     * @param m degree of the approximant numerator
     * @param n degree of the approximant denominator
     * @return the coefficients <code>q[0], ..., q[n]</code> or <code>null</code> if the system has
     *         no solution
     */
    private static IExpr[] padeDenominatorCoefficients(IExpr[] a, int m, int n, EvalEngine engine) {
      IExpr[] q = new IExpr[n + 1];
      q[0] = F.C1;
      if (n == 0) {
        return q;
      }

      IASTAppendable matrix = F.ListAlloc(n);
      IASTAppendable vector = F.ListAlloc(n);
      for (int i = 1; i <= n; i++) {
        IASTAppendable row = F.ListAlloc(n);
        for (int j = 1; j <= n; j++) {
          row.append(coefficient(a, m + i - j));
        }
        matrix.append(row);
        vector.append(engine.evaluate(F.Negate(coefficient(a, m + i))));
      }

      // a rank deficient system is solved for one particular solution, which reduces the order of
      // the approximant; `LinearSolve` reports the deficiency in messages which aren't relevant
      // here
      final boolean quietMode = engine.isQuietMode();
      IExpr solution;
      try {
        engine.setQuietMode(true);
        solution = engine.evaluate(F.LinearSolve(matrix, vector));
      } finally {
        engine.setQuietMode(quietMode);
      }
      if (!solution.isList() || solution.argSize() != n) {
        return null;
      }

      IAST solutionList = (IAST) solution;
      for (int j = 1; j <= n; j++) {
        q[j] = solutionList.get(j);
      }
      return q;
    }

    /**
     * The Pade approximant of order <code>{m, n}</code> when the system for
     * <code>q[0] == 1</code> has no solution: a nonzero vector <code>q[0], ..., q[n]</code> of the
     * null space of
     *
     * <pre>
     * Sum(a[k-j]*q[j], {j, 0, n}) == 0   for k = m+1, ..., m+n
     * </pre>
     *
     * always exists. With <code>p[k] = Sum(a[k-j]*q[j], {j, 0, Min(k, n)})</code>, the quotient
     * <code>P/Q</code> after cancelling the common powers of <code>t</code> is the same rational
     * function for every such vector: <code>Cos(x)</code> of order <code>{1, 1}</code> is
     * <code>1</code>.
     *
     * @param t the expansion variable <code>x-x0</code>
     * @return the cancelled quotient, or {@link F#NIL} if no null space vector was found
     */
    private static @AllowNIL IExpr degeneratePade(IExpr[] a, int m, int n, IExpr t,
        EvalEngine engine) {
      IASTAppendable matrix = F.ListAlloc(n);
      for (int k = m + 1; k <= m + n; k++) {
        IASTAppendable row = F.ListAlloc(n + 1);
        for (int j = 0; j <= n; j++) {
          row.append(coefficient(a, k - j));
        }
        matrix.append(row);
      }
      IExpr nullSpace = LinearAlgebra.pivotNullSpace(matrix, engine);
      if (!nullSpace.isList() || nullSpace.argSize() == 0 || !nullSpace.first().isList()
          || nullSpace.first().argSize() != n + 1) {
        return F.NIL;
      }
      IAST q = (IAST) nullSpace.first();
      IASTAppendable numerator = F.PlusAlloc(m + 1);
      for (int k = 0; k <= m; k++) {
        for (int j = 0; j <= Math.min(k, n); j++) {
          numerator.append(F.Times(coefficient(a, k - j), q.get(j + 1), F.Power(t, F.ZZ(k))));
        }
      }
      IASTAppendable denominator = F.PlusAlloc(n + 1);
      for (int j = 0; j <= n; j++) {
        denominator.append(F.Times(q.get(j + 1), F.Power(t, F.ZZ(j))));
      }
      return engine.evaluate(F.Cancel(F.Divide(numerator, denominator)));
    }

    /**
     * Return the Taylor coefficient <code>a[k]</code>, or <code>0</code> if <code>k</code> is
     * outside the computed range.
     */
    private static IExpr coefficient(IExpr[] a, int k) {
      return (k < 0 || k >= a.length) ? F.C0 : a[k];
    }

    /**
     * Normalize the constant term of the denominator of the Pade approximant to <code>1</code>.
     *
     * @param num the numerator in powers of <code>x-x0</code>, with <code>x</code> in place of
     *        <code>x-x0</code>
     * @param den the denominator, likewise
     */
    private static IExpr normalizePade(IExpr num, IExpr den, IExpr x, IExpr x0, EvalEngine engine) {
      IExpr constantFactor = engine.evaluate(F.ReplaceAll(den, F.Rule(x, F.C0)));
      if (!constantFactor.isZero() && !constantFactor.isOne()) {
        num = engine.evaluate(F.Expand(F.Divide(num, constantFactor)));
        den = engine.evaluate(F.Expand(F.Divide(den, constantFactor)));
      }
      final IExpr quotient =
          F.Divide(collectCoefficients(num, x, engine), collectCoefficients(den, x, engine));
      return x0.isZero() ? quotient : F.subst(quotient, x, F.Subtract(x, x0));
    }

    /**
     * Collect <code>poly</code> in powers of <code>x</code> and apply <code>Together</code> to each
     * coefficient.
     *
     * <p>
     * The linear system which is solved for the Pade approximant divides by the series
     * coefficients. For symbolic coefficients (for example the Taylor coefficients
     * <code>f'(0), f''(0),...</code> of an unknown function <code>f</code>) that leaves the result
     * as a sum of deeply nested fractions. Collecting the powers of <code>x</code> and combining
     * each coefficient over a common denominator recovers the compact form. For purely numeric
     * coefficients this is a no-op.
     */
    private static IExpr collectCoefficients(IExpr poly, IExpr x, EvalEngine engine) {
      IExpr collected = engine.evaluate(F.ternaryAST3(S.Collect, poly, x, S.Together));
      // a coefficient can be too large for a common denominator
      return collected.isFree(S.Collect, true) ? collected : engine.evaluate(F.Collect(poly, x));
    }

    /**
     * In a degenerate case the approximant of the rational arithmetic can exceed the degrees
     * <code>{m, n}</code> (<code>5*x^3</code> of order <code>{1, 2}</code>); the series path
     * computes it from the null space then.
     *
     * @throws JASConversionException if a degree is too large
     */
    private static void checkPadeDegrees(Quotient<BigRational> approximant, int m, int n)
        throws JASConversionException {
      if (approximant.num.degree() > m || approximant.den.degree() > n) {
        throw JASConversionException.FAILED;
      }
    }

    /**
     * Pade approximant of the rational function
     * <code>numeratorDenominatorParts[0]/numeratorDenominatorParts[1]</code>, computed with exact
     * rational arithmetic.
     *
     * @throws JASConversionException if numerator and denominator aren't polynomials in
     *         <code>x</code> with rational coefficients, or <code>x0</code> isn't a rational number
     */
    private static IExpr quotientTaylorFunction(IExpr[] numeratorDenominatorParts, IExpr x,
        IExpr x0, final int m, final int n, EvalEngine engine) throws JASConversionException {
      if (!x0.isRational()) {
        throw JASConversionException.FAILED;
      }
      BigRational bf = ((IRational) x0).toBigRational();
      UnivPowerSeriesRing<BigRational> fac = new UnivPowerSeriesRing<>(BigRational.ZERO);
      JASConvert<BigRational> jas = new JASConvert<>(x.makeList(), BigRational.ZERO);

      GenPolynomial<BigRational> numerator = jas.expr2JAS(numeratorDenominatorParts[0], false);
      GenPolynomial<BigRational> denominator = jas.expr2JAS(numeratorDenominatorParts[1], false);
      if (numerator == null || denominator == null) {
        throw JASConversionException.FAILED;
      }

      QuotientRing<BigRational> qr = new QuotientRing<>(fac.polyRing());
      TaylorFunction<BigRational> TF =
          new QuotientTaylorFunction<>(new Quotient<>(qr, numerator, denominator));

      Quotient<BigRational> approximant = PolyUfdUtil.approximantOfPade(fac, TF, bf, m, n);
      checkPadeDegrees(approximant, m, n);
      IExpr numExpr = jas.rationalPoly2Expr(approximant.num, false);
      IExpr denExpr = jas.rationalPoly2Expr(approximant.den, false);

      return normalizePade(numExpr, denExpr, x, x0, engine);
    }

    /**
     * Pade approximant of the polynomial <code>function</code>, computed with exact rational
     * arithmetic.
     *
     * @throws JASConversionException if <code>function</code> isn't a polynomial in <code>x</code>
     *         with rational coefficients, or <code>x0</code> isn't a rational number
     */
    private static IExpr taylorFunction(IExpr function, IExpr x, IExpr x0, int m, int n,
        EvalEngine engine) throws JASConversionException {
      if (!x0.isRational()) {
        throw JASConversionException.FAILED;
      }
      BigRational expansionPoint = ((IRational) x0).toBigRational();
      JASConvert<BigRational> jas = new JASConvert<>(x.makeList(), BigRational.ZERO);
      GenPolynomial<BigRational> numerator = jas.expr2JAS(function, false);
      if (numerator == null) {
        throw JASConversionException.FAILED;
      }

      UnivPowerSeriesRing<BigRational> fac = new UnivPowerSeriesRing<>(BigRational.ZERO);
      TaylorFunction<BigRational> TF = new PolynomialTaylorFunction<>(numerator);

      Quotient<BigRational> approximant =
          PolyUfdUtil.approximantOfPade(fac, TF, expansionPoint, m, n);
      checkPadeDegrees(approximant, m, n);
      IExpr numExpr = jas.rationalPoly2Expr(approximant.num, false);
      IExpr denExpr = jas.rationalPoly2Expr(approximant.den, false);

      return normalizePade(numExpr, denExpr, x, x0, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }
  }


  /**
   *
   *
   * <pre>
   * ComposeSeries(series1, series2)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * substitute <code>series2</code> into <code>series1</code>
   *
   * </blockquote>
   *
   * <pre>
   * ComposeSeries(series1, series2, series3)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return multiple series composed.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ComposeSeries(SeriesData(x, 0, {1, 3}, 2, 4, 1), SeriesData(x, 0, {1, 1,0,0}, 0, 4, 1) - 1)
   * x^2+3*x^3+O(x)^4
   * </pre>
   */
  private static final class ComposeSeries extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() > 2) {
        if (ast.arg1() instanceof ASTSeriesData) {
          ASTSeriesData result = (ASTSeriesData) ast.arg1();
          for (int i = 2; i < ast.size(); i++) {
            if (ast.get(i) instanceof ASTSeriesData) {
              ASTSeriesData s2 = (ASTSeriesData) ast.get(i);
              result = result.composeCapped(s2);
              if (result == null) {
                return F.NIL;
              }
            }
          }
          return result;
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  /**
   *
   *
   * <pre>
   * InverseSeries(series)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the inverse series.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; InverseSeries(Series(Sin(x), {x, 0, 7}))
   * x+x^3/6+3/40*x^5+5/112*x^7+O(x)^8
   * </pre>
   */
  /**
   * <pre>
   * InverseSeries(series)
   * </pre>
   * 
   * <blockquote>
   * <p>
   * return the inverse series.
   * </p>
   * </blockquote> *
   * 
   * <pre>
   * InverseSeries(f(x), x)
   * </pre>
   * 
   * <blockquote>
   * <p>
   * generates the inverse power series of the function f(x) using the Lagrange-Bürmann formula.
   * </p>
   * </blockquote>
   */
  private static final class InverseSeries extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      // 1. Invertierung eines bereits generierten ASTSeriesData Objekts
      if (ast.arg1() instanceof ASTSeriesData) {
        ASTSeriesData ps = (ASTSeriesData) ast.arg1();
        IExpr variable = ps.expansionVariable();
        if (ast.isAST2()) {
          variable = ast.arg2();
        }
        IExpr temp = ps.reversion(variable, engine);
        if (temp.isPresent()) {
          return temp;
        }
      }
      // 2. Direkte analytische Invertierung einer Funktion f(x) via Lagrange-Bürmann
      else if (ast.isAST2() && ast.arg2().isSymbol()) {
        IExpr f = ast.arg1();
        IExpr x = ast.arg2();

        // prüfen, ob f(0) == 0 gilt
        IExpr f0 = engine.evaluate(F.subst(f, x, F.C0));
        if (f0.isZero()) {
          int order = 6;
          IASTAppendable coeffs = F.ListAlloc(order);

          for (int i = 1; i < order; i++) {
            IExpr c = ASTSeriesData.lagrangeBurmannCoefficient(f, x, F.C0, F.ZZ(i), engine);
            if (c.isPresent()) {
              coeffs.append(c);
            } else {
              return F.NIL;
            }
          }

          // Konstruiert exakt ein SeriesData Objekt bis zur Ordnung O(x^6)
          return new ASTSeriesData(x, F.C0, coeffs, 1, order, 1);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }
  }

  private static final class Residue extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST2() && (ast.arg2().isList2())) {
        IExpr function = ast.arg1();
        IAST list = (IAST) ast.arg2();

        IExpr x = list.arg1();
        IExpr x0 = list.arg2();
        if (!x.isVariable()) {
          // `1` is not a valid variable.
          return Errors.printMessage(S.Residue, "ivar", F.List(x), engine);
        }

        // Handle Residue at Infinity
        // Res(f(x), {x, Infinity}) = -Res(1/x^2 * f(1/x), {x, 0})
        if (x0.isDirectedInfinity()) {
          IExpr subFunc = engine.evaluate(F.subst(function, x, F.Power(x, F.CN1)));
          IExpr newFunc = engine.evaluate(F.Times(F.CN1, F.Power(x, F.CN2), subFunc));
          return engine.evaluate(F.Residue(newFunc, F.List(x, F.C0)));
        }

        IExpr inexact = inexactRationalResidue(function, x, x0, engine);
        if (inexact.isPresent()) {
          return inexact;
        }

        // w^j*Exp(c + a*w + b/w) terms with w = x-x0: a closed form in BesselI; the series code
        // can't expand such an essential singularity
        IExpr exponential = exponentialLaurentResidue(function, x, x0, engine);
        if (exponential.isPresent()) {
          return exponential;
        }

        // Fast-Path: Try direct evaluation via our optimized SeriesCoefficient
        IExpr coeff = engine.evaluate(F.SeriesCoefficient(function, F.List(x, x0, F.CN1)));
        if (coeff.isPresent() && coeff.isFree(S.SeriesCoefficient, true)) {
          if (!coeff.isFreeOfInfinityOrIndeterminate()) {
            // the -1 coefficient isn't determined - a residue is finite by definition, so don't
            // guess with the series fallback either
            return F.NIL;
          }
          return coeff.isNumber() ? coeff : tidyResidue(engine.evaluate(F.Together(coeff)), engine);
        }

        // Essential singularity: if the function is analytic on the whole punctured plane, its
        // Laurent series around x0 is the expansion at Infinity, which the Series() code handles.
        IExpr essential = essentialSingularityResidue(function, x, x0, engine);
        if (essential.isPresent()) {
          return essential;
        }

        // Robust Fallback: Compute the Laurent series explicitly up to O((x-x0)^0)
        // and extract the precise -1 coefficient using ASTSeriesData properties.
        IExpr series = engine.evaluate(F.Series(function, F.List(x, x0, F.C0)));
        if (series instanceof ASTSeriesData && isPlainLaurentSeries((ASTSeriesData) series)) {
          ASTSeriesData seriesData = (ASTSeriesData) series;
          return tidyResidue(engine.evaluate(F.Together(seriesData.coefficient(-1))), engine);
        }
      }
      return F.NIL;
    }

    /**
     * The residue of a rational function at a numeric point, where the function or the point has
     * inexact numbers: the point is only near a root of the denominator, so the residue at the
     * nearest root is taken. A simple pole <code>r</code> has the residue
     * <code>numerator(r)/denominator'(r)</code>, and a point which is no root has the residue 0.
     *
     * A multiple root, which a machine root finder splits into nearby roots, is taken as one root.
     *
     * @return {@link F#NIL} if the function isn't a rational function with numeric coefficients or
     *         the roots aren't found
     */
    private static @AllowNIL IExpr inexactRationalResidue(IExpr function, IExpr x, IExpr x0,
        EvalEngine engine) {
      if (!x0.isNumericFunction(true) || (function.isFree(IExpr::isInexactNumber, false)
          && x0.isFree(IExpr::isInexactNumber, false))) {
        return F.NIL;
      }
      IExpr together = engine.evalQuiet(F.Together(function));
      IExpr numerator = engine.evalQuiet(F.Numerator(together));
      IExpr denominator = engine.evalQuiet(F.Denominator(together));
      IAST variables = F.list(x);
      if (!numerator.isPolynomial(variables) || !denominator.isPolynomial(variables)
          || !engine.evalQuiet(F.Variables(together)).equals(variables)) {
        return F.NIL;
      }
      Complex point;
      try {
        point = x0.evalfc();
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      }
      IExpr roots = engine.evalQuiet(F.binaryAST2(S.NSolve, F.Equal(denominator, F.C0), x));
      if (!roots.isListOfLists()) {
        return F.NIL;
      }
      java.util.List<IExpr> rootList = new java.util.ArrayList<IExpr>();
      java.util.List<Complex> rootValues = new java.util.ArrayList<Complex>();
      for (IExpr solution : (IAST) roots) {
        IExpr root = solution.isList1() && solution.first().isRuleAST()
            ? solution.first().second() : F.NIL;
        if (!root.isNumber()) {
          return F.NIL;
        }
        rootList.add(root);
        rootValues.add(((INumber) root).evalfc());
      }
      int nearestIndex = -1;
      double distance = Double.MAX_VALUE;
      double rootScale = 1.0;
      for (int i = 0; i < rootValues.size(); i++) {
        double d = rootValues.get(i).subtract(point).norm();
        rootScale = Math.max(rootScale, rootValues.get(i).norm());
        if (d < distance) {
          distance = d;
          nearestIndex = i;
        }
      }
      if (nearestIndex < 0) {
        return F.NIL;
      }
      IExpr nearest = rootList.get(nearestIndex);
      Complex nearestValue = rootValues.get(nearestIndex);
      double duplicate =
          DUPLICATE_ROOT * Math.max(nearestValue.norm(), DUPLICATE_ROOT_FLOOR * rootScale);
      // the roots of a multiple root, which the root finder may have split
      java.util.List<Complex> cluster = new java.util.ArrayList<Complex>();
      for (int i = 0; i < rootValues.size(); i++) {
        if (rootValues.get(i).subtract(nearestValue).norm() <= duplicate) {
          cluster.add(rootValues.get(i));
        }
      }
      if (cluster.size() > 1) {
        return multiplePoleResidue(numerator, denominator, x, point, cluster, rootScale, engine);
      }
      // a point which is a rounded root: relative to the point, with a floor for a root at 0
      double tolerance = INEXACT_POLE_DISTANCE * Math.max(point.norm(), nearestValue.norm())
          + ROOT_FLOOR * rootScale;
      if (distance > tolerance) {
        // no pole at the point
        return F.C0;
      }
      IExpr derivative = engine.evalQuiet(F.D(denominator, x));
      IExpr slope = engine.evalQuiet(F.N(F.subst(derivative, x, nearest)));
      IExpr value = engine.evalQuiet(F.N(F.subst(numerator, x, nearest)));
      if (!slope.isNumber() || !value.isNumber()) {
        return F.NIL;
      }
      double scale =
          engine.evalQuiet(F.N(F.Abs(F.subst(derivative, x, F.Plus(nearest, F.C1))))).evalfNaN();
      if (!(((INumber) slope).abs().evalfNaN() > MULTIPLE_POLE * Math.max(1.0, scale))) {
        // a multiple root: the series has the residue
        return F.NIL;
      }
      IExpr residue = engine.evalQuiet(F.Divide(value, slope));
      return residue.isNumber() ? dropRoundingPart((INumber) residue, engine) : residue;
    }

    /**
     * The residue of <code>numerator/denominator</code> at a multiple root of the denominator,
     * given by the roots <code>cluster</code> of a machine root finder: the root is their mean,
     * and the residue at a root <code>r</code> of multiplicity <code>m</code> is the derivative of
     * order <code>m-1</code> of <code>numerator/q</code> at <code>r</code> divided by
     * <code>(m-1)!</code>, where <code>denominator == (x-r)^m*q</code>.
     *
     * @return <code>0</code> if the point isn't the root, {@link F#NIL} if the quotient isn't found
     */
    private static @AllowNIL IExpr multiplePoleResidue(IExpr numerator, IExpr denominator,
        IExpr x, Complex point, java.util.List<Complex> cluster, double rootScale,
        EvalEngine engine) {
      final int m = cluster.size();
      Complex center = Complex.ZERO;
      for (Complex c : cluster) {
        center = center.add(c);
      }
      center = center.divide(m);
      double spread = 0.0;
      for (Complex c : cluster) {
        spread = Math.max(spread, c.subtract(center).norm());
      }
      double tolerance = Math.max(2.0 * spread,
          INEXACT_POLE_DISTANCE * Math.max(point.norm(), center.norm()) + ROOT_FLOOR * rootScale);
      if (center.subtract(point).norm() > tolerance) {
        // no pole at the point
        return F.C0;
      }
      IExpr root = Math.abs(center.getImaginary()) <= ROUNDING_PART * center.norm()
          ? F.num(center.getReal())
          : F.complexNum(center.getReal(), center.getImaginary());
      IExpr quotient = engine.evalQuiet(F.PolynomialQuotient(denominator,
          F.Expand(F.Power(F.Subtract(x, root), F.ZZ(m))), x));
      if (!quotient.isPolynomial(F.list(x))) {
        return F.NIL;
      }
      IExpr derivative = engine.evalQuiet(F.D(F.Divide(numerator, quotient), F.list(x, F.ZZ(m - 1))));
      IExpr residue = engine.evalQuiet(
          F.N(F.Divide(F.subst(derivative, x, root), F.Factorial(F.ZZ(m - 1)))));
      return residue.isNumber() ? dropRoundingPart((INumber) residue, engine) : F.NIL;
    }

    /**
     * The complex number <code>z</code> without a real or imaginary part which is rounding noise
     * relative to the absolute value of <code>z</code>.
     */
    private static IExpr dropRoundingPart(INumber z, EvalEngine engine) {
      if (z.isReal()) {
        return z;
      }
      double abs = z.abs().evalfNaN();
      if (!(abs > 0.0)) {
        return z;
      }
      if (z.im().abs().evalfNaN() <= ROUNDING_PART * abs) {
        return z.re();
      }
      if (z.re().abs().evalfNaN() <= ROUNDING_PART * abs) {
        return engine.evaluate(F.Times(F.CI, z.im()));
      }
      return z;
    }

    /** The relative distance of a point and a root of the denominator for an inexact residue. */
    private static final double INEXACT_POLE_DISTANCE = 1.0e-9;

    /** The distance of a point and a root, relative to the largest root, below which they agree. */
    private static final double ROOT_FLOOR = 1.0e-14;

    /**
     * The relative distance of two roots of the denominator below which they are one multiple root
     * which the root finder split: a double root splits by about the square root of the precision.
     */
    private static final double DUPLICATE_ROOT = 1.0e-6;

    /** The scale of {@link #DUPLICATE_ROOT} at a root near 0, relative to the largest root. */
    private static final double DUPLICATE_ROOT_FLOOR = 1.0e-8;

    /** A part of a complex residue below this size relative to its absolute value is rounding. */
    private static final double ROUNDING_PART = 1.0e-14;

    /** A derivative of the denominator at its root below this relative size is a multiple root. */
    private static final double MULTIPLE_POLE = 1.0e-8;

    /**
     * The shortest of <code>Together</code>, <code>Simplify</code> and the
     * <code>ComplexExpand</code> of an exact algebraic residue; on a tie the one without a compound
     * denominator, then the one with smaller integers: <code>(-9-2*I*Sqrt(3))/36</code> for
     * <code>(-72-16*I*Sqrt(3))/288</code>.
     */
    private static IExpr tidyResidue(IExpr residue, EvalEngine engine) {
      if (!residue.isNumber() && !residue.isNumericFunction(true)) {
        // a residue at a point like (1+Sqrt(1+4*c))/2 is a rational function of c and the root
        IExpr reduced = ASTSeriesData.reduceQuadraticRadical(residue, engine);
        return reduced.isPresent() && reduced.leafCount() <= residue.leafCount() ? reduced
            : residue;
      }
      if (residue.isNumber() || !residue.isNumericFunction(true)
          || !residue.isFree(IExpr::isInexactNumber, false)
          // only an algebraic number has a form to tidy: a radical or a root of unity
          || residue.isFree(e -> e.isPower() && e.base().isNumber() && e.exponent().isFraction(),
              true)) {
        return residue;
      }
      IExpr best = residue;
      long bestCount = residue.leafCount();
      boolean bestCompound = hasCompoundDenominator(best, engine);
      IExpr expanded = engine.evalQuiet(F.Together(F.ComplexExpand(residue)));
      IExpr[] candidates = {cancelIntegerContent(residue, engine),
          cancelIntegerContent(expanded, engine), engine.evalQuiet(F.Simplify(residue))};
      for (IExpr candidate : candidates) {
        if (!candidate.isPresent() || !candidate.isFree(IExpr::isInexactNumber, false)) {
          continue;
        }
        long count = candidate.leafCount();
        boolean candidateCompound = hasCompoundDenominator(candidate, engine);
        if (count < bestCount || (count == bestCount && bestCompound && !candidateCompound)
            || (count == bestCount && bestCompound == candidateCompound
                && candidate.toString().length() < best.toString().length())) {
          best = candidate;
          bestCount = count;
          bestCompound = candidateCompound;
        }
      }
      return best;
    }

    /**
     * <code>p/d</code> with an integer <code>d</code> and the common integer factor of
     * <code>d</code> and the coefficients of the sum <code>p</code> cancelled.
     */
    private static IExpr cancelIntegerContent(IExpr expr, EvalEngine engine) {
      if (!expr.isPresent()) {
        return expr;
      }
      IExpr denominator = engine.evalQuiet(F.Denominator(expr));
      IExpr numerator = engine.evalQuiet(F.Numerator(expr));
      if (!denominator.isInteger() || !numerator.isPlus()) {
        return expr;
      }
      IInteger gcd = (IInteger) denominator;
      for (IExpr term : (IAST) numerator) {
        IExpr coefficient = term.isTimes() && term.first().isNumber() ? term.first()
            : term.isNumber() ? term : F.C1;
        IExpr re = coefficient.re();
        IExpr im = coefficient.im();
        if (!re.isInteger() || !im.isInteger()) {
          return expr;
        }
        gcd = gcd.gcd((IInteger) re).gcd((IInteger) im);
      }
      if (gcd.isOne() || gcd.isZero()) {
        return expr;
      }
      return engine.evalQuiet(F.Divide(F.Expand(F.Divide(numerator, gcd)),
          ((IInteger) denominator).div(gcd)));
    }

    private static boolean hasCompoundDenominator(IExpr expr, EvalEngine engine) {
      return !engine.evalQuiet(F.Denominator(expr)).isNumber();
    }

    /**
     * Compute the residue of a function with an essential singularity at <code>x0</code>.
     *
     * <p>
     * If <code>function</code> is analytic in the whole punctured plane <code>0 &lt; |x-x0|</code>,
     * its Laurent series around <code>x0</code> is unique and identical to the expansion at
     * <code>Infinity</code>, which <code>Series()</code> computes. That expansion is indexed in
     * <code>w == 1/(x-x0)</code>, so the residue is the coefficient of <code>w^1</code>.
     *
     * @return {@link F#NIL} if the function isn't recognized as analytic on the punctured plane or
     *         no usable series could be computed
     */
    private static @AllowNIL IExpr essentialSingularityResidue(IExpr function, IExpr x, IExpr x0,
        EvalEngine engine) {
      IExpr shifted = function;
      if (!x0.isZero()) {
        if (!x0.isFree(x) || x0.isDirectedInfinity()) {
          return F.NIL;
        }
        shifted = engine.evaluate(F.subst(function, x, F.Plus(x0, x)));
      }
      IExpr otherResidues = F.C0;
      if (!isAnalyticOnPuncturedPlane(shifted, x)) {
        if (!shifted.has(e -> isExponentialOfInverse(e, x), true)) {
          // a pole at 0, not an essential singularity: the series code finds the residue
          return F.NIL;
        }
        // the residues of a function which is analytic at Infinity sum to 0: subtract the
        // residues at the poles of a rational factor
        otherResidues = rationalFactorPoleResidues(shifted, x, engine);
        if (otherResidues.isNIL()) {
          return F.NIL;
        }
      }

      boolean quietMode = engine.isQuietMode();
      try {
        engine.setQuietMode(true);
        for (int order : new int[] {4, 12}) {
          IExpr series = engine.evaluate(F.Series(shifted, F.List(x, F.CInfinity, F.ZZ(order))));
          if (series instanceof ASTSeriesData) {
            ASTSeriesData seriesData = (ASTSeriesData) series;
            if (seriesData.puiseuxDenominator() == 1 && seriesData.truncateOrder() >= 2
                && isPlainLaurentSeries(seriesData)) {
              IExpr residue = engine.evaluate(
                  F.Together(F.Subtract(seriesData.coefficient(1), otherResidues)));
              return realForm(residue, function, engine);
            }
          } else {
            // the expansion at Infinity isn't a Laurent series at all - retrying won't help
            break;
          }
        }
      } finally {
        engine.setQuietMode(quietMode);
      }
      return F.NIL;
    }

    /**
     * The sum of the residues of <code>p(x)/q(x)*g(x)</code> at the zeros of the polynomial
     * <code>q(x)</code> other than <code>0</code>, where <code>g(x)</code> is analytic on the
     * punctured plane.
     *
     * @return {@link F#NIL} if the function doesn't have this form or a residue isn't found
     */
    private static @AllowNIL IExpr rationalFactorPoleResidues(IExpr function, IExpr x, EvalEngine engine) {
      if (IN_POLE_SUM.get()) {
        return F.NIL;
      }
      IN_POLE_SUM.set(Boolean.TRUE);
      try {
        return poleResidueSum(function, x, engine);
      } finally {
        IN_POLE_SUM.remove();
      }
    }

    /**
     * Set while {@link #rationalFactorPoleResidues} evaluates the residues at the poles, which must
     * not sum the residues of other poles again.
     */
    private static final ThreadLocal<Boolean> IN_POLE_SUM =
        ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static @AllowNIL IExpr poleResidueSum(IExpr function, IExpr x, EvalEngine engine) {
      IExpr together = engine.evalQuiet(F.Together(function));
      IExpr numerator = engine.evalQuiet(F.Numerator(together));
      IExpr denominator = engine.evalQuiet(F.Denominator(together));
      if (denominator.isFree(x, true) || !denominator.isPolynomial(x)
          || !isAnalyticOnPuncturedPlane(numerator, x)) {
        return F.NIL;
      }
      IExpr solutions = engine.evalQuiet(F.Solve(F.Equal(denominator, F.C0), x));
      if (!solutions.isListOfLists() || solutions.argSize() == 0) {
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(solutions.argSize());
      for (IExpr solution : (IAST) solutions) {
        if (!solution.isList1() || !solution.first().isRuleAST()) {
          return F.NIL;
        }
        IExpr pole = solution.first().second();
        if (pole.isZero()) {
          continue;
        }
        if (!pole.isFree(x, true) || !pole.isFree(S.Root, true)) {
          return F.NIL;
        }
        IExpr residue = engine.evalQuiet(F.Residue(function, F.List(x, pole)));
        if (!residue.isFree(h -> h == S.Residue || h == S.SeriesCoefficient
            || h == S.Indeterminate || h.isDirectedInfinity(), true)) {
          return F.NIL;
        }
        sum.append(residue);
      }
      return engine.evaluate(sum.oneIdentity0());
    }

    /**
     * The residue at <code>x0</code> of a sum of terms <code>k*w^j*Exp(c + a*w + b/w)</code> with
     * <code>w == x-x0</code>, after rewriting circular and hyperbolic functions to exponentials.
     * The coefficient of <code>1/w</code> in <code>w^j*Exp(a*w + b/w)</code> is
     * <code>Sum(a^m*b^(m+j+1)/(m!*(m+j+1)!), m)</code>, which is a <code>BesselI</code> value.
     *
     * @return {@link F#NIL} if no term has an essential singularity <code>Exp(b/w)</code> or a term
     *         doesn't have this form
     */
    private static @AllowNIL IExpr exponentialLaurentResidue(IExpr function, IExpr x, IExpr x0,
        EvalEngine engine) {
      if (x0.isDirectedInfinity() || !x0.isFree(x, true)
          || !function.has(e -> isExponentialOfInverse(e, x), true)) {
        return F.NIL;
      }
      IExpr shifted =
          x0.isZero() ? function : engine.evaluate(F.subst(function, x, F.Plus(x0, x)));
      IExpr expanded = engine.evalQuiet(F.Expand(F.TrigToExp(shifted)));
      IAST terms = expanded.isPlus() ? (IAST) expanded : F.List(expanded);
      IASTAppendable sum = F.PlusAlloc(terms.argSize());
      boolean essential = false;
      for (IExpr term : terms) {
        // {k, j, a, b, c}
        IExpr[] parts = exponentialTerm(term, x, engine);
        if (parts == null) {
          return F.NIL;
        }
        if (!parts[3].isZero()) {
          essential = true;
        }
        sum.append(exponentialTermResidue(parts, engine));
      }
      if (!essential) {
        return F.NIL;
      }
      return engine.evaluate(sum.oneIdentity0());
    }

    /**
     * Test if <code>e</code> is <code>Exp(g)</code> or a circular or hyperbolic function of
     * <code>g</code>, where <code>g</code> contains a negative power of an expression in
     * <code>x</code>.
     */
    private static boolean isExponentialOfInverse(IExpr e, IExpr x) {
      IExpr argument;
      if (e.isPower() && e.base().isE()) {
        argument = e.exponent();
      } else if (e.isAST1() && (e.isSin() || e.isCos() || e.isSinh() || e.isCosh())) {
        argument = e.first();
      } else {
        return false;
      }
      return argument.has(
          p -> p.isPower() && p.exponent().isNegative() && !p.base().isFree(x, true), true);
    }

    /**
     * Split <code>term</code> into <code>{k, j, a, b, c}</code> with
     * <code>term == k*x^j*Exp(c + a*x + b/x)</code>.
     *
     * @return <code>null</code> if the term doesn't have this form
     */
    private static IExpr[] exponentialTerm(IExpr term, IExpr x, EvalEngine engine) {
      IASTAppendable constant = F.TimesAlloc(4);
      IASTAppendable exponent = F.PlusAlloc(4);
      int j = 0;
      IAST factors = term.isTimes() ? (IAST) term : F.List(term);
      for (IExpr factor : factors) {
        if (factor.isFree(x, true)) {
          constant.append(factor);
        } else if (factor.equals(x)) {
          j++;
        } else if (factor.isPower() && factor.base().equals(x) && factor.exponent().isInteger()) {
          int k = factor.exponent().toIntDefault();
          if (k == Integer.MIN_VALUE || Math.abs(k) > 1000) {
            return null;
          }
          j += k;
        } else if (factor.isPower() && factor.base().isE()) {
          exponent.append(factor.exponent());
        } else {
          return null;
        }
      }
      if (Math.abs(j) > 1000) {
        return null;
      }
      IExpr g = engine.evalQuiet(F.Expand(exponent.oneIdentity0()));
      IASTAppendable a = F.PlusAlloc(2);
      IASTAppendable b = F.PlusAlloc(2);
      IASTAppendable c = F.PlusAlloc(2);
      IAST gTerms = g.isPlus() ? (IAST) g : F.List(g);
      for (IExpr t : gTerms) {
        if (t.isFree(x, true)) {
          c.append(t);
          continue;
        }
        IASTAppendable coefficient = F.TimesAlloc(2);
        int power = 0;
        IAST tFactors = t.isTimes() ? (IAST) t : F.List(t);
        for (IExpr factor : tFactors) {
          if (factor.isFree(x, true)) {
            coefficient.append(factor);
          } else if (power == 0 && factor.equals(x)) {
            power = 1;
          } else if (power == 0 && factor.isPower() && factor.base().equals(x)
              && factor.exponent().isMinusOne()) {
            power = -1;
          } else {
            return null;
          }
        }
        if (power == 1) {
          a.append(coefficient.oneIdentity1());
        } else {
          b.append(coefficient.oneIdentity1());
        }
      }
      return new IExpr[] {constant.oneIdentity1(), F.ZZ(j), engine.evaluate(a.oneIdentity0()),
          engine.evaluate(b.oneIdentity0()), engine.evaluate(c.oneIdentity0())};
    }

    /**
     * The residue at <code>0</code> of <code>k*x^j*Exp(c + a*x + b/x)</code> for
     * <code>parts == {k, j, a, b, c}</code>.
     */
    private static IExpr exponentialTermResidue(IExpr[] parts, EvalEngine engine) {
      IExpr a = parts[2];
      IExpr b = parts[3];
      int nu = parts[1].toIntDefault() + 1;
      IExpr value;
      if (b.isZero()) {
        // a^(-nu)/(-nu)! from Exp(a*x)
        if (nu > 0) {
          value = F.C0;
        } else if (a.isZero()) {
          value = nu == 0 ? F.C1 : F.C0;
        } else {
          value = F.Divide(F.Power(a, F.ZZ(-nu)), F.Factorial(F.ZZ(-nu)));
        }
      } else if (a.isZero()) {
        // b^nu/nu! from Exp(b/x)
        value = nu < 0 ? F.C0 : F.Divide(F.Power(b, F.ZZ(nu)), F.Factorial(F.ZZ(nu)));
      } else {
        // b^nu*c^(-nu)*BesselI(nu, 2*c) with c^2 == a*b is b^nu times an entire function of a*b,
        // whatever square root c is: a root without radicals is taken where there is one, and
        // BesselI(nu, 2*I*d)/(I*d)^nu == BesselJ(nu, 2*d)/d^nu where -a*b == d^2
        int m = Math.abs(nu);
        IExpr ab = engine.evaluate(F.Times(a, b));
        IExpr negativeAB = engine.evaluate(F.Negate(ab));
        IExpr d = rootWithoutRadicals(negativeAB, engine);
        boolean besselJ = negativeAB.isPositive() || (d.isPresent() && rootWithoutRadicals(ab, engine).isNIL());
        IExpr root;
        if (besselJ) {
          root = d.isPresent() ? d : F.Sqrt(negativeAB);
        } else {
          IExpr c = rootWithoutRadicals(ab, engine);
          root = c.isPresent() ? c : F.Sqrt(ab);
        }
        value = F.Times(F.Power(nu >= 0 ? b : a, F.ZZ(m)), F.Power(root, F.ZZ(-m)),
            besselJ ? F.BesselJ(F.ZZ(m), F.Times(F.C2, root))
                : F.BesselI(F.ZZ(m), F.Times(F.C2, root)));
      }
      return engine.evaluate(F.Times(parts[0], F.Exp(parts[4]), value));
    }

    /**
     * The residue of a function without complex numbers, from residues at complex poles, in the
     * form of trigonometric functions if that is shorter: <code>Sin(1)</code> of
     * <code>(I-I*E^(2*I))/(2*E^I)</code>.
     */
    private static IExpr realForm(IExpr residue, IExpr function, EvalEngine engine) {
      if (!function.isFree(e -> e.isComplex() || e.isComplexNumeric(), true)
          || residue.isFree(e -> e.isComplex(), true)) {
        return residue;
      }
      IExpr trig = engine.evalQuiet(F.Simplify(F.ExpToTrig(residue)));
      return trig.isPresent() && trig.leafCount() < residue.leafCount() ? trig : residue;
    }

    /**
     * A square root of <code>expr</code> without fractional powers, like <code>a/2</code> of
     * <code>a^2/4</code>, or {@link F#NIL}.
     */
    private static @AllowNIL IExpr rootWithoutRadicals(IExpr expr, EvalEngine engine) {
      IExpr root = engine.evalQuiet(F.PowerExpand(F.Sqrt(expr)));
      boolean radical = root.has(e -> e.isPower() && e.exponent().isFraction(), true)
          || root.has(e -> e.isComplex() || e.isComplexNumeric(), true);
      return radical ? F.NIL : root;
    }

    /**
     * Test if the coefficients of <code>series</code> are free of nested series, of
     * <code>Indeterminate</code> and of infinities: the expansion of an essential singularity
     * leaves such coefficients behind.
     */
    private static boolean isPlainLaurentSeries(ASTSeriesData series) {
      return series.coefficientList().isFree(e -> e instanceof ASTSeriesData || e.isIndeterminate()
          || e.isDirectedInfinity() || e == S.O || e == S.SeriesData, true);
    }

    /**
     * Test if <code>expr</code> is analytic in the punctured plane <code>0 &lt; |x| &lt; Infinity
     * </code>, i.e. if <code>x == 0</code> is its only singularity in the finite complex plane.
     *
     * <p>
     * The test is deliberately conservative - it only accepts rational monomials in <code>x</code>
     * and entire functions applied to such arguments.
     */
    private static boolean isAnalyticOnPuncturedPlane(IExpr expr, IExpr x) {
      if (expr.isFree(x, true) || expr.equals(x)) {
        return true;
      }
      if (expr.isPower()) {
        IExpr base = expr.base();
        IExpr exponent = expr.exponent();
        if (base.isFree(x, true)) {
          // b^f(x) == Exp(f(x)*Log(b)) is entire in f(x). This is the Exp() case, because
          // Exp(f(x)) is represented as Power(E, f(x)).
          return !base.isZero() && isAnalyticOnPuncturedPlane(exponent, x);
        }
        if (!exponent.isInteger()) {
          return false;
        }
        if (exponent.isNegative()) {
          // 1/f(x) introduces a pole at every zero of f(x) - only monomials c*x^n are safe
          return isMonomial(base, x);
        }
        return isAnalyticOnPuncturedPlane(base, x);
      }
      if (expr.isPlus() || expr.isTimes()) {
        IAST ast = (IAST) expr;
        for (int i = 1; i < ast.size(); i++) {
          if (!isAnalyticOnPuncturedPlane(ast.get(i), x)) {
            return false;
          }
        }
        return true;
      }
      if (expr.isAST1() && expr.head().isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) expr.head()).ordinal()) {
          case ID.Sin:
          case ID.Cos:
          case ID.Sinh:
          case ID.Cosh:
          case ID.Erf:
          case ID.Erfi:
            return isAnalyticOnPuncturedPlane(expr.first(), x);
          default:
            return false;
        }
      }
      return false;
    }

    /**
     * Test if <code>expr</code> is of the form <code>c * x^n</code> with <code>c</code> free of
     * <code>x</code> and integer <code>n</code>.
     */
    private static boolean isMonomial(IExpr expr, IExpr x) {
      if (expr.isFree(x, true)) {
        return true;
      }
      if (expr.equals(x)) {
        return true;
      }
      if (expr.isPower()) {
        return expr.base().equals(x) && expr.exponent().isInteger();
      }
      if (expr.isTimes()) {
        IAST times = (IAST) expr;
        for (int i = 1; i < times.size(); i++) {
          if (!isMonomial(times.get(i), x)) {
            return false;
          }
        }
        return true;
      }
      return false;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   *
   *
   * <pre>
   * O(x) ^ n
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * represents a term of order <code>x^n</code> in a power series.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; O(x)^3 // InputForm
   * SeriesData(x,0,{},3,3,1)
   * </pre>
   */
  private static final class O extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.isAST2()) {
        // O(x, x0) is O(x - x0)
        IExpr x0 = ast.arg2();
        if (arg1.isVariable() && x0.isFree(arg1) && (!x0.isInfinite() || x0.isInfinity())) {
          // at Infinity a series in 1/x
          return new ASTSeriesData(arg1, x0, 1, 1, 1);
        }
        return F.NIL;
      }
      if (arg1.isVariable()) {
        return new ASTSeriesData(arg1, F.C0, 1, 1, 1);
      }
      if (arg1.isPlus() && arg1.size() == 3) {
        // O(x - x0) expands at the point x0
        IAST plus = (IAST) arg1;
        IExpr x = plus.arg2();
        IExpr x0 = plus.arg1();
        if (!x.isVariable()) {
          x = plus.arg1();
          x0 = plus.arg2();
        }
        if (x.isVariable() && !x0.isVariable() && x0.isFree(x)) {
          return new ASTSeriesData(x, engine.evaluate(x0.negate()), 1, 1, 1);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   *
   * <pre>
   * Series(expr, {x, x0, n})
   * </pre>
   *
   * <blockquote>
   * <p>
   * create a power series of <code>expr</code> up to order <code>(x- x0)^n</code> at the point
   * <code>x = x0</code> </blockquote>
   */
  /**
   * The series of a product like <code>E^(-1/x)*ExpIntegralEi(1/x)</code>, in which the exponential
   * factors cancel, as a part of a larger expression.
   *
   * @return <code>null</code> if the product has another form
   */
  public static ASTSeriesData exponentialIntegralProduct(IAST times, IExpr x, IExpr x0, int n,
      EvalEngine engine) {
    final IExpr series = Series.scaledExponentialIntegral(times, x, x0, n, engine);
    return series instanceof ASTSeriesData ? (ASTSeriesData) series : null;
  }

  private static final class Series extends AbstractFunctionEvaluator {

    /**
     * Direction flag for {@link ASTSeriesData#seriesDataRecursive}: <code>-1</code> when expanding
     * at <code>+Infinity</code>, <code>+1</code> at <code>-Infinity</code>, <code>0</code>
     * otherwise.
     */
    private static int seriesDirection(IExpr x0) {
      if (x0.equals(F.CInfinity)) {
        return -1;
      }
      if (x0.equals(F.CNInfinity)) {
        return 1;
      }
      return 0;
    }

    /**
     * Map a series iterator over the coefficients of an existing series in a <em>different</em>
     * variable, which is how a multivariate expansion is built up one variable at a time.
     */
    private static ASTSeriesData remapCoefficients(ASTSeriesData outerSeries, IAST iterator,
        EvalEngine engine) {
      IAST coefficients = outerSeries.arg3();
      IASTAppendable newCoeffs = F.ListAlloc(coefficients.argSize());
      for (int j = 1; j <= coefficients.argSize(); j++) {
        IAST coefficientSeries = F.Series(coefficients.get(j), iterator);
        // a coefficient keeps its leading term even beyond the order: y^3 is y^3+O(y)^4
        newCoeffs.append(iterator.isList3()
            ? seriesToOrder(coefficientSeries, true, engine).orElse(coefficientSeries)
            : engine.evaluate(coefficientSeries));
      }
      return new ASTSeriesData(outerSeries.expansionVariable(), outerSeries.expansionPoint(),
          newCoeffs, outerSeries.minExponent(), outerSeries.truncateOrder(),
          outerSeries.puiseuxDenominator());
    }

    /**
     * The series of an expression with a power like <code>x^m</code>, <code>(x-x0)^Pi</code> or
     * <code>Sin(x)^m</code>, which has no Laurent or Puiseux series at <code>x0</code>. A power
     * <code>(x-x0)^m</code> is kept like a constant:
     * <ul>
     * <li>an expression which depends on <code>x</code> only through such powers, like
     * <code>1/(1-x^m)</code>, is returned as it is,</li>
     * <li>in a sum the other terms are expanded, <code>x^m+(x+O(x)^4)</code>,</li>
     * <li>in a product the power stays a factor in front of the series of the other factors,
     * <code>x^a*(x-x^3/6+O(x)^4)</code>; the rational part of its exponent goes into the series,
     * <code>x^(m+1/2) -&gt; x^m*(x^(1/2)+...)</code>,</li>
     * <li>a power <code>f^m</code> of a base with the leading term <code>c*(x-x0)^p</code>,
     * <code>c &gt; 0</code>, is written as
     * <code>c^m*(x-x0)^(p*m)*(f/(c*(x-x0)^p))^m</code>, with <code>((x-x0)^p)^m</code> if the two
     * powers of <code>x-x0</code> differ on a part of the complex plane, like
     * <code>(x^2)^m</code> or <code>(1/x)^m</code>.</li>
     * </ul>
     *
     * @param seriesAST the <code>Series(f, iterator1, iterator2,...)</code> call
     * @param i the index of the iterator of <code>x</code> in <code>seriesAST</code>: the
     *        remaining factors are expanded with this and the following iterators
     * @return {@link F#NIL} if the expression can't be written in this form
     */
    private static @AllowNIL IExpr irregularPowerSeries(IExpr currentExpr, IExpr x, IExpr x0,
        int direction, IAST seriesAST, int i, EvalEngine engine) {
      final IExpr shifted = x0.isDirectedInfinity() ? x : engine.evaluate(F.Subtract(x, x0));
      final Predicate<IExpr> isPrefactor = factor -> factor.isPower()
          && factor.base().equals(shifted) && ASTSeriesData.isIrregularPower(factor, x, x0, engine);
      ISymbol dummy = F.Dummy("c");
      IExpr withoutPrefactors =
          currentExpr.replaceAll(y -> isPrefactor.test(y) ? dummy : F.NIL).orElse(currentExpr);
      if (withoutPrefactors.isFree(x) && !isPrefactorProduct(currentExpr, x, isPrefactor)) {
        // like 1/(1-x^m): a function of the power alone
        return currentExpr;
      }
      if (currentExpr.isPlus()) {
        IASTAppendable result = F.PlusAlloc(currentExpr.argSize());
        IASTAppendable regular = F.PlusAlloc(currentExpr.argSize());
        for (IExpr term : (IAST) currentExpr) {
          if (ASTSeriesData.hasIrregularPower(term, x, x0, engine)) {
            IExpr termSeries =
                irregularPowerSeries(term, x, x0, direction, seriesAST, i, engine);
            if (termSeries.isNIL()) {
              return F.NIL;
            }
            result.append(termSeries);
          } else {
            regular.append(term);
          }
        }
        if (regular.argSize() > 0) {
          IExpr regularSeries = seriesOf(regular.oneIdentity0(), seriesAST, i, engine);
          if (regularSeries.isNIL()) {
            return F.NIL;
          }
          result.append(regularSeries);
        }
        return engine.evaluate(result.oneIdentity0());
      }
      IASTAppendable prefactors = F.TimesAlloc(4);
      IASTAppendable rest = F.TimesAlloc(4);
      for (IExpr factor : currentExpr.isTimes() ? (IAST) currentExpr : F.list(currentExpr)) {
        if (!ASTSeriesData.hasIrregularPower(factor, x, x0, engine)) {
          rest.append(factor);
          continue;
        }
        if (currentExpr.isTimes() && factor.isPlus()
            && ((IAST) factor).exists(term -> !term.isFree(x)
                && !ASTSeriesData.hasIrregularPower(term, x, x0, engine)
                || hasSymbolicPowerFactor(term, x) && !currentExpr.equals(factor))) {
          final IExpr expanded = expandSymbolicPowerSum(currentExpr, x);
          return expanded.isPlus()
              ? irregularPowerSeries(engine.evaluate(expanded), x, x0, direction, seriesAST, i,
                  engine)
              : F.NIL;
        }
        IExpr base;
        IExpr exponent;
        if (isPrefactor.test(factor)) {
          base = factor.base();
          exponent = factor.exponent();
        } else if (factor.isPower() && ASTSeriesData.isIrregularPower(factor, x, x0, engine)) {
          // f^m = c^m*(x-x0)^(p*m)*(f/(c*(x-x0)^p))^m with the leading term c*(x-x0)^p of f
          IExpr[] lead = leadingTerm(factor.base(), x, x0, direction, engine);
          if (lead == null) {
            return F.NIL;
          }
          rest.append(F.Power(lead[0], factor.exponent()));
          rest.append(F.Power(engine.evaluate(F.Times(factor.base(), F.Power(lead[0], F.CN1),
              F.Power(shifted, F.Negate(lead[1])))), factor.exponent()));
          if (direction == 0 && lead[1].isRational()
              && (((IRational) lead[1]).isGT(F.C1) || !((IRational) lead[1]).isGT(F.CN1))) {
            // (x^2)^m is x^(2*m) and (1/x)^m is x^(-m) only for a positive x
            prefactors.append(F.Power(F.Power(shifted, lead[1]), factor.exponent()));
            continue;
          }
          base = shifted;
          exponent = engine.evaluate(F.Times(lead[1], factor.exponent()));
        } else {
          // like Sin(x)/(1-x^m)
          return F.NIL;
        }
        IExpr rational = rationalPart(exponent);
        if (!rational.isZero()) {
          // the rational part of the exponent is a part of the Puiseux series
          rest.append(F.Power(base, rational));
          exponent = engine.evaluate(F.Subtract(exponent, rational));
        }
        prefactors.append(F.Power(base, exponent));
      }
      IExpr restExpr = engine.evaluate(rest.oneIdentity1());
      if (prefactors.argSize() == 0 || ASTSeriesData.hasIrregularPower(restExpr, x, x0, engine)) {
        return F.NIL;
      }
      IExpr prefactor = engine.evaluate(prefactors.oneIdentity1());
      if (restExpr.isFree(x)) {
        return engine.evaluate(F.Times(prefactor, restExpr));
      }
      IExpr restSeries = seriesOf(restExpr, seriesAST, i, engine);
      if (restSeries.isNIL()) {
        return F.NIL;
      }
      return engine.evaluate(F.Times(prefactor, restSeries));
    }

    /**
     * <code>true</code> if <code>expr</code> is a power like <code>x^m</code> or a product of
     * such powers and constants.
     */
    private static boolean isPrefactorProduct(IExpr expr, IExpr x, Predicate<IExpr> isPrefactor) {
      if (isPrefactor.test(expr)) {
        return true;
      }
      if (!expr.isTimes()) {
        return false;
      }
      boolean found = false;
      for (IExpr factor : (IAST) expr) {
        if (isPrefactor.test(factor)) {
          found = true;
        } else if (!factor.isFree(x)) {
          return false;
        }
      }
      return found;
    }

    /** The sum of the rational terms of <code>exponent</code>. */
    private static IExpr rationalPart(IExpr exponent) {
      if (exponent.isPlus()) {
        IExpr sum = F.C0;
        for (IExpr term : (IAST) exponent) {
          if (term.isRational()) {
            sum = sum.plus(term);
          }
        }
        return sum;
      }
      return F.C0;
    }

    /**
     * The coefficient <code>c</code> and the exponent <code>p</code> of the leading term
     * <code>c*(x-x0)^p</code> (or <code>c*x^p</code> at an infinite point) of <code>f</code> at
     * <code>x0</code>, for a positive number <code>c</code>.
     *
     * @return <code>null</code> if the leading term isn't of this form
     */
    private static IExpr[] leadingTerm(IExpr f, IExpr x, IExpr x0, int direction,
        EvalEngine engine) {
      final boolean isInfinity = x0.isDirectedInfinity();
      if (isInfinity && !x0.isInfinity()) {
        return null;
      }
      // at infinity the series of f(1/t) at t == 0: c*t^p is c*x^(-p)
      IExpr t = isInfinity ? F.Dummy("t") : x;
      IExpr g = isInfinity ? engine.evaluate(F.subst(f, x, F.Power(t, F.CN1))) : f;
      IExpr point = isInfinity ? F.C0 : x0;
      for (int order = 2; order <= 32; order *= 4) {
        ASTSeriesData series =
            ASTSeriesData.seriesDataRecursive(g, t, point, order, direction, engine);
        if (series == null) {
          return null;
        }
        for (int j = series.minExponent(); j < series.truncateOrder(); j++) {
          IExpr c = series.coefficient(j);
          if (!c.isZero()) {
            if (!c.isFree(t) || !c.isPositiveResult()) {
              return null;
            }
            IRational p = F.QQ(j, series.puiseuxDenominator());
            return new IExpr[] {c, isInfinity ? p.negate() : p};
          }
        }
      }
      return null;
    }

    /** <code>Series(f, iterator_i, iterator_(i+1),...)</code> without a remaining Series head. */
    private static @AllowNIL IExpr seriesOf(IExpr f, IAST seriesAST, int i, EvalEngine engine) {
      IASTAppendable series = F.ast(S.Series, seriesAST.argSize() - i + 2);
      series.append(f);
      for (int j = i; j <= seriesAST.argSize(); j++) {
        series.append(seriesAST.get(j));
      }
      IExpr result = engine.evaluate(series);
      return result.isFreeAST(S.Series) ? result : F.NIL;
    }

    /**
     * Last-resort fallback when the expansion engine declines: expand each argument that depends on
     * the variable and rebuild the head around the results, e.g. <code>E^f(x)</code> becomes
     * <code>E^SeriesData(...)</code> and the arithmetic evaluators take it from there.
     *
     * @return the rebuilt expression, or {@link F#NIL} when no argument could be expanded
     */
    private static @AllowNIL IExpr mapSeriesOverArguments(IExpr currentExpr, IExpr x, IAST iterator,
        EvalEngine engine) {
      if (!currentExpr.isAST() || !x.isPresent() || currentExpr.isAST(S.Product)) {
        // the product of the series of the factors over a range isn't the series of the product
        return F.NIL;
      }
      if (currentExpr.isAST(S.Root) || currentExpr.isAST(S.Function)) {
        // the arguments of a pure function have no series, and the numbering of the roots of a
        // polynomial changes where its degree does
        return F.NIL;
      }
      if (currentExpr.isAST(S.Sum, 3) && iterator.isList3()
          && IndexedSumSeries.hasIndexedPower((IAST) currentExpr, x,
              Math.max(iterator.arg3().toIntDefault(), 0), 0, engine)) {
        // the series of the summand x^k or 1/(1-x^k) depends on the value of the index k
        return F.NIL;
      }
      if (currentExpr.isPower() && !currentExpr.base().isFree(x)
          && !currentExpr.exponent().isFree(x)) {
        // f^g == E^(g*Log(f)): an exponent g*Log(f) with a pole is an essential singularity
        IExpr logSeries = engine.evaluate(
            F.Series(F.Times(currentExpr.exponent(), F.Log(currentExpr.base())), iterator));
        if (logSeries instanceof ASTSeriesData) {
          return engine.evaluate(F.Power(S.E, logSeries));
        }
      }
      IAST astFunc = (IAST) currentExpr;
      IASTAppendable resultAST = F.ast(astFunc.head(), astFunc.argSize());
      boolean changed = false;
      for (int j = 1; j <= astFunc.argSize(); j++) {
        IExpr arg = astFunc.get(j);
        if (!arg.isFree(x)) {
          IExpr argSeries = engine.evaluate(F.Series(arg, iterator));
          if (astFunc.isTimes() && !(argSeries instanceof ASTSeriesData)
              && iterator.isList3() && iterator.arg3().isZero()) {
            // the argument of an essential factor like Cos(x) at Infinity
            argSeries = engine.evaluate(F.Series(arg, iterator.setAtCopy(3, F.C1)));
          }
          if (j == 1 && astFunc.isPower() && astFunc.exponent().isNegativeResult()
              && argSeries instanceof ASTSeriesData && ((ASTSeriesData) argSeries).isOrder()) {
            // the reciprocal of O(x)^n isn't O(x)^(-n): the pole may have any higher order
            return F.NIL;
          }
          if (argSeries.isPresent() && !argSeries.equals(arg)) {
            resultAST.append(argSeries);
            changed = true;
            continue;
          }
        }
        resultAST.append(arg);
      }
      if (changed && astFunc.isTimes()) {
        for (int j = 1; j <= astFunc.argSize(); j++) {
          if (astFunc.get(j).isPlus() && !astFunc.get(j).isFree(x)
              && !(resultAST.get(j) instanceof ASTSeriesData)) {
            // (Sin(x)-x*Cos(x))/x^(3/2): the terms have factors without a series, and the error
            // term of the common factor 1/x^(3/2) would be multiplied by the powers in them
            IAST rest = astFunc.removeAtCopy(j);
            IExpr terms =
                engine.evaluate(((IAST) astFunc.get(j)).map(t -> F.Times(rest.oneIdentity1(), t)));
            IExpr sum = terms.isPlus() ? seriesOfTerms((IAST) terms, iterator, engine) : F.NIL;
            if (sum.isPresent()) {
              return sum;
            }
          }
        }
      }
      if (changed && resultAST.isTimes()
          && resultAST.exists(y -> !(y instanceof ASTSeriesData) && !y.isFree(x))) {
        // next to a factor without a series, like Cos(x) at Infinity, the others have their leading
        // terms
        for (int j = 1; j <= astFunc.argSize(); j++) {
          resultAST.set(j, withLeadingTerm(resultAST.get(j), astFunc.get(j), iterator, engine));
        }
      }
      return changed ? engine.evaluate(resultAST) : F.NIL;
    }

    /**
     * The <code>series</code> of <code>function</code>, or its leading term if that is of a higher
     * order than the <code>iterator</code> asks for and <code>series</code> has no term.
     */
    private static IExpr withLeadingTerm(IExpr series, IExpr function, IAST iterator,
        EvalEngine engine) {
      if (series instanceof ASTSeriesData && iterator.isList3()
          && ((ASTSeriesData) series).arg3().argSize() == 0) {
        ASTSeriesData empty = (ASTSeriesData) series;
        int order = Math.floorDiv(empty.minExponent() + empty.puiseuxDenominator() - 1,
            empty.puiseuxDenominator());
        IExpr leading =
            engine.evaluate(F.Series(function, iterator.setAtCopy(3, F.ZZ(order))));
        if (leading instanceof ASTSeriesData && ((ASTSeriesData) leading).arg3().argSize() > 0) {
          return leading;
        }
      }
      return series;
    }

    /**
     * Truncate an existing series in the same variable and at the same point down to <code>n</code>
     * orders. Precision can only be dropped, never added: the discarded coefficients are gone, so a
     * higher requested order is silently kept at the order already computed.
     *
     * @return the truncated series, or {@link F#NIL} when nothing needs to change
     */
    private static @AllowNIL IExpr truncateExistingSeries(ASTSeriesData outerSeries, IExpr x, IExpr x0,
        int n) {
      int targetTruncate = n * outerSeries.puiseuxDenominator() + outerSeries.truncationOffset();
      if (targetTruncate >= outerSeries.truncateOrder()) {
        return F.NIL;
      }
      int newNMin = Math.min(outerSeries.minExponent(), targetTruncate);
      int capacity = targetTruncate - newNMin;
      IASTAppendable newList = F.ListAlloc(capacity < 0 ? 1 : capacity + 1);
      for (int j = newNMin; j < targetTruncate; j++) {
        newList.append(outerSeries.coefficient(j));
      }
      return new ASTSeriesData(x, x0, newList, newNMin, targetTruncate,
          outerSeries.puiseuxDenominator());
    }

    /**
     * <code>Series(f, {g, g0, n})</code> for a function expression <code>g</code> like
     * <code>Sin(x)</code>: <code>g</code> is replaced by a new variable <code>t</code> in
     * <code>f</code>, the series of <code>f</code> in <code>t</code> is computed and <code>t</code>
     * is replaced by <code>g</code> again. The remaining occurrences of the variables of
     * <code>g</code> are constants for the expansion: <code>Series(Cos(x), {Sin(x), 0, 2})</code>
     * is <code>Cos(x)</code>.
     *
     * @return {@link F#NIL} if every expansion variable of <code>ast</code> is a variable
     */
    private static @AllowNIL IExpr seriesInSubexpression(final IAST ast, EvalEngine engine) {
      for (int i = 2; i <= ast.argSize(); i++) {
        IExpr iterator = ast.get(i);
        if (!iterator.isList3() && !iterator.isRuleAST()) {
          continue;
        }
        IExpr g = iterator.first();
        if (!g.isAST() || g.isVariable() || !g.isVariable(true) || g.isNumericFunction(true)
            || g.isList()) {
          continue;
        }
        ISymbol t = F.Dummy();
        IAST newIterator = ((IAST) iterator).setAtCopy(1, t);
        IExpr f = F.subst(ast.arg1(), g, t);
        IExpr series = engine.evaluate(ast.setAtCopy(1, f).setAtCopy(i, newIterator));
        if (series.isFreeAST(S.Series) || !series.has(t, true)) {
          return substituteBack(series, t, g);
        }
        return F.NIL;
      }
      return F.NIL;
    }

    /** Replace the variable <code>t</code> by the expression <code>g</code>. */
    private static IExpr substituteBack(IExpr expr, ISymbol t, IExpr g) {
      if (expr instanceof ASTSeriesData) {
        ASTSeriesData series = (ASTSeriesData) expr;
        IExpr x = series.expansionVariable();
        IAST coefficients = series.arg3();
        IASTAppendable newCoefficients = F.ListAlloc(coefficients.argSize());
        for (IExpr c : coefficients) {
          newCoefficients.append(substituteBack(c, t, g));
        }
        return new ASTSeriesData(x.equals(t) ? g : F.subst(x, t, g),
            F.subst(series.expansionPoint(), t, g), newCoefficients, series.minExponent(),
            series.truncateOrder(), series.puiseuxDenominator());
      }
      if (expr.isAST() && expr.has(e -> e instanceof ASTSeriesData, true)) {
        return ((IAST) expr).map(arg -> substituteBack(arg, t, g));
      }
      return F.subst(expr, t, g);
    }

    /** The largest root <code>x^(1/d)</code> for which {@link #seriesOfRootPowers} substitutes. */
    private static final int MAX_ROOT_DENOMINATOR = 6;

    /**
     * <code>Series(f, {x, 0, n})</code> for an <code>f</code> which depends on <code>x</code> only
     * through powers <code>x^(p/d)</code>, like <code>Cos(Sqrt(x))</code>: with
     * <code>x == t^d</code>, <code>f</code> is a function <code>g(t)</code> without roots, whose
     * series to the order <code>d*n+d-1</code> gives the coefficients of the powers of
     * <code>x^(1/d)</code>. If every coefficient of a power which isn't an integer power of
     * <code>x</code> vanishes, the result is the series in <code>x</code> to the order
     * <code>n</code> (<code>Cos(Sqrt(x))</code> is analytic in <code>x</code>), otherwise the
     * Puiseux series beyond <code>x^n</code>. Only for a root of <code>x</code> in the argument of
     * a function: sums, products and powers of roots are left to the general rules.
     *
     * @return {@link F#NIL} if <code>f</code> has another form or <code>g</code> has no Taylor
     *         series
     */
    private static @AllowNIL IExpr seriesOfRootPowers(final IAST ast, EvalEngine engine) {
      if (ast.argSize() != 2 || !ast.arg2().isList3()) {
        return F.NIL;
      }
      final IAST iterator = (IAST) ast.arg2();
      final IExpr x = iterator.arg1();
      final int n = iterator.arg3().toIntDefault();
      if (!x.isSymbol() || !iterator.arg2().isZero() || n < 0 || n > 1000) {
        return F.NIL;
      }
      final IExpr f = ast.arg1();
      int[] d = {1};
      boolean[] valid = {true};
      // the denominators of the exponents of x, and no x outside a power or as a base of a
      // symbolic power
      f.has(e -> {
        if (e.isPower() && e.base().equals(x)) {
          if (e.exponent().isRational()) {
            int den = ((org.matheclipse.core.interfaces.IRational) e.exponent()).denominator()
                .toIntDefault();
            if (den > 0 && den <= MAX_ROOT_DENOMINATOR) {
              d[0] = d[0] / gcd(d[0], den) * den;
            } else {
              valid[0] = false;
            }
          } else {
            valid[0] = false;
          }
        }
        // visit every subexpression
        return false;
      }, true);
      if (!valid[0] || d[0] == 1 || d[0] > MAX_ROOT_DENOMINATOR) {
        return F.NIL;
      }
      // sums, products and powers of roots of x are expanded by the general rules; a root in the
      // argument of a function, like Cos(Sqrt(x)), is substituted here
      if (!f.has(e -> e.isAST() && !e.isPlus() && !e.isTimes() && !e.isPower()
          && e.has(r -> r.isPower() && r.base().equals(x) && !r.exponent().isInteger(), true),
          true)) {
        return F.NIL;
      }
      final int den = d[0];
      final ISymbol t = F.Dummy("t");
      IExpr g = f.replaceAll(e -> {
        if (e.isPower() && e.base().equals(x)) {
          return F.Power(t, ((org.matheclipse.core.interfaces.IRational) e.exponent())
              .multiply(F.ZZ(den)));
        }
        if (e.equals(x)) {
          return F.Power(t, F.ZZ(den));
        }
        return F.NIL;
      }).orElse(f);
      if (!g.isFree(x) || g.has(e -> e.isAST(S.Log) || e.isAST(S.Abs), true)) {
        return F.NIL;
      }
      final int order = den * n + den - 1;
      IExpr tSeries = engine.evaluate(F.Series(g, F.list(t, F.C0, F.ZZ(order))));
      if (!(tSeries instanceof ASTSeriesData)) {
        return F.NIL;
      }
      ASTSeriesData series = (ASTSeriesData) tSeries;
      if (series.puiseuxDenominator() != 1 || !series.expansionVariable().equals(t)
          || !series.expansionPoint().isZero()) {
        return F.NIL;
      }
      int truncate = series.truncateOrder();
      int nMin = series.minExponent();
      for (int j = nMin; j < truncate; j++) {
        if (!series.coefficient(j).isFree(t)) {
          return F.NIL;
        }
      }
      boolean integral = true;
      for (int j = nMin; j < truncate; j++) {
        if (j % den != 0 && !series.coefficient(j).isZero()) {
          integral = false;
          break;
        }
      }
      if (!integral) {
        // a Puiseux series in x^(1/den): a leading exponent between 0 and 1 puts the O term on
        // the first exponent beyond n which differs from it by an integer, Sqrt(x)+... truncates
        // at x^(n+1/2); otherwise it sits on the first multiple of 1/den beyond n
        int puiseuxTruncate = nMin > 0 && nMin < den
            ? nMin + den * (Math.floorDiv(den * n - nMin, den) + 1)
            : den * n + 1;
        puiseuxTruncate = Math.min(truncate, puiseuxTruncate);
        int last = puiseuxTruncate;
        while (last > nMin + 1 && series.coefficient(last - 1).isZero()) {
          last--;
        }
        IASTAppendable coefficients = F.ListAlloc(Math.max(1, last - nMin));
        for (int j = nMin; j < last; j++) {
          coefficients.append(series.coefficient(j));
        }
        return new ASTSeriesData(x, F.C0, coefficients, Math.min(nMin, puiseuxTruncate),
            puiseuxTruncate, den);
      }
      // every power t^j with j < truncate which isn't a power of x is 0
      int xTruncate = Math.floorDiv(truncate - 1, den) + 1;
      int xMin = Math.floorDiv(nMin + den - 1, den);
      if (xMin > xTruncate) {
        xMin = xTruncate;
      }
      IASTAppendable coefficients = F.ListAlloc(Math.max(1, xTruncate - xMin));
      for (int k = xMin; k < xTruncate; k++) {
        coefficients.append(series.coefficient(k * den));
      }
      return new ASTSeriesData(x, F.C0, coefficients, xMin, xTruncate, 1);
    }

    private static int gcd(int a, int b) {
      return b == 0 ? a : gcd(b, a % b);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr oneSided = seriesOfBothSides(ast, engine);
      if (oneSided.isPresent()) {
        return oneSided;
      }
      if (switchesAtExpansionPoint(ast, engine)) {
        // the function has different expansions on the two sides of the point
        return F.NIL;
      }
      IExpr withJumps = seriesWithJumpFactors(ast, engine);
      if (withJumps.isPresent()) {
        return withJumps;
      }
      IExpr inSubexpression = seriesInSubexpression(ast, engine);
      if (inSubexpression.isPresent()) {
        return inSubexpression;
      }
      IExpr rootPowers = seriesOfRootPowers(ast, engine);
      if (rootPowers.isPresent()) {
        return rootPowers;
      }
      // Series(f, {x, x0, n}, Assumptions -> assum); without the option the value of $Assumptions
      // is used, as in Refine, Simplify and Limit
      IAST seriesAST = ast;
      IExpr assumptionOption = S.$Assumptions;
      if (ast.argSize() >= 3 && ast.last().isRuleAST() && ast.last().first() == S.Assumptions) {
        assumptionOption = ast.last().second();
        seriesAST = ast.removeAtCopy(ast.argSize());
      }
      IExpr assumptionExpr = OptionArgs.determineAssumptions(assumptionOption);
      if (!assumptionExpr.isPresent() || !assumptionExpr.isAST()) {
        return reduceRadicalPointCoefficients(
            withoutAbsDerivatives(seriesToOrder(seriesAST, engine), seriesAST), engine);
      }
      IAssumptions oldAssumptions = engine.getAssumptions();
      try {
        final IAssumptions assumptions = IAssumptions.extend(oldAssumptions, assumptionExpr);
        engine.setAssumptions(assumptions);
        IExpr series = withoutAbsDerivatives(seriesToOrder(seriesAST, engine), seriesAST);
        if (series instanceof ASTSeriesData && assumptions != null) {
          // the assumptions also decide the coefficients: Sqrt(a^2) is a for a > 0
          ASTSeriesData data = (ASTSeriesData) series;
          IAST coefficients = data.arg3();
          IASTAppendable refined = F.ListAlloc(coefficients.argSize());
          for (int j = 1; j <= coefficients.argSize(); j++) {
            refined.append(
                AssumptionFunctions.refineAssumptions(coefficients.get(j), assumptions, engine));
          }
          return new ASTSeriesData(data.expansionVariable(), data.expansionPoint(), refined,
              data.minExponent(), data.truncateOrder(), data.puiseuxDenominator());
        }
        return reduceRadicalPointCoefficients(series, engine);
      } finally {
        engine.setAssumptions(oldAssumptions);
      }
    }

    /**
     * Whether <code>Series(f, {x, x0, n})</code> has a function of <code>x</code> which switches its
     * branch at the finite point <code>x0</code>: an <code>If</code>, <code>Which</code>,
     * <code>Boole</code> or <code>Piecewise</code> condition whose comparison has equal sides at
     * <code>x0</code>. <code>If(x &gt; 0, Sin(x), 0)</code> has no series at <code>0</code>;
     * <code>Sign</code> and <code>UnitStep</code> of a series stay factors of the result.
     */
    private static boolean switchesAtExpansionPoint(final IAST ast, EvalEngine engine) {
      if (ast.argSize() < 2 || !ast.arg2().isList3() || !ast.arg2().first().isSymbol()
          || ast.arg1().isList()) {
        // the series of a list is the list of the series
        return false;
      }
      IExpr x = ast.arg2().first();
      IExpr x0 = ast.arg2().second();
      if (x0.isDirectedInfinity() || !x0.isNumericFunction(true)) {
        return false;
      }
      return ast.arg1().has(e -> {
        if (!e.isAST() || e.isFree(x, true)) {
          return false;
        }
        if (e.isAST(S.If) || e.isAST(S.Which) || e.isAST(S.Boole, 2) || e.isAST(S.Piecewise)) {
          return e.has(c -> {
            final int step = c.isFree(x, true) ? 0 : comparisonStep(c);
            for (int i = 1; step > 0 && i + step <= c.argSize(); i += step) {
              if (vanishesAt(F.Subtract(c.getAt(i), c.getAt(i + step)), x, x0, engine)) {
                return true;
              }
            }
            return false;
          }, true);
        }
        return false;
      }, true);
    }

    /**
     * The series of an <code>If</code>, <code>Which</code> or <code>Piecewise</code> which switches
     * from one branch to another at the expansion point <code>x0</code>: the two series as a
     * <code>Piecewise</code>, whose condition <code>x&lt;=x0</code> or <code>x&lt;x0</code> tells
     * which of them has the value at <code>x0</code>.
     *
     * @return {@link F#NIL} if the branches aren't known, if there is no switch, or if the value at
     *         <code>x0</code> belongs to neither side
     */
    private static @AllowNIL IExpr seriesOfBothSides(final IAST ast, EvalEngine engine) {
      if (ast.argSize() < 2 || !ast.arg2().isList3() || !ast.arg2().first().isSymbol()
          || ast.arg2().getAt(3).toIntDefault() == Integer.MIN_VALUE) {
        return F.NIL;
      }
      final IExpr function = ast.arg1();
      final IExpr x = ast.arg2().first();
      final IExpr x0 = ast.arg2().second();
      if (!x0.isSpecialsFree() || !x0.isFree(x)) {
        return F.NIL;
      }
      final IExpr left = branchNextTo(function, x, x0, -1, engine);
      final IExpr center = left.isNIL() ? F.NIL : branchNextTo(function, x, x0, 0, engine);
      final IExpr right = center.isNIL() ? F.NIL : branchNextTo(function, x, x0, 1, engine);
      if (right.isNIL() || left.equals(right) || !center.equals(left) && !center.equals(right)) {
        return F.NIL;
      }
      final IExpr leftSeries = engine.evaluate(ast.setAtCopy(1, left));
      final IExpr rightSeries = engine.evaluate(ast.setAtCopy(1, right));
      if (!leftSeries.isFree(S.Series, true) || !rightSeries.isFree(S.Series, true)) {
        return F.NIL;
      }
      return F.Piecewise(
          F.list(F.list(leftSeries, center.equals(left) ? F.LessEqual(x, x0) : F.Less(x, x0))),
          rightSeries);
    }

    /**
     * The series of a product with factors <code>Sign(u)</code>, <code>UnitStep(u)</code> or
     * <code>HeavisideTheta(u)</code> whose argument vanishes at the expansion point: those factors
     * jump there and have no derivatives, so they stay as functions of the series of their
     * argument. <code>Series(x*Sign(x), {x, 0, 2})</code> is the series of <code>x</code> times
     * <code>Sign</code> of the series of <code>x</code>.
     *
     * @return {@link F#NIL} if there is no such factor
     */
    private static @AllowNIL IExpr seriesWithJumpFactors(final IAST ast, EvalEngine engine) {
      if (ast.argSize() != 2 || !ast.arg2().isList3() || !ast.arg2().first().isSymbol()) {
        return F.NIL;
      }
      IAST spec = (IAST) ast.arg2();
      IExpr x = spec.first();
      IExpr x0 = spec.second();
      if (x0.isDirectedInfinity() || !x0.isNumericFunction(true)) {
        return F.NIL;
      }
      IExpr f = ast.arg1();
      IAST factors = f.isTimes() ? (IAST) f : F.Times(f);
      IASTAppendable rest = F.TimesAlloc(factors.argSize());
      IASTAppendable jumps = F.TimesAlloc(factors.argSize());
      for (IExpr factor : factors) {
        if (factor.isAST1() && (factor.isAST(S.Sign) || factor.isAST(S.UnitStep)
            || factor.isAST(S.HeavisideTheta)) && !factor.first().isFree(x, true)
            && vanishesAt(factor.first(), x, x0, engine)) {
          IExpr argumentSeries = engine.evaluate(F.Series(factor.first(), spec));
          if (!argumentSeries.isFree(S.Series, true)) {
            return F.NIL;
          }
          jumps.append(F.unaryAST1(factor.head(), argumentSeries));
        } else {
          rest.append(factor);
        }
      }
      if (jumps.argSize() == 0) {
        return F.NIL;
      }
      IExpr restSeries = engine.evaluate(F.Series(rest.oneIdentity1(), spec));
      if (!restSeries.isFree(S.Series, true)) {
        return F.NIL;
      }
      jumps.append(1, restSeries);
      return jumps;
    }

    private static boolean vanishesAt(IExpr u, IExpr x, IExpr x0, EvalEngine engine) {
      return engine.evalQuiet(F.subst(u, x, x0)).isZero();
    }

    /**
     * At an expansion point like <code>(-1+Sqrt(1+4*c))/2</code> the coefficients are rational
     * functions of the parameters and the root: bring each one to the form
     * <code>(a+b*Sqrt(d))/e</code> when that is not larger.
     */
    private static IExpr reduceRadicalPointCoefficients(IExpr series, EvalEngine engine) {
      if (!(series instanceof ASTSeriesData)) {
        return series;
      }
      ASTSeriesData data = (ASTSeriesData) series;
      IExpr x0 = data.expansionPoint();
      if (x0.isNumericFunction(true) || !x0.has(
          e -> e.isPower() && e.base().isPlus() && e.exponent().isFraction(), true)) {
        return series;
      }
      IAST coefficients = data.arg3();
      IASTAppendable reduced = F.ListAlloc(coefficients.argSize());
      boolean changed = false;
      for (int j = 1; j <= coefficients.argSize(); j++) {
        IExpr coefficient = coefficients.get(j);
        IExpr r = ASTSeriesData.reduceQuadraticRadical(coefficient, engine);
        if (r.isPresent() && r.leafCount() <= coefficient.leafCount()) {
          reduced.append(r);
          changed |= !r.equals(coefficient);
        } else {
          reduced.append(coefficient);
        }
      }
      if (!changed) {
        return series;
      }
      return new ASTSeriesData(data.expansionVariable(), x0, reduced, data.minExponent(),
          data.truncateOrder(), data.puiseuxDenominator());
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.Assumptions, S.$Assumptions)));
    }

    /** The largest number of orders {@link #seriesToOrder} looks ahead for a leading term. */
    private static final int MAX_LOOK_AHEAD = 32;

    /**
     * The expansion of <code>Series(f, {x, x0, n})</code> to the order <code>n</code>: terms
     * beyond <code>(x-x0)^n</code> are dropped, and a series whose leading term lies beyond the
     * order is the order term of that leading term, like <code>O(x)^4</code> for
     * <code>Series(x^4/(1+x), {x, 0, 2})</code>.
     *
     * @param keepLeadingTerm <code>true</code> for a coefficient of a multivariate series, which
     *        keeps a leading term beyond the order: <code>y^3+O(y)^4</code> instead of
     *        <code>O(y)^4</code>
     */
    private static IExpr seriesToOrder(IAST seriesAST, EvalEngine engine) {
      return seriesToOrder(seriesAST, false, engine);
    }

    private static IExpr seriesToOrder(IAST seriesAST, boolean keepLeadingTerm,
        EvalEngine engine) {
      IExpr result = evaluateSeries(seriesAST, engine);
      if (!(result instanceof ASTSeriesData) || seriesAST.argSize() != 2
          || !seriesAST.arg2().isList3()) {
        return result;
      }
      ASTSeriesData series = (ASTSeriesData) result;
      final IAST iterator = (IAST) seriesAST.arg2();
      final int n = iterator.arg3().toIntDefault();
      if (n == Integer.MIN_VALUE || n > Integer.MAX_VALUE / 2
          || series.puiseuxDenominator() != 1
          || !series.expansionVariable().equals(iterator.arg1())
          || !series.expansionPoint().equals(iterator.arg2())) {
        return result;
      }
      final int target = n + 1;
      int leadIndex = firstNonZeroIndex(series);
      if (leadIndex == Integer.MAX_VALUE) {
        // no term up to the order: look further ahead for the leading term
        for (int order = Math.max(n + 4, 1); order <= n + MAX_LOOK_AHEAD; order *= 2) {
          engine.checkTimeLimit();
          IExpr ahead = evaluateSeries(seriesAST.setAtCopy(2,
              F.list(iterator.arg1(), iterator.arg2(), F.ZZ(order))), engine);
          if (!(ahead instanceof ASTSeriesData)
              || ((ASTSeriesData) ahead).puiseuxDenominator() != 1) {
            break;
          }
          leadIndex = firstNonZeroIndex((ASTSeriesData) ahead);
          if (leadIndex != Integer.MAX_VALUE) {
            series = (ASTSeriesData) ahead;
            break;
          }
        }
        if (leadIndex == Integer.MAX_VALUE) {
          leadIndex = series.truncateOrder();
        }
      }
      if (leadIndex >= target || leadIndex >= series.truncateOrder()) {
        if (keepLeadingTerm && leadIndex < series.truncateOrder()) {
          return new ASTSeriesData(series.expansionVariable(), series.expansionPoint(),
              F.list(series.coefficient(leadIndex)), leadIndex, leadIndex + 1, 1);
        }
        return new ASTSeriesData(series.expansionVariable(), series.expansionPoint(), F.CEmptyList,
            leadIndex, leadIndex, 1);
      }
      if (series.truncateOrder() > target) {
        IASTAppendable coefficients = F.ListAlloc(target - series.minExponent());
        for (int j = series.minExponent(); j < target; j++) {
          coefficients.append(series.coefficient(j));
        }
        return new ASTSeriesData(series.expansionVariable(), series.expansionPoint(), coefficients,
            series.minExponent(), target, 1);
      }
      return series;
    }

    /**
     * <code>Abs, Re, Im, Arg</code> and <code>Conjugate</code> have no complex derivative: a result
     * which contains derivatives of them is replaced by the function itself. <code>Sign(u)</code>
     * and <code>Mod(u,m)</code> become the function of the series of <code>u</code>.
     */
    private static @AllowNIL IExpr withoutAbsDerivatives(IExpr series, IAST seriesAST) {
      if (!series.isPresent() || series.isFree(Series::isNonAnalyticDerivative, true)) {
        return series;
      }
      final IExpr function = seriesAST.arg1();
      final EvalEngine engine = EvalEngine.get();
      if (seriesAST.isAST2() && seriesAST.arg2().isList3()) {
        final IAST iterator = (IAST) seriesAST.arg2();
        if (function.isAST(S.Sign, 2) || function.isAST(S.Mod, 3)
            && function.second().isFree(iterator.arg1())) {
          final IExpr argument = engine.evaluate(F.Series(function.first(), iterator));
          return argument instanceof ASTSeriesData ? ((IAST) function).setAtCopy(1, argument)
              : function;
        }
      }
      return function;
    }

    private static boolean isNonAnalyticDerivative(IExpr y) {
      if (!y.isAST() || !y.head().isAST1() || !y.head().head().isAST(S.Derivative)) {
        return false;
      }
      final IExpr head = y.head().first();
      return head == S.Abs || head == S.Re || head == S.Im || head == S.Arg
          || head == S.Conjugate || head == S.Sign || head == S.Mod || head == S.Clip;
    }

    /**
     * The expression with every <code>Clip</code>, <code>Ramp</code>, <code>If</code>,
     * <code>Which</code> and <code>Piecewise</code> replaced by the piece which it has next to the
     * point <code>x0</code>.
     *
     * @return {@link F#NIL} if there is none whose piece is known
     */
    private static @AllowNIL IExpr pieceNextTo(IExpr expr, IExpr x, IExpr x0, EvalEngine engine) {
      return expr.replaceAll(y -> {
        if (y.isAST(S.Clip)) {
          return clipNextTo((IAST) y, x, x0, engine);
        }
        if (y.isAST(S.Ramp, 2)) {
          return rampNextTo(y.first(), x, x0, engine);
        }
        final IExpr branch = branchNextTo(y, x, x0, 0, engine);
        if (branch.isNIL() || !branch.equals(branchNextTo(y, x, x0, -1, engine))
            || !branch.equals(branchNextTo(y, x, x0, 1, engine))) {
          return F.NIL;
        }
        // the branch may have pieces of its own
        return pieceNextTo(branch, x, x0, engine).orElse(branch);
      });
    }

    /**
     * The branch of an <code>If</code>, <code>Which</code> or <code>Piecewise</code>: the one of
     * the first condition which is true, if all conditions before it are false. A branch which is
     * such an expression itself is replaced by its branch.
     *
     * @param side <code>-1</code> for the branch next to <code>x0</code> on the left, <code>0</code>
     *        at <code>x0</code> and <code>1</code> on the right
     * @return {@link F#NIL} for other expressions, and if the branch isn't known
     */
    private static @AllowNIL IExpr branchNextTo(IExpr expr, IExpr x, IExpr x0, int side,
        EvalEngine engine) {
      IExpr branch = F.NIL;
      if (expr.isAST(S.If, 3, 5)) {
        final IExpr value = conditionNextTo(expr.first(), x, x0, side, engine);
        branch = value.isTrue() ? expr.second()
            : value.isFalse() && expr.argSize() >= 3 ? expr.getAt(3) : F.NIL;
      } else if (expr.isAST(S.Which) && (expr.argSize() & 1) == 0) {
        for (int i = 1; i < expr.argSize(); i += 2) {
          final IExpr value = conditionNextTo(expr.getAt(i), x, x0, side, engine);
          if (!value.isFalse()) {
            branch = value.isTrue() ? expr.getAt(i + 1) : F.NIL;
            break;
          }
        }
      } else if (expr.isAST(S.Piecewise, 2, 3) && expr.first().isListOfLists()) {
        branch = expr.isAST2() ? expr.second() : F.C0;
        for (IExpr piece : (IAST) expr.first()) {
          final IExpr value = piece.isList2() //
              ? conditionNextTo(piece.second(), x, x0, side, engine)
              : F.NIL;
          if (!value.isFalse()) {
            branch = value.isTrue() ? piece.first() : F.NIL;
            break;
          }
        }
      }
      return branch.isPresent() ? branchNextTo(branch, x, x0, side, engine).orElse(branch) : F.NIL;
    }

    /**
     * The value <code>True</code> or <code>False</code> of a condition next to <code>x0</code> on
     * the given side, or at <code>x0</code> for the side <code>0</code>.
     *
     * @return {@link F#NIL} if the value isn't known
     */
    private static @AllowNIL IExpr conditionNextTo(IExpr condition, IExpr x, IExpr x0, int side,
        EvalEngine engine) {
      if (condition.isFree(x)) {
        final IExpr value = engine.evalQuiet(condition);
        return value.isTrue() || value.isFalse() ? value : F.NIL;
      }
      if (condition.isAnd() || condition.isOr() || condition.isNot()) {
        final IASTMutable values = ((IAST) condition).copy();
        for (int i = 1; i < values.size(); i++) {
          final IExpr value = conditionNextTo(values.get(i), x, x0, side, engine);
          if (value.isNIL()) {
            return F.NIL;
          }
          values.set(i, value);
        }
        return engine.evaluate(values);
      }
      final int step = comparisonStep(condition);
      if (step == 0 || mayJump(condition)) {
        return F.NIL;
      }
      boolean isTrue = true;
      for (int i = 1; i + step <= condition.argSize(); i += step) {
        final int sign =
            signNextTo(condition.getAt(i), condition.getAt(i + step), x, x0, side, engine);
        if (sign == Integer.MIN_VALUE) {
          return F.NIL;
        }
        final IExpr relation = step == 2 ? condition.getAt(i + 1) : condition.head();
        if (relation == S.Less) {
          isTrue &= sign < 0;
        } else if (relation == S.LessEqual) {
          isTrue &= sign <= 0;
        } else if (relation == S.Greater) {
          isTrue &= sign > 0;
        } else if (relation == S.GreaterEqual) {
          isTrue &= sign >= 0;
        } else if (relation == S.Equal) {
          isTrue &= sign == 0;
        } else if (relation == S.Unequal) {
          isTrue &= sign != 0;
        } else {
          return F.NIL;
        }
      }
      return F.booleSymbol(isTrue);
    }

    /**
     * The distance between the sides of a comparison: <code>1</code> for <code>a &lt; x &lt; b</code>
     * and <code>2</code> for <code>Inequality(a, LessEqual, x, Less, b)</code>, <code>0</code> if
     * <code>expr</code> isn't a comparison.
     */
    private static int comparisonStep(IExpr expr) {
      if (expr.isAST(S.Equal, 3) || expr.isAST(S.Unequal, 3)) {
        return 1;
      }
      if (expr.argSize() >= 2 && (expr.isAST(S.Less) || expr.isAST(S.LessEqual)
          || expr.isAST(S.Greater) || expr.isAST(S.GreaterEqual))) {
        return 1;
      }
      return expr.isAST(S.Inequality) && expr.argSize() >= 3 && (expr.argSize() & 1) == 1 ? 2 : 0;
    }

    /** The derivatives which are looked at for the sign of a function next to one of its zeros. */
    private static final int MAX_ZERO_ORDER = 4;

    /**
     * The sign of the real valued <code>a-b</code> next to <code>x0</code> on the given side, or at
     * <code>x0</code> for the side <code>0</code>. If <code>a-b</code> vanishes at <code>x0</code>,
     * its first derivative which doesn't vanish there gives the sign.
     *
     * @return {@link Integer#MIN_VALUE} if the sign isn't known
     */
    private static int signNextTo(IExpr a, IExpr b, IExpr x, IExpr x0, int side,
        EvalEngine engine) {
      final IExpr a0 = engine.evalQuiet(F.subst(a, x, x0));
      final IExpr b0 = engine.evalQuiet(F.subst(b, x, x0));
      if (!a0.isSpecialsFree() || !b0.isSpecialsFree()) {
        return Integer.MIN_VALUE;
      }
      if (engine.evalTrue(F.Less(a0, b0))) {
        return -1;
      }
      if (engine.evalTrue(F.Greater(a0, b0))) {
        return 1;
      }
      IExpr derivative = F.Subtract(a, b);
      if (!vanishesAt(derivative, x, x0, engine)) {
        return Integer.MIN_VALUE;
      }
      if (side == 0) {
        return 0;
      }
      for (int k = 1; k <= MAX_ZERO_ORDER; k++) {
        derivative = engine.evalQuiet(F.D(derivative, x));
        final IExpr value = engine.evalQuiet(F.subst(derivative, x, x0));
        if (!value.isZero()) {
          final int sign = value.isPositiveResult() ? 1 : value.isNegativeResult() ? -1 : 0;
          return sign == 0 ? Integer.MIN_VALUE : (k & 1) == 1 ? sign * side : sign;
        }
      }
      return Integer.MIN_VALUE;
    }

    /** Whether the value of <code>u</code> at a point may differ from its values next to it. */
    private static boolean mayJump(IExpr u) {
      return u.has(y -> y instanceof ASTSeriesData || y.isAST(S.Sign) || y.isAST(S.If)
          || y.isAST(S.Which) || LeadTerm.isDiscontinuousHead(y.head()), true);
    }

    /**
     * <code>Clip(u)</code>, <code>Clip(u,{min,max})</code> or
     * <code>Clip(u,{min,max},{below,above})</code> next to the point <code>x0</code>: <code>u</code>
     * or one of the constants.
     *
     * @return {@link F#NIL} if <code>u</code> may jump at <code>x0</code>, or if its value there
     *         isn't known to be real and different from both limits
     */
    private static @AllowNIL IExpr clipNextTo(IAST clip, IExpr x, IExpr x0, EvalEngine engine) {
      final int argSize = clip.argSize();
      if (argSize < 1 || argSize > 3 || clip.arg1().isFree(x)
          || argSize >= 2 && !clip.arg2().isList2() || argSize == 3 && !clip.arg3().isList2()) {
        return F.NIL;
      }
      final IExpr u = clip.arg1();
      final IExpr min = argSize == 1 ? F.CN1 : clip.arg2().first();
      final IExpr max = argSize == 1 ? F.C1 : clip.arg2().second();
      if (!min.isFree(x) || !max.isFree(x) || mayJump(u)) {
        return F.NIL;
      }
      final IExpr u0 = engine.evalQuiet(F.subst(u, x, x0));
      if (!u0.isRealResult() || !u0.isSpecialsFree()) {
        return F.NIL;
      }
      if (engine.evalTrue(F.Greater(u0, max))) {
        return argSize == 3 ? clip.arg3().second() : max;
      }
      if (engine.evalTrue(F.Less(u0, min))) {
        return argSize == 3 ? clip.arg3().first() : min;
      }
      return engine.evalTrue(F.And(F.Greater(u0, min), F.Less(u0, max))) ? u : F.NIL;
    }

    /** <code>Ramp(u)</code> next to a point where <code>u</code> is real and not zero. */
    private static @AllowNIL IExpr rampNextTo(IExpr u, IExpr x, IExpr x0, EvalEngine engine) {
      if (u.isFree(x) || mayJump(u)) {
        return F.NIL;
      }
      final IExpr u0 = engine.evalQuiet(F.subst(u, x, x0));
      if (!u0.isRealResult() || !u0.isSpecialsFree()) {
        return F.NIL;
      }
      return engine.evalTrue(F.Less(u0, F.C0)) ? F.C0
          : engine.evalTrue(F.Greater(u0, F.C0)) ? u : F.NIL;
    }

    /** <code>Clip(u)</code> whose <code>u</code> has a symbolic value at <code>x0</code>. */
    private static boolean isClipAtSymbolicPoint(IExpr y, IExpr x, IExpr x0, EvalEngine engine) {
      if (!y.isAST(S.Clip, 2) || y.first().isFree(x)
          || y.first().has(e -> e instanceof ASTSeriesData, true)) {
        return false;
      }
      final IExpr u0 = engine.evalQuiet(F.subst(y.first(), x, x0));
      return u0.isSpecialsFree() && !u0.isNumericFunction(true);
    }

    /**
     * The coefficient <code>c</code> of an argument <code>c*x</code>, if its sign is known.
     *
     * @return {@link F#NIL} otherwise
     */
    private static @AllowNIL IExpr scaleOf(IExpr arg, IExpr x, EvalEngine engine) {
      IExpr c = engine.evaluate(F.Divide(arg, x));
      if (!c.isFree(x) || !(c.isPositiveResult() || c.isNegativeResult())) {
        return F.NIL;
      }
      return c;
    }

    /**
     * <code>WhittakerM(k, m, u)</code> written as
     * <code>E^(-u/2)*u^(m+1/2)*Hypergeometric1F1(1/2+m-k, 1+2*m, u)</code>; at <code>Infinity</code>
     * only if the hypergeometric function is a polynomial. <code>WhittakerW(k, m, u)</code> written
     * as <code>E^(-u/2)*u^(m+1/2)*HypergeometricU(1/2+m-k, 1+2*m, u)</code>, at <code>0</code> and
     * at <code>Infinity</code> only if <code>HypergeometricU</code> is a polynomial.
     *
     * @return {@link F#NIL} if a WhittakerM or WhittakerW can't be rewritten
     */
    private static @AllowNIL IExpr whittakerMAsHypergeometric(IExpr expr, IExpr x, boolean atInfinity,
        EvalEngine engine) {
      final boolean[] failed = new boolean[] {false};
      IExpr rewritten = F.subst(expr, y -> {
        if (isWhittaker(y, x)) {
          IExpr k = y.first();
          IExpr m = y.second();
          IExpr u = ((IAST) y).arg3();
          if (!k.isFree(x) || !m.isFree(x)) {
            failed[0] = true;
            return F.NIL;
          }
          final boolean whittakerW = y.isAST(S.WhittakerW, 4);
          IExpr a = engine.evaluate(F.Plus(F.C1D2, m, F.Negate(k)));
          boolean polynomial = a.isInteger() && !a.isPositive();
          if (!m.isRational() || ((atInfinity || whittakerW) && !polynomial)) {
            // a symbolic m gives the power x^(m+1/2), whose exponent the expansion needs to know;
            // HypergeometricU which is no polynomial has a logarithm or a power x^(-2*m) at 0
            failed[0] = true;
            return F.NIL;
          }
          IExpr b = F.Plus(F.C1, F.Times(F.C2, m));
          return F.Times(F.Exp(F.Times(F.CN1D2, u)), F.Power(u, F.Plus(m, F.C1D2)),
              whittakerW ? F.HypergeometricU(a, b, u) : F.Hypergeometric1F1(a, b, u));
        }
        return F.NIL;
      });
      return failed[0] || rewritten.equals(expr) ? F.NIL : engine.evaluate(rewritten);
    }

    /**
     * The asymptotic expansion
     * <code>WhittakerW(k, m, x) ~ E^(-x/2)*x^k*Sum(Pochhammer(1/2+m-k, j)*Pochhammer(1/2-m-k, j)/j!*(-x)^(-j))</code>
     * at <code>Infinity</code>, with enough terms for the order <code>n</code>.
     *
     * @return {@link F#NIL} if <code>function</code> is not <code>WhittakerW(k, m, x)</code> with a
     *         rational <code>k</code> and an <code>m</code> free of <code>x</code>
     */
    private static @AllowNIL IExpr whittakerWAsymptotic(IExpr function, IExpr x, int n, EvalEngine engine) {
      if (!function.isAST(S.WhittakerW, 4) || !((IAST) function).arg3().equals(x)) {
        return F.NIL;
      }
      IExpr k = function.first();
      IExpr m = function.second();
      if (!k.isRational() || !m.isFree(x)) {
        return F.NIL;
      }
      // the terms x^(k-j) down to the order n: a positive k needs about k more terms
      double kValue = ((IRational) k).doubleValue();
      int terms = n + 2 + (kValue > 0 ? (int) Math.ceil(kValue) : 0);
      if (terms > MAX_ASYMPTOTIC_TERMS) {
        return F.NIL;
      }
      IExpr a1 = engine.evaluate(F.Plus(F.C1D2, m, F.Negate(k)));
      IExpr a2 = engine.evaluate(F.Plus(F.C1D2, F.Negate(m), F.Negate(k)));
      IASTAppendable sum = F.PlusAlloc(terms + 1);
      // c(j) = c(j-1)*(a1+j-1)*(a2+j-1)/(-j), c(0) = 1
      IExpr coefficient = F.C1;
      sum.append(F.C1);
      for (int j = 1; j <= terms; j++) {
        IInteger jMinus1 = F.ZZ(j - 1);
        coefficient = engine.evaluate(F.Times(coefficient, F.Plus(a1, jMinus1), F.Plus(a2, jMinus1),
            F.QQ(-1, j)));
        sum.append(F.Times(coefficient, F.Power(x, F.ZZ(-j))));
      }
      return engine.evaluate(F.Times(F.Exp(F.Times(F.CN1D2, x)), F.Power(x, k), sum));
    }

    /** The largest number of terms {@link #whittakerWAsymptotic} writes out. */
    private static final int MAX_ASYMPTOTIC_TERMS = 100;

    /** Test for <code>WhittakerM(k, m, u)</code> or <code>WhittakerW(k, m, u)</code> with x in u. */
    private static boolean isWhittaker(IExpr y, IExpr x) {
      return (y.isAST(S.WhittakerM, 4) || y.isAST(S.WhittakerW, 4)) && !y.isFree(x);
    }

    /**
     * The series of a product of <code>E^z</code> and <code>Gamma(a, z)</code> or
     * <code>ExpIntegralE(m, z)</code>, or of <code>E^(-z)</code> and
     * <code>ExpIntegralEi(z)</code>, with integers <code>a</code> and <code>m</code> where
     * <code>z</code> is <code>c*x^k</code> at <code>Infinity</code> or <code>c/(x-x0)^k</code> at a
     * finite <code>x0</code>, or a polynomial in <code>x</code> or <code>1/(x-x0)</code>. The
     * exponential factors cancel:
     * <code>E^z*ExpIntegralE(m, z) ~ Sum((-1)^j*Pochhammer(m, j)/z^(j+1))</code> (DLMF 8.20.2).
     * Terms smaller than every power, like <code>I*Pi*E^z</code> for a negative <code>z</code>, are
     * dropped. A further factor may be a power of <code>x-x0</code>.
     *
     * @return {@link F#NIL} if the product has not this form
     */
    private static @AllowNIL IExpr scaledExponentialIntegral(IAST times, IExpr x, IExpr x0, int n,
        EvalEngine engine) {
      final Predicate<IExpr> isIntegral = f -> (f.isAST(S.Gamma, 3) || f.isAST(S.ExpIntegralE, 3))
          && f.first().isInteger() && !f.second().isFree(x)
          || f.isAST(S.ExpIntegralEi, 2) && !f.first().isFree(x);
      if (!x0.isInfinity() && x0.isDirectedInfinity() || !times.exists(isIntegral)) {
        return F.NIL;
      }
      // t is 1/x at Infinity and x-x0 at a finite point
      final ISymbol t = F.Dummy("t");
      final IExpr product = engine.evaluate(
          F.subst(times, x, x0.isInfinity() ? F.Power(t, F.CN1) : F.Plus(x0, t)));
      if (!product.isTimes()) {
        return F.NIL;
      }
      IExpr integral = F.NIL;
      final IASTAppendable exponents = F.PlusAlloc(4);
      final IASTAppendable factors = F.TimesAlloc(4);
      for (IExpr factor : (IAST) product) {
        if (factor.isAST(S.Gamma, 3) || factor.isAST(S.ExpIntegralE, 3)
            || factor.isAST(S.ExpIntegralEi, 2)) {
          if (integral.isPresent()) {
            return F.NIL;
          }
          integral = factor;
        } else if (factor.isPower() && factor.base().isE()) {
          exponents.append(factor.exponent());
        } else {
          factors.append(factor);
        }
      }
      if (integral.isNIL()) {
        return F.NIL;
      }
      final boolean isEi = integral.isAST(S.ExpIntegralEi, 2);
      final boolean isGamma = integral.isAST(S.Gamma, 3);
      // Ei(u) is -E1(-u) up to a constant, Gamma(a, z) is z^a*E(1-a, z)
      final IExpr z =
          isEi ? engine.evaluate(F.Negate(integral.first())) : integral.second();
      final int index = isEi ? 1
          : F.isPresent(integral.first().toIntDefault())
              ? isGamma ? 1 - integral.first().toIntDefault() : integral.first().toIntDefault()
              : Config.INVALID_INT;
      final IExpr constant =
          engine.evaluate(F.Expand(F.Subtract(exponents.oneIdentity0(), z)));
      if (F.isNotPresent(index) || Math.abs((long) index) > MAX_ASYMPTOTIC_TERMS
          || !constant.isFree(t)) {
        return F.NIL;
      }
      if (isEi && !isExponentialDominant(integral.first(), t, x0.isInfinity(), engine)) {
        return F.NIL;
      }
      final int[] exponent = new int[1];
      final IExpr c = monomialCoefficient(z, t, exponent);
      if (c.isNIL()) {
        final IExpr scale =
            monomialCoefficient(engine.evaluate(factors.oneIdentity1()), t, exponent);
        return scale.isNIL() ? F.NIL
            : scaledExponentialIntegral(z, index, isGamma ? 1 - index : 0,
                F.Times(isEi ? F.CN1 : F.C1, F.Exp(constant), scale), exponent[0], t, x, x0, n,
                engine);
      }
      if (isGamma) {
        factors.append(F.Power(z, F.ZZ(1 - index)));
      }
      final long k = -(long) exponent[0];
      final IExpr scale = monomialCoefficient(engine.evaluate(factors.oneIdentity1()), t, exponent);
      final long shift = exponent[0];
      if (c.isNIL() || scale.isNIL() || k < 1) {
        return F.NIL;
      }
      // the term j has the order k*(j+1)+shift
      final long first = k + shift;
      final long end = Math.max(n + 1L, first + 1);
      if (end - first > MAX_ASYMPTOTIC_TERMS || Math.abs(first) > Short.MAX_VALUE) {
        return F.NIL;
      }
      final IASTAppendable coefficients = F.ListAlloc((int) (end - first));
      IExpr coefficient = engine.evaluate(F.Times(isEi ? F.CN1 : F.C1, F.Exp(constant), scale,
          F.Power(c, F.CN1)));
      for (long order = first; order < end; order++) {
        if ((order - first) % k != 0) {
          coefficients.append(F.C0);
          continue;
        }
        coefficients.append(coefficient);
        final long j = (order - first) / k;
        coefficient =
            engine.evaluate(F.Times(F.CN1, F.ZZ(index + j), F.Power(c, F.CN1), coefficient));
      }
      return new ASTSeriesData(x, x0, coefficients, (int) first, (int) end, 1);
    }

    /**
     * Whether <code>E^(-u)*ExpIntegralEi(u)</code> has a series in powers of <code>t</code>.
     * <code>ExpIntegralEi(u)</code> is <code>-ExpIntegralE(1,-u)</code> for a real <code>u</code>,
     * up to a constant which is small against <code>E^u</code> for a positive one, and
     * <code>I*Pi*Sign(Im(u))-ExpIntegralE(1,-u)</code> for the other numbers. The product
     * <code>I*Pi*E^(-u)</code> gets small only if the real part of <code>u</code> grows: it
     * oscillates for <code>u = I/t</code> and grows for <code>u = I-1/t</code>. Symbolic
     * coefficients are taken as real.
     *
     * @param u a polynomial in <code>1/t</code>
     * @param oneSided <code>true</code> if <code>t</code> is positive, <code>false</code> if it has
     *        both signs
     */
    private static boolean isExponentialDominant(IExpr u, ISymbol t, boolean oneSided,
        EvalEngine engine) {
      final IExpr polynomial = engine.evaluate(F.Expand(F.subst(u, t, F.Power(t, F.CN1))));
      if (!polynomial.isPolynomial(t)) {
        return false;
      }
      if (engine.evaluate(F.ComplexExpand(F.Im(polynomial))).isZero()) {
        return true;
      }
      final int degree = engine.evaluate(F.Exponent(polynomial, t)).toIntDefault();
      if (degree < 1 || !oneSided && (degree & 1) != 0) {
        return false;
      }
      final IExpr leading = F.Coefficient(polynomial, t, F.ZZ(degree));
      return engine.evaluate(F.ComplexExpand(F.Re(leading))).isPositiveResult();
    }

    /**
     * The series of <code>factor*t^shift*z^p*E^z*ExpIntegralE(m, z)</code> for a polynomial
     * <code>z</code> in <code>1/t</code> like <code>1+1/t</code>: with <code>w = 1/z</code> it is the
     * one of <code>factor*t^shift*z^p*w*(1-m*w*(1-(m+1)*w*(1-...)))</code>.
     *
     * @param t the small variable <code>1/x</code> or <code>x-x0</code>
     */
    private static @AllowNIL IExpr scaledExponentialIntegral(IExpr z, int m, int p, IExpr factor,
        int shift, ISymbol t, IExpr x, IExpr x0, int n, EvalEngine engine) {
      final IExpr polynomial = engine.evaluate(F.Expand(F.subst(z, t, F.Power(t, F.CN1))));
      final int k = polynomial.isPolynomial(t)
          ? engine.evaluate(F.Exponent(polynomial, t)).toIntDefault()
          : Config.INVALID_INT;
      if (F.isNotPresent(k) || k < 1) {
        return F.NIL;
      }
      // the order of the leading term, and the orders after it
      final long first = (1L - p) * k + shift;
      final long orders = Math.max(n - first, 0L);
      if (orders > MAX_ASYMPTOTIC_TERMS || Math.abs(first) > Short.MAX_VALUE) {
        return F.NIL;
      }
      final IExpr w =
          engine.evaluate(F.Series(F.Power(z, F.CN1), F.List(t, F.C0, F.ZZ(k + orders))));
      if (!(w instanceof ASTSeriesData)) {
        return F.NIL;
      }
      IExpr sum = F.C1;
      for (long j = orders / k + 1L; j >= 1L; j--) {
        engine.checkTimeLimit();
        sum = engine.evaluate(F.Plus(F.C1, F.Times(F.ZZ(1L - m - j), w, sum)));
      }
      final IExpr result = engine.evaluate(F.Series(
          F.Times(F.Normal(F.Times(w, sum)), factor, F.Power(t, F.ZZ(shift)), F.Power(z, F.ZZ(p))),
          F.List(t, F.C0, F.ZZ(first + orders))));
      if (!(result instanceof ASTSeriesData)
          || ((ASTSeriesData) result).puiseuxDenominator() != 1) {
        return F.NIL;
      }
      final ASTSeriesData series = (ASTSeriesData) result;
      final IASTAppendable coefficients = F.ListAlloc((int) orders + 1);
      for (long i = first; i <= first + orders; i++) {
        coefficients.append(series.coefficient((int) i));
      }
      return new ASTSeriesData(x, x0, coefficients, (int) first, (int) (first + orders) + 1, 1);
    }

    /**
     * The coefficient <code>c</code> of <code>c*t^k</code> with an integer <code>k</code>.
     *
     * @param exponent <code>exponent[0]</code> is set to <code>k</code>
     * @return {@link F#NIL} if <code>f</code> has not this form
     */
    private static @AllowNIL IExpr monomialCoefficient(IExpr f, IExpr t, int[] exponent) {
      exponent[0] = 0;
      final IAST factors = f.isTimes() ? (IAST) f : F.Times(f);
      final IASTAppendable constants = F.TimesAlloc(factors.argSize());
      long k = 0;
      for (IExpr factor : factors) {
        if (factor.isFree(t)) {
          constants.append(factor);
        } else if (factor.equals(t)) {
          k++;
        } else if (factor.isPower() && factor.base().equals(t)
            && F.isPresent(factor.exponent().toIntDefault())) {
          k += factor.exponent().toIntDefault();
        } else {
          return F.NIL;
        }
      }
      if (Math.abs(k) > Short.MAX_VALUE) {
        return F.NIL;
      }
      exponent[0] = (int) k;
      return constants.oneIdentity1();
    }

    /**
     * The asymptotic series of <code>factor*x^k0*SinIntegral(c*x)</code> and
     * <code>factor*x^k0*CosIntegral(c*x)</code> with <code>c &gt; 0</code> for
     * <code>x -&gt; Infinity</code> (DLMF 6.2.17 and 6.12.3):
     *
     * <pre>
     * SinIntegral(z) == Pi/2 - f(z)*Cos(z) - g(z)*Sin(z)
     * CosIntegral(z) == f(z)*Sin(z) - g(z)*Cos(z)
     * f(z) ~ Sum((-1)^k*(2*k)!/z^(2*k+1), {k,0,Infinity})
     * g(z) ~ Sum((-1)^k*(2*k+1)!/z^(2*k+2), {k,0,Infinity})
     * </pre>
     */
    private static @AllowNIL IExpr trigIntegralAsymptotic(IAST function, IExpr factor, int k0,
        IExpr x, int n, EvalEngine engine) {
      final IExpr c = scaleOf(function.arg1(), x, engine);
      // the terms up to (1/x)^terms of the function give the ones up to (1/x)^n of the product
      final long terms = (long) n + k0;
      if (c.isNIL() || !c.isPositiveResult() || terms < 1 || terms > MAX_ASYMPTOTIC_TERMS) {
        return F.NIL;
      }
      final IExpr z = engine.evaluate(
          F.Series(F.Times(c, x), F.List(x, F.CInfinity, F.ZZ(terms))));
      // the coefficients of (1/x)^1, (1/x)^2,...: the odd ones belong to f, the even ones to g
      final IASTAppendable f = F.ListAlloc((int) terms);
      final IASTAppendable g = F.ListAlloc((int) terms);
      for (int k = 1; k <= terms; k++) {
        final IExpr coefficient = engine.evaluate(F.Times((k - 1 & 2) == 0 ? F.C1 : F.CN1, factor,
            F.ZZ(k - 1).factorial(), F.Power(c, F.ZZ(-k))));
        f.append((k & 1) == 1 ? coefficient : F.C0);
        g.append((k & 1) == 0 ? coefficient : F.C0);
      }
      final boolean isSin = function.isAST(S.SinIntegral, 2);
      final IExpr fSeries = new ASTSeriesData(x, F.CInfinity, f, 1 - k0, n + 1, 1);
      final IExpr minusG =
          F.Negate(new ASTSeriesData(x, F.CInfinity, g, 1 - k0, n + 1, 1));
      return engine.evaluate(isSin
          ? F.Plus(k0 == 0 ? F.Times(factor, F.CPiHalf)
              : F.Series(F.Times(factor, F.CPiHalf, F.Power(x, F.ZZ(k0))),
                  F.List(x, F.CInfinity, F.ZZ(n))),
              F.Times(F.Cos(z), F.Negate(fSeries)), F.Times(F.Sin(z), minusG))
          : F.Plus(F.Times(F.Sin(z), fSeries), F.Times(F.Cos(z), minusG)));
    }

    /**
     * Expansions at <code>Infinity</code> which the substitution <code>x -&gt; 1/x</code> can't
     * do: <code>ArcSinh(c*x)</code> and <code>ArcCosh(c*x)</code> have a logarithm in their
     * leading term, <code>ExpIntegralE(1, c*x)</code>, <code>Gamma(0, c*x)</code>,
     * <code>ExpIntegralEi(c*x)</code> and a product with a factor <code>E^u</code> (<code>u</code>
     * a polynomial in <code>x</code>) have an exponential factor, which is kept in front of the
     * series as for <code>Gamma</code>. <code>HypergeometricU(a, b, x)</code> has the
     * factor <code>x^(-a)</code>. The sign of <code>c</code> has to be known.
     *
     * @return {@link F#NIL} if <code>function</code> is not of one of these forms
     */
    private static @AllowNIL IExpr asymptoticAtInfinity(IExpr function, IExpr x, int n, EvalEngine engine) {
      final IAST iterator = F.List(x, F.CInfinity, F.ZZ(n));
      IExpr bessel = BesselSeriesAtInfinity.series(function, x, n, engine);
      if (bessel.isPresent()) {
        return engine.evaluate(bessel);
      }
      if (function.isAST(S.HypergeometricU, 4) && ((IAST) function).arg3().equals(x)
          && function.first().isFree(x) && function.second().isFree(x)
          && n < MAX_ASYMPTOTIC_TERMS) {
        // HypergeometricU(a, b, x) ~ x^(-a)*Sum(Pochhammer(a,k)*Pochhammer(1+a-b,k)/k!*(-1/x)^k)
        // (DLMF 13.7.3)
        IExpr a = function.first();
        IExpr a1 = engine.evaluate(F.Plus(F.C1, a, F.Negate(function.second())));
        // a rational a: the series of x^(-a)*Sum(...) is truncated at an absolute order like the
        // series of other powers; the terms up to (1/x)^(n+1-a) are enough
        int floor = a.isRational() ? ((IRational) a).floor().toIntDefault(Integer.MIN_VALUE) : 0;
        // at least the leading term x^(-a), which may lie beyond the order n
        int terms = a.isRational() ? Math.max(n + 1 - floor, 0) : n;
        if (floor == Integer.MIN_VALUE || terms > MAX_ASYMPTOTIC_TERMS) {
          return F.NIL;
        }
        IASTAppendable coefficients = F.ListAlloc(Math.max(terms, 0) + 1);
        if (n < 0 && !a.isRational()) {
          return F.NIL;
        }
        IExpr coefficient = F.C1;
        for (int k = 0; k <= terms; k++) {
          if (k > 0) {
            IInteger kMinus1 = F.ZZ(k - 1);
            coefficient = engine.evaluate(F.Times(coefficient, F.Plus(a, kMinus1),
                F.Plus(a1, kMinus1), F.QQ(-1, k)));
          }
          coefficients.append(coefficient);
        }
        if (a.isRational()) {
          IASTAppendable sum = F.PlusAlloc(coefficients.argSize());
          for (int k = 1; k < coefficients.size(); k++) {
            sum.append(F.Times(coefficients.get(k), F.Power(x, F.Subtract(F.Negate(a), F.ZZ(k - 1)))));
          }
          IExpr series = engine.evaluate(F.Series(sum.oneIdentity0(), iterator));
          return series instanceof ASTSeriesData ? series : F.NIL;
        }
        return F.Times(F.Power(x, F.Negate(a)),
            new ASTSeriesData(x, F.CInfinity, coefficients, 0, n + 1, 1));
      }
      if (function.isAST(S.HermiteH, 3) && function.second().equals(x)
          && !function.first().isInteger() && function.first().isFree(x)) {
        // HermiteH(v, x) ~ (2*x)^v*Sum((-1)^k*v*(v-1)*...*(v-2*k+1)/k!*(2*x)^(-2*k))
        IExpr v = function.first();
        IASTAppendable sum = F.PlusAlloc(n / 2 + 2);
        for (int k = 0; 2 * k <= n + 1; k++) {
          IASTAppendable term = F.TimesAlloc(2 * k + 3);
          term.append(F.QQ((k & 1) == 1 ? -1 : 1, 1).divide(F.ZZ(k).factorial()));
          for (int j = 0; j < 2 * k; j++) {
            term.append(F.Subtract(v, F.ZZ(j)));
          }
          term.append(F.Power(F.Times(F.C2, x), F.ZZ(-2 * k)));
          sum.append(term);
        }
        IExpr series = engine.evaluate(F.Series(sum, iterator));
        if (!(series instanceof ASTSeriesData)) {
          return F.NIL;
        }
        return F.Times(series, F.Power(F.Times(F.C2, x), v));
      }
      if (function.isAST(S.SinIntegral, 2) || function.isAST(S.CosIntegral, 2)) {
        return trigIntegralAsymptotic((IAST) function, F.C1, 0, x, n, engine);
      }
      if (function.isTimes()) {
        final IAST times = (IAST) function;
        final int position =
            times.indexOf(y -> y.isAST(S.SinIntegral, 2) || y.isAST(S.CosIntegral, 2));
        final int[] exponent = new int[1];
        final IExpr factor = position > 0
            ? monomialCoefficient(times.removeAtCopy(position).oneIdentity1(), x, exponent)
            : F.NIL;
        if (factor.isPresent()) {
          return trigIntegralAsymptotic((IAST) times.get(position), factor, exponent[0], x, n,
              engine);
        }
      }
      if (function.isAST(S.ArcSinh, 2) || function.isAST(S.ArcCosh, 2)) {
        IExpr c = scaleOf(function.first(), x, engine);
        if (c.isNIL()) {
          return F.NIL;
        }
        final boolean isSinh = function.isAST(S.ArcSinh, 2);
        final boolean negative = c.isNegativeResult();
        // ArcSinh(z) == Log(2*z) + Log((1 + Sqrt(1 + 1/z^2))/2) and the same with 1 - 1/z^2 for
        // ArcCosh, the second part analytic in 1/z, for z > 1; a negative scale by
        // ArcSinh(-z) == -ArcSinh(z) and ArcCosh(-z) == I*Pi + ArcCosh(z)
        IExpr z = engine.evaluate(F.Times(negative ? F.Negate(c) : c, x));
        IExpr analytic = F.Log(F.Times(F.C1D2,
            F.Plus(F.C1, F.Sqrt(F.Plus(F.C1, F.Times(isSinh ? F.C1 : F.CN1, F.Power(z, F.CN2)))))));
        // one order more: the expansion engine reports a vanishing order as unknown
        IExpr series = engine.evaluate(F.Series(analytic, F.List(x, F.CInfinity, F.ZZ(n + 1))));
        if (!(series instanceof ASTSeriesData)) {
          return F.NIL;
        }
        IExpr result = withConstantTerm((ASTSeriesData) series,
            engine.evaluate(F.Log(F.Times(F.C2, z))), n + 1);
        if (result.isNIL() || !negative) {
          return result;
        }
        return isSinh ? engine.evaluate(F.Negate(result))
            : engine.evaluate(F.Plus(F.Times(F.CI, S.Pi), result));
      }
      if (function.isAST(S.ExpIntegralE, 3) && function.first().isOne()
          || function.isAST(S.Gamma, 3) && function.first().isZero()
          || function.isAST(S.ExpIntegralEi, 2)) {
        IExpr arg = function.isAST(S.ExpIntegralEi, 2) ? function.first() : function.second();
        IExpr c = scaleOf(arg, x, engine);
        // E1(z) ~ E^(-z)*Sum((-1)^k*k!/z^(k+1)), Ei(z) ~ E^z*Sum(k!/z^(k+1)) for z -> Infinity
        final boolean isEi = function.isAST(S.ExpIntegralEi, 2);
        if (c.isNIL() && n >= 0 && arg.isPolynomial(x)
            && engine.evaluate(F.Coefficient(arg, x, F.Exponent(arg, x))).isPositiveResult()) {
          final IExpr inverse = isEi ? F.Negate(arg) : arg;
          final IExpr scaled = scaledExponentialIntegral(F.Times(F.Exp(inverse), function), x,
              F.CInfinity, Math.max(n, 1), engine);
          final IExpr exponent = engine.evaluate(F.Series(F.Negate(inverse), iterator));
          return scaled.isPresent() && exponent instanceof ASTSeriesData
              ? F.Times(scaled, F.Power(S.E, exponent))
              : F.NIL;
        }
        if (c.isNIL() || !c.isPositiveResult() || n < 0) {
          return F.NIL;
        }
        IExpr z = F.Times(c, x);
        // keep at least the leading term (1/x)^1
        final int order = Math.max(n, 1);
        IASTAppendable sum = F.PlusAlloc(order + 1);
        for (int k = 0; k <= order; k++) {
          IExpr term = F.Times(F.ZZ(k).factorial(), F.Power(z, F.ZZ(-k - 1)));
          sum.append(isEi || (k & 1) == 0 ? term : F.Negate(term));
        }
        IExpr series = engine.evaluate(F.Series(sum, F.List(x, F.CInfinity, F.ZZ(order))));
        IExpr exponent = engine.evaluate(F.Series(isEi ? z : F.Negate(z), iterator));
        if (!(series instanceof ASTSeriesData) || !(exponent instanceof ASTSeriesData)) {
          return F.NIL;
        }
        return F.Times(series, F.Power(S.E, exponent));
      }
      if (function.isTimes()) {
        IAST times = (IAST) function;
        for (int i = 1; i < times.size(); i++) {
          IExpr factor = times.get(i);
          if (factor.isPower() && factor.base().isE() && factor.exponent().isPolynomial(F.list(x))
              && !factor.exponent().isFree(x)) {
            IExpr rest = times.removeAtCopy(i).oneIdentity1();
            if (rest.has(y -> y.isPower() && y.base().isE() && !y.isFree(x), true)) {
              return F.NIL;
            }
            IExpr series =
                withLeadingTerm(engine.evaluate(F.Series(rest, iterator)), rest, iterator, engine);
            IExpr exponent = engine.evaluate(
                F.Series(factor.exponent(), iterator.setAtCopy(3, F.ZZ(Math.max(n, 1)))));
            if (!(series instanceof ASTSeriesData) || !(exponent instanceof ASTSeriesData)) {
              return F.NIL;
            }
            return F.Times(series, F.Power(S.E, exponent));
          }
        }
      }
      return F.NIL;
    }

    /**
     * The series with <code>constant</code> added to its coefficient of <code>x^0</code>, truncated
     * at <code>x^truncate</code>.
     */
    private static @AllowNIL IExpr withConstantTerm(ASTSeriesData series, IExpr constant, int truncate) {
      int min = Math.min(series.minExponent(), 0);
      if (truncate <= 0 || series.truncateOrder() < truncate || series.puiseuxDenominator() != 1) {
        return F.NIL;
      }
      IASTAppendable coefficients = F.ListAlloc(truncate - min);
      for (int j = min; j < truncate; j++) {
        IExpr coefficient = series.coefficient(j);
        coefficients.append(
            j == 0 ? EvalEngine.get().evaluate(F.Plus(constant, coefficient)) : coefficient);
      }
      return new ASTSeriesData(series.expansionVariable(), series.expansionPoint(), coefficients,
          min, truncate, 1);
    }

    private static final ThreadLocal<Boolean> BRANCH_SIDES =
        ThreadLocal.withInitial(() -> Boolean.FALSE);

    /**
     * The expansion at <code>0</code> of a function with even roots, which can differ on the two
     * sides: <code>Sqrt(x^2)</code> is <code>x</code> on the right and <code>-x</code> on the
     * left. The sign of <code>x</code> selects the side if the assumptions give it; otherwise the
     * coefficients are written with <code>Sqrt(x^2)/x</code>, which is 1 on the right and -1 on the
     * left.
     *
     * @return {@link F#NIL} if the two sides cannot be compared term by term
     */
    private static @AllowNIL IExpr twoSidedSeries(IExpr function, IExpr x, int n, EvalEngine engine) {
      if (BRANCH_SIDES.get().booleanValue()) {
        return F.NIL;
      }
      BRANCH_SIDES.set(Boolean.TRUE);
      try {
        IAST iterator = F.List(x, F.C0, F.ZZ(n));
        IExpr right = engine.evaluate(F.Series(function, iterator));
        if (!(right instanceof ASTSeriesData) || x.isPositiveResult()) {
          return right instanceof ASTSeriesData ? right : F.NIL;
        }
        if (((ASTSeriesData) right).puiseuxDenominator() != 1
            || !((ASTSeriesData) right).arg3().isFree(x, true)) {
          // fractional powers and coefficients with logarithms of the variable can't be compared:
          // don't expand f(-t), which may take long
          return F.NIL;
        }
        // in a variable of its own: an assumption about the sign of x is not one about -x
        ISymbol t = F.Dummy("t");
        IExpr mirrored = engine.evaluate(F.Series(
            engine.evaluate(F.subst(function, x, F.Negate(t))), F.List(t, F.C0, F.ZZ(n))));
        if (!(mirrored instanceof ASTSeriesData)) {
          return F.NIL;
        }
        ASTSeriesData p = (ASTSeriesData) right;
        ASTSeriesData m = (ASTSeriesData) mirrored;
        if (p.puiseuxDenominator() != 1 || m.puiseuxDenominator() != 1
            || p.minExponent() != m.minExponent() || p.truncateOrder() != m.truncateOrder()) {
          return F.NIL;
        }
        IAST pList = p.arg3();
        IAST mList = m.arg3();
        if (pList.argSize() != mList.argSize() || !pList.isFree(x, true) || !mList.isFree(t, true)) {
          // coefficients with logarithms of the variable are not compared term by term
          return F.NIL;
        }
        final boolean left = x.isNegativeResult();
        IExpr side = F.Times(F.Power(x, F.CN1), F.Sqrt(F.Sqr(x)));
        boolean same = true;
        IASTAppendable result = F.ListAlloc(pList.argSize());
        for (int j = 1; j <= pList.argSize(); j++) {
          int exponent = p.minExponent() + j - 1;
          IExpr onRight = pList.get(j);
          IExpr onLeft =
              (exponent & 1) == 1 ? engine.evaluate(F.Negate(mList.get(j))) : mList.get(j);
          if (left) {
            result.append(onLeft);
          } else if (onRight.equals(onLeft)
              || engine.evalQuiet(F.Together(F.Subtract(onRight, onLeft))).isZero()) {
            result.append(onRight);
          } else {
            same = false;
            result.append(engine.evaluate(F.Plus(F.Times(F.C1D2, F.Plus(onRight, onLeft)),
                F.Times(F.C1D2, F.Subtract(onRight, onLeft), side))));
          }
        }
        if (!left && same) {
          return right;
        }
        return new ASTSeriesData(x, F.C0, result, p.minExponent(), p.truncateOrder(), 1);
      } finally {
        BRANCH_SIDES.set(Boolean.FALSE);
      }
    }

    /**
     * <code>LogGamma(u)</code> for an argument <code>u</code> which is <code>0</code> or a small
     * negative integer at the expansion point, or a Bessel function of <code>u</code> with a
     * rational order which is no integer and no half-integer, for an argument which is
     * <code>0</code> there.
     */
    private static boolean isBranchPointFunction(IExpr f, IExpr x, IExpr x0, EvalEngine engine) {
      final IExpr u;
      if (f.isAST(S.LogGamma, 2)) {
        u = f.first();
      } else if ((f.isAST(S.BesselJ, 3) || f.isAST(S.BesselI, 3) || f.isAST(S.BesselY, 3)
          || f.isAST(S.BesselK, 3)) && f.first().isFraction()
          && !f.first().times(F.C2).isInteger()) {
        u = f.second();
      } else if ((f.isAST(S.HankelH1, 3) || f.isAST(S.HankelH2, 3)) && f.first().isRational()) {
        u = f.second();
      } else {
        return false;
      }
      if (u.isFree(x)) {
        return false;
      }
      final IExpr u0 = engine.evalQuiet(F.subst(u, x, x0));
      return u0.isZero() || f.isAST(S.LogGamma, 2) && u0.isInteger() && u0.isNegative()
          && u0.toIntDefault() >= -MAX_LOG_GAMMA_POLE;
    }

    /** The last pole <code>-n</code> of <code>LogGamma</code> with an expansion. */
    private static final int MAX_LOG_GAMMA_POLE = 50;

    /**
     * The functions of {@link #isBranchPointFunction(IExpr, IExpr, IExpr, EvalEngine)} as the powers
     * or the logarithm of their argument and functions with a Taylor series at <code>0</code>:
     *
     * <pre>
     * LogGamma(u) == LogGamma(u+n+1)-Log(u)-Log(u+1)-...-Log(u+n)    for u -> -n
     * BesselJ(n, u) == (u/2)^n/Gamma(1+n)*Hypergeometric0F1(1+n, -u^2/4)
     * BesselY(n, u) == Cot(n*Pi)*BesselJ(n, u)-Csc(n*Pi)*BesselJ(-n, u)
     * BesselK(n, u) == Pi/2*Csc(n*Pi)*(BesselI(-n, u)-BesselI(n, u))
     * HankelH1(n, u) == BesselJ(n, u)+I*BesselY(n, u)
     * HankelH2(n, u) == BesselJ(n, u)-I*BesselY(n, u)
     * </pre>
     */
    private static IExpr withoutBranchPoint(IAST f, IExpr x, IExpr x0, EvalEngine engine) {
      if (f.isAST(S.LogGamma, 2)) {
        final int pole = -engine.evalQuiet(F.subst(f.arg1(), x, x0)).toIntDefault();
        final IASTAppendable sum = F.PlusAlloc(pole + 2);
        sum.append(F.LogGamma(F.Plus(F.ZZ(pole + 1), f.arg1())));
        for (int j = 0; j <= pole; j++) {
          sum.append(F.Negate(F.Log(F.Plus(F.ZZ(j), f.arg1()))));
        }
        return sum;
      }
      final IExpr n = f.arg1();
      final IExpr u = f.arg2();
      if (f.isAST(S.HankelH1) || f.isAST(S.HankelH2)) {
        IExpr j = F.BesselJ(n, u);
        IExpr y = F.BesselY(n, u);
        if (isBranchPointFunction(y, x, x0, engine)) {
          j = withoutBranchPoint((IAST) j, x, x0, engine);
          y = withoutBranchPoint((IAST) y, x, x0, engine);
        }
        return F.Plus(j, F.Times(f.isAST(S.HankelH1) ? F.CI : F.CNI, y));
      }
      final IExpr angle = F.Times(n, S.Pi);
      if (f.isAST(S.BesselY)) {
        return F.Subtract(F.Times(F.Cot(angle), besselPowerSeries(n, u, F.CN1D4)),
            F.Times(F.Csc(angle), besselPowerSeries(F.Negate(n), u, F.CN1D4)));
      }
      if (f.isAST(S.BesselK)) {
        return F.Times(F.C1D2, S.Pi, F.Csc(angle),
            F.Subtract(besselPowerSeries(F.Negate(n), u, F.C1D4), besselPowerSeries(n, u, F.C1D4)));
      }
      return besselPowerSeries(n, u, f.isAST(S.BesselJ) ? F.CN1D4 : F.C1D4);
    }

    private static IExpr besselPowerSeries(IExpr n, IExpr u, IExpr factor) {
      return F.Times(F.Power(F.C2, F.Negate(n)), F.Power(u, n),
          F.Power(F.Gamma(F.Plus(F.C1, n)), F.CN1),
          F.Hypergeometric0F1(F.Plus(F.C1, n), F.Times(factor, F.Sqr(u))));
    }

    private static @AllowNIL IExpr evaluateSeries(final IAST ast, EvalEngine engine) {
      if (ast.argSize() < 2) {
        return F.NIL;
      }
      IExpr currentExpr = ast.arg1();
      if (currentExpr.isList() || currentExpr.isAST(S.Equal)) {
        if (!validIterators(ast, engine)) {
          return F.NIL;
        }
        // a list of series and an equation of series, like in WMA
        return ((IAST) currentExpr).mapThread(ast, 1);
      }
      if (currentExpr.isRuleAST() || currentExpr.isBooleanFunction()
          || currentExpr.isComparatorFunction()) {
        // no function of x which could be expanded: a Taylor series would differentiate the head
        // itself (Derivative(0,1)[Less]), WMA returns the input unevaluated
        return F.NIL;
      }

      // Process iterators from LEFT to RIGHT to build the SeriesData hierarchy correctly!
      // Series(f, {x, x0, nx}, {y, y0, ny}) -> expands x first, then y.
      // This mathematically ensures x is the outer-most boundary.
      for (int i = 2; i <= ast.argSize(); i++) {
        IExpr iterator = ast.get(i);

        // Two iterator forms, differing only in how much of the expansion is wanted:
        // {x, x0, n} asks for n orders, x -> x0 asks for the leading term alone.
        final IExpr x;
        final IExpr x0;
        final int n;
        final boolean leadingTermMode;
        if (iterator.isList3()) {
          IAST list = (IAST) iterator;
          x = list.arg1();
          x0 = list.arg2();
          n = list.arg3().toMachineInt();
          leadingTermMode = false;
          if (F.isNotPresent(n)) {
            // Series order specification `1` is not a machine-sized integer.
            return Errors.printMessage(S.Series, "serlim", F.List(list.arg3()), engine);
          }
        } else if (iterator.isRuleAST()) {
          IAST rule = (IAST) iterator;
          x = rule.arg1();
          x0 = rule.arg2();
          n = 1;
          leadingTermMode = true;
        } else {
          return F.NIL;
        }
        if (!x.isVariable()) {
          return Errors.printMessage(S.Series, "ivar", F.List(x), engine);
        }
        if (currentExpr.isFree(x)) {
          continue; // Optimization: if free of x, series in x is the expression itself
        }

        // An expansion of an existing series: either in another variable (multivariate, map over
        // the coefficients), or in the same one (truncate, or flatten and start again elsewhere).
        if (currentExpr instanceof ASTSeriesData) {
          ASTSeriesData outerSeries = (ASTSeriesData) currentExpr;
          if (!outerSeries.expansionVariable().equals(x)) {
            currentExpr = remapCoefficients(outerSeries, (IAST) iterator, engine);
            continue;
          }
          if (!leadingTermMode && outerSeries.expansionPoint().equals(x0)) {
            IExpr truncated = truncateExistingSeries(outerSeries, x, x0, n);
            currentExpr = truncated.orElse(currentExpr);
            continue;
          }
          // a different expansion point (or leading-term mode): flatten and start over
          currentExpr = outerSeries.normal(false);
        }

        if (!leadingTermMode && !x0.isDirectedInfinity()) {
          final IExpr piece = pieceNextTo(currentExpr, x, x0, engine);
          if (piece.isPresent()) {
            currentExpr = engine.evaluate(piece);
            if (currentExpr.isFree(x)) {
              // a constant piece is its own series
              continue;
            }
          }
          if (currentExpr.has(y -> isClipAtSymbolicPoint(y, x, x0, engine), true)) {
            // the piece isn't known: no series describes the function next to the point
            continue;
          }
        }

        final boolean isInfinity = leadingTermMode //
            ? (x0.isInfinity() || x0.isNegativeInfinity())
            : x0.isDirectedInfinity();
        final int direction = seriesDirection(x0);

        if (!leadingTermMode && currentExpr.isTimes()) {
          IExpr exponentialIntegral =
              scaledExponentialIntegral((IAST) currentExpr, x, x0, n, engine);
          if (exponentialIntegral.isPresent()) {
            currentExpr = exponentialIntegral;
            continue;
          }
        }

        // Expand the eight Arc* heads at their branch points (returns a composite IExpr for the
        // logarithmic / complex branches).
        if (!leadingTermMode && !isInfinity && currentExpr.isAST()) {
          IExpr arcSeries = ASTSeriesData.arcBranchSeries((IAST) currentExpr, x, x0, n, engine);
          if (arcSeries.isPresent()) {
            currentExpr = arcSeries;
            continue;
          }
        }

        if (!leadingTermMode && (x0.isZero() || x0.isInfinity())
            && currentExpr.has(y -> isWhittaker(y, x), true)) {
          IExpr hypergeometric = whittakerMAsHypergeometric(currentExpr, x, x0.isInfinity(), engine);
          if (hypergeometric.isNIL() && x0.isInfinity()) {
            hypergeometric = whittakerWAsymptotic(currentExpr, x, n, engine);
          }
          if (hypergeometric.isPresent()) {
            // expanded below like any other function
            currentExpr = hypergeometric;
          } else {
            // no expansion is known; the derivatives at the point are of no use either
            return F.NIL;
          }
        }

        if (!isInfinity && currentExpr.has(y -> isIncompleteGammaAtZero(y, x, x0, engine), true)) {
          // the derivatives of u^a with a non-integer a don't exist at the point
          final int order = n + poleOrders(currentExpr, x);
          currentExpr = currentExpr.replaceAll(y -> isIncompleteGammaAtZero(y, x, x0, engine)
              ? incompleteGammaPuiseux((IAST) y, x, x0, order, direction, engine) : F.NIL)
              .orElse(currentExpr);
        }

        if (!leadingTermMode && !isInfinity
            && currentExpr.has(y -> isSymbolicPowerFunction(y, x, x0, engine), true)) {
          // functions with a factor x^a; the terms beyond the order leave their O(x)^n
          final int order = n + 2 + poleOrders(currentExpr, x);
          currentExpr = engine.evaluate(currentExpr.replaceAll(
              y -> isSymbolicPowerFunction(y, x, x0, engine) ? symbolicPowerSum((IAST) y, order)
                  : F.NIL)
              .orElse(currentExpr));
          // the sum of the different powers of x has to be the outer function
          currentExpr = engine.evaluate(currentExpr.isPlus()
              ? ((IAST) currentExpr).map(term -> expandSymbolicPowerSum(term, x), 1)
              : expandSymbolicPowerSum(currentExpr, x));
        }

        if (!leadingTermMode && x0.isZero()
            && currentExpr.has(y -> ASTSeriesData.isHyperbolicOfLogarithm(y, x), true)) {
          // Sinh(Log(x)+x) == (x*E^x-E^(-x)/x)/2 has powers of x for the exponential of Log(x)
          currentExpr = engine.evaluate(currentExpr.replaceAll(
              y -> ASTSeriesData.isHyperbolicOfLogarithm(y, x) ? F.TrigToExp(y) : F.NIL)
              .orElse(currentExpr));
          if (currentExpr.isFree(x)) {
            continue;
          }
        }

        if (!leadingTermMode && !isInfinity
            && currentExpr.has(y -> isBranchPointFunction(y, x, x0, engine), true)) {
          currentExpr = engine.evaluate(currentExpr.replaceAll(
              y -> isBranchPointFunction(y, x, x0, engine) ? withoutBranchPoint((IAST) y, x, x0, engine)
                  : F.NIL)
              .orElse(currentExpr));
        }

        if (isInfinity && !leadingTermMode) {
          if (x0.isInfinity()) {
            currentExpr = binomialsAsGamma(currentExpr, x, engine);
          }
          currentExpr = shiftGammaArguments(currentExpr, x, engine);
          if (currentExpr.isFree(x)) {
            continue;
          }
          if (x0.isInfinity()) {
            IExpr stirling = stirlingSeries(currentExpr, x, n, engine);
            if (stirling.isPresent()) {
              currentExpr = stirling;
              continue;
            }
            IExpr polyGamma = polyGammaSeries(currentExpr, x, n, engine);
            if (polyGamma.isPresent()) {
              currentExpr = polyGamma;
              continue;
            }
            IExpr erfc = erfcSeries(currentExpr, x, n, engine);
            if (erfc.isPresent()) {
              currentExpr = erfc;
              continue;
            }
            IExpr stirlingProduct = stirlingProductSeries(currentExpr, x, n, engine);
            if (stirlingProduct.isPresent()) {
              currentExpr = stirlingProduct;
              continue;
            }
            currentExpr = logGammaAsymptotic(currentExpr, x, n, engine);
            IExpr asymptotic = asymptoticAtInfinity(currentExpr, x, n, engine);
            if (asymptotic.isPresent()) {
              currentExpr = asymptotic;
              continue;
            }
          }
          if (x0.isInfinity() && currentExpr.isPlus()
              && currentExpr.has(y -> isGammaAtInfinity(y, x)
                  || y.isAST(S.SinIntegral, 2) || y.isAST(S.CosIntegral, 2)
                  || BesselSeriesAtInfinity.isBessel(y, x), true)) {
            // the asymptotic series of the terms one by one: PolyGamma(x) + Log(1/x)
            IExpr sum = seriesOfTerms((IAST) currentExpr, (IAST) iterator, engine);
            if (sum.isPresent()) {
              currentExpr = sum;
              continue;
            }
          }
          if (currentExpr.has(y -> isGammaAtInfinity(y, x), true)) {
            // an essential singularity at infinity: there is no expansion in powers of 1/x, and
            // the Taylor coefficients of Gamma(1/x) at 0 can't be computed
            return F.NIL;
          }
        }

        if (!leadingTermMode && (x0.isZero() || x0.isInfinity())
            && currentExpr.has(y -> y.isLog() && !y.first().isFree(x), true)) {
          IExpr logSeries = logCoefficientSeries(currentExpr, x, (IAST) iterator, engine);
          if (logSeries.isPresent()) {
            currentExpr = logSeries;
            continue;
          }
        }

        if (!leadingTermMode && x0.isZero() && currentExpr.hasEvenRootIn(x)) {
          IExpr twoSided = twoSidedSeries(currentExpr, x, n, engine);
          if (twoSided.isPresent()) {
            currentExpr = twoSided;
            continue;
          }
        }
        if (!leadingTermMode && x0.isNegativeInfinity() && (currentExpr.hasEvenRootIn(x)
            || currentExpr.has(y -> y.isAST(S.ArcSinh, 2) && !y.first().isFree(x), true)
            || currentExpr.has(y -> y.isLog() && !y.first().isFree(x), true))) {
          // An even root or a logarithm takes its branch from the sign of x: expand f(-x) at
          // +Infinity, where the positive branch is the right one, and put -x back into the
          // powers and into the coefficients, as in Log(-x) for the Log(t) of the expansion.
          ISymbol t = F.Dummy("t");
          IExpr reflected = engine.evaluate(F.subst(currentExpr, x, F.Negate(t)));
          IExpr atInfinity = engine.evaluate(F.Series(reflected, F.List(t, F.CInfinity, F.ZZ(n))));
          if (atInfinity instanceof ASTSeriesData
              && ((ASTSeriesData) atInfinity).puiseuxDenominator() == 1) {
            ASTSeriesData data = (ASTSeriesData) atInfinity;
            IAST coefficients = data.arg3();
            IASTAppendable flipped = F.ListAlloc(coefficients.argSize());
            for (int j = 1; j <= coefficients.argSize(); j++) {
              int exponent = data.minExponent() + j - 1;
              IExpr coefficient = coefficients.get(j);
              if (!coefficient.isFree(t)) {
                coefficient = engine.evaluate(F.subst(coefficient, t, F.Negate(x)));
              }
              flipped.append(
                  (exponent & 1) == 1 ? engine.evaluate(F.Negate(coefficient)) : coefficient);
            }
            currentExpr = new ASTSeriesData(x, x0, flipped, data.minExponent(),
                data.truncateOrder(), 1);
            continue;
          }
        }

        // At an infinite expansion point substitute x -> 1/x and expand at zero; the result is
        // re-tagged with the infinite point afterwards, so index i then means x^(-i).
        IExpr seriesX0 = isInfinity ? F.C0 : x0;
        IExpr seriesFunction =
            isInfinity ? engine.evaluate(F.subst(currentExpr, x, F.Power(x, F.CN1))) : currentExpr;

        IExpr expanded = leadingTermMode
            ? leadingTermSeries(seriesFunction, x, x0, seriesX0, direction, isInfinity, engine)
            : fixedOrderSeries(seriesFunction, x, x0, seriesX0, n, direction, isInfinity, engine);
        if (expanded.isPresent()) {
          currentExpr = expanded;
          continue;
        }
        if (isInfinity && currentExpr.isUserSymbolFunction()) {
          // WMA: Series(f(x),{x,Infinity,n}) returns f(x), an undefined function has no known
          // behaviour at infinity
          continue;
        }

        if (ASTSeriesData.hasIrregularPower(currentExpr, x, x0, engine)) {
          // a power like x^m stays in front of the series in x and the following variables
          return irregularPowerSeries(currentExpr, x, x0, direction, ast, i, engine);
        }
        IExpr mapped = mapSeriesOverArguments(currentExpr, x, (IAST) iterator, engine);
        if (mapped.isNIL()) {
          return F.NIL;
        }
        currentExpr = mapped;
      }
      if (currentExpr instanceof ASTSeriesData) {
        // don't carry a Puiseux denominator which the exponents don't need
        return ((ASTSeriesData) currentExpr).reducePuiseuxDenominator();
      }
      return currentExpr;
    }

    /**
     * The sum of the series of the terms of <code>plus</code>.
     *
     * @return {@link F#NIL} if a term has no series
     */
    private static @AllowNIL IExpr seriesOfTerms(IAST plus, IAST iterator, EvalEngine engine) {
      IASTMutable result = plus.copy();
      for (int i = 1; i < plus.size(); i++) {
        IExpr term = engine.evaluate(F.Series(plus.get(i), iterator));
        if (term.has(S.Series, true)) {
          return F.NIL;
        }
        result.set(i, term);
      }
      return engine.evaluate(result);
    }

    /** The <code>{x, x0, n}</code> form: expand to a fixed number of orders. */
    private static @AllowNIL IExpr fixedOrderSeries(IExpr seriesFunction, IExpr x, IExpr x0, IExpr seriesX0,
        int n, int direction, boolean isInfinity, EvalEngine engine) {
      ASTSeriesData series =
          ASTSeriesData.seriesDataRecursive(seriesFunction, x, seriesX0, n, direction, engine);
      if (series == null) {
        return F.NIL;
      }
      series = series.togetherRationalCoefficients(engine);
      if (isInfinity && !series.arg3().isFree(S.Limit)) {
        // the Taylor coefficients at 1/x == 0 are unevaluated limits, e.g. of an undefined f(1/x)
        return F.NIL;
      }
      return isInfinity //
          ? new ASTSeriesData(x, x0, coefficientsAtInfinity(series.arg3(), x, x0, engine),
              series.minExponent(), series.truncateOrder(), series.puiseuxDenominator())
          : series;
    }

    /**
     * The coefficients of a series in <code>x</code> at <code>0</code>, which was computed for
     * <code>f(1/x)</code>, as coefficients of the series of <code>f(x)</code> at
     * <code>x0 = +/-Infinity</code>: a coefficient with <code>x</code> in it, like
     * <code>Log(x)</code>, has <code>1/x</code> in place of <code>x</code>, and the logarithms of
     * powers of <code>x</code> are split for the sign of <code>x</code> at <code>x0</code>, so that
     * <code>Log(x)</code> becomes <code>-Log(x)</code> at <code>Infinity</code>.
     */
    private static IAST coefficientsAtInfinity(IAST coefficients, IExpr x, IExpr x0,
        EvalEngine engine) {
      if (coefficients.isFree(x)) {
        return coefficients;
      }
      final boolean negative = !x0.isInfinity();
      IExpr inverted = F.subst(coefficients, x, F.Power(x, F.CN1));
      IExpr split = inverted.replaceAll(y -> {
        if (y.isLog() && !y.first().isFree(x)) {
          IExpr arg = engine.evaluate(y.first());
          IExpr log = logOfPower(arg, x, F.Log(x), negative, negative);
          return log.isPresent() ? log : F.Log(arg);
        }
        return F.NIL;
      }).orElse(inverted);
      IExpr result = engine.evaluate(split);
      return result.isList() ? (IAST) result : coefficients;
    }

    /**
     * Test the variables of the iterators <code>{x, x0, n}</code> and <code>x -&gt; x0</code>, and
     * print <code>Series::ivar</code> for the first one which isn't a variable.
     */
    private static boolean validIterators(IAST ast, EvalEngine engine) {
      for (int i = 2; i <= ast.argSize(); i++) {
        IExpr iterator = ast.get(i);
        if (iterator.isList3() || iterator.isRuleAST()) {
          IExpr x = iterator.first();
          if (!x.isVariable()) {
            Errors.printMessage(S.Series, "ivar", F.List(x), engine);
            return false;
          }
        }
      }
      return true;
    }

    /**
     * Is <code>y</code> an incomplete <code>Gamma(a, u)</code> or a Bessel function with a symbolic
     * <code>a</code> free of <code>x</code>, and is <code>u</code> analytic at <code>x0</code> with the value
     * <code>0</code>?
     */
    private static boolean isSymbolicPowerFunction(IExpr y, IExpr x, IExpr x0, EvalEngine engine) {
      if (!y.isAST2() || y.first().isNumericFunction(true) || !y.first().isFree(x)
          || y.second().isFree(x) || !(y.isAST(S.Gamma) || y.isAST(S.BesselJ)
              || y.isAST(S.BesselI) || y.isAST(S.BesselY) || y.isAST(S.BesselK))) {
        return false;
      }
      if (!engine.evalQuiet(F.subst(y.second(), x, x0)).isZero()) {
        return false;
      }
      if (y.second().isPolynomial(F.List(x))) {
        return true;
      }
      // like Sin(x), with a power series in x-x0
      final ASTSeriesData u = ASTSeriesData.seriesDataRecursive(y.second(), x, x0, 1, engine);
      return u != null && u.puiseuxDenominator() == 1 && u.isFreeOfCoefficients(x);
    }

    /**
     * The terms of a function <code>f(a, u)</code> with a symbolic <code>a</code> up to
     * <code>u^(a+order)</code>, with the factors <code>u^a</code> and <code>u^(-a)</code> in front of
     * the polynomials in <code>u</code>:
     *
     * <pre>
     * Gamma(a, u) == Gamma(a) - u^a*Sum((-u)^k/(k!*(a+k)), {k,0,Infinity})
     * BesselJ(a, u) == p(a)/Gamma(1+a)
     * BesselY(a, u) == -Cos(Pi*a)*Gamma(-a)/Pi*p(a) - Gamma(a)/Pi*p(-a)
     * BesselK(a, u) == Gamma(-a)/2*q(a) + Gamma(a)/2*q(-a)
     * p(a) == u^a*Sum((-1)^k*2^(-2*k-a)*u^(2*k)/(k!*Pochhammer(1+a,k)), {k,0,Infinity})
     * </pre>
     *
     * with <code>q(a)</code> for the sum <code>p(a)</code> without the factor <code>(-1)^k</code>.
     */
    private static IExpr symbolicPowerSum(IAST function, int order) {
      final IExpr a = function.arg1();
      final IExpr u = function.arg2();
      if (function.isAST(S.Gamma)) {
        final IASTAppendable sum = F.PlusAlloc(order + 1);
        for (int k = 0; k <= order; k++) {
          sum.append(F.Times(F.QQ((k & 1) == 0 ? -1 : 1, 1).divide(F.ZZ(k).factorial()),
              F.Power(F.Plus(a, F.ZZ(k)), F.CN1), F.Power(u, F.ZZ(k))));
        }
        return F.Plus(F.Gamma(a), F.Times(F.Power(u, a), sum));
      }
      if (function.isAST(S.BesselJ) || function.isAST(S.BesselI)) {
        return besselSum(F.Power(F.Gamma(F.Plus(F.C1, a)), F.CN1), a, u,
            function.isAST(S.BesselJ), order);
      }
      final IExpr gamma = F.Gamma(a);
      final IExpr negativeGamma = F.Gamma(F.Negate(a));
      if (function.isAST(S.BesselY)) {
        final IExpr minusOverPi = F.Negate(F.Power(S.Pi, F.CN1));
        return F.Plus(
            besselSum(F.Times(minusOverPi, F.Cos(F.Times(S.Pi, a)), negativeGamma), a, u, true,
                order),
            besselSum(F.Times(minusOverPi, gamma), F.Negate(a), u, true, order));
      }
      return F.Plus(besselSum(F.Times(F.C1D2, negativeGamma), a, u, false, order),
          besselSum(F.Times(F.C1D2, gamma), F.Negate(a), u, false, order));
    }

    /**
     * Multiply out the first factor of a product <code>term</code> which is a sum with a term
     * <code>x^a</code> for a symbolic <code>a</code>. The other sums stay factors.
     */
    private static IExpr expandSymbolicPowerSum(IExpr term, IExpr x) {
      if (!term.isTimes()) {
        return term;
      }
      final IAST times = (IAST) term;
      for (int i = 1; i < times.size(); i++) {
        final IExpr factor = times.get(i);
        if (factor.isPlus() && ((IAST) factor).exists(summand -> hasSymbolicPowerFactor(summand, x))) {
          final int position = i;
          return ((IAST) factor).map(summand -> times.setAtCopy(position, summand), 1);
        }
      }
      return term;
    }

    private static boolean hasSymbolicPowerFactor(IExpr summand, IExpr x) {
      final IAST factors = summand.isTimes() ? (IAST) summand : F.Times(summand);
      return factors.exists(factor -> factor.isPower() && !factor.base().isFree(x)
          && factor.exponent().isFree(x) && !factor.exponent().isNumericFunction(true));
    }

    private static IExpr besselSum(IExpr factor, IExpr a, IExpr u, boolean alternating,
        int order) {
      final IASTAppendable sum = F.PlusAlloc(order / 2 + 1);
      final IASTAppendable pochhammer = F.TimesAlloc(order / 2 + 1);
      for (int k = 0; 2 * k <= order; k++) {
        if (k > 0) {
          pochhammer.append(F.Plus(a, F.ZZ(k)));
        }
        sum.append(F.Times(alternating && (k & 1) == 1 ? F.CN1 : F.C1, factor,
            F.Power(F.C2, F.Subtract(F.ZZ(-2 * k), a)), F.Power(F.Factorial(F.ZZ(k)), F.CN1),
            F.Power(pochhammer.copy(), F.CN1), F.Power(u, F.ZZ(2 * k))));
      }
      return F.Times(F.Power(u, a), sum);
    }

    /**
     * <code>Gamma(a, u)</code> with a rational, non-integer <code>a</code> and an argument
     * <code>u</code> which vanishes at <code>x0</code>.
     */
    private static boolean isIncompleteGammaAtZero(IExpr y, IExpr x, IExpr x0, EvalEngine engine) {
      if (!y.isAST(S.Gamma, 3) || !y.first().isRational() || y.first().isInteger()
          || y.second().isFree(x)) {
        return false;
      }
      return engine.evaluate(F.subst(y.second(), x, x0)).isZero();
    }

    /**
     * The sum of the orders of the poles <code>b^e</code> with a negative rational <code>e</code> in
     * <code>expr</code>, counting each base as a pole of order one: by so many orders a product or
     * a quotient may lower the order of the series of a factor.
     */
    private static int poleOrders(IExpr expr, IExpr x) {
      if (!expr.isAST() || expr.isFree(x)) {
        return 0;
      }
      int sum = 0;
      if (expr.isPower() && expr.exponent().isRational() && expr.exponent().isNegative()) {
        sum += ((IRational) expr.exponent()).negate().ceilFraction().toIntDefault(0);
      }
      for (IExpr arg : (IAST) expr) {
        sum += poleOrders(arg, x);
        if (sum >= MAX_ASYMPTOTIC_TERMS) {
          return MAX_ASYMPTOTIC_TERMS;
        }
      }
      return sum;
    }

    /**
     * <code>Gamma(a, u) == Gamma(a) - Sum((-1)^k*u^(a+k)/(k!*(a+k)), {k, 0, m})</code> for a
     * non-integer <code>a</code>, with the terms up to the order <code>n</code> in
     * <code>x-x0</code>: <code>u^(a+k)</code> has the order <code>(a+k)*p</code> for the order
     * <code>p</code> of <code>u</code>.
     *
     * @return {@link F#NIL} if the order of <code>u</code> isn't a positive rational number
     */
    private static @AllowNIL IExpr incompleteGammaPuiseux(IAST gamma, IExpr x, IExpr x0, int n,
        int direction, EvalEngine engine) {
      IRational a = (IRational) gamma.first();
      IExpr u = gamma.second();
      ASTSeriesData uSeries = ASTSeriesData.seriesDataRecursive(u, x, x0, 4, direction, engine);
      if (uSeries == null) {
        return F.NIL;
      }
      IRational p = null;
      for (int j = uSeries.minExponent(); j < uSeries.truncateOrder(); j++) {
        if (!uSeries.coefficient(j).isZero()) {
          p = F.QQ(j, uSeries.puiseuxDenominator());
          break;
        }
      }
      if (p == null || !p.isPositive()) {
        return F.NIL;
      }
      // (a+k)*p <= n + 1
      int terms = F.ZZ(n + 1).divideBy(p).subtract(a).ceilFraction().toIntDefault(-1) + 1;
      if (terms < 0 || terms > MAX_ASYMPTOTIC_TERMS) {
        return F.NIL;
      }
      return incompleteGammaSum(a, u, terms);
    }

    /**
     * Rewrite <code>CatalanNumber(u)</code>, and <code>Binomial(u,v)</code>,
     * <code>Pochhammer(u,v)</code> and <code>FactorialPower(u,v)</code> whose <code>v</code>
     * depends on <code>x</code> or is a fraction, with <code>Gamma</code> functions, if all their arguments grow
     * with <code>x</code> or are free of it. The asymptotic series of <code>Gamma</code> is known.
     */
    private static @AllowNIL IExpr binomialsAsGamma(IExpr expr, IExpr x, EvalEngine engine) {
      final IExpr result = expr.replaceAll(e -> {
        if (e.isFree(x)) {
          return F.NIL;
        }
        final IExpr numerator;
        final IExpr[] denominators;
        if (e.isAST(S.CatalanNumber, 2)) {
          final IExpr u = e.first();
          numerator = F.Plus(F.C1, F.Times(F.C2, u));
          denominators = new IExpr[] {F.Plus(F.C1, u), F.Plus(F.C2, u)};
        } else if (e.isAST2() && (!e.second().isFree(x) || e.second().isFraction())
            && (e.isAST(S.Binomial) || e.isAST(S.Pochhammer) || e.isAST(S.FactorialPower))) {
          final IExpr u = e.first();
          final IExpr v = e.second();
          if (e.isAST(S.Pochhammer)) {
            numerator = F.Plus(u, v);
            denominators = new IExpr[] {u};
          } else {
            numerator = F.Plus(F.C1, u);
            final IExpr difference = F.Plus(F.C1, u, F.Negate(v));
            denominators = e.isAST(S.Binomial) ? new IExpr[] {F.Plus(F.C1, v), difference}
                : new IExpr[] {difference};
          }
        } else {
          return F.NIL;
        }
        final IExpr upper = engine.evaluate(F.Expand(numerator));
        if (linearArgument(upper, x) == null) {
          return F.NIL;
        }
        final IASTAppendable product = F.TimesAlloc(denominators.length + 1);
        product.append(F.Gamma(upper));
        for (IExpr denominator : denominators) {
          final IExpr lower = engine.evaluate(F.Expand(denominator));
          if (lower.isFree(x) ? !lower.isPositiveResult() : linearArgument(lower, x) == null) {
            return F.NIL;
          }
          product.append(F.Power(F.Gamma(lower), F.CN1));
        }
        return product;
      });
      return result.isPresent() ? engine.evaluate(result) : expr;
    }

    /**
     * Rewrite <code>Gamma(x+k)</code> for an integer <code>k</code> as a rational function of
     * <code>x</code> times <code>Gamma(x)</code>, so that quotients like
     * <code>Gamma(x+1)/Gamma(x)</code> cancel before they are expanded at infinity.
     */
    private static @AllowNIL IExpr shiftGammaArguments(IExpr expr, IExpr x, EvalEngine engine) {
      IExpr result = expr.replaceAll(e -> {
        if (e.isAST(S.Gamma, 2)) {
          IExpr k = engine.evaluate(F.Subtract(e.first(), x));
          if (k.isInteger() && !k.isZero()) {
            int shift = k.toIntDefault();
            if (shift != Integer.MIN_VALUE && Math.abs(shift) <= 32) {
              IASTAppendable factors = F.TimesAlloc(Math.abs(shift) + 1);
              factors.append(F.Gamma(x));
              if (shift > 0) {
                // Gamma(x+k) == x*(x+1)*...*(x+k-1)*Gamma(x)
                for (int i = 0; i < shift; i++) {
                  factors.append(F.Plus(x, F.ZZ(i)));
                }
              } else {
                // Gamma(x-k) == Gamma(x)/((x-1)*(x-2)*...*(x-k))
                for (int i = 1; i <= -shift; i++) {
                  factors.append(F.Power(F.Subtract(x, F.ZZ(i)), F.CN1));
                }
              }
              return factors;
            }
          }
        }
        return F.NIL;
      });
      return result.isPresent() ? engine.evaluate(result) : expr;
    }

    /**
     * The asymptotic (Stirling) series of <code>LogGamma(x+a)</code>, <code>Gamma(x+a)</code> and
     * <code>Factorial(x+a)</code> for a rational <code>a</code> at <code>x == Infinity</code>, in
     * the form WMA returns for <code>a == 0</code>. With
     * <code>c(k) == (-1)^(k+1)*BernoulliB(k+1,a)/(k*(k+1))</code> (DLMF 5.11.8):
     *
     * <ul>
     * <li><code>LogGamma(x+a) == x*(-1+Log(x)) + (Log(2*Pi)+(2*a-1)*Log(x))/2 + Sum(c(k)/x^k)</code>
     * <li><code>Gamma(x+a) == E^(x*(-1+Log(x))) * Sqrt(2*Pi)*x^(a-1/2) * Exp(Sum(c(k)/x^k))</code>
     * <li><code>Factorial(x+a) == Gamma(x+a+1)</code>
     * </ul>
     *
     * @return {@link F#NIL} if <code>expr</code> isn't one of these functions
     */
    private static @AllowNIL IExpr stirlingSeries(IExpr expr, IExpr x, int n, EvalEngine engine) {
      if (n < 0 || !expr.isAST1()) {
        return F.NIL;
      }
      final IExpr head = expr.head();
      if (head != S.LogGamma && head != S.Gamma && head != S.Factorial) {
        return F.NIL;
      }
      IExpr shift = engine.evaluate(F.Subtract(expr.first(), x));
      if (!shift.isRational()) {
        return F.NIL;
      }
      IRational a = (IRational) shift;
      if (head == S.Factorial) {
        a = a.add(F.C1);
      }
      final IExpr xTimesLogPart = F.Plus(F.CN1, F.Log(x));
      if (head == S.LogGamma) {
        IASTAppendable coefficients = F.ListAlloc(n + 2);
        coefficients.append(xTimesLogPart);
        coefficients.append(F.Times(F.C1D2, F.Plus(F.Log(F.Times(F.C2, S.Pi)),
            F.Times(F.Subtract(F.Times(F.C2, a), F.C1), F.Log(x)))));
        for (int k = 1; k <= n; k++) {
          coefficients.append(stirlingCoefficient(a, k));
        }
        return new ASTSeriesData(x, F.CInfinity, (IAST) engine.evaluate(coefficients), -1, n + 1,
            1);
      }
      // Sqrt(2*Pi)*(1/x)^(1/2-a)*Sum(b(j)/x^j) with the Puiseux denominator q
      final int denominator;
      final int numerator;
      try {
        denominator = a.toBigDenominator().intValueExact();
        numerator = a.toBigNumerator().intValueExact();
      } catch (ArithmeticException aex) {
        return F.NIL;
      }
      final int q = (int) ArithmeticUtils.lcm(2L, denominator);
      if (q > 64 || Math.abs(numerator) > 1024) {
        return F.NIL;
      }
      final int minExponent = q / 2 - numerator * (q / denominator);
      // truncate at (1/x)^(n+1/2) like WMA, but keep at least the leading term
      final int truncateOrder = Math.max((2 * n + 1) * q / 2, minExponent + q);
      final int terms = (truncateOrder - minExponent + q - 1) / q;
      IExpr t = F.Dummy("t");
      IASTAppendable sum = F.PlusAlloc(terms);
      for (int k = 1; k < terms; k++) {
        sum.append(F.Times(stirlingCoefficient(a, k), F.Power(t, F.ZZ(k))));
      }
      IASTAppendable coefficients = F.ListAlloc(terms * q);
      IExpr sqrt2Pi = F.Sqrt(F.Times(F.C2, S.Pi));
      if (terms == 1) {
        coefficients.append(sqrt2Pi);
      } else {
        IExpr exp =
            engine.evaluate(F.Series(F.Exp(sum.oneIdentity0()), F.list(t, F.C0, F.ZZ(terms))));
        if (!(exp instanceof ASTSeriesData)) {
          return F.NIL;
        }
        ASTSeriesData expSeries = (ASTSeriesData) exp;
        for (int k = 0; k < terms; k++) {
          for (int j = 1; k > 0 && j < q; j++) {
            coefficients.append(F.C0);
          }
          coefficients.append(F.Times(sqrt2Pi, expSeries.coefficient(k)));
        }
      }
      ASTSeriesData series = new ASTSeriesData(x, F.CInfinity, (IAST) engine.evaluate(coefficients),
          minExponent, truncateOrder, q);
      ASTSeriesData exponent =
          new ASTSeriesData(x, F.CInfinity, F.list(xTimesLogPart), -1, n + 1, 1);
      return F.Times(F.Power(S.E, exponent), series);
    }

    /**
     * <code>Log(x)</code> as a coefficient: the logarithms of powers of <code>x</code> become
     * multiples of a constant, the rest is expanded as usual, and <code>Log(x)</code> is put back
     * into the coefficients, as in <code>SeriesData(x, Infinity, {Log(x), 0, 1}, -1, 3, 1)</code>
     * for <code>x*Log(x) + 1/x</code>.
     *
     * @return {@link F#NIL} if the logarithms aren't all of powers of <code>x</code> or the rest
     *         has no expansion
     */
    private static @AllowNIL IExpr logCoefficientSeries(IExpr expr, IExpr x, IAST iterator,
        EvalEngine engine) {
      final ISymbol logX = F.Dummy("logx");
      final boolean[] failed = new boolean[] {false};
      // at 0 the logarithms which don't split stay as constants: Log(x^2) is not 2*Log(x) for a
      // negative x
      final boolean bothSides = iterator.arg2().isZero() && !x.isPositiveResult();
      final boolean negative = bothSides && x.isNegativeResult();
      final Map<IExpr, IExpr> keptLogs = new HashMap<IExpr, IExpr>();
      IExpr replaced = expr.replaceAll(y -> {
        if (y.isLog() && !y.first().isFree(x)) {
          IExpr log = logOfPower(y.first(), x, logX, bothSides, negative);
          if (log.isNIL()) {
            failed[0] = true;
          } else if (!log.isFree(x)) {
            ISymbol kept = F.Dummy("log" + keptLogs.size());
            keptLogs.put(kept, log);
            return kept;
          }
          return log;
        }
        return F.NIL;
      });
      if (failed[0] || replaced.isNIL()) {
        return F.NIL;
      }
      IExpr series = engine.evaluate(F.Series(engine.evaluate(replaced), iterator));
      if (!(series instanceof ASTSeriesData)) {
        int n = iterator.arg3().toIntDefault();
        if (!series.isFree(x) || n < 0) {
          return F.NIL;
        }
        // a sum of logarithms of powers, like Log(1/x) == -Log(x) at Infinity, is constant in the
        // expansion
        series = new ASTSeriesData(x, iterator.arg2(), F.list(series), 0, n + 1, 1);
      }
      ASTSeriesData data = (ASTSeriesData) series;
      IExpr restored = F.subst(data.arg3(), logX, F.Log(x));
      for (Map.Entry<IExpr, IExpr> entry : keptLogs.entrySet()) {
        restored = F.subst(restored, entry.getKey(), entry.getValue());
      }
      if (!keptLogs.isEmpty()) {
        // a multiple of a restored Log(c*(-1)^k) + k*Log(-x) cancels only when expanded
        restored = F.Map(S.Expand, restored);
      }
      IExpr coefficients = engine.evaluate(restored);
      return new ASTSeriesData(data.expansionVariable(), data.expansionPoint(), (IAST) coefficients,
          data.minExponent(), data.truncateOrder(), data.puiseuxDenominator());
    }

    /**
     * The logarithm of <code>c*x^k</code> for a positive constant <code>c</code> and a real
     * <code>k</code> free of <code>x</code>, as <code>Log(c) + k*logX</code>.
     *
     * @param bothSides if the logarithm must hold for negative <code>x</code> too, where it splits
     *        only for <code>-1 &lt; k &lt;= 1</code>; else <code>Log(arg)</code> is returned
     * @param negative if <code>x &lt; 0</code>, where the logarithm is
     *        <code>Log(c*(-1)^k) + k*Log(-x)</code>
     * @return {@link F#NIL} for any other argument
     */
    private static @AllowNIL IExpr logOfPower(IExpr arg, IExpr x, IExpr logX, boolean bothSides,
        boolean negative) {
      IExpr constant = F.C1;
      IExpr power = arg;
      if (arg.isTimes()) {
        IAST times = (IAST) arg;
        IASTAppendable constants = F.TimesAlloc(times.argSize());
        power = F.NIL;
        for (IExpr factor : times) {
          if (factor.isFree(x)) {
            constants.append(factor);
          } else if (power.isNIL()) {
            power = factor;
          } else {
            return F.NIL;
          }
        }
        constant = constants.oneIdentity1();
        if (power.isNIL() || !constant.isPositiveResult()) {
          return F.NIL;
        }
      }
      IExpr k;
      if (power.equals(x)) {
        k = F.C1;
      } else if (power.isPower() && power.base().equals(x) && power.exponent().isRealResult()) {
        k = power.exponent();
      } else {
        return F.NIL;
      }
      if (negative && k.isRational()) {
        // on the negative side every logarithm is written with Log(-x), so that they cancel
        return F.Plus(F.Log(F.Times(constant, F.Power(F.CN1, k))),
            F.Times(k, F.Log(F.Negate(x))));
      }
      if (bothSides
          && !(k.isRational() && ((IRational) k).isGT(F.CN1) && !((IRational) k).isGT(F.C1))) {
        return F.Log(arg);
      }
      return F.Plus(F.Log(constant), F.Times(k, logX));
    }

    /**
     * <code>Gamma</code>, <code>LogGamma</code>, <code>Factorial</code>, <code>PolyGamma</code> or
     * <code>HarmonicNumber</code> of a polynomial in <code>x</code> of a positive degree, which
     * grows beyond all bounds at infinity, or <code>Gamma</code>, <code>Factorial</code> of a
     * rational function like <code>x+1/x</code> which does the same.
     */
    private static boolean isGammaAtInfinity(IExpr y, IExpr x) {
      if (!y.isAST() || y.isFree(x)) {
        return false;
      }
      IExpr head = y.head();
      if (head != S.Gamma && head != S.LogGamma && head != S.Factorial && head != S.PolyGamma
          && head != S.HarmonicNumber) {
        return false;
      }
      IExpr arg = ((IAST) y).last();
      if (arg.isFree(x)) {
        return false;
      }
      return arg.isPolynomial(F.list(x)) || (head == S.Gamma || head == S.Factorial)
          && y.argSize() == 1 && arg.isRationalFunctionShape(z -> z.equals(x) || z.isRational())
          && EvalEngine.get().evalQuiet(F.Limit(arg, F.Rule(x, F.CInfinity)))
              .isDirectedInfinity();
    }

    /**
     * The argument <code>c*x+a</code> of a function with a positive rational <code>c</code> and a
     * rational <code>a</code> as <code>{a, c}</code>, or <code>null</code>.
     */
    private static IRational[] linearArgument(IExpr arg, IExpr x) {
      final IExpr[] linear = arg.linear(x);
      return linear != null && linear[0].isRational() && linear[1].isRational()
          && linear[1].isPositive()
              ? new IRational[] {(IRational) linear[0], (IRational) linear[1]}
              : null;
    }

    /**
     * The asymptotic expansion of <code>LogGamma(y+a)</code> for <code>y == c*x</code> at infinity
     * with the terms up to <code>(1/x)^terms</code>:
     * <code>(y+a-1/2)*(Log(c)+Log(x)) - y + Log(2*Pi)/2 + Sum(c(k)/y^k, {k, 1, terms})</code> with
     * the coefficients of {@link #stirlingCoefficient}.
     *
     * @param linear the rational numbers <code>{a, c}</code>
     */
    private static IExpr logGammaExpansion(IRational[] linear, IExpr x, int terms) {
      final IRational a = linear[0];
      final IRational c = linear[1];
      final IExpr y = c.isOne() ? x : F.Times(c, x);
      IASTAppendable sum = F.PlusAlloc(terms + 3);
      sum.append(
          F.Times(F.Plus(y, a, F.CN1D2), c.isOne() ? F.Log(x) : F.Plus(logOfPrimes(c), F.Log(x))));
      sum.append(F.Negate(y));
      sum.append(F.Times(F.C1D2, F.Log(F.Times(F.C2, S.Pi))));
      for (int k = 1; k <= terms; k++) {
        sum.append(F.Times(stirlingCoefficient(a, k), F.Power(y, F.ZZ(-k))));
      }
      return sum;
    }

    /** The logarithm of a positive rational number as a sum of logarithms of primes. */
    private static IExpr logOfPrimes(IRational c) {
      final IAST factors = c.factorInteger();
      final IASTAppendable sum = F.PlusAlloc(factors.argSize());
      for (IExpr factor : factors) {
        sum.append(F.Times(factor.second(), F.Log(factor.first())));
      }
      return sum;
    }

    /** The largest order for which the asymptotic expansion of LogGamma is written out. */
    private static final int MAX_STIRLING_ORDER = 200;

    /**
     * Replace <code>LogGamma(c*x+a)</code> for rational <code>a</code> and <code>c &gt; 0</code> by
     * its asymptotic expansion, so that a sum like <code>LogGamma(x) - (x-1/2)*Log(x) + x</code>
     * cancels before it is expanded.
     *
     * @return <code>expr</code> if there is no such <code>LogGamma</code>
     */
    private static @AllowNIL IExpr logGammaAsymptotic(IExpr expr, IExpr x, int n, EvalEngine engine) {
      if (n < 0 || n > MAX_STIRLING_ORDER) {
        return expr;
      }
      IExpr replaced = expr.replaceAll(y -> {
        if (y.isAST(S.LogGamma, 2)) {
          final IRational[] linear = linearArgument(y.first(), x);
          if (linear != null) {
            return logGammaExpansion(linear, x, n + 2);
          }
        }
        return F.NIL;
      });
      return replaced.isPresent() ? engine.evaluate(F.Expand(replaced)) : expr;
    }

    /**
     * The asymptotic series of a product of powers of <code>Gamma(c*x+a)</code> or
     * <code>Factorial(c*x+a)</code> (<code>a, c</code> rational, <code>c &gt; 0</code>),
     * <code>E^u</code> and
     * <code>x^p</code>, like the quotient <code>Gamma(x)/(E^(-x)*x^(x-1/2))</code> of
     * <code>Gamma</code> and its Stirling approximation. The logarithms of these factors are added
     * up with the asymptotic expansion of <code>LogGamma</code>, which cancels the terms that grow
     * with <code>x</code>; what is left over goes into a factor <code>E^(...)</code> in front of
     * the series, as for <code>Gamma(x)</code> alone. The other factors are expanded as usual.
     *
     * @return {@link F#NIL} if <code>expr</code> has no such factor
     */
    private static @AllowNIL IExpr stirlingProductSeries(IExpr expr, IExpr x, int n, EvalEngine engine) {
      if (n < 0 || n > MAX_STIRLING_ORDER || !(expr.isTimes() || expr.isPower()
          || expr.isAST(S.Gamma, 2) || expr.isAST(S.Factorial, 2))) {
        return F.NIL;
      }
      IAST factors = expr.isTimes() ? (IAST) expr : F.Times(expr);
      // a margin of terms for powers of x in front of the vanishing part
      final int terms = n + 12;
      IASTAppendable exponent = F.PlusAlloc(factors.argSize());
      IASTAppendable rest = F.TimesAlloc(factors.argSize());
      boolean gamma = false;
      // Log(4) has to cancel the 2*Log(2) of the scaled argument in Gamma(2*x)
      final boolean scaled = !expr.isFree(y -> {
        if (!y.isAST(S.Gamma, 2) && !y.isAST(S.Factorial, 2)) {
          return false;
        }
        final IRational[] linear = linearArgument(y.first(), x);
        return linear != null && !linear[1].isOne();
      }, true);
      for (IExpr factor : factors) {
        if (factor.isFree(x)) {
          rest.append(factor);
          continue;
        }
        IExpr base = factor.isPower() ? factor.base() : factor;
        IExpr e = factor.isPower() ? factor.exponent() : F.C1;
        if ((base.isAST(S.Gamma, 2) || base.isAST(S.Factorial, 2)) && e.isRational()) {
          final IRational[] linear = linearArgument(base.first(), x);
          if (linear != null) {
            if (base.isAST(S.Factorial, 2)) {
              linear[0] = linear[0].add(F.C1);
            }
            exponent.append(F.Times(e, logGammaExpansion(linear, x, terms)));
            gamma = true;
            continue;
          }
        }
        if (base.isE()) {
          exponent.append(e);
        } else if (base.equals(x)) {
          exponent.append(F.Times(e, F.Log(x)));
        } else if (base.isFree(x) && base.isPositiveResult()) {
          IExpr logarithm = F.Log(base);
          if (scaled) {
            logarithm = engine.evaluate(F.PowerExpand(logarithm));
            logarithm = F.subst(logarithm, y -> y.isLog() && y.first().isRational()
                && y.first().isPositive() ? logOfPrimes((IRational) y.first()) : F.NIL);
          }
          exponent.append(F.Times(e, logarithm));
        } else {
          rest.append(factor);
        }
      }
      if (!gamma) {
        return F.NIL;
      }
      // split the exponent into the terms which vanish at infinity, the multiple of Log(x) and
      // the terms which grow with x
      final ISymbol logX = F.Dummy("logx");
      IExpr expanded =
          engine.evaluate(F.Expand(F.subst(exponent.oneIdentity0(), F.Log(x), logX)));
      IAST summands = expanded.isPlus() ? (IAST) expanded : F.Plus(expanded);
      IASTAppendable vanishing = F.PlusAlloc(summands.argSize());
      IASTAppendable logPower = F.PlusAlloc(2);
      IASTAppendable growing = F.PlusAlloc(summands.argSize());
      IASTAppendable constants = F.PlusAlloc(4);
      for (IExpr term : summands) {
        if (term.isFree(x)) {
          // c + k*logX
          IExpr k = engine.evaluate(F.D(term, logX));
          if (!k.isFree(logX)) {
            return F.NIL;
          }
          logPower.append(k);
          final IExpr constant = engine.evaluate(F.subst(term, logX, F.C0));
          if (scaled) {
            constants.append(constant);
          } else {
            growing.append(constant);
          }
        } else if (term.isFree(logX) && isVanishingMonomial(term, x)) {
          vanishing.append(term);
        } else {
          growing.append(term);
        }
      }
      IExpr p = engine.evaluate(logPower.oneIdentity0());
      if (scaled) {
        rest.append(engine.evaluate(F.PowerExpand(F.Exp(constants.oneIdentity0()))));
      }
      IExpr inner = engine.evaluate(
          F.Times(rest.oneIdentity1(), F.Power(x, p), F.Exp(vanishing.oneIdentity0())));
      IExpr series = engine.evaluate(F.Series(inner, F.list(x, F.CInfinity, F.ZZ(n))));
      if (!(series instanceof ASTSeriesData)) {
        return F.NIL;
      }
      IExpr g = engine.evaluate(growing.oneIdentity0());
      if (g.isFree(x)) {
        return engine.evaluate(F.Times(F.Exp(F.subst(g, logX, F.Log(x))), series));
      }
      // the growing part as a series in 1/x with Log(x) in the coefficients, as for Gamma(x)
      if (!g.isPolynomial(F.list(x))) {
        return F.NIL;
      }
      IExpr coefficientList = engine.evaluate(F.CoefficientList(g, x));
      if (!coefficientList.isList() || coefficientList.argSize() < 2) {
        return F.NIL;
      }
      IAST list = (IAST) coefficientList;
      int degree = list.argSize() - 1;
      IASTAppendable coefficients = F.ListAlloc(degree + 1);
      for (int j = list.argSize(); j >= 1; j--) {
        coefficients.append(F.subst(list.get(j), logX, F.Log(x)));
      }
      ASTSeriesData exponentSeries = new ASTSeriesData(x, F.CInfinity,
          (IAST) engine.evaluate(coefficients), -degree, n + 1, 1);
      return F.Times(F.Power(S.E, exponentSeries), series);
    }

    /** A term <code>c*x^k</code> with a negative <code>k</code>, which vanishes at infinity. */
    private static boolean isVanishingMonomial(IExpr term, IExpr x) {
      IExpr power = term;
      if (term.isTimes()) {
        power = F.NIL;
        for (IExpr factor : (IAST) term) {
          if (!factor.isFree(x)) {
            if (power.isPresent()) {
              return false;
            }
            power = factor;
          }
        }
      }
      return power.isPower() && power.base().equals(x) && power.exponent().isNegativeResult();
    }

    /**
     * The asymptotic series of <code>Erfc(c*x)</code> and <code>Erf(c*x)</code> for a positive
     * <code>c</code> at <code>x == Infinity</code>:
     * <code>Erfc(z) == E^(-z^2)*Sum((-1)^k*(2*k-1)!!/(2^k*Sqrt(Pi))*(1/z)^(2*k+1))</code> (DLMF
     * 7.12.1) and <code>Erf(z) == 1 - Erfc(z)</code>. The factor <code>E^(-z^2)</code> stays
     * outside of the series. In a product <code>f(x)*Erfc(c*x)</code> the factors
     * <code>E^u</code> with a polynomial <code>u</code> join that factor, and the series of the
     * other factors is multiplied with enough terms of the asymptotic series.
     *
     * @return {@link F#NIL} if <code>expr</code> isn't one of these functions of <code>x</code> or
     *         such a product
     */
    private static @AllowNIL IExpr erfcSeries(IExpr expr, IExpr x, int n, EvalEngine engine) {
      if (n < 0) {
        return F.NIL;
      }
      if (expr.isAST(S.Erfc, 2) || expr.isAST(S.Erf, 2)) {
        IExpr[] parts = erfcParts(expr, x, engine);
        if (parts == null) {
          return F.NIL;
        }
        // keep at least the leading term (1/x)^1
        IExpr erfc = F.Times(F.Power(S.E, F.Negate(F.Sqr(F.Times(parts[0], x)))),
            erfcAsymptotic(parts[0], x, Math.max(n, 1), engine));
        if (parts[2].isMinusOne()) {
          erfc = F.Negate(erfc);
        }
        if (parts[1].isZero()) {
          return erfc;
        }
        return F.Plus(new ASTSeriesData(x, F.CInfinity, F.list(parts[1]), 0, n + 1, 1), erfc);
      }
      if (!expr.isTimes()) {
        return F.NIL;
      }
      IAST times = (IAST) expr;
      IASTAppendable[] split = times.filter(factor -> factor.isFree(x));
      IExpr function = split[1].oneIdentity1();
      if (function.isAST(S.Erfc, 2) || function.isAST(S.Erf, 2)) {
        // a constant multiple like -Erf(x)
        IExpr series = erfcSeries(function, x, n, engine);
        return series.isPresent() ? engine.evaluate(F.Times(split[0].oneIdentity1(), series))
            : F.NIL;
      }
      IExpr[] parts = null;
      boolean exponentialFactor = false;
      IASTAppendable exponent = F.PlusAlloc(times.argSize());
      IASTAppendable rest = F.TimesAlloc(times.argSize());
      for (IExpr factor : times) {
        if ((factor.isAST(S.Erfc, 2) || factor.isAST(S.Erf, 2)) && parts == null) {
          parts = erfcParts(factor, x, engine);
          if (parts == null) {
            return F.NIL;
          }
          exponent.append(F.Negate(F.Sqr(F.Times(parts[0], x))));
        } else if (factor.isPower() && factor.base().isE() && !factor.exponent().isFree(x)) {
          if (!factor.exponent().isPolynomial(F.list(x))) {
            return F.NIL;
          }
          exponentialFactor = true;
          exponent.append(factor.exponent());
        } else if (factor.has(y -> y.isAST(S.Erfc, 2) || y.isAST(S.Erf, 2)
            || (y.isPower() && y.base().isE() && !y.isFree(x)), true)) {
          return F.NIL;
        } else {
          rest.append(factor);
        }
      }
      if (parts == null || (exponentialFactor && !parts[1].isZero())) {
        // the constant part times E^u has no series in powers of 1/x
        return F.NIL;
      }
      IExpr restExpr = rest.oneIdentity1();
      IExpr restSeries = restExpr;
      IExpr constantPart = restExpr;
      int lead = 0;
      if (!restExpr.isFree(x)) {
        // the index of the leading term of the other factors, which may lie beyond n
        IExpr leading = engine.evaluate(F.Series(restExpr, F.Rule(x, F.CInfinity)));
        if (!(leading instanceof ASTSeriesData)
            || ((ASTSeriesData) leading).puiseuxDenominator() != 1) {
          return F.NIL;
        }
        lead = ((ASTSeriesData) leading).minExponent();
        restSeries = engine.evaluate(
            F.Series(restExpr, F.List(x, F.CInfinity, F.ZZ(Math.max(n, lead)))));
        if (!(restSeries instanceof ASTSeriesData)
            || ((ASTSeriesData) restSeries).puiseuxDenominator() != 1) {
          return F.NIL;
        }
        if (!parts[1].isZero()) {
          constantPart = engine.evaluate(F.Series(restExpr, F.List(x, F.CInfinity, F.ZZ(n))));
          if (!(constantPart instanceof ASTSeriesData)) {
            return F.NIL;
          }
        }
      }
      // the asymptotic series starts with (1/x)^1: its terms up to (1/x)^(n-lead) reach (1/x)^n;
      // at least the leading term is kept
      int order = Math.max(n - lead, 1);
      if (order > MAX_ASYMPTOTIC_TERMS) {
        return F.NIL;
      }
      IExpr product = engine.evaluate(
          F.Times(parts[2], restSeries, erfcAsymptotic(parts[0], x, order, engine)));
      IExpr e = engine.evaluate(F.Expand(exponent.oneIdentity0()));
      IExpr result = e.isZero() ? product : F.Times(F.Power(S.E, e), product);
      if (parts[1].isZero()) {
        return result;
      }
      return F.Plus(engine.evaluate(F.Times(parts[1], constantPart)), result);
    }

    /**
     * <code>Erfc(c*x)</code> or <code>Erf(c*x)</code> for a real <code>c</code> free of
     * <code>x</code> as <code>k + s*Erfc(c*x)</code>, whose asymptotic part has the series of
     * {@link #erfcAsymptotic}: <code>Erfc(c*x) == 1-t + t*Erfc(|c|*x)</code> with
     * <code>t == Sqrt(c^2)/c</code>, and the series of <code>t*Erfc(|c|*x)</code> is the one of
     * <code>Erfc(c*x)</code> with <code>c</code> in place of <code>|c|</code>.
     *
     * @return <code>{c, k, s}</code> or <code>null</code> if the argument isn't such a multiple of
     *         <code>x</code>
     */
    private static IExpr[] erfcParts(IExpr function, IExpr x, EvalEngine engine) {
      IExpr c =
          function.first().equals(x) ? F.C1 : engine.evaluate(F.Divide(function.first(), x));
      if (!c.isFree(x) || c.isZero() || c.has(y -> y.isNumber() && !y.isReal(), true)) {
        return null;
      }
      IExpr constant;
      if (c.isPositiveResult()) {
        constant = F.C0;
      } else if (c.isNegativeResult()) {
        constant = F.C2;
      } else {
        constant = engine.evaluate(F.Subtract(F.C1, F.Divide(F.Sqrt(F.Sqr(c)), c)));
      }
      if (function.isAST(S.Erf, 2)) {
        // Erf(z) == 1 - Erfc(z)
        return new IExpr[] {c, engine.evaluate(F.Subtract(F.C1, constant)), F.CN1};
      }
      return new IExpr[] {c, constant, F.C1};
    }

    /**
     * The series <code>E^(z^2)*Erfc(z)</code> for <code>z = c*x</code> at <code>x ==
     * Infinity</code> up to the order <code>n</code>.
     */
    private static ASTSeriesData erfcAsymptotic(IExpr c, IExpr x, int n, EvalEngine engine) {
      IASTAppendable coefficients = F.ListAlloc(n + 1);
      // (2*k-1)!!/2^k with alternating sign, times c^(-j)
      IRational factor = F.C1;
      for (int j = 1; j <= n; j++) {
        if ((j & 1) == 1) {
          coefficients.append(
              F.Times(factor, F.Power(S.Pi, F.CN1D2), F.Power(c, F.ZZ(-j))));
          int k = (j + 1) / 2;
          factor = factor.multiply(F.QQ(-(2 * k - 1), 2));
        } else {
          coefficients.append(F.C0);
        }
      }
      return new ASTSeriesData(x, F.CInfinity, (IAST) engine.evaluate(coefficients), 1, n + 1, 1);
    }

    /**
     * The asymptotic series of <code>PolyGamma(m, x+a)</code>, <code>PolyGamma(x+a)</code> and
     * <code>HarmonicNumber(x+a)</code> for a rational <code>a</code> at <code>x == Infinity</code>:
     * the derivative of the Stirling series of <code>LogGamma(x+a)</code>,
     * <code>PolyGamma(x+a) == Log(x) + (a-1/2)/x + Sum((-1)^k*BernoulliB(k+1,a)/((k+1)*x^(k+1)))</code>
     * (DLMF 5.11.8), differentiated <code>m</code> times term by term.
     * <code>HarmonicNumber(x+a) == PolyGamma(x+a+1) + EulerGamma</code>.
     *
     * @return {@link F#NIL} if <code>expr</code> isn't one of these functions
     */
    private static @AllowNIL IExpr polyGammaSeries(IExpr expr, IExpr x, int n, EvalEngine engine) {
      if (n < 0) {
        return F.NIL;
      }
      int m;
      IExpr argument;
      boolean harmonic = false;
      if (expr.isAST(S.PolyGamma, 2)) {
        m = 0;
        argument = expr.first();
      } else if (expr.isAST(S.PolyGamma, 3) && expr.first().isInteger()) {
        m = expr.first().toIntDefault();
        if (m < 0 || m > 64) {
          return F.NIL;
        }
        argument = expr.second();
      } else if (expr.isAST(S.HarmonicNumber, 2)) {
        m = 0;
        harmonic = true;
        argument = F.Plus(expr.first(), F.C1);
      } else {
        return F.NIL;
      }
      IExpr shift = engine.evaluate(F.Subtract(argument, x));
      if (!shift.isRational()) {
        return F.NIL;
      }
      IRational a = (IRational) shift;
      // coefficients of (1/x)^j of PolyGamma(x+a) for j = 1..n+m, the Log(x) term aside
      IExpr[] c = new IExpr[n + 2];
      c[1] = engine.evaluate(F.Subtract(a, F.C1D2));
      for (int j = 2; j <= n + 1; j++) {
        int k = j - 1;
        c[j] = engine.evaluate(F.Times(F.ZZ(k % 2 == 0 ? 1 : -1), F.BernoulliB(F.ZZ(k + 1), a),
            F.QQ(1, k + 1)));
      }
      int low = 0;
      if (m == 0) {
        IASTAppendable coefficients = F.ListAlloc(n + 2);
        coefficients.append(harmonic ? F.Plus(F.Log(x), S.EulerGamma) : F.Log(x));
        for (int j = 1; j <= n; j++) {
          coefficients.append(c[j]);
        }
        return new ASTSeriesData(x, F.CInfinity, (IAST) engine.evaluate(coefficients), low, n + 1,
            1);
      }
      // the first derivative: d/dx Log(x) == (1/x)^1, d/dx (1/x)^j == -j*(1/x)^(j+1)
      IExpr[] d = new IExpr[n + m + 2];
      java.util.Arrays.fill(d, F.C0);
      d[1] = F.C1;
      for (int j = 1; j <= n && j + 1 < d.length; j++) {
        d[j + 1] = engine.evaluate(F.Times(F.ZZ(-j), c[j]));
      }
      for (int derivative = 2; derivative <= m; derivative++) {
        IExpr[] next = new IExpr[d.length];
        java.util.Arrays.fill(next, F.C0);
        for (int j = 1; j + 1 < d.length; j++) {
          next[j + 1] = engine.evaluate(F.Times(F.ZZ(-j), d[j]));
        }
        d = next;
      }
      if (n < m) {
        return F.NIL;
      }
      IASTAppendable coefficients = F.ListAlloc(n - m + 2);
      for (int j = m; j <= n; j++) {
        coefficients.append(d[j]);
      }
      return new ASTSeriesData(x, F.CInfinity, (IAST) engine.evaluate(coefficients), m, n + 1, 1);
    }

    /** <code>(-1)^(k+1)*BernoulliB(k+1,a)/(k*(k+1))</code> */
    private static IExpr stirlingCoefficient(IRational a, int k) {
      return F.Times(F.ZZ((k & 1) != 0 ? 1 : -1), F.BernoulliB(F.ZZ(k + 1), a),
          F.QQ(1, (long) k * (k + 1)));
    }

    /**
     * The <code>x -&gt; x0</code> form: the lowest-order non-vanishing term alone, returned as a
     * series with a single coefficient.
     *
     * <p>
     * This deliberately does NOT delegate to the shared
     * {@link LeadTerm} primitive, although every other leading-term
     * site in the code base now does. What is wanted here is a truncated <em>series</em>, and the
     * <code>O(...)</code> boundary it carries is the index of the next non-vanishing term - series
     * information that a leading term does not have. Measured: substituting the primitive here
     * reproduces every leading coefficient but shifts that boundary on Laurent and at-infinity
     * expansions (e.g. the tail of <code>Series(Gamma(Sin(x)-x), x -&gt; 0)</code> ends at index
     * -7, not -8), so the expansion would have to be run anyway to recover it.
     */
    private static @AllowNIL IExpr leadingTermSeries(IExpr seriesFunction, IExpr x, IExpr x0, IExpr seriesX0,
        int direction, boolean isInfinity, EvalEngine engine) {
      // Raise the order until a non-zero coefficient appears: the leading term of a function whose
      // low-order coefficients all cancel sits deeper than any fixed order would reach.
      int currentN = 1;
      final int probeLimit = 30;
      ASTSeriesData series = ASTSeriesData.seriesDataRecursive(seriesFunction, x, seriesX0,
          currentN, direction, engine);
      while (series != null && currentN < probeLimit && !hasNonZeroCoefficient(series)) {
        currentN += 4;
        series = ASTSeriesData.seriesDataRecursive(seriesFunction, x, seriesX0, currentN, direction,
            engine);
      }
      if (series == null || series.isOrder()) {
        return F.NIL;
      }
      int leadIndex = firstNonZeroIndex(series);
      if (leadIndex == Integer.MAX_VALUE) {
        return F.NIL;
      }
      int nextIndex = -1;
      if (isInfinity || leadIndex < 0) {
        for (int j = leadIndex + 1; j < series.truncateOrder(); j++) {
          if (!series.coefficient(j).isZero()) {
            nextIndex = j;
            break;
          }
        }
        if (nextIndex == -1) {
          nextIndex = series.truncateOrder();
        }
      }
      if (nextIndex == -1 && series.puiseuxDenominator() == 1) {
        // the leading term of the expansion to the order max(1, leadIndex): the order term is the
        // next non-vanishing term of that expansion, or the order of the expansion itself. Cos(z)
        // is 1+O(z)^2, Exp(z) at 1 is E+O(z-1)^1.
        final int order = Math.max(1, leadIndex);
        ASTSeriesData known = series;
        if (known.truncateOrder() <= order) {
          // the coefficients up to the order must be known before the order term may lie beyond
          ASTSeriesData longer = ASTSeriesData.seriesDataRecursive(seriesFunction, x, seriesX0,
              order + 1, direction, engine);
          if (longer != null && !longer.isOrder()) {
            known = longer;
          }
        }
        // never beyond what was computed
        nextIndex = Math.min(order + 1, known.truncateOrder());
        for (int j = leadIndex + 1; j <= order && j < known.truncateOrder(); j++) {
          if (!known.coefficient(j).isZero()) {
            nextIndex = j;
            break;
          }
        }
      }
      if (nextIndex == -1) {
        nextIndex = leadIndex + series.puiseuxDenominator();
      }
      IASTAppendable coeffs = F.ListAlloc(2);
      coeffs.append(series.coefficient(leadIndex));
      return new ASTSeriesData(x, isInfinity ? x0 : seriesX0,
          isInfinity ? coefficientsAtInfinity(coeffs, x, x0, engine) : coeffs, leadIndex,
          nextIndex, series.puiseuxDenominator());
    }

    /** Index of the first non-vanishing coefficient, or {@link Integer#MAX_VALUE}. */
    private static int firstNonZeroIndex(ASTSeriesData series) {
      for (int j = series.minExponent(); j < series.truncateOrder(); j++) {
        if (!series.coefficient(j).isZero()) {
          return j;
        }
      }
      return Integer.MAX_VALUE;
    }

    private static boolean hasNonZeroCoefficient(ASTSeriesData series) {
      return !series.isOrder() && firstNonZeroIndex(series) != Integer.MAX_VALUE;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return IFunctionEvaluator.ARGS_2_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }
  /**
   *
   *
   * <pre>
   * SeriesCoefficient(expr, {x, x0, n})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the coefficient of <code>(x- x0)^n</code> at the point <code>x = x0</code>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; SeriesCoefficient(Sin(x),{x,f+g,n})
   * Piecewise({{Sin(f+g+1/2*n*Pi)/n!,n&gt;=0}},0)
   * </pre>
   */
  public static final class SeriesCoefficient extends AbstractFunctionEvaluator {
    private static com.google.common.base.Supplier<Matcher> MATCHER1;

    private static Matcher matcher1() {
      return MATCHER1.get();
    }

    // --- Recursion Guard to prevent StackOverflowError in Holonomic Engine ---
    private static final ThreadLocal<java.util.Set<IExpr>> HOLONOMIC_GUARD =
        ThreadLocal.withInitial(java.util.HashSet::new);

    /** Set while {@link #probe} evaluates. */
    private static final ThreadLocal<Boolean> IS_PROBING = ThreadLocal.withInitial(() -> false);

    /**
     * <code>SeriesCoefficient(function, {x, x0, n})</code> for the terms of a series, in quiet mode: a
     * negative order stays unevaluated if the function has a value at <code>x0</code>, which tells
     * the series to use the derivatives.
     */
    public static IExpr probe(IExpr function, IExpr x, IExpr x0, IExpr n, EvalEngine engine) {
      final boolean isProbing = IS_PROBING.get();
      IS_PROBING.set(true);
      try {
        return engine.evalQuiet(F.SeriesCoefficient(function, F.list(x, x0, n)));
      } finally {
        IS_PROBING.set(isProbing);
      }
    }

    /**
     * The coefficient under assumptions, which decide the conditions of a <code>Piecewise</code>
     * coefficient of a symbolic order.
     */
    private static @AllowNIL IExpr withAssumptions(IAST ast, IExpr assumptions,
        EvalEngine engine) {
      if (!assumptions.isPresent() || !assumptions.isAST()) {
        return engine.evaluate(ast);
      }
      final IAssumptions oldAssumptions = engine.getAssumptions();
      try {
        final IAssumptions extended = IAssumptions.extend(oldAssumptions, assumptions);
        engine.setAssumptions(extended);
        final IExpr coefficient = engine.evaluate(ast);
        return coefficient.isFree(S.SeriesCoefficient, true)
            ? AssumptionFunctions.refineAssumptions(coefficient, extended, engine)
            : F.NIL;
      } finally {
        engine.setAssumptions(oldAssumptions);
      }
    }

    /**
     * The coefficient of an integer order <code>n</code>, which has no other rule: <code>0</code>
     * for a negative <code>n</code> if the function has a value at <code>x0</code>, and the
     * coefficient of order <code>-n</code> of <code>g</code> for an entire function <code>g</code>
     * of <code>1/(x-x0)</code>, like <code>E^(1/x)</code>.
     */
    private static @AllowNIL IExpr laurentCoefficientOfOtherFunction(IExpr function, IExpr x,
        IExpr x0, IExpr n, EvalEngine engine) {
      if (!n.isInteger() || x0.isDirectedInfinity() || IS_PROBING.get()) {
        return F.NIL;
      }
      if (!isSingularValue(engine.evalQuiet(F.subst(function, x, x0)), engine)) {
        return n.isNegative() ? F.C0 : F.NIL;
      }
      final IExpr reciprocal =
          engine.evalQuiet(F.subst(function, x, F.Plus(x0, F.Power(x, F.CN1))));
      if (!isEntire(reciprocal, x)) {
        return F.NIL;
      }
      if (n.isPositive()) {
        return F.C0;
      }
      if (n.toIntDefault() < -MAX_LAURENT_ORDER) {
        return F.NIL;
      }
      final IExpr coefficient = TimeLimits.evaluateOrNil(
          F.SeriesCoefficient(reciprocal, F.list(x, F.C0, n.negate())),
          MachineProfile.millis(SYMBOLIC_COEFFICIENT_MILLIS));
      return coefficient.isFree(S.SeriesCoefficient, true) ? coefficient : F.NIL;
    }

    /**
     * Whether <code>coefficient</code> has a value: no infinity or <code>Indeterminate</code>, and
     * no power of <code>0</code>, like the <code>0^(-n)</code> of a function with a singularity at
     * the expansion point.
     */
    private static boolean isDefinedCoefficient(IExpr coefficient) {
      return coefficient.isSpecialsFree()
          && coefficient.isFree(e -> e.isPower() && e.base().isZero(), true);
    }

    /**
     * Test if <code>f</code> is built from <code>x</code> and constants by sums, products, positive
     * integer powers, exponentials, <code>Sin, Cos, Sinh</code> and <code>Cosh</code>.
     */
    private static boolean isEntire(IExpr f, IExpr x) {
      if (f.isFree(x)) {
        return f.isSpecialsFree();
      }
      if (f.equals(x)) {
        return true;
      }
      if (f.isPlus() || f.isTimes()) {
        return ((IAST) f).forAll(t -> isEntire(t, x));
      }
      if (f.isPower()) {
        return f.exponent().isInteger() ? f.exponent().isPositive() && isEntire(f.base(), x)
            : (f.base().isE() || f.base().isRational() && f.base().isPositive())
                && isEntire(f.exponent(), x);
      }
      return (f.isSin() || f.isCos() || f.isAST(S.Sinh, 2) || f.isAST(S.Cosh, 2))
          && isEntire(f.first(), x);
    }

    /** The functions whose coefficient is being read off their series. */
    private static final ThreadLocal<java.util.Set<IExpr>> SERIES_GUARD =
        ThreadLocal.withInitial(java.util.HashSet::new);

    /**
     * Whether {@code spec} names a variable to expand in: either the variable itself, or a
     * <code>{x, x0, n}</code> list whose first element is one.
     *
     * @param spec one of the arguments after the expression
     * @return {@code true} if a series can be taken with respect to it
     */
    private static boolean isSeriesSpecification(IExpr spec) {
      if (spec.isVariable()) {
        return true;
      }
      return spec.isList3() && ((IAST) spec).arg1().isVariable();
    }

    /**
     * The largest number of products which {@link #rationalMonomialCoefficient(IAST, EvalEngine)}
     * computes: beyond it the coefficients are taken in one variable after the other.
     */
    private static final long RATIONAL_COEFFICIENT_PRODUCTS = 2000000L;

    /** Time budget of the series at a removable singularity of a derivative, in milliseconds. */
    private static final long REMOVABLE_SINGULARITY_MILLIS = 1000L;

    /**
     * Time budget of a coefficient which is computed from the ones of another function, in
     * milliseconds.
     */
    private static final long SYMBOLIC_COEFFICIENT_MILLIS = 2000L;

    /**
     * The largest number of terms of an expanded product or power whose coefficients of a symbolic
     * order are added.
     */
    private static final int MAX_EXPANDED_TERMS = 200;

    /** Time budget of {@link #polynomialMonomialCoefficient(IAST, EvalEngine)} in milliseconds. */
    private static final long MONOMIAL_COEFFICIENT_MILLIS = 2000L;

    /**
     * The fallback for other coefficients expands the whole polynomial: it gives up if a bound of its
     * number of terms is larger than this.
     */
    private static final long MONOMIAL_FALLBACK_TERMS = 20000L;

    /**
     * The coefficient of <code>x^n</code> in the polynomial <code>polynomial</code>, computed with
     * the products and powers truncated at the degree <code>n</code> in <code>x</code>; the other
     * symbols are constants.
     *
     * @return {@link F#NIL} if <code>polynomial</code> is no polynomial in <code>x</code> or the
     *         computation takes too long
     */
    public static @AllowNIL IExpr polynomialCoefficient(IExpr polynomial, IExpr x, long n,
        EvalEngine engine) {
      return polynomialMonomialCoefficient(
          F.SeriesCoefficient(polynomial, F.list(x, F.C0, F.ZZ(n))), engine);
    }

    /**
     * The coefficient of <code>x^n</code> in the polynomial <code>polynomial</code> in
     * <code>x</code>, computed with truncated products and powers. A compound subexpression free of
     * <code>x</code>, like <code>(a+b)^3</code> or <code>Sqrt(2)</code>, is a single coefficient,
     * which isn't multiplied out.
     *
     * @return {@link F#NIL} if the computation takes too long
     */
    public static @AllowNIL IExpr truncatedPolynomialCoefficient(IExpr polynomial, IExpr x, long n,
        EvalEngine engine) {
      final java.util.Map<IExpr, IExpr> opaque = new HashMap<IExpr, IExpr>();
      final java.util.Map<IExpr, IExpr> back = new HashMap<IExpr, IExpr>();
      IExpr replaced = polynomial.replaceAll(e -> {
        if (e.isAST() && e.isFree(x)) {
          return opaque.computeIfAbsent(e, key -> {
            ISymbol dummy = F.Dummy("c" + opaque.size() + "$");
            back.put(dummy, key);
            return dummy;
          });
        }
        return F.NIL;
      }).orElse(polynomial);
      IExpr coefficient = polynomialCoefficient(replaced, x, n, engine);
      if (coefficient.isNIL() || back.isEmpty()) {
        return coefficient;
      }
      return engine.evaluate(F.subst(coefficient, back));
    }

    /**
     * <code>SeriesCoefficient(polynomial, {x1,0,n1}, {x2,0,n2},...)</code> for a polynomial in the
     * distinct variables <code>x1, x2,...</code> and integer orders: the coefficient of
     * <code>x1^n1*x2^n2*...</code>. Products and powers are computed with every term dropped whose
     * exponent of some <code>xi</code> exceeds <code>ni</code>, so that only the part of the
     * polynomial which can reach the requested monomial is built.
     *
     * @return {@link F#NIL} if the arguments are not of this form or the computation takes too long
     */
    private static @AllowNIL IExpr polynomialMonomialCoefficient(final IAST ast,
        EvalEngine engine) {
      int count = ast.argSize() - 1;
      IASTAppendable variables = F.ListAlloc(count);
      long[] orders = new long[count];
      for (int i = 2; i <= ast.argSize(); i++) {
        if (!ast.get(i).isList3()) {
          return F.NIL;
        }
        IAST spec = (IAST) ast.get(i);
        if (!spec.arg2().isZero() || !spec.arg1().isVariable() || variables.contains(spec.arg1())) {
          return F.NIL;
        }
        long order = spec.arg3().toLongDefault();
        if (order == Config.INVALID_LONG) {
          return F.NIL;
        }
        variables.append(spec.arg1());
        orders[i - 2] = order;
      }
      IExpr polynomial = ast.arg1();
      if (!polynomial.isPolynomial(variables)) {
        return F.NIL;
      }
      long termBound = 1L;
      for (int j = 0; j < count; j++) {
        if (orders[j] < 0) {
          return F.C0;
        }
        long degree = degreeBound(polynomial, variables.get(j + 1));
        if (orders[j] > degree) {
          return F.C0;
        }
        termBound = degree >= MONOMIAL_FALLBACK_TERMS || termBound >= MONOMIAL_FALLBACK_TERMS
            ? Long.MAX_VALUE
            : termBound * (degree + 1);
      }
      final long fallbackTermBound = termBound;
      return TimeLimits.callOrNil(engine,
          () -> monomialCoefficient(polynomial, variables, orders, fallbackTermBound, engine),
          MachineProfile.millis(MONOMIAL_COEFFICIENT_MILLIS));
    }

    /**
     * <code>SeriesCoefficient(p/q, {x1,0,n1}, {x2,0,n2},...)</code> for polynomials <code>p</code>
     * and <code>q</code> with rational coefficients in the distinct variables
     * <code>x1, x2,...</code>, where <code>q</code> doesn't vanish at the origin, from
     * the recurrence of the coefficients up to the orders <code>n1, n2,...</code>. An indexed variable like <code>x(1)</code> is
     * replaced by a symbol.
     *
     * @return {@link F#NIL} if the arguments are not of this form or the recurrence needs too
     *         many products or too long
     */
    private static @AllowNIL IExpr rationalMonomialCoefficient(final IAST ast, EvalEngine engine) {
      final int count = ast.argSize() - 1;
      final IASTAppendable variables = F.ListAlloc(count);
      final long[] orders = new long[count];
      final java.util.Map<IExpr, IExpr> indexed = new HashMap<IExpr, IExpr>();
      long boxSize = 1;
      for (int i = 2; i <= ast.argSize(); i++) {
        if (!ast.get(i).isList3()) {
          return F.NIL;
        }
        IAST spec = (IAST) ast.get(i);
        final int order = spec.arg3().toIntDefault();
        IExpr variable = spec.arg1();
        if (variable.isAST() && variable.head().isSymbol() && !variable.head().isBuiltInSymbol()
            && !indexed.containsKey(variable)) {
          IExpr dummy = F.Dummy("x" + i + "$");
          indexed.put(variable, dummy);
          variable = dummy;
        }
        if (!spec.arg2().isZero() || !variable.isVariable() || variables.contains(variable)
            || order < 0) {
          return F.NIL;
        }
        variables.append(variable);
        orders[i - 2] = order;
        boxSize *= order + 1L;
        if (boxSize > RATIONAL_COEFFICIENT_PRODUCTS) {
          return F.NIL;
        }
      }
      final long size = boxSize;
      final IExpr function = indexed.isEmpty() ? ast.arg1() : F.subst(ast.arg1(), indexed);
      return TimeLimits.callOrNil(engine, () -> {
        IExpr together = engine.evaluate(F.Together(function));
        IExpr numerator = engine.evaluate(F.Numerator(together));
        IExpr denominator = engine.evaluate(F.Denominator(together));
        if (denominator.isFree(x -> variables.contains(x), false)
            || !numerator.isPolynomial(variables) || !denominator.isPolynomial(variables)) {
          return F.NIL;
        }
        try {
          final JASConvert<BigRational> jas =
              new JASConvert<BigRational>(variables, BigRational.ZERO);
          final GenPolynomial<BigRational> q =
              truncatedPolynomial(denominator, jas, orders, count, engine);
          final BigRational constant = q.trailingBaseCoefficient();
          if (constant.isZERO() || size * q.length() > RATIONAL_COEFFICIENT_PRODUCTS) {
            return F.NIL;
          }
          final GenPolynomial<BigRational> p =
              truncatedPolynomial(numerator, jas, orders, count, engine);
          BigRational coefficient =
              quotientCoefficient(p, q, constant.inverse(), orders, (int) size, engine);
          return F.fraction(coefficient.numerator(), coefficient.denominator());
        } catch (JASConversionException jce) {
          // coefficients which are no rational numbers
          return F.NIL;
        }
      }, MachineProfile.millis(MONOMIAL_COEFFICIENT_MILLIS));
    }

    /**
     * The coefficient of <code>x1^n1*x2^n2*...</code> in the power series <code>s</code> of
     * <code>p/q</code>. The coefficients up to the orders are computed one after the other from
     * <code>q*s==p</code>.
     *
     * @param inverse the reciprocal of the constant term of <code>q</code>
     * @param orders <code>n1, n2,...</code>
     * @param size the number <code>(n1+1)*(n2+1)*...</code> of coefficients up to the orders
     */
    private static BigRational quotientCoefficient(GenPolynomial<BigRational> p,
        GenPolynomial<BigRational> q, BigRational inverse, long[] orders, int size,
        EvalEngine engine) {
      final int count = orders.length;
      final int[] strides = new int[count];
      int stride = 1;
      for (int j = count - 1; j >= 0; j--) {
        strides[j] = stride;
        stride *= (int) orders[j] + 1;
      }
      // null stands for 0
      final BigRational[] series = new BigRational[size];
      for (Map.Entry<ExpVector, BigRational> entry : p.getMap().entrySet()) {
        int index = 0;
        for (int j = 0; j < count; j++) {
          index += (int) entry.getKey().getVal(count - j - 1) * strides[j];
        }
        series[index] = entry.getValue();
      }
      // the terms of q without the constant one, scaled to the constant term 1
      final int length = q.length() - 1;
      final int[][] exponents = new int[length][count];
      final int[] offsets = new int[length];
      final BigRational[] factors = new BigRational[length];
      int k = 0;
      for (Map.Entry<ExpVector, BigRational> entry : q.getMap().entrySet()) {
        if (entry.getKey().isZERO()) {
          continue;
        }
        for (int j = 0; j < count; j++) {
          exponents[k][j] = (int) entry.getKey().getVal(count - j - 1);
          offsets[k] += exponents[k][j] * strides[j];
        }
        factors[k++] = entry.getValue().multiply(inverse);
      }
      final int[] position = new int[count];
      for (int index = 0; index < size; index++) {
        BigRational sum = series[index] == null ? null : series[index].multiply(inverse);
        for (int t = 0; t < length; t++) {
          boolean inside = true;
          for (int j = 0; j < count && inside; j++) {
            inside = exponents[t][j] <= position[j];
          }
          BigRational previous = inside ? series[index - offsets[t]] : null;
          if (previous != null) {
            BigRational product = previous.multiply(factors[t]);
            sum = sum == null ? product.negate() : sum.subtract(product);
          }
        }
        series[index] = sum == null || sum.isZERO() ? null : sum;
        for (int j = count - 1; j >= 0 && ++position[j] > orders[j]; j--) {
          position[j] = 0;
        }
        if ((index & 0xFF) == 0) {
          engine.checkTimeLimit();
        }
      }
      return series[size - 1] == null ? BigRational.ZERO : series[size - 1];
    }

    private static @AllowNIL IExpr monomialCoefficient(IExpr polynomial, IAST variables,
        long[] orders, long fallbackTermBound, EvalEngine engine) {
      final int count = orders.length;
      try {
        // the other symbols become further variables of the ring, so that a coefficient which is a
        // polynomial with rational coefficients in them is computed with truncation as well
        final IAST symbols = new VariablesSet(polynomial).getVarList();
        IASTAppendable ringVariables = variables.copyAppendable(symbols.argSize());
        for (IExpr symbol : symbols) {
          if (!ringVariables.contains(symbol)) {
            ringVariables.append(symbol);
          }
        }
        final int size = ringVariables.argSize();
        JASConvert<BigRational> jas = new JASConvert<BigRational>(ringVariables, BigRational.ZERO);
        GenPolynomial<BigRational> rationalPoly =
            truncatedPolynomial(polynomial, jas, orders, size, engine);
        IASTAppendable coefficient = F.PlusAlloc(4);
        for (Monomial<BigRational> monomial : rationalPoly) {
          ExpVector exponents = monomial.exponent();
          if (hasOrders(exponents, orders, size)) {
            BigRational c = monomial.coefficient();
            IASTAppendable term = F.TimesAlloc(size - count + 1);
            term.append(F.fraction(c.numerator(), c.denominator()));
            for (int j = count; j < size; j++) {
              long exponent = exponents.getVal(size - j - 1);
              if (exponent != 0L) {
                term.append(F.Power(ringVariables.get(j + 1), F.ZZ(exponent)));
              }
            }
            coefficient.append(term.oneIdentity1());
          }
        }
        return engine.evaluate(coefficient.oneIdentity0());
      } catch (JASConversionException jce) {
        // coefficients which are no polynomials with rational coefficients
      }
      if (fallbackTermBound > MONOMIAL_FALLBACK_TERMS) {
        return F.NIL;
      }
      ExprPolynomial poly = new ExprPolynomialRing(variables)
          .create(engine.evaluate(F.Expand(polynomial)), false, true, false);
      for (IExpr rule : poly.coefficientRules()) {
        IAST exponents = (IAST) rule.first();
        boolean equal = true;
        for (int j = 0; j < count && equal; j++) {
          equal = exponents.get(j + 1).toLongDefault() == orders[j];
        }
        if (equal) {
          return engine.evaluate(rule.second());
        }
      }
      return F.C0;
    }

    /**
     * Whether the exponents of the first <code>orders.length</code> variables of a JAS monomial in
     * <code>size</code> variables equal <code>orders</code>.
     */
    private static boolean hasOrders(ExpVector exponents, long[] orders, int size) {
      for (int j = 0; j < orders.length; j++) {
        if (exponents.getVal(size - j - 1) != orders[j]) {
          return false;
        }
      }
      return true;
    }

    /**
     * Convert <code>expr</code> into a JAS polynomial with rational coefficients, without the terms
     * whose exponent of the <code>j</code>-th variable exceeds <code>orders[j]</code>. As every
     * exponent is non-negative, such a term contributes to no term within the orders of a sum or
     * product it is part of.
     *
     * @throws JASConversionException if a coefficient is no rational number
     */
    private static GenPolynomial<BigRational> truncatedPolynomial(IExpr expr,
        JASConvert<BigRational> jas, long[] orders, int size, EvalEngine engine)
        throws JASConversionException {
      if (expr.isPlus()) {
        IAST plus = (IAST) expr;
        GenPolynomial<BigRational> sum =
            truncatedPolynomial(plus.arg1(), jas, orders, size, engine);
        for (int i = 2; i <= plus.argSize(); i++) {
          sum = sum.sum(truncatedPolynomial(plus.get(i), jas, orders, size, engine));
        }
        return sum;
      }
      if (expr.isTimes()) {
        IAST times = (IAST) expr;
        GenPolynomial<BigRational> product =
            truncatedPolynomial(times.arg1(), jas, orders, size, engine);
        for (int i = 2; i <= times.argSize(); i++) {
          GenPolynomial<BigRational> factor =
              truncatedPolynomial(times.get(i), jas, orders, size, engine);
          product = truncate(product.multiply(factor), orders, size);
          engine.checkTimeLimit();
        }
        return product;
      }
      if (expr.isPower() && expr.exponent().isInteger() && expr.exponent().isPositive()
          && !expr.base().isNumber()) {
        // repeated squaring over the bits of the exponent, also of one beyond the long range:
        // (1-x)^(10^10) truncated at x^3 has four terms
        final java.math.BigInteger exponent = ((IInteger) expr.exponent()).toBigNumerator();
        GenPolynomial<BigRational> base =
            truncatedPolynomial(expr.base(), jas, orders, size, engine);
        final BigRational constant = base.coefficient(base.ring.evzero);
        // the constant term c^e has at least e bits unless c is 0 or a unit: beyond the bit limit
        // the expansion below reports the overflow without squaring numbers of that size first
        if (constant.isZERO() || constant.abs().isONE()
            || exponent.compareTo(java.math.BigInteger.valueOf(Config.MAX_BIT_LENGTH)) <= 0) {
          GenPolynomial<BigRational> result = null;
          final int bits = exponent.bitLength();
          for (int bit = 0; bit < bits; bit++) {
            if (exponent.testBit(bit)) {
              result = result == null ? base : truncate(result.multiply(base), orders, size);
            }
            if (bit + 1 < bits) {
              base = truncate(base.multiply(base), orders, size);
            }
            engine.checkTimeLimit();
          }
          return result;
        }
      }
      GenPolynomial<BigRational> poly = jas.expr2JAS(expr, false);
      if (poly == null) {
        // a symbol which is no variable
        throw JASConversionException.FAILED;
      }
      return truncate(poly, orders, size);
    }

    /** <code>poly</code> without the terms which exceed <code>orders</code> in some variable. */
    private static GenPolynomial<BigRational> truncate(GenPolynomial<BigRational> poly,
        long[] orders, int size) {
      final int count = orders.length;
      GenPolynomial<BigRational> result = null;
      for (Map.Entry<ExpVector, BigRational> entry : poly.getMap().entrySet()) {
        ExpVector exponents = entry.getKey();
        boolean inside = true;
        for (int j = 0; j < count && inside; j++) {
          inside = exponents.getVal(size - j - 1) <= orders[j];
        }
        if (!inside) {
          if (result == null) {
            // copy the terms before this one
            result = poly.ring.getZERO().copy();
            for (Map.Entry<ExpVector, BigRational> previous : poly.getMap().entrySet()) {
              if (previous.getKey().equals(exponents)) {
                break;
              }
              result.doPutToMap(previous.getKey(), previous.getValue());
            }
          }
        } else if (result != null) {
          result.doPutToMap(exponents, entry.getValue());
        }
      }
      return result == null ? poly : result;
    }

    /**
     * An upper bound of the degree of the polynomial <code>expr</code> in <code>variable</code>;
     * {@link Long#MAX_VALUE} if it is not known.
     */
    private static long degreeBound(IExpr expr, IExpr variable) {
      if (expr.equals(variable)) {
        return 1L;
      }
      if (expr.isFree(variable)) {
        return 0L;
      }
      if (expr.isPlus() || expr.isTimes()) {
        IAST ast = (IAST) expr;
        long bound = 0L;
        for (int i = 1; i <= ast.argSize(); i++) {
          long argBound = degreeBound(ast.get(i), variable);
          if (expr.isPlus()) {
            bound = Math.max(bound, argBound);
          } else if (argBound == Long.MAX_VALUE || bound > Long.MAX_VALUE - argBound) {
            return Long.MAX_VALUE;
          } else {
            bound += argBound;
          }
        }
        return bound;
      }
      if (expr.isPower()) {
        long exponent = expr.exponent().toLongDefault();
        long baseBound = degreeBound(expr.base(), variable);
        if (exponent < 0 || baseBound == Long.MAX_VALUE
            || (baseBound > 0 && exponent > Long.MAX_VALUE / baseBound)) {
          return Long.MAX_VALUE;
        }
        return baseBound * exponent;
      }
      return Long.MAX_VALUE;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() > 2 && ast.last().isRuleAST() && ast.last().first() == S.Assumptions) {
        return withAssumptions(ast.removeAtCopy(ast.argSize()),
            OptionArgs.determineAssumptions(ast.last().second()), engine);
      }
      if (ast.argSize() > 2) {
        // Every specification has to be one before any folding starts. One that is not - an
        // Interval, a Rule, a pattern - does not evaluate, so the fold wraps the whole expression
        // in another unevaluated SeriesCoefficient and carries on, and the nesting deepens with
        // each argument. A later argument that *is* a specification then expands that nest, and
        // the result grows about elevenfold per level: depth 1 answers 28 characters, depth 3
        // answers 28531, and the nine argument calls the fuzzer found never returned at all.
        for (int i = 2; i <= ast.argSize(); i++) {
          if (!isSeriesSpecification(ast.get(i))) {
            return F.NIL;
          }
        }
        IExpr monomialCoefficient = polynomialMonomialCoefficient(ast, engine);
        if (monomialCoefficient.isPresent()) {
          return monomialCoefficient;
        }
        monomialCoefficient = rationalMonomialCoefficient(ast, engine);
        if (monomialCoefficient.isPresent()) {
          return monomialCoefficient;
        }
        IExpr currentExpr = ast.arg1();
        for (int i = 2; i <= ast.argSize(); i++) {
          currentExpr = engine.evaluate(F.SeriesCoefficient(currentExpr, ast.get(i)));
          if (!currentExpr.isPresent()) {
            return F.NIL;
          }
        }
        return currentExpr;
      }

      if (ast.isAST2()) {
        if (ast.arg1() instanceof ASTSeriesData) {
          IExpr arg1 = ast.arg1();
          IExpr arg2 = ast.arg2();
          ASTSeriesData seriesData = (ASTSeriesData) arg1;
          if (arg2.isList() && arg2.argSize() >= 1 && ((IAST) arg2).forAll(IExpr::isRational)) {
            // {n1, n2, ...}: the coefficient of the series in the first variable, whose coefficients
            // are series in the next variables
            IAST orders = (IAST) arg2;
            IExpr coefficient =
                engine.evaluate(F.SeriesCoefficient(seriesData, orders.arg1()));
            if (orders.argSize() == 1) {
              return coefficient;
            }
            IAST rest = orders.rest();
            if (coefficient instanceof ASTSeriesData) {
              return engine.evaluate(F.SeriesCoefficient(coefficient, rest));
            }
            if (coefficient.isIndeterminate()) {
              // beyond the order of the series
              return coefficient;
            }
            if (coefficient.isNumber()) {
              // a constant coefficient: only its 0th coefficient in the other variables is not 0
              return rest.forAll(IExpr::isZero) ? coefficient : F.C0;
            }
            return F.NIL;
          }
          IExpr list = seriesData.arg3();
          IExpr nminExpr = seriesData.arg4();
          IExpr nmaxExpr = seriesData.arg5();
          IExpr denExpr = seriesData.arg6();
          IExpr nExpr = arg2;
          if (arg2.isList3()) {
            nExpr = ((IAST) arg2).arg3();
          }

          IAST listAST = (IAST) list;
          IExpr kExpr = engine.evaluate(F.Subtract(F.Times(nExpr, denExpr), nminExpr));

          if (kExpr.isInteger()) {
            int k = kExpr.toIntDefault();

            if (k < 0) {
              return F.C0;
            }

            int nmax = nmaxExpr.toIntDefault();
            int nmin = nminExpr.toIntDefault();

            if (k >= nmax - nmin) {
              return S.Indeterminate;
            }

            if (k < listAST.argSize()) {
              return listAST.get(k + 1);
            } else {
              return F.C0;
            }
          } else if (kExpr.isRational()) {
            return F.C0;
          }
          return F.NIL;
        }
        if (ast.arg2().isList3() && ((IAST) ast.arg2()).arg3().isInteger()
            && ast.arg1().has(y -> Series.isWhittaker(y, ((IAST) ast.arg2()).arg1()), true)) {
          // the coefficient is read off the expansion, which goes through Hypergeometric1F1 for
          // WhittakerM and HypergeometricU (or the asymptotic sum at Infinity) for WhittakerW
          IAST spec = (IAST) ast.arg2();
          IExpr series = engine.evaluate(F.Series(ast.arg1(), spec));
          if (series instanceof ASTSeriesData) {
            return engine.evaluate(F.SeriesCoefficient(series, spec.arg3()));
          }
          return F.NIL;
        }
        if (ast.arg2().isList3()) {
          IAST spec = (IAST) ast.arg2();
          if (spec.arg1().isVariable() && !spec.arg2().isDirectedInfinity()
              && ASTSeriesData.hasIrregularPower(ast.arg1(), spec.arg1(), spec.arg2(), engine)) {
            // a power like x^m has no power series
            return F.NIL;
          }
          if (spec.arg1().isVariable() && !spec.arg2().isDirectedInfinity()
              && ast.arg1().has(y -> Series.isSymbolicPowerFunction(y, spec.arg1(), spec.arg2(),
                  engine), true)) {
            // a function with the factor x^m, like Gamma(m, x)
            return F.NIL;
          }
          IExpr matched = matcher1().apply(ast);
          if (matched.isPresent()) {
            // the rule for Log(x) at x0 gives powers of 1/x0, which are no coefficients at 0
            final IExpr coefficient = engine.evalQuiet(matched);
            if (isDefinedCoefficient(coefficient)) {
              return coefficient;
            }
          }
          IExpr function = ast.arg1();

          IAST list = (IAST) ast.arg2();
          IExpr x = list.arg1();
          if (!x.isVariable()) {
            // Everything below builds substitution rules keyed on x. A literal there gives a rule
            // that matches in places it was never meant to and rewrites them into something that
            // matches again, so the substitution never reaches a fixed point and runs out of
            // stack rather than answering.
            // `1` is not a valid variable.
            return Errors.printMessage(S.SeriesCoefficient, "ivar", F.List(x), engine);
          }
          IExpr x0 = list.arg2();

          IExpr n = list.arg3();
          IExpr functionCoefficient = F.NIL;

          if (function.isAST()) {
            functionCoefficient = specialFunctionCoefficient((IAST) function, x, x0, n);
            if (functionCoefficient.isPresent()
                && functionCoefficient.isFree(f -> f.isIndeterminate(), true)) {
              return functionCoefficient;
            }
          }
          functionCoefficient = functionCoefficient(ast, function, x, x0, n, engine);
          if (functionCoefficient.isPresent()
              && functionCoefficient.isFree(f -> f.isIndeterminate(), true)) {
            return functionCoefficient;
          }
          return laurentCoefficientOfOtherFunction(function, x, x0, n, engine);
        }
      }

      return F.NIL;
    }

    /**
     * The coefficient of <code>(x-x0)^n</code> for a fraction <code>n</code> from the Puiseux
     * series of the function: <code>1</code> for <code>Sqrt(x)+x</code> and <code>n == 1/2</code>.
     *
     * @return {@link F#NIL} if the function has no such series
     */
    private static @AllowNIL IExpr fractionalCoefficient(IExpr function, IExpr x, IExpr x0,
        IFraction n, EvalEngine engine) {
      if (function.isFree(x) || function.isPolynomial(x)) {
        return F.C0;
      }
      final IExpr series =
          engine.evaluate(F.Series(function, F.list(x, x0, F.Max(F.C0, n.ceilFraction()))));
      if (!(series instanceof ASTSeriesData)) {
        return F.NIL;
      }
      final IExpr coefficient = engine.evaluate(F.SeriesCoefficient(series, n));
      return coefficient.isIndeterminate() ? F.NIL : coefficient;
    }

    private static @AllowNIL IExpr functionCoefficient(final IAST ast, IExpr function, IExpr x, IExpr x0,
        IExpr n, EvalEngine engine) {

      if (n.isFraction() && x0.isDirectedInfinity()) {
        return fractionalCoefficient(function, x, x0, (IFraction) n, engine);
      }
      if (x0.isDirectedInfinity()) {
        IExpr subFunc = engine.evaluate(F.Together(F.subst(function, x, F.Power(x, F.CN1))));
        return functionCoefficient(ast, subFunc, x, F.C0, n, engine);
      }

      if (n.isReal()) {
        if (n.isFraction() && !((IFraction) n).denominator().isOne()) {
          return fractionalCoefficient(function, x, x0, (IFraction) n, engine);
        }
        if (!n.isInteger()) {
          return F.NIL;
        }
      }
      if (function.isFree(x)) {
        if (n.isZero()) {
          return function;
        }
        return F.Piecewise(F.list(F.list(function, F.Equal(n, F.C0))), F.C0);
      }
      if (n.isInteger()) {
        // the derivatives of Binomial(x, 8) are products 0*ComplexInfinity at the integers
        IExpr product = ASTSeriesData.replaceFactorialPowers(function, x, x0, engine);
        if (!product.equals(function)) {
          return functionCoefficient(ast, product, x, x0, n, engine);
        }
      }

      if (n.isInteger() && x0.isZero() && function.isPolynomial(x)) {
        // the products and powers of a polynomial are truncated at the degree n, the expanded
        // polynomial can be much larger: Product((1-x^k)^(20*k), {k,1,20})
        IExpr truncatedCoeff = truncatedPolynomialCoefficient(function, x, n.toLongDefault(), engine);
        if (truncatedCoeff.isPresent()) {
          return truncatedCoeff;
        }
      }
      if (n.isInteger() && x0.isZero()) {
        // one coefficient of a rational function: power series division, no partial fractions
        IExpr divisionCoeff =
            TruncatedPowerSeries.rationalDivisionCoefficient(function, x, n.toIntDefault(), engine);
        if (divisionCoeff.isPresent()) {
          return divisionCoeff;
        }
      }

      // Rational Function Expansion Fast-Path ---
      IExpr rationalCoeff = rationalSeriesCoefficient(function, x, x0, n, engine);
      if (rationalCoeff.isPresent()) {
        return rationalCoeff;
      }

      // Binomial Power Fast-Path: (a + b*x)^p with a symbolic index yields a closed Binomial form
      // (avoids the opaque DifferenceRoot the holonomic engine would otherwise emit).
      IExpr binomialCoeff = binomialPowerSeriesCoefficient(function, x, x0, n, engine);
      if (binomialCoeff.isPresent()) {
        return binomialCoeff;
      }

      IExpr temp = polynomialSeriesCoefficient(function, x, x0, n, ast, engine);
      if (temp.isPresent()) {
        return function.isPlus() && !n.isNumber()
            ? withMergedPiecewise(engine.evaluate(temp), n, engine)
            : temp;
      }

      // --- 1. Linearity over Plus Fast-Path ---
      if (function.isPlus()) {
        IAST plus = (IAST) function;
        IExpr sum =
            engine.evaluate(plus.mapThread(F.SeriesCoefficient(F.Slot1, F.List(x, x0, n)), 1));
        return n.isNumber() ? sum : withMergedPiecewise(sum, n, engine);
      }
      if (!n.isNumber()) {
        IExpr scaled = scaledCoefficient(function, x, x0, n, engine);
        if (scaled.isPresent()) {
          return scaled;
        }
      }

      final IExpr point = x0;
      if (n.isInteger() && !n.isNegative()
          && function.has(y -> isNomeSeriesCall(y, x, point, engine), true)) {
        // a q-series has no derivatives at q == 0 (EllipticTheta(2, 0, q) has the branch point
        // of q^(1/4) there), the coefficient is read off the series
        IExpr series = engine.evaluate(F.Series(function, F.list(x, x0, n)));
        if (series instanceof ASTSeriesData) {
          IExpr coefficient = engine.evaluate(F.SeriesCoefficient(series, n));
          if (coefficient.isPresent() && !coefficient.has(S.Derivative, true)) {
            return coefficient;
          }
        }
        return F.NIL;
      }

      if (x0.isZero() && !n.isNumber()
          && (function.isAST(S.SinIntegral, 2) || function.isAST(S.SinhIntegral, 2))) {
        IExpr c = engine.evaluate(F.Divide(function.first(), x));
        if (c.isFree(x)) {
          // only odd powers: c^n/(n*n!), for SinIntegral with the sign (-1)^((n-1)/2) == -I*I^n
          IExpr coefficient = F.Times(F.Power(c, n), F.Power(n, F.CN2),
              F.Power(F.Gamma(n), F.CN1));
          if (function.isAST(S.SinIntegral, 2)) {
            coefficient = F.Times(F.CNI, F.Power(F.CI, n), coefficient);
          }
          return engine.evaluate(F.Piecewise(F.list(F.list(coefficient,
              F.And(F.Equal(F.Mod(n, F.C2), F.C1), F.GreaterEqual(n, F.C1)))), F.C0));
        }
      }

      if (n.isInteger()
          && function.has(y -> isExponentialIntegral(y, x) && isSingularAt(y, x, point, engine),
              true)
          && SERIES_GUARD.get().add(function)) {
        // Series asks for coefficients too: only the first call reads them off the series
        try {
          // a series to a negative order isn't expanded
          final IExpr order = n.isNegative() ? F.C0 : n;
          IExpr series = engine.evaluate(F.Series(function, F.list(x, x0, order)));
          if (series instanceof ASTSeriesData) {
            IExpr coefficient = engine.evaluate(F.SeriesCoefficient(series, n));
            if (coefficient.isPresent() && !coefficient.has(S.Derivative, true)) {
              return coefficient;
            }
          }
        } finally {
          SERIES_GUARD.get().remove(function);
        }
      }

      // --- 2. Holonomic Sequence Fast-Path (Fibonacci, ChebyshevU, DifferenceRoot) ---
      IExpr holonomicCoeff = holonomicSeriesCoefficient(function, x, x0, n, engine);
      if (holonomicCoeff.isPresent()) {
        return holonomicCoeff;
      }
      if (!n.isNumber()) {
        IExpr expandedCoeff = expandedCoefficient(function, x, x0, n, engine);
        if (expandedCoeff.isPresent()) {
          return expandedCoeff;
        }
        IExpr trigCoeff = trigProductCoefficient(function, x, x0, n, engine);
        if (trigCoeff.isPresent()) {
          return trigCoeff;
        }
      }

      // --- Series Multiplication (Cauchy Product) Fast-Path ---
      if (function.isTimes()) {
        IAST times = (IAST) function;
        IExpr varPart = x0.isZero() ? x : engine.evaluate(F.Subtract(x, x0));

        IExpr extractedPower = F.C0;
        IASTAppendable restTimes = F.TimesAlloc(times.argSize());

        for (int i = 1; i <= times.argSize(); i++) {
          IExpr arg = times.get(i);
          if (arg.equals(varPart)) {
            extractedPower = engine.evaluate(F.Plus(extractedPower, F.C1));
          } else if (arg.isPower() && arg.base().equals(varPart) && arg.exponent().isInteger()) {
            extractedPower = engine.evaluate(F.Plus(extractedPower, arg.exponent()));
          } else {
            restTimes.append(arg);
          }
        }

        if (!extractedPower.isZero()) {
          IExpr restFunction = engine.evaluate(restTimes.oneIdentity1());
          IExpr shiftedN = engine.evaluate(F.Subtract(n, extractedPower));
          return engine.evaluate(F.SeriesCoefficient(restFunction, F.List(x, x0, shiftedN)));
        }

        if (n.isInteger()) {
          int nInt = n.toIntDefault();
          ASTSeriesData productSeries = null;
          boolean success = true;

          int minTotal = 0;
          java.util.List<ASTSeriesData> components = new java.util.ArrayList<>();

          for (int i = 1; i <= times.argSize(); i++) {
            IExpr arg = times.get(i);
            ASTSeriesData probed = ASTSeriesData.seriesDataRecursive(arg, x, x0, 1, engine);
            if (probed == null) {
              success = false;
              break;
            }
            minTotal += probed.minExponent();
            components.add(probed);
          }

          if (success) {
            for (int i = 0; i < components.size(); i++) {
              ASTSeriesData probed = components.get(i);
              int minOthers = minTotal - probed.minExponent();
              int targetTruncate = Math.max(nInt - minOthers + 1, 0) + 2;

              ASTSeriesData componentSeries = ASTSeriesData.seriesDataRecursive(times.get(i + 1), x,
                  x0, targetTruncate, engine);

              if (componentSeries == null) {
                success = false;
                break;
              }

              if (productSeries == null) {
                productSeries = componentSeries;
              } else {
                productSeries = productSeries.timesPS(componentSeries);
              }
            }

            if (success && productSeries != null) {
              int kIdx = nInt * productSeries.puiseuxDenominator();
              IExpr coeff = productSeries.coefficient(kIdx);
              if (coeff != null) {
                if (!x0.isNumericFunction(true)) {
                  // at a point like (-1+Sqrt(1+4*c))/2 reduce by the root before expanding
                  IExpr reduced = ASTSeriesData.reduceQuadraticRadical(coeff, engine);
                  if (reduced.isPresent()) {
                    return reduced;
                  }
                }
                return engine.evaluate(F.Together(F.ExpandAll(coeff)));
              }
            }
          }
        }
      }

      if (function.isAST(S.InverseSeries) && function.argSize() >= 1) {
        IExpr f = function.first();
        IExpr innerX = x;
        if (function.argSize() >= 2) {
          innerX = function.second();
        }
        IExpr lbCoeff = ASTSeriesData.lagrangeBurmannCoefficient(f, innerX, x0, n, engine);
        if (lbCoeff.isPresent()) {
          return lbCoeff;
        }
      } else if (function.isAST1() && function.head().isAST(S.InverseFunction)) {
        IExpr fExpr = function.head().first();
        if (fExpr.isSymbol() || fExpr.isAST(S.Function)) {
          IExpr f = engine.evaluate(F.unaryAST1(fExpr, x));
          IExpr lbCoeff = ASTSeriesData.lagrangeBurmannCoefficient(f, x, x0, n, engine);
          if (lbCoeff.isPresent()) {
            return lbCoeff;
          }
        } else {
          return F.NIL;
        }
      }

      IExpr compositeCoeff = compositeSeriesCoefficient(function, x, x0, n, engine);
      if (compositeCoeff.isPresent()) {
        return engine.evaluate(F.Expand(compositeCoeff));
      }
      if (function.isPower()) {
        IExpr b = function.base();
        IExpr exponent = function.exponent();
        if (b.equals(x)) {
          if (exponent.isNumber()) {
            INumber exp = (INumber) exponent;
            if (exp.isInteger()) {
              if (x0.isZero()) {
                return F.Piecewise(F.list(F.list(F.C1, F.Equal(n, exp))), F.C0);
              }
              return F.Piecewise(
                  F.list(F.list(F.Times(F.Power(x0, F.Plus(exp, n.negate())), F.Binomial(exp, n)),
                      F.LessEqual(F.C0, n, exp))),
                  F.C0);
            }
          }
          if (!x0.isZero() && exponent.isFree(x)) {
            IExpr exp = exponent;
            return F.Piecewise(
                F.list(F.list(F.Times(F.Power(x0, F.Plus(exp, n.negate())), F.Binomial(exp, n)),
                    F.GreaterEqual(n, F.C0))),
                F.C0);
          }
        }
        if (b.isFree(x)) {
          IExpr[] linear = exponent.linear(x);
          if (linear != null) {
            if (x0.isZero()) {
              IExpr a = linear[0];
              IExpr c = linear[1];
              return F
                  .Piecewise(F.list(F.list(F.Times(F.Power(b, a), F.Power(F.Factorial(n), F.CN1),
                      F.Power(F.Times(c, F.Log(b)), n)), F.GreaterEqual(n, F.C0))), F.C0);
            } else if (linear[0].isZero() && linear[1].isOne()) {
              return expSeriesCoefficient(b, x0, n);
            } else if (!n.isNumber()) {
              final IExpr value =
                  engine.evaluate(F.Power(b, F.Plus(linear[0], F.Times(linear[1], x0))));
              return F.Piecewise(F.list(F.list(
                  F.Times(value, F.Power(F.Factorial(n), F.CN1),
                      F.Power(F.Times(linear[1], F.Log(b)), n)),
                  F.GreaterEqual(n, F.C0))), F.C0);
            }
          }
        } else if (b.equals(exponent) && x0.isZero()) {
          if (exponent.equals(x)) {
            return expSeriesCoefficient(b, x0, n);
          }
        }
      }

      if (x0.isReal()) {
        final int x0Value = x0.toIntDefault();
        if (x0Value != 0) {
          return taylorCoefficient(function, x, x0, n, engine);
        }
        x0 = F.ZZ(x0Value);
      }

      return taylorCoefficient(function, x, x0, n, engine);
    }

    /**
     * The coefficient of <code>(x-x0)^n</code> for a symbolic <code>n</code> in
     * <code>c*f(x)</code> from the one of <code>f(x)</code>, and in <code>f(a+b*x)</code> from the
     * one of <code>f(x)</code> at <code>a+b*x0</code>.
     *
     * @return {@link F#NIL} if the function has another form or the coefficient of
     *         <code>f(x)</code> isn't known
     */
    private static @AllowNIL IExpr scaledCoefficient(IExpr function, IExpr x, IExpr x0, IExpr n,
        EvalEngine engine) {
      if (function.isTimes()) {
        final IAST times = (IAST) function;
        final IASTAppendable constants = F.TimesAlloc(times.argSize());
        final IASTAppendable rest = F.TimesAlloc(times.argSize());
        times.filter(constants, rest, factor -> factor.isFree(x));
        if (constants.argSize() > 0) {
          return timesCoefficient(rest.oneIdentity1(), constants.oneIdentity1(), x, x0, n, engine);
        }
      }
      if (function.isAST1() && function.head().isFree(x)) {
        final IExpr[] linear = function.first().linear(x);
        if (linear == null || linear[1].isZero() || linear[0].isZero() && linear[1].isOne()) {
          return F.NIL;
        }
        // f(a+b*x) at x0 is f(y) at y0==a+b*x0 with y-y0==b*(x-x0)
        final IExpr y0 = engine.evaluate(F.Plus(linear[0], F.Times(linear[1], x0)));
        return timesCoefficient(F.unaryAST1(function.head(), x), F.Power(linear[1], n), x, y0, n,
            engine);
      }
      return F.NIL;
    }

    /**
     * The coefficient of <code>(x-x0)^n</code> for a symbolic <code>n</code> in a product or power
     * like <code>(E^x-1)^2</code> from the ones of the expanded terms.
     *
     * @return {@link F#NIL} if there is nothing to expand or the coefficient of a term isn't known
     */
    private static @AllowNIL IExpr expandedCoefficient(IExpr function, IExpr x, IExpr x0, IExpr n,
        EvalEngine engine) {
      if (function.isTimes() || function.isPower()) {
        if (expandedTerms(function) > MAX_EXPANDED_TERMS) {
          return F.NIL;
        }
        return TimeLimits.callOrNil(engine, () -> {
          final IExpr expanded = engine.evaluate(F.Expand(function));
          if (expanded.isPlus()) {
            final IExpr sum = engine.evaluate(F.SeriesCoefficient(expanded, F.List(x, x0, n)));
            return sum.isFree(S.SeriesCoefficient, true) ? sum : F.NIL;
          }
          return F.NIL;
        }, MachineProfile.millis(SYMBOLIC_COEFFICIENT_MILLIS));
      }
      return F.NIL;
    }

    /**
     * The coefficient of <code>(x-x0)^n</code> for a symbolic <code>n</code> in a product of
     * sines, cosines, exponential functions with linear arguments and powers of <code>x</code>,
     * like <code>Sin(x)^2</code> or <code>E^(2*x)*Cosh(3*x)</code>, from the ones of the sum which
     * is equal to it.
     *
     * @return {@link F#NIL} if the function has another form or the coefficient of a term isn't
     *         known
     */
    private static @AllowNIL IExpr trigProductCoefficient(IExpr function, IExpr x, IExpr x0,
        IExpr n, EvalEngine engine) {
      if (!function.isTimes() && !function.isPower()) {
        return F.NIL;
      }
      final IAST factors = function.isTimes() ? (IAST) function : F.unaryAST1(S.Times, function);
      int trigDegree = 0;
      boolean isTrigOnly = true;
      boolean hasExponential = false;
      for (IExpr factor : factors) {
        if (factor.isFree(x)) {
          continue;
        }
        final boolean isPower = factor.isPower() && factor.exponent().isInteger();
        final IExpr base = isPower ? factor.base() : factor;
        if (base.isAST1() && (base.isSin() || base.isCos() || base.isSinh() || base.isCosh())
            && base.first().linear(x) != null) {
          final int degree = isPower ? factor.exponent().toIntDefault() : 1;
          if (degree < 1 || degree > MAX_EXPANDED_TERMS) {
            return F.NIL;
          }
          trigDegree += degree;
          continue;
        }
        isTrigOnly = false;
        if (base.equals(x)) {
          continue;
        }
        if (!factor.isPower() || !factor.base().isFree(x) || factor.exponent().linear(x) == null) {
          return F.NIL;
        }
        hasExponential = true;
      }
      if (trigDegree == 0 || trigDegree > MAX_EXPANDED_TERMS
          // nothing to expand in x^k*Sin(x)
          || trigDegree == 1 && !hasExponential) {
        return F.NIL;
      }
      final boolean isReduced = isTrigOnly;
      return TimeLimits.callOrNil(engine, () -> {
        if (isReduced) {
          // the multiple angles have real coefficients
          final IExpr reduced = engine.evaluate(F.TrigReduce(function));
          final IExpr coefficient = coefficientOfSum(reduced, x, x0, n, engine);
          if (coefficient.isPresent()) {
            return coefficient;
          }
        }
        return coefficientOfSum(engine.evaluate(F.Expand(F.TrigToExp(function))), x, x0, n, engine);
      }, MachineProfile.millis(SYMBOLIC_COEFFICIENT_MILLIS));
    }

    /** The coefficient in the sum <code>sum</code> or {@link F#NIL} if it isn't known. */
    private static @AllowNIL IExpr coefficientOfSum(IExpr sum, IExpr x, IExpr x0, IExpr n,
        EvalEngine engine) {
      if (sum.has(y -> y.isTimes() && ((IAST) y).count(z -> z.isPlus() && !z.isFree(x)) > 0,
          false)) {
        sum = engine.evaluate(F.Expand(sum));
      }
      if (!sum.isPlus()) {
        final IExpr single = sum;
        if (sum.has(y -> y.isTimes() && ((IAST) y).count(z -> z.isAST1() && !z.isFree(x)) > 1
            || y.isPower() && y.base().isAST1() && !y.base().isFree(x), false)
            || single.isFree(x)) {
          return F.NIL;
        }
      }
      final IExpr coefficient = engine.evaluate(F.SeriesCoefficient(sum, F.List(x, x0, n)));
      return coefficient.isFree(S.SeriesCoefficient, true) ? coefficient : F.NIL;
    }

    /**
     * A bound for the number of terms of the expanded <code>expr</code>, at most
     * {@link Long#MAX_VALUE}.
     */
    private static long expandedTerms(IExpr expr) {
      if (expr.isPlus()) {
        long sum = 0L;
        for (IExpr term : (IAST) expr) {
          sum = LongMath.saturatedAdd(sum, expandedTerms(term));
        }
        return sum;
      }
      if (expr.isTimes()) {
        long product = 1L;
        for (IExpr factor : (IAST) expr) {
          product = LongMath.saturatedMultiply(product, expandedTerms(factor));
        }
        return product;
      }
      if (expr.isPower() && expr.exponent().isInteger()) {
        final long terms = expandedTerms(expr.base());
        if (terms > 1L) {
          final int exponent = expr.exponent().toIntDefault();
          if (F.isNotPresent(exponent) || Math.abs(exponent) > MAX_EXPANDED_TERMS
              || terms > MAX_EXPANDED_TERMS) {
            return Long.MAX_VALUE;
          }
          // the number of monomials of the degree exponent
          final int degree = Math.abs(exponent);
          return LongMath.binomial(degree + (int) terms - 1, degree);
        }
      }
      return 1L;
    }

    /**
     * The coefficient of <code>(x-x0)^n</code> in <code>function</code> times
     * <code>factor</code>, which is free of <code>x</code>.
     *
     * @return {@link F#NIL} if the coefficient isn't known
     */
    private static @AllowNIL IExpr timesCoefficient(IExpr function, IExpr factor, IExpr x, IExpr x0,
        IExpr n, EvalEngine engine) {
      final IExpr coefficient =
          engine.evaluate(F.SeriesCoefficient(function, F.List(x, x0, n)));
      if (!coefficient.isFree(S.SeriesCoefficient, true) || !isDefinedCoefficient(coefficient)) {
        return F.NIL;
      }
      final IAST cases = casesOrZero(coefficient);
      if (cases.isNIL()) {
        return engine.evaluate(F.Times(factor, coefficient));
      }
      final IASTAppendable result = F.ListAlloc(cases.argSize());
      for (IExpr element : cases) {
        final IExpr condition = element.second();
        // c^n is c^k in the case n==k
        final IExpr value = condition.isAST(S.Equal, 3) && condition.first().equals(n)
            ? F.subst(factor, n, condition.second())
            : factor;
        result.append(
            F.list(engine.evaluate(F.Times(value, element.first())), condition));
      }
      return F.Piecewise(result, F.C0);
    }

    /**
     * The list <code>{{v1, c1}, {v2, c2},...}</code> of a <code>Piecewise</code> function which is
     * <code>0</code> otherwise.
     *
     * @return {@link F#NIL} for other expressions
     */
    private static @AllowNIL IAST casesOrZero(IExpr expr) {
      if (expr.isAST(S.Piecewise) && expr.argSize() >= 1 && expr.argSize() <= 2
          && expr.first().isList() && (expr.argSize() == 1 || expr.second().isZero())
          && ((IAST) expr.first()).forAll(element -> element.isList2())) {
        return (IAST) expr.first();
      }
      return F.NIL;
    }

    /** The largest number of orders written as cases of their own when cases are combined. */
    private static final int MAX_SINGLE_ORDERS = 10;

    /**
     * Write the <code>Piecewise</code> terms of a sum as one: the coefficient of
     * <code>E^(2*x)+E^(5*x)</code> is <code>Piecewise({{(2^n+5^n)/n!, n&gt;=0}}, 0)</code>, the one
     * of <code>(1+x)*E^x</code> is
     * <code>Piecewise({{1, n==0}, {1/(-1+n)!+1/n!, n&gt;=1}}, 0)</code>. Terms with other conditions
     * than <code>n==k, n&gt;k, n&gt;=k</code> for an integer <code>k</code> are only combined with
     * those of the same condition.
     */
    private static IExpr withMergedPiecewise(IExpr sum, IExpr n, EvalEngine engine) {
      if (!sum.isPlus()) {
        return sum;
      }
      final Map<IExpr, IASTAppendable> values = new java.util.LinkedHashMap<IExpr, IASTAppendable>();
      final IASTAppendable result = F.PlusAlloc(sum.argSize());
      final IASTAppendable ordered = F.PlusAlloc(sum.argSize());
      for (IExpr term : (IAST) sum) {
        final IAST cases = casesOrZero(term);
        if (cases.isPresent() && isOrderedCases(cases, n)) {
          ordered.append(term);
        } else if (cases.argSize() == 1) {
          values.computeIfAbsent(cases.arg1().second(), c -> F.PlusAlloc(sum.argSize()))
              .append(cases.arg1().first());
        } else {
          result.append(term);
        }
      }
      if (ordered.argSize() > 1) {
        final IExpr merged = mergedOrders(ordered, n, engine);
        if (merged.isPresent()) {
          result.append(merged);
        } else {
          result.appendArgs(ordered);
        }
      } else {
        result.appendArgs(ordered);
      }
      if (values.size() + result.argSize() == sum.argSize()) {
        return sum;
      }
      values.forEach((condition, plus) -> result
          .append(F.Piecewise(F.list(F.list(sumOfValues(plus, engine), condition)), F.C0)));
      return engine.evaluate(result.oneIdentity0());
    }

    /**
     * The first integer <code>k</code> of the condition <code>n&gt;=k</code> or
     * <code>n&gt;k-1</code>, or {@link Config#INVALID_INT}.
     */
    private static int firstOrder(IExpr condition, IExpr n) {
      if ((condition.isAST(S.GreaterEqual, 3) || condition.isAST(S.Greater, 3))
          && condition.first().equals(n) && condition.second().isInteger()) {
        final int k = condition.second().toIntDefault();
        return F.isPresent(k) && condition.isAST(S.Greater) ? k + 1 : k;
      }
      return Config.INVALID_INT;
    }

    /** The integer <code>k</code> of the condition <code>n==k</code>, or {@link Config#INVALID_INT}. */
    private static int singleOrder(IExpr condition, IExpr n) {
      return condition.isAST(S.Equal, 3) && condition.first().equals(n)
          && condition.second().isInteger() ? condition.second().toIntDefault()
              : Config.INVALID_INT;
    }

    /** Test for disjoint conditions <code>n==k</code> and at most one <code>n&gt;=k</code>. */
    private static boolean isOrderedCases(IAST cases, IExpr n) {
      final java.util.Set<Integer> single = new java.util.HashSet<Integer>();
      int first = Config.INVALID_INT;
      for (IExpr element : cases) {
        final int k = singleOrder(element.second(), n);
        if (F.isPresent(k)) {
          if (!single.add(k)) {
            return false;
          }
        } else if (F.isPresent(first) || F.isNotPresent(first = firstOrder(element.second(), n))) {
          return false;
        }
      }
      final int start = first;
      return F.isNotPresent(start) || single.stream().allMatch(k -> k < start);
    }

    /**
     * The sum of <code>Piecewise</code> functions whose conditions satisfy
     * {@link #isOrderedCases(IAST, IExpr)} as one <code>Piecewise</code> function.
     *
     * @return {@link F#NIL} if none has a condition <code>n&gt;=k</code>, there are too many single
     *         orders or a value isn't defined
     */
    private static @AllowNIL IExpr mergedOrders(IAST terms, IExpr n, EvalEngine engine) {
      final java.util.TreeMap<Integer, IASTAppendable> single =
          new java.util.TreeMap<Integer, IASTAppendable>();
      final java.util.TreeMap<Integer, IASTAppendable> ranges =
          new java.util.TreeMap<Integer, IASTAppendable>();
      for (IExpr term : terms) {
        for (IExpr element : casesOrZero(term)) {
          final int k = singleOrder(element.second(), n);
          (F.isPresent(k) ? single : ranges)
              .computeIfAbsent(F.isPresent(k) ? k : firstOrder(element.second(), n),
                  key -> F.PlusAlloc(4))
              .append(element.first());
        }
      }
      if (ranges.isEmpty()) {
        return F.NIL;
      }
      int last = ranges.lastKey();
      if ((long) last - ranges.firstKey() + single.size() > MAX_SINGLE_ORDERS) {
        return F.NIL;
      }
      final java.util.TreeSet<Integer> orders = new java.util.TreeSet<Integer>(single.keySet());
      for (int k = ranges.firstKey(); k < last; k++) {
        orders.add(k);
      }
      while (orders.contains(last)) {
        last++;
      }
      final IASTAppendable cases = F.ListAlloc(orders.size() + 1);
      for (int k : orders) {
        final IASTAppendable value = F.PlusAlloc(4);
        if (single.containsKey(k)) {
          value.appendArgs(single.get(k));
        }
        for (IAST range : ranges.headMap(k, true).values()) {
          value.append(F.subst(range, n, F.ZZ(k)));
        }
        IExpr coefficient = engine.evalQuiet(value);
        if (!coefficient.isSpecialsFree()) {
          return F.NIL;
        }
        if (coefficient.isPlus() && coefficient.isNumericFunction()) {
          // (3+Sqrt(2))*(1-Sqrt(2))+... of a sum of powers of conjugate radicals
          final IExpr expanded = engine.evalQuiet(F.Expand(coefficient));
          if (expanded.leafCount() < coefficient.leafCount()) {
            coefficient = expanded;
          }
        }
        if (k > last || !coefficient.isZero()) {
          cases.append(F.list(coefficient, F.Equal(n, F.ZZ(k))));
        }
      }
      final IASTAppendable all = F.PlusAlloc(terms.argSize());
      ranges.values().forEach(all::appendArgs);
      cases.append(F.list(sumOfValues(all, engine), F.GreaterEqual(n, F.ZZ(last))));
      return F.Piecewise(cases, F.C0);
    }

    /** The sum of the terms, over a common denominator like <code>n!</code> if that is shorter. */
    private static IExpr sumOfValues(IAST plus, EvalEngine engine) {
      final IExpr sum = engine.evaluate(plus.oneIdentity0());
      if (!sum.isPlus()) {
        return sum;
      }
      final IExpr denominator = engine.evaluate(F.Denominator(sum.first()));
      if (denominator.isNumber()) {
        return sum;
      }
      final IExpr numerator = engine.evaluate(((IAST) sum).map(t -> F.Times(t, denominator), 1));
      final IExpr quotient = engine.evaluate(F.Divide(numerator, denominator));
      return quotient.leafCount() < sum.leafCount() ? quotient : sum;
    }

    /**
     * The coefficient <code>Piecewise({{b^x0*Log(b)^n/n!, n&gt;=0}}, 0)</code> of the
     * <code>n</code>-th power in the series of <code>b^x</code> around <code>x0</code>.
     */
    private static IExpr expSeriesCoefficient(IExpr b, IExpr x0, IExpr n) {
      return F.Piecewise(F.list(F.list(
          F.Times(F.Power(b, x0), F.Power(F.Factorial(n), F.CN1), F.Power(F.Log(b), n)),
          F.GreaterEqual(n, F.C0))), F.C0);
    }

    /**
     * Series coefficient of a binomial power <code>(a + b*x)^p</code> with a symbolic index
     * <code>n</code>, expanded around <code>x==0</code>.
     *
     * <p>
     * The coefficient of <code>x^n</code> in <code>(a + b*x)^p</code> is
     * <code>b^n * a^(p-n) * Binomial(p, n)</code>. When <code>p</code> is a non-negative integer
     * the expansion is finite, so the index is bounded by <code>0 &lt;= n &lt;= p</code>; otherwise
     * the series runs for all <code>n &gt;= 0</code>. Returning this closed Binomial form is a
     * readability improvement over the equivalent (but opaque) <code>DifferenceRoot</code> the
     * holonomic engine would otherwise emit for a finite binomial power.
     *
     * @return a {@link S#Piecewise} expression, or {@link F#NIL} if <code>function</code> is not a
     *         binomial power with a symbolic index expanded around zero
     */
    private static @AllowNIL IExpr binomialPowerSeriesCoefficient(IExpr function, IExpr x, IExpr x0, IExpr n,
        EvalEngine engine) {
      if (n.isNumber() || !x0.isZero() || !function.isPower()) {
        return F.NIL;
      }
      IExpr p = function.exponent();
      if (!p.isFree(x)) {
        return F.NIL;
      }
      // Negative integer exponents are rational functions handled by rationalSeriesCoefficient.
      if (p.isInteger() && p.isNegative()) {
        return F.NIL;
      }
      IExpr[] linear = function.base().linear(x);
      if (linear == null) {
        return F.NIL;
      }
      IExpr a = linear[0];
      IExpr b = linear[1];
      // a==0 would leave the messy 0^(p-n) factor; b==0 means the base is free of x.
      if (a.isZero() || b.isZero()) {
        return F.NIL;
      }
      IExpr coeff =
          engine.evaluate(F.Times(F.Power(b, n), F.Power(a, F.Subtract(p, n)), F.Binomial(p, n)));
      IExpr condition = p.isInteger() //
          ? F.LessEqual(F.C0, n, p) //
          : F.GreaterEqual(n, F.C0);
      return F.Piecewise(F.list(F.list(coeff, condition)), F.C0);
    }

    /**
     * Constructs a DifferenceRoot (Holonomic sequence) representation for the series coefficients
     * of rational functions P(x)/Q(x) when 'n' is symbolic, and matches known identities (like
     * Fibonacci and ChebyshevU) for both numeric and symbolic 'n'.
     */
    private static @AllowNIL IExpr holonomicSeriesCoefficient(IExpr function, IExpr x, IExpr x0, IExpr n,
        EvalEngine engine) {
      java.util.Set<IExpr> guard = HOLONOMIC_GUARD.get();
      if (guard.contains(function)) {
        return F.NIL;
      }
      guard.add(function);
      try {
        IExpr funcToExpand = function;
        if (!x0.isZero()) {
          if (x0.isDirectedInfinity()) {
            funcToExpand = engine.evaluate(F.subst(function, x, F.Power(x, F.CN1)));
          } else {
            funcToExpand = engine.evaluate(F.subst(function, x, F.Plus(x, x0)));
          }
        }

        IExpr num = engine.evaluate(F.Numerator(F.Together(funcToExpand)));
        IExpr den = engine.evaluate(F.Denominator(F.Together(funcToExpand)));

        if (num.isPolynomial(x) && den.isPolynomial(x)) {
          IExpr denAtZero = engine.evaluate(F.subst(den, x, F.C0));
          if (!denAtZero.isZero() && !ASTSeriesData.isExactNumericZero(denAtZero, engine)
              // a pole at a point like 1+Sqrt(1+c): the constant term is zero without evaluating
              // to 0
              && !ASTSeriesData.isExactRadicalZero(denAtZero, engine)) {
            // Normalize so that the constant term of the denominator is 1
            IExpr normFactor = engine.evaluate(F.Divide(F.C1, denAtZero));
            IExpr normNum = engine.evaluate(F.Expand(F.Times(num, normFactor)));
            IExpr normDen = engine.evaluate(F.Expand(F.Times(den, normFactor)));

            IAST denCoeffs = ASTSeriesData.coefficientList(normDen, F.List(x));
            IAST numCoeffs = ASTSeriesData.coefficientList(normNum, F.List(x));

            if (denCoeffs.isList() && denCoeffs.argSize() > 0) {

              // --- Safely restrict Order-2 Identity extractions ---
              if (denCoeffs.argSize() == 3) {
                IExpr q1 = denCoeffs.get(2);
                IExpr q2 = denCoeffs.get(3);

                // 1/(1 - x - x^2) => Fibonacci
                if (q1.equals(F.CN1) && q2.equals(F.CN1)) {
                  if (normNum.isOne()) {
                    return F.Piecewise(
                        F.list(F.list(F.Fibonacci(F.Plus(n, F.C1)), F.GreaterEqual(n, F.C0))),
                        F.C0);
                  } else if (normNum.equals(x)) {
                    return F.Piecewise(F.list(F.list(F.Fibonacci(n), F.GreaterEqual(n, F.C0))),
                        F.C0);
                  }
                }

                // 1/(1 - 2*t*x + x^2) => ChebyshevU and ChebyshevT
                if (q2.isOne()) {
                  IExpr t = engine.evaluate(F.Divide(F.Negate(q1), F.C2));
                  if (normNum.isOne()) {
                    return F.Piecewise(F.list(F.list(F.ChebyshevU(n, t), F.GreaterEqual(n, F.C0))),
                        F.C0);
                  } else {
                    IExpr expectedNum = engine.evaluate(F.Expand(F.Subtract(F.C1, F.Times(t, x))));
                    if (normNum.equals(expectedNum)) {
                      return F.Piecewise(
                          F.list(F.list(F.ChebyshevT(n, t), F.GreaterEqual(n, F.C0))), F.C0);
                    }
                  }
                }

                // --- Unification: Order-2 Denominators ---
                // 1 / (1 + q1*x + q2*x^2) => y_n = -q1 * y_{n-1} - q2 * y_{n-2}
                if (normNum.isOne()) {
                  IExpr a = engine.evaluate(F.Negate(q1));
                  IExpr b = q2;

                  // The generating function 1/(1-ax+bx^2) corresponds to the sequence shifted by
                  // n+1
                  IExpr binetCoeff = AlgebraUtil.generalizedBinet(a, b, F.Plus(n, F.C1), engine);
                  if (binetCoeff.isPresent()) {
                    return F.Piecewise(F.list(F.list(binetCoeff, F.GreaterEqual(n, F.C0))), F.C0);
                  }
                }
              }

              if (!n.isNumber()) {
                final IExpr quadratic =
                    quadraticTermCoefficient(funcToExpand, x, F.C0, n, engine);
                if (quadratic.isPresent()) {
                  return quadratic;
                }
              }

              // Only generate explicit DifferenceRoot if 'n' is symbolic
              if (!n.isNumber()) {
                int d = denCoeffs.argSize() - 1; // degree of denominator
                int m = numCoeffs.isList() ? numCoeffs.argSize() - 1 : 0; // degree of numerator

                ISymbol y = F.y;
                ISymbol k = F.n;

                IASTAppendable recSum = F.PlusAlloc(d + 1);
                for (int i = 0; i <= d; i++) {
                  IExpr q_i = denCoeffs.get(i + 1);
                  if (!q_i.isZero()) {
                    recSum.append(F.Times(q_i, F.unaryAST1(y, F.Plus(k, F.ZZ(d - i)))));
                  }
                }
                IExpr recurrence = F.Equal(recSum, F.C0);

                int maxInit = Math.max(d - 1, m);

                ASTSeriesData sd =
                    ASTSeriesData.seriesDataRecursive(funcToExpand, x, F.C0, maxInit + 1, engine);
                if (sd != null) {
                  java.util.List<IExpr> initialConditions = new java.util.ArrayList<>(maxInit + 1);
                  for (int i = 0; i <= maxInit; i++) {
                    initialConditions.add(sd.coefficient(i));
                  }
                  // Shared DifferenceRoot + initial-condition embedding (also used by RSolve).
                  return AlgebraUtil.differenceRoot(recurrence, y, k, initialConditions, n);
                }
              }
            }
          }
        }
        return F.NIL;
      } finally {
        guard.remove(function);
      }
    }

    /**
     * The derivatives of these functions of <code>x</code> are quotients like
     * <code>Sin(x)/x</code>, or the functions have a logarithm at <code>0</code>.
     */
    private static boolean isExponentialIntegral(IExpr y, IExpr x) {
      return y.isAST() && !y.isFree(x)
          && (y.isAST(S.SinIntegral, 2) || y.isAST(S.CosIntegral, 2) || y.isAST(S.SinhIntegral, 2)
              || y.isAST(S.CoshIntegral, 2) || y.isAST(S.ExpIntegralEi, 2)
              || y.isAST(S.LogIntegral, 2) || y.isAST(S.ExpIntegralE, 3)
              || y.isAST(S.EllipticK, 2) || y.isAST(S.EllipticE, 2)
              || y.isAST(S.PolyLog, 3) && y.first().isInteger() && y.first().isPositive()
              || (y.isAST(S.BesselY, 3) || y.isAST(S.BesselK, 3)) && y.first().isInteger()
              || y.isAST(S.Gamma, 3) && y.first().isInteger() && !y.first().isPositive());
    }

    /**
     * Whether the argument of a function <code>y</code> with {@link #isExponentialIntegral} is
     * <code>0</code>, <code>1</code> or not finite at <code>x0</code>. At every other point the
     * derivatives have a value, like the ones of <code>SinIntegral(a+x)</code> at <code>0</code>,
     * and no series is needed for a coefficient.
     */
    private static boolean isSingularAt(IExpr y, IExpr x, IExpr x0, EvalEngine engine) {
      final IExpr value = engine.evalQuiet(F.subst(((IAST) y).last(), x, x0));
      return value.isZero() || value.isOne() || !value.isSpecialsFree();
    }

    /**
     * Test if <code>expr</code> is <code>EllipticTheta(a, z, q)</code>,
     * <code>QPochhammer(a, q)</code> or <code>InverseEllipticNomeQ(q)</code> with a nome
     * <code>q</code> which depends on <code>x</code> and vanishes at <code>x0</code>: there the
     * function is a q-series in <code>x</code>. Also <code>EllipticNomeQ(q)</code>, whose
     * derivatives grow fast.
     */
    private static boolean isNomeSeriesCall(IExpr expr, IExpr x, IExpr x0, EvalEngine engine) {
      if ((expr.isAST(S.EllipticTheta, 4) || expr.isAST(S.QPochhammer, 3)
          || expr.isAST(S.EllipticNomeQ, 2) || expr.isAST(S.InverseEllipticNomeQ, 2))
          && !expr.last().isFree(x)) {
        return engine.evalQuiet(F.subst(expr.last(), x, x0)).isZero();
      }
      if ((expr.isAST(S.Sum, 3) || expr.isAST(S.Product, 3)) && x0.isZero()) {
        // a generating function like Sum(x^(k^2)/(1-x)^k, {k, 0, Infinity})
        return IndexedSumSeries.hasIndexedPower((IAST) expr, x, 0, 0, engine);
      }
      return false;
    }

    private static @AllowNIL IExpr rationalSeriesCoefficient(IExpr function, IExpr x, IExpr x0, IExpr n,
        EvalEngine engine) {
      IExpr den = engine.evaluate(F.Denominator(function));
      if (den.isOne() || den.isFree(x)) {
        return F.NIL;
      }

      IExpr apart = engine.evaluate(F.Apart(function, x));

      if (apart.isPlus()) {
        final IAST apartPlus = (IAST) apart;
        final IASTAppendable sum = F.PlusAlloc(apartPlus.argSize());
        for (IExpr term : apartPlus) {
          IExpr termCoeff = rationalTermCoefficient(term, x, x0, n, engine);
          if (termCoeff.isNIL() && !n.isNumber()) {
            termCoeff = quadraticTermCoefficient(term, x, x0, n, engine);
          }
          if (termCoeff.isNIL()) {
            return F.NIL;
          }
          sum.append(termCoeff);
        }
        final IExpr coefficient = engine.evaluate(sum);
        // the conditions n==0 and n>=0 of a constant and a geometric series aren't disjoint
        return n.isNumber() ? coefficient : withMergedPiecewise(coefficient, n, engine);
      } else {
        return rationalTermCoefficient(apart, x, x0, n, engine);
      }
    }

    private static @AllowNIL IExpr rationalTermCoefficient(IExpr term, IExpr x, IExpr x0, IExpr n,
        EvalEngine engine) {
      IExpr c = F.C1;
      IExpr core = term;

      if (term.isTimes()) {
        IAST times = (IAST) term;
        IASTAppendable cTimes = F.TimesAlloc(times.argSize());
        IASTAppendable coreTimes = F.TimesAlloc(times.argSize());
        for (int i = 1; i <= times.argSize(); i++) {
          IExpr arg = times.get(i);
          if (arg.isFree(x)) {
            cTimes.append(arg);
          } else {
            coreTimes.append(arg);
          }
        }
        c = cTimes.oneIdentity1();
        core = coreTimes.oneIdentity1();
      }

      if (core.isPower()) {
        IExpr base = core.base();
        IExpr exp = core.exponent();

        if (exp.isInteger() && ((IInteger) exp).isNegative()) {
          IExpr[] linear = base.linear(x);
          if (linear != null) {
            IExpr a = linear[0];
            IExpr b = linear[1];

            IExpr aPrime = engine.evaluate(F.Plus(a, F.Times(b, x0)));
            IExpr bPrime = b;

            if (aPrime.isZero() || ASTSeriesData.isExactNumericZero(aPrime, engine)) {
              IExpr coeff = engine.evaluate(F.Times(c, F.Power(bPrime, exp)));
              return F.Piecewise(F.list(F.list(coeff, F.Equal(n, exp))), F.C0);
            }

            boolean useGroupedBase = !aPrime.isNumber();
            IExpr negRatio = engine.evaluate(F.Divide(F.Negate(bPrime), aPrime));

            IExpr coeff;
            if (exp.isMinusOne()) {
              if (useGroupedBase) {
                IExpr signShift = F.CN1;
                IExpr baseA = F.Power(F.Negate(aPrime), F.Subtract(exp, n));
                IExpr baseB = F.Power(bPrime, n);
                coeff = engine.evaluate(F.Together(F.Times(c, signShift, baseA, baseB)));
              } else {
                coeff = engine.evaluate(F.Times(c, F.Power(aPrime, F.CN1), F.Power(negRatio, n)));
              }
            } else {
              int m = exp.negate().toIntDefault();
              if (m > 1 && m < 1000) {
                IASTAppendable num = F.TimesAlloc(m);
                for (int i = 1; i < m; i++) {
                  num.append(F.Plus(n, F.ZZ(i)));
                }
                IExpr den = engine.evaluate(F.Factorial(F.ZZ(m - 1)));
                IExpr binomialExpanded = engine.evaluate(F.Divide(F.ExpandAll(num), den));

                if (useGroupedBase) {
                  IExpr signShift = F.Power(F.CN1, exp);
                  IExpr baseA = F.Power(F.Negate(aPrime), F.Subtract(exp, n));
                  IExpr baseB = F.Power(bPrime, n);

                  coeff = engine
                      .evaluate(F.Together(F.Times(c, signShift, baseA, baseB, binomialExpanded)));
                } else {
                  coeff = engine.evaluate(F.Together(
                      F.Times(c, F.Power(aPrime, exp), F.Power(negRatio, n), binomialExpanded)));
                }
              } else {
                coeff = engine.evaluate(F.Times(c, F.Power(aPrime, exp), F.Binomial(exp, n),
                    F.Power(F.Divide(bPrime, aPrime), n)));
              }
            }
            return F.Piecewise(F.list(F.list(coeff, F.GreaterEqual(n, F.C0))), F.C0);
          }
        }
      } else if (core.isFree(x)) {
        return F.Piecewise(F.list(F.list(engine.evaluate(F.Times(c, core)), F.Equal(n, F.C0))),
            F.C0);
      }
      if (x0.isZero() && (core.equals(x) || core.isPower() && core.base().equals(x)
          && core.exponent().isInteger() && core.exponent().isPositive())) {
        // a term of the polynomial part
        final IExpr degree = core.equals(x) ? F.C1 : core.exponent();
        return F.Piecewise(F.list(F.list(c, F.Equal(n, degree))), F.C0);
      }

      return F.NIL;
    }

    /**
     * The coefficient of <code>(x-x0)^n</code> for a symbolic <code>n</code> in
     * <code>(p0+p1*x)/(e0+e1*x+e2*x^2)</code> with rational coefficients, whose denominator has no
     * rational roots, as a combination of the <code>n</code>-th powers of the inverse roots.
     *
     * @return {@link F#NIL} if <code>function</code> has another form
     */
    private static @AllowNIL IExpr quadraticTermCoefficient(IExpr function, IExpr x, IExpr x0,
        IExpr n, EvalEngine engine) {
      if (x0.isDirectedInfinity()) {
        return F.NIL;
      }
      final IExpr shifted = engine.evaluate(
          F.Together(x0.isZero() ? function : F.subst(function, x, F.Plus(x, x0))));
      final IExpr numerator = engine.evaluate(F.Numerator(shifted));
      final IExpr denominator = engine.evaluate(F.Denominator(shifted));
      if (!numerator.isPolynomial(x) || !denominator.isPolynomial(x)) {
        return F.NIL;
      }
      final IAST p = ASTSeriesData.coefficientList(engine.evaluate(F.Expand(numerator)), F.List(x));
      final IAST e =
          ASTSeriesData.coefficientList(engine.evaluate(F.Expand(denominator)), F.List(x));
      if (!p.isList() || p.argSize() < 1 || !e.isList() || p.argSize() >= e.argSize()
          || e.argSize() < 3 || e.arg1().isZero() || !p.forAll(y -> y.isRational())
          || !e.forAll(y -> y.isRational())) {
        return F.NIL;
      }
      if (e.argSize() != 3) {
        return quadraticPowerCoefficient(p, e, denominator, x, n, engine);
      }
      // y(n) == a*y(n-1) - b*y(n-2)
      final IRational e0 = (IRational) e.arg1();
      final IRational a = ((IRational) e.arg2()).divideBy(e0).negate();
      final IRational b = ((IRational) e.arg3()).divideBy(e0);
      final IRational p0 = ((IRational) p.arg1()).divideBy(e0);
      final IRational p1 = p.argSize() == 2 ? ((IRational) p.arg2()).divideBy(e0) : F.C0;
      final IRational discriminant = a.multiply(a).subtract(b.multiply(F.C4));
      final IExpr root = engine.evaluate(F.Sqrt(discriminant));
      if (discriminant.isZero() || root.isRational()) {
        return F.NIL;
      }
      final IExpr value;
      if (a.isOne() && b.isMinusOne()) {
        value = F.Plus(F.Times(p0, F.Fibonacci(F.Plus(n, F.C1))), F.Times(p1, F.Fibonacci(n)));
      } else if (b.isOne() && p1.isZero()) {
        value = F.Times(p0, F.ChebyshevU(n, a.multiply(F.C1D2)));
      } else if (b.isOne() && p0.multiply(a).multiply(F.C1D2).add(p1).isZero()) {
        value = F.Times(p0, F.ChebyshevT(n, a.multiply(F.C1D2)));
      } else {
        final IExpr scale = engine.evaluate(F.Sqrt(b));
        if (discriminant.isNegative() && scale.isRational()) {
          final IExpr t = engine.evaluate(F.Divide(a, F.Times(F.C2, scale)));
          value = F.Times(F.Power(scale, n),
              F.Plus(F.Times(p0, F.ChebyshevU(n, t)), F.Times(p1, F.Power(scale, F.CN1),
                  F.ChebyshevU(F.Subtract(n, F.C1), t))));
        } else {
          // c1*r1^n+c2*r2^n with r=(a+-root)/2, c=p0/2+-(p0*a/2+p1)/root
          final IExpr half = F.Times(F.C1D2, p0);
          final IExpr factor =
              F.Times(p0.multiply(a).multiply(F.C1D2).add(p1), F.Power(root, F.CN1));
          value = F.Plus(
              F.Times(F.Plus(half, factor),
                  F.Power(F.Expand(F.Times(F.C1D2, F.Plus(a, root))), n)),
              F.Times(F.Subtract(half, factor),
                  F.Power(F.Expand(F.Times(F.C1D2, F.Subtract(a, root))), n)));
        }
      }
      return F.Piecewise(F.list(F.list(engine.evaluate(value), F.GreaterEqual(n, F.C0))), F.C0);
    }

    /** The largest exponent of the denominator in {@link #quadraticPowerCoefficient}. */
    private static final int MAX_QUADRATIC_POWER = 4;

    /**
     * The coefficient of <code>x^n</code> for a symbolic <code>n</code> in a proper fraction with
     * the numerator coefficients <code>p</code> and the denominator
     * <code>c*(q0+q1*x+q2*x^2)^m</code>, <code>m &gt; 1</code>, with the coefficients <code>e</code>.
     * With the coefficients <code>U(n)</code> of <code>q0/(q0+q1*x+q2*x^2)</code> it is
     * <code>A(n)*U(n)+B(n)*U(n-1)</code> for polynomials <code>A</code>, <code>B</code> of a degree
     * less than <code>m</code>, which the first <code>2*m</code> coefficients determine.
     *
     * @return {@link F#NIL} if the denominator has another form or rational roots
     */
    private static @AllowNIL IExpr quadraticPowerCoefficient(IAST p, IAST e, IExpr denominator,
        IExpr x, IExpr n, EvalEngine engine) {
      final IExpr factored = engine.evaluate(F.Factor(denominator));
      IExpr power = factored;
      if (factored.isTimes() && factored.argSize() == 2 && factored.first().isRational()) {
        power = factored.second();
      }
      if (!power.isPower() || !power.exponent().isInteger()) {
        return F.NIL;
      }
      final int m = power.exponent().toIntDefault();
      if (m < 2 || m > MAX_QUADRATIC_POWER || e.argSize() != 2 * m + 1) {
        return F.NIL;
      }
      final IAST q = ASTSeriesData.coefficientList(power.base(), F.List(x));
      if (!q.isList() || q.argSize() != 3 || !q.forAll(y -> y.isRational())) {
        return F.NIL;
      }
      // U(n) == a*U(n-1) - b*U(n-2)
      final IRational q0 = (IRational) q.arg1();
      final IRational a = ((IRational) q.arg2()).divideBy(q0).negate();
      final IRational b = ((IRational) q.arg3()).divideBy(q0);
      final IRational discriminant = a.multiply(a).subtract(b.multiply(F.C4));
      final IExpr root = engine.evaluate(F.Sqrt(discriminant));
      if (discriminant.isZero() || root.isRational()) {
        return F.NIL;
      }
      final int size = 2 * m;
      final IRational[] u = new IRational[size + 1]; // u[i] is U(i-1)
      final IRational[] y = new IRational[size];
      u[0] = F.C0;
      u[1] = F.C1;
      final IASTAppendable matrix = F.ListAlloc(size);
      final IASTAppendable rhs = F.ListAlloc(size);
      for (int i = 0; i < size; i++) {
        if (i > 0) {
          u[i + 1] = a.multiply(u[i]).subtract(b.multiply(u[i - 1]));
        }
        IRational sum = i < p.argSize() ? (IRational) p.get(i + 1) : F.C0;
        for (int j = 1; j <= i; j++) {
          sum = sum.subtract(((IRational) e.get(j + 1)).multiply(y[i - j]));
        }
        y[i] = sum.divideBy((IRational) e.arg1());
        final IASTAppendable row = F.ListAlloc(size);
        IRational indexPower = F.C1;
        for (int j = 0; j < m; j++) {
          row.append(indexPower.multiply(u[i + 1]));
          row.append(indexPower.multiply(u[i]));
          indexPower = indexPower.multiply(F.ZZ(i));
        }
        matrix.append(row);
        rhs.append(y[i]);
      }
      final IExpr solution = engine.evalQuiet(F.LinearSolve(matrix, rhs));
      if (!solution.isList() || solution.argSize() != size) {
        return F.NIL;
      }
      final IASTAppendable first = F.PlusAlloc(m);
      final IASTAppendable second = F.PlusAlloc(m);
      for (int j = 0; j < m; j++) {
        first.append(F.Times(solution.getAt(2 * j + 1), F.Power(n, F.ZZ(j))));
        second.append(F.Times(solution.getAt(2 * j + 2), F.Power(n, F.ZZ(j))));
      }
      final IExpr scale = engine.evaluate(F.Sqrt(b));
      final IExpr value;
      if (a.isOne() && b.isMinusOne()) {
        value = F.Plus(F.Times(first, F.Fibonacci(F.Plus(n, F.C1))),
            F.Times(second, F.Fibonacci(n)));
      } else if (b.isOne() || discriminant.isNegative() && scale.isRational()) {
        final IExpr t = engine.evaluate(F.Divide(a, F.Times(F.C2, scale)));
        value = F.Times(F.Power(scale, n),
            F.Plus(F.Times(first, F.ChebyshevU(n, t)), F.Times(second, F.Power(scale, F.CN1),
                F.ChebyshevU(F.Subtract(n, F.C1), t))));
      } else {
        // U(n) == (r1^(n+1)-r2^(n+1))/(r1-r2)
        final IExpr r1 = engine.evaluate(F.Expand(F.Times(F.C1D2, F.Plus(a, root))));
        final IExpr r2 = engine.evaluate(F.Expand(F.Times(F.C1D2, F.Subtract(a, root))));
        value = F.Times(F.Power(root, F.CN1),
            F.Subtract(
                F.Times(F.Expand(F.Plus(F.Times(first, r1), second)), F.Power(r1, n)),
                F.Times(F.Expand(F.Plus(F.Times(first, r2), second)), F.Power(r2, n))));
      }
      return F.Piecewise(
          F.list(F.list(engine.evaluate(F.Together(value)), F.GreaterEqual(n, F.C0))), F.C0);
    }

    private static @AllowNIL IExpr compositeSeriesCoefficient(IExpr function, IExpr x, IExpr x0, IExpr n,
        EvalEngine engine) {
      if (!n.isInteger() || !n.isPositive()) {
        return F.NIL;
      }
      int nInt = n.toIntDefault();

      if (function.isAST1()) {
        IExpr fHead = function.head();
        IExpr gExpr = function.first();

        if (gExpr.isFree(x)) {
          return F.NIL;
        }

        IExpr g0 = engine.evalQuiet(F.subst(gExpr, x, x0));
        if (!engine.evalQuiet(F.unaryAST1(fHead, g0)).isSpecialsFree()) {
          // a singularity of the outer function: no derivatives there
          return F.NIL;
        }

        IASTAppendable gDerivs = F.ListAlloc(nInt);
        IExpr currentGDeriv = gExpr;
        for (int i = 1; i <= nInt; i++) {
          currentGDeriv = engine.evaluate(F.D(currentGDeriv, x));
          IExpr gDerivAtX0 = engine.evaluate(F.subst(currentGDeriv, x, x0));
          gDerivs.append(gDerivAtX0);
        }

        IASTAppendable sum = F.PlusAlloc(nInt);
        ISymbol yDum = F.Dummy("y");
        IExpr currentFDeriv = F.unaryAST1(fHead, yDum);

        IExpr[][] bellCache = new IExpr[nInt + 1][nInt + 1];

        for (int k = 1; k <= nInt; k++) {
          currentFDeriv = engine.evaluate(F.D(currentFDeriv, yDum));
          IExpr fDerivAtG0 = engine.evalQuiet(F.subst(currentFDeriv, yDum, g0));
          if (!fDerivAtG0.isSpecialsFree()) {
            // a removable singularity of the derivative, as the one of ProductLog(y) with its
            // factor ProductLog(y)/y at 0
            return F.NIL;
          }

          IExpr bellY = org.matheclipse.core.reflection.system.BellY.bellY(nInt, k, gDerivs,
              (IAST) function, engine, bellCache);

          sum.append(F.Times(fDerivAtG0, bellY));
        }

        return engine.evaluate(F.Times(F.Power(F.Factorial(n), F.CN1), sum));
      }
      return F.NIL;
    }

    /** The functions whose coefficient at a singular point is being read off their series. */
    private static final ThreadLocal<java.util.Set<IExpr>> SINGULAR_GUARD =
        ThreadLocal.withInitial(java.util.HashSet::new);

    /** The largest order which is read off the series at a singular point. */
    private static final int MAX_LAURENT_ORDER = 1000;

    /**
     * The coefficient at a point where the function has no value, as at a pole: the derivatives
     * there give no coefficients, the Laurent (or Puiseux) series does.
     *
     * @return {@link F#NIL} if there is no series with plain coefficients, as at an essential
     *         singularity
     */
    private static @AllowNIL IExpr laurentCoefficient(IExpr function, IExpr x, IExpr x0, int n,
        EvalEngine engine) {
      final IExpr key = F.List(function, x, x0);
      // the series asks for coefficients itself
      if (Math.abs(n) > MAX_LAURENT_ORDER || !SINGULAR_GUARD.get().add(key)) {
        return F.NIL;
      }
      try {
        ASTSeriesData series =
            ASTSeriesData.seriesDataRecursive(function, x, x0, Math.max(n, 0) + 1, engine);
        // arg3() are the coefficients; coefficientList() is the polynomial in x for x0 != 0
        if (series == null || !series.arg3().isFree(
            e -> e instanceof ASTSeriesData || e.isIndeterminate() || e.isDirectedInfinity()
                || e == S.O || e == S.SeriesData || e == S.SeriesCoefficient || e == S.Limit
                || e.equals(x),
            true)) {
          return F.NIL;
        }
        IExpr coefficient = knownCoefficient(series, n);
        if (coefficient.isNIL()) {
          return F.NIL;
        }
        if (!x0.isNumericFunction(true)) {
          // reduce by the root before Together, which multiplies out nested denominators like
          // 1/(1+2/(-1+Sqrt(1+4*c))+...)^3 into a polynomial of high degree
          IExpr reduced = ASTSeriesData.reduceQuadraticRadical(coefficient, engine);
          if (reduced.isPresent()) {
            return reduced;
          }
        }
        return engine.evaluate(F.Together(coefficient));
      } finally {
        SINGULAR_GUARD.get().remove(key);
      }
    }

    /**
     * The coefficient of <code>(x-x0)^n</code> in <code>series</code>.
     *
     * @return {@link F#NIL} if the series ends before the order <code>n</code>: it can have fewer
     *         terms than asked for, and the coefficient isn't 0 then
     */
    private static @AllowNIL IExpr knownCoefficient(ASTSeriesData series, int n) {
      final int index = n * series.puiseuxDenominator();
      return index < series.truncateOrder() ? series.coefficient(index) : F.NIL;
    }

    private static @AllowNIL IExpr taylorCoefficient(IExpr function, IExpr x, IExpr x0, IExpr n,
        EvalEngine engine) {
      final int nInt = n.toIntDefault();
      if (n.isInteger() && F.isPresent(nInt)
          && isSingularValue(engine.evalQuiet(F.subst(function, x, x0)), engine)) {
        IExpr coefficient = laurentCoefficient(function, x, x0, nInt, engine);
        if (coefficient.isPresent() && !x0.isNumericFunction(true)) {
          // a coefficient at a point like (1+Sqrt(1+4*c))/2 is a rational function of c and the
          // root
          IExpr reduced = ASTSeriesData.reduceQuadraticRadical(coefficient, engine);
          if (reduced.isPresent() && reduced.leafCount() <= coefficient.leafCount()) {
            return reduced;
          }
        }
        return coefficient;
      }
      if (nInt < 0) {
        return F.NIL;
      }

      if (nInt == 0) {
        // Evaluate, don't just substitute: a bare subs() leaves the grafted subexpression
        // carrying its old evaluated flag, so Series(Exp(Sin(x)),{x,0,5}) kept a literal
        // E^Sin(0) as its constant term instead of collapsing to 1.
        return engine.evaluate(F.subst(function, x, x0));
      }

      // Use efficient truncated Series evaluation before falling back to explosive symbolic
      // derivatives
      if (nInt >= 5 && nInt < 1000) {
        IExpr seriesExp = engine.evaluate(F.Series(function, F.List(x, x0, n)));
        if (seriesExp instanceof ASTSeriesData) {
          IExpr coefficient = knownCoefficient((ASTSeriesData) seriesExp, nInt);
          return coefficient.isPresent() ? engine.evaluate(F.Together(coefficient)) : F.NIL;
        }
      }

      IExpr derivedFunction = S.D.of(engine, function, F.list(x, n));
      if (!derivedFunction.isFree(S.D, true) && function.isFree(S.D, true)) {
        // an unevaluated derivative gives no coefficient when x0 is substituted into it
        return F.NIL;
      }
      // Same reason as the nInt == 0 branch above, and the same shape every other
      // substitution in this file uses.
      IExpr substituted = engine.evalQuiet(F.subst(derivedFunction, x, x0));
      if (F.isPresent(nInt) && !substituted.isSpecialsFree()) {
        // the derivative is a removable singularity at x0, as the one of 1/(1+ProductLog(x)) with
        // its factor ProductLog(x)/x at 0
        IExpr seriesExp = TimeLimits.callOrNil(engine,
            () -> engine.evalQuiet(F.Series(function, F.List(x, x0, n))),
            MachineProfile.millis(REMOVABLE_SINGULARITY_MILLIS));
        if (seriesExp instanceof ASTSeriesData) {
          IExpr coefficient = knownCoefficient((ASTSeriesData) seriesExp, nInt);
          if (coefficient.isPresent() && coefficient.isSpecialsFree() && coefficient.isFree(x)) {
            return engine.evaluate(F.Together(coefficient));
          }
        }
      }
      if (nInt < 5 && function.isFree(S.Derivative, true)
          && substituted.has(y -> isBuiltinDerivativeCall(y), true)) {
        // derivatives of a built-in function like QPochhammer(z/7,1/7) at the point aren't known,
        // its series may know the coefficient; an undefined f(x) keeps its derivatives
        IExpr seriesExp = engine.evaluate(F.Series(function, F.List(x, x0, n)));
        if (seriesExp instanceof ASTSeriesData) {
          IExpr coefficient = knownCoefficient((ASTSeriesData) seriesExp, nInt);
          if (coefficient.isPresent() && coefficient.isFree(S.Derivative, true)) {
            return engine.evaluate(F.Together(coefficient));
          }
        }
      }

      IExpr rawCoefficient = engine.evaluate(F.Times(F.Power(F.Factorial(n), F.CN1), substituted));
      return engine.evaluate(F.Together(F.ExpandAll(rawCoefficient)));
    }

    /**
     * Whether the value of a function at the expansion point is no finite value: an infinity or
     * <code>Indeterminate</code>, or a negative power of a sum which is zero but doesn't evaluate
     * to <code>0</code>, like the denominator of <code>1/(x^2-x+a)</code> at the root
     * <code>(1+Sqrt(1-4*a))/2</code>.
     */
    private static boolean isSingularValue(IExpr value, EvalEngine engine) {
      return !value.isSpecialsFree() || ASTSeriesData.hasVanishingDenominator(value, engine);
    }

    /** <code>true</code> for <code>Derivative(n1, ...)[h][args]</code> of a built-in function h. */
    private static boolean isBuiltinDerivativeCall(IExpr expr) {
      if (!expr.isAST() || !expr.head().isAST1()) {
        return false;
      }
      IAST derivative = (IAST) expr.head();
      return derivative.head().isAST(S.Derivative) && derivative.arg1().isBuiltInSymbol();
    }

    private static @AllowNIL IExpr specialFunctionCoefficient(IAST function, IExpr x, IExpr x0, IExpr n) {
      if (function.isAST3()) {
        IExpr head = function.head();
        IExpr arg1 = function.first();
        IExpr arg2 = function.second();
        IExpr arg3 = function.arg3();

        if (arg3.equals(x) && head.isBuiltInSymbol()) {
          switch (((IBuiltInSymbol) head).ordinal()) {
            case ID.HypergeometricPFQ:
              if (x0.isZero() && arg1.isList() && arg2.isList()) {
                IAST aList = (IAST) arg1;
                IAST bList = (IAST) arg2;

                if (n.isInteger()) {
                  int nInt = n.toIntDefault();
                  if (nInt < 0) {
                    return F.C0;
                  }

                  IASTAppendable num = F.TimesAlloc(aList.argSize() * nInt + 1);
                  IASTAppendable den = F.TimesAlloc(bList.argSize() * nInt + 2);

                  for (int i = 1; i <= aList.argSize(); i++) {
                    IExpr a = aList.get(i);
                    for (int j = 0; j < nInt; j++) {
                      num.append(F.Plus(a, F.ZZ(j)));
                    }
                  }

                  for (int i = 1; i <= bList.argSize(); i++) {
                    IExpr b = bList.get(i);
                    for (int j = 0; j < nInt; j++) {
                      den.append(F.Plus(b, F.ZZ(j)));
                    }
                  }
                  den.append(F.Factorial(n));

                  return F.Divide(num.oneIdentity1(), den.oneIdentity1());

                } else {
                  IASTAppendable num = F.TimesAlloc(aList.argSize() + bList.argSize() + 1);
                  IASTAppendable den = F.TimesAlloc(aList.argSize() + bList.argSize() + 2);

                  for (int i = 1; i <= aList.argSize(); i++) {
                    IExpr a = aList.get(i);
                    num.append(F.Gamma(F.Plus(a, n)));
                    den.append(F.Gamma(a));
                  }

                  for (int i = 1; i <= bList.argSize(); i++) {
                    IExpr b = bList.get(i);
                    num.append(F.Gamma(b));
                    den.append(F.Gamma(F.Plus(b, n)));
                  }
                  den.append(F.Factorial(n));

                  IExpr coeff = F.Divide(num.oneIdentity1(), den.oneIdentity1());
                  return F.Piecewise(F.list(F.list(coeff, F.GreaterEqual(n, F.C0))), F.C0);
                }
              }
              break;
          }
        }
      }
      return F.NIL;
    }

    /** Up to this degree the coefficients of a polynomial at a point are listed one by one. */
    private static final int MAX_EXPLICIT_DEGREE = 32;

    public static @AllowNIL IExpr polynomialSeriesCoefficient(IExpr univariatePolynomial, IExpr x, IExpr x0,
        IExpr n, final IAST seriesTemplate, EvalEngine engine) {
      try {
        Map<IExpr, IExpr> coefficientMap = new HashMap<IExpr, IExpr>();
        IASTAppendable rest = F.ListAlloc(4);
        ExprPolynomialRing.create(univariatePolynomial, x, coefficientMap, rest);
        IASTAppendable coefficientPlus = F.PlusAlloc(2);

        if (coefficientMap.size() > 0) {

          if (x0.isZero()) {
            IExpr coeff = coefficientMap.get(n);
            if (coeff != null) {
              coefficientPlus.append(coeff);
            } else if (!n.isNumber()) {
              IASTAppendable rules = F.ListAlloc(coefficientMap.size());
              for (Map.Entry<IExpr, IExpr> entry : coefficientMap.entrySet()) {
                rules.append(F.list(entry.getValue(), F.Equal(n, entry.getKey())));
              }
              coefficientPlus.append(F.Piecewise(rules, F.C0));
            }
          } else {
            // the coefficient of (x-x0)^n of c*x^k is c*Binomial(k,n)*x0^(k-n), also for k < 0
            IASTAppendable plus = F.PlusAlloc(coefficientMap.size());
            IASTAppendable valueAtX0 = F.PlusAlloc(coefficientMap.size());
            boolean hasConstant = false;
            boolean integerExponents = true;
            boolean negativeExponent = false;
            int maxDegree = 0;
            for (Map.Entry<IExpr, IExpr> entry : coefficientMap.entrySet()) {
              final IExpr exp = entry.getKey();
              final IExpr coefficient = entry.getValue();
              if (coefficient.isZero()) {
                continue;
              }
              valueAtX0.append(F.Times(coefficient, F.Power(x0, exp)));
              if (exp.isZero()) {
                hasConstant = true;
                continue;
              }
              final int k = exp.toIntDefault();
              final IExpr bin;
              if (F.isPresent(k) && k < 0) {
                // Binomial(-m, n) == (-1)^n*(n+1)*(n+2)*...*(n+m-1)/(m-1)!
                negativeExponent = true;
                final int m = -k;
                IASTAppendable binomial = F.TimesAlloc(m + 1);
                binomial.append(F.Power(F.CN1, n));
                for (int i = 1; i < m; i++) {
                  binomial.append(F.Plus(n, F.ZZ(i)));
                }
                binomial.append(F.Power(F.Factorial(F.ZZ(m - 1)), F.CN1));
                bin = binomial;
              } else {
                if (F.isPresent(k)) {
                  maxDegree = Math.max(maxDegree, k);
                } else {
                  integerExponents = false;
                }
                bin = F.Binomial(exp, n);
              }
              plus.append(F.Times(coefficient, F.Power(x0, exp), bin));
            }

            IASTAppendable rules = F.ListAlloc(2);
            if (integerExponents && !negativeExponent && !n.isNumber()
                && maxDegree <= MAX_EXPLICIT_DEGREE) {
              // a polynomial: one case for every power of (x-x0), the highest first
              for (int j = maxDegree; j >= 0; j--) {
                IASTAppendable cj = F.PlusAlloc(coefficientMap.size());
                for (Map.Entry<IExpr, IExpr> entry : coefficientMap.entrySet()) {
                  final int k = entry.getKey().toIntDefault();
                  if (k >= j) {
                    cj.append(F.Times(entry.getValue(), F.Binomial(F.ZZ(k), F.ZZ(j)),
                        F.Power(x0, F.ZZ(k - j))));
                  }
                }
                IExpr value = engine.evaluate(F.Expand(cj.oneIdentity0()));
                if (!value.isZero()) {
                  rules.append(F.list(value, F.Equal(n, F.ZZ(j))));
                }
              }
            } else if (hasConstant || !integerExponents) {
              // the constant term only contributes to the coefficient of (x-x0)^0
              if (!engine.evaluate(plus).isZero()) {
                rules.append(F.list(engine.evaluate(F.Times(F.Power(x0, n.negate()), plus)),
                    F.Greater(n, F.C0)));
              }
              rules.append(F.list(engine.evaluate(valueAtX0), F.Equal(n, F.C0)));
            } else {
              IAST condition = negativeExponent ? F.GreaterEqual(n, F.C0)
                  : F.LessEqual(F.C0, n, F.ZZ(maxDegree));
              rules.append(
                  F.list(engine.evaluate(F.Times(F.Power(x0, n.negate()), plus)), condition));
            }
            coefficientPlus.append(F.Piecewise(rules, F.C0));
          }
        } else {
          if (!univariatePolynomial.isPlus()) {
            return F.NIL;
          }
        }

        for (int i = 1; i < rest.size(); i++) {
          IASTMutable term = seriesTemplate.copy();
          term.set(1, rest.get(i));
          coefficientPlus.append(term);
        }

        return coefficientPlus.oneIdentity0();

      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.SeriesCoefficient, rex, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return IFunctionEvaluator.ARGS_2_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      MATCHER1 = Suppliers.memoize(SeriesCoefficientRules::init1);
    }
  }


  /**
   *
   *
   * <pre>
   * SeriesData(x, x0, {coeff0, coeff1, coeff2,...}, nMin, nMax, denominator)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * internal structure of a power series at the point <code>x = x0</code> the <code>coeff</code> -i
   * are coefficients of the power series.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; SeriesData(x, 0,{1,0,-1/6,0,1/120,0,-1/5040,0,1/362880}, 1, 11, 2)
   * Sqrt(x)-x^(3/2)/6+x^(5/2)/120-x^(7/2)/5040+x^(9/2)/362880+O(x)^(11/2)
   * </pre>
   */
  private static final class SeriesData extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int denominator = 1;
      if (ast.size() == 6 || ast.size() == 7) {
        if (ast.arg3().isVector() < 0 || !ast.arg3().isAST()) {
          // Before the numeric first argument below: an
          // argument list that does not describe a series at all is reported as such rather than
          // read as a request to evaluate one somewhere. Dropping an argument from a series -
          // Rest() or Delete() of one - shifts a number into this position, and the "evaluate at
          // a number" path then answered Indeterminate.
          // Coefficient specification `1` in `2` is not a list.
          return Errors.printMessage(S.SeriesData, "sdatc", F.List(ast.arg3(), ast), engine);
        }
        if (ast.arg1().isNumber()) {
          // Attempt to evaluate a series at the number `1`. Returning Indeterminate.
          Errors.printMessage(S.SeriesData, "ssdn", F.List(), engine);
          return S.Indeterminate;
        }
        IExpr x = ast.arg1();
        IExpr x0 = ast.arg2();

        IAST coefficients = (IAST) ast.arg3();
        final int nMin = ast.arg4().toMachineInt();
        if (F.isNotPresent(nMin)) {
          return F.NIL;
        }
        final int truncate = ast.arg5().toMachineInt();
        if (F.isNotPresent(truncate)) {
          return F.NIL;
        }
        if (ast.size() == 7) {
          denominator = ast.get(6).toMachineInt();
          if (F.isNotPresent(denominator) || denominator < 1) {
            // The exponents of a Puiseux series are divided by this, so anything but a positive
            // machine integer describes no series at all. It was read straight through, and
            // SeriesData(x,0,{1},0,3,Undefined) became 1+1/O(x)^(3/2147483648) - the denominator
            // silently taken from what toMachineInt answers when it cannot convert.
            // Power denominator specification `1` in `2` is not a positive machine-sized integer.
            return Errors.printMessage(S.SeriesData, "sdatd", F.List(ast.get(6), ast), engine);
          }
        }
        if (x instanceof ASTSeriesData) {
          // f /. x -> g with a series g: the composition f(g)
          ASTSeriesData outer =
              new ASTSeriesData(F.Dummy("x"), x0, coefficients, nMin, truncate, denominator);
          ASTSeriesData composed = outer.composeSubstituted((ASTSeriesData) x);
          if (composed != null) {
            return composed;
          }
          // ASTSeriesData.evaluate() prints the message
        }
        if (coefficients.forAll(c -> c.isZero())) {
          // no coefficient is left, also of inexact zeros: the series is only its order
          return new ASTSeriesData(x, x0, truncate, truncate, denominator);
        }
        return new ASTSeriesData(x, x0, coefficients, nMin, truncate, denominator);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // Without a declared arity nothing checked the count, so Append() of a series produced a
      // seven argument SeriesData that was simply left standing.
      return ARGS_3_6;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private SeriesFunctions() {}

  /**
   * <code>Gamma(a) - Sum((-1)^k*u^(a+k)/(k!*(a+k)), {k, 0, terms})</code>: the incomplete
   * <code>Gamma(a, u)</code> for a non-integer <code>a</code>, truncated after the power
   * <code>u^(a+terms)</code>. The identity holds on the principal branch of <code>u^a</code>.
   */
  public static IAST incompleteGammaSum(IRational a, IExpr u, int terms) {
    IASTAppendable sum = F.PlusAlloc(terms + 2);
    sum.append(F.Gamma(a));
    for (int k = 0; k <= terms; k++) {
      IRational exponent = a.add(F.ZZ(k));
      IRational coefficient = exponent.multiply(F.ZZ(k).factorial()).inverse();
      sum.append(F.Times((k & 1) == 0 ? coefficient.negate() : coefficient,
          F.Power(u, exponent)));
    }
    return sum;
  }
}

