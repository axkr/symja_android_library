package org.matheclipse.core.reflection.system;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;
import org.hipparchus.analysis.polynomials.FieldPolynomialFunctionLagrangeForm;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.util.MathArrays;
import org.hipparchus.util.MathArrays.OrderDirection;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.OptionTable;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;

/**
 *
 *
 * <pre>
 * InterpolatingPolynomial(data - list, symbol)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * get the polynomial representation for the given <code>data-list</code>.
 *
 * </blockquote>
 *
 * <p>
 * Newton polynomial interpolation, is the interpolation polynomial for a given set of data points
 * in the Newton form. The Newton polynomial is sometimes called Newton's divided differences
 * interpolation polynomial because the coefficients of the polynomial are calculated using divided
 * differences.
 *
 * <p>
 * See:<br>
 *
 * <ul>
 * <li><a href="https://en.wikipedia.org/wiki/Newton_polynomial">Wikipedia - Newton Polynomial</a>
 * </ul>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * &gt;&gt; InterpolatingPolynomial({{1,7},{3,11},{5,27}},x)
 * (3/2*x-5/2)*(x-1)+7
 * </pre>
 */
public class InterpolatingPolynomial extends AbstractEvaluator {

  public InterpolatingPolynomial() {}

  /**
   * Check that the given array is sorted for real numbers. If symbolic expressions occur we don't
   * compare.
   *
   * @param val Values.
   * @param dir Ordering direction.
   * @param strict Whether the order should be strict.
   * @param abort Whether to throw an exception if the check fails.
   * @return {@code true} if the array is sorted.
   * @throws MathIllegalArgumentException if the array is not sorted and {@code abort} is {@code
   *     true}.
   */
  public static boolean checkPartialRealOrder(IExpr[] val, OrderDirection dir, boolean strict,
      boolean abort) throws MathIllegalArgumentException {
    IReal previous = F.C0;
    final int max = val.length;
    int start = max;
    for (int i = 0; i < val.length; i++) {
      if (val[i] instanceof IReal) {
        previous = (IReal) val[i];
        start = i + 1;
        break;
      }
    }

    int index;
    ITEM: for (index = start; index < max; index++) {
      if (val[index] instanceof IReal) {
        switch (dir) {
          case INCREASING:
            if (strict) {
              if (((IReal) val[index]).isLE(previous)) {
                break ITEM;
              }
            } else {
              if (((IReal) val[index]).isLT(previous)) {
                break ITEM;
              }
            }
            break;
          case DECREASING:
            if (strict) {
              if (((IReal) val[index]).isGE(previous)) {
                break ITEM;
              }
            } else {
              if (((IReal) val[index]).isGT(previous)) {
                break ITEM;
              }
            }
            break;
          default:
            // Should never happen.
            throw MathRuntimeException.createInternalError();
        }

        previous = (IReal) val[index];
      }
    }

    if (index == max) {
      // Loop completed.
      return true;
    }

    // Loop early exit means wrong ordering.
    if (abort) {
      throw new MathIllegalArgumentException(
          dir == MathArrays.OrderDirection.INCREASING
              ? (strict ? LocalizedCoreFormats.NOT_STRICTLY_INCREASING_SEQUENCE
                  : LocalizedCoreFormats.NOT_INCREASING_SEQUENCE)
              : (strict ? LocalizedCoreFormats.NOT_STRICTLY_DECREASING_SEQUENCE
                  : LocalizedCoreFormats.NOT_DECREASING_SEQUENCE),
          val[index], previous, index, index - 1);
    } else {
      return false;
    }
  }

  /**
   * Check that the interpolation arrays are valid. The arrays features checked by this method are
   * that both arrays have the same length and this length is at least 2.
   *
   * @param x Interpolating points array.
   * @param y Interpolating values array.
   * @param abort Whether to throw an exception if {@code x} is not sorted.
   * @throws MathIllegalArgumentException if the array lengths are different.
   * @throws MathIllegalArgumentException if the number of points is less than 2.
   * @throws org.hipparchus.exception.MathIllegalArgumentException if {@code x} is not sorted in
   *         strictly increasing order and {@code abort} is {@code true}.
   * @return {@code false} if the {@code x} is not sorted in increasing order, {@code true}
   *         otherwise.
   * @see #evaluate(double[], double[], double)
   * @see #computeCoefficients()
   */
  public static boolean verifyInterpolationArray(IExpr x[], IExpr y[], boolean abort)
      throws MathIllegalArgumentException {
    if (x.length < 2) {
      throw new MathIllegalArgumentException(LocalizedCoreFormats.WRONG_NUMBER_OF_POINTS, 2,
          x.length, true);
    }

    return checkPartialRealOrder(x, MathArrays.OrderDirection.INCREASING, true, abort);
  }

  /**
   * Return a copy of the divided difference array.
   *
   * <p>
   * The divided difference array is defined recursively by
   *
   * <pre>
   * f[x0] = f(x0)
   * f[x0,x1,...,xk] = (f[x1,...,xk] - f[x0,...,x[k-1]]) / (xk - x0)
   * </pre>
   *
   * <p>
   * The computational complexity is O(N^2).
   *
   * @param x Interpolating points array.
   * @param y Interpolating values array.
   * @return a fresh copy of the divided difference array.
   * @throws MathIllegalArgumentException if the array lengths are different.
   * @throws MathIllegalArgumentException if the number of points is less than 2.
   * @throws MathIllegalArgumentException if two points of {@code x} are equal.
   */
  protected static IExpr[] computeDividedDifference(final IExpr x[], final IExpr y[],
      EvalEngine engine) {
    // see org.hipparchus.analysis.interpolation.DividedDifferenceInterpolator
    if (x.length < 2) {
      throw new MathIllegalArgumentException(LocalizedCoreFormats.WRONG_NUMBER_OF_POINTS, 2,
          x.length, true);
    }
    final int n = x.length;
    if (isRationalArray(x) && isRationalArray(y)) {
      return rationalDividedDifference(x, y, engine);
    }
    final IExpr[] divdiff = y.clone(); // initialization

    final IExpr[] a = new IExpr[n];
    a[0] = divdiff[0];
    for (int i = 1; i < n; i++) {
      for (int j = 0; j < n - i; j++) {
        // the points may come in any order, but no two of them may be equal
        final IExpr denominator = engine.evaluate(F.Subtract(x[j + i], x[j]));
        if (denominator.isZero()) {
          throw new MathIllegalArgumentException(
              LocalizedCoreFormats.DUPLICATED_ABSCISSA_DIVISION_BY_ZERO, x[j]);
        }
        divdiff[j] = engine.evaluate(F.Divide(F.Subtract(divdiff[j + 1], divdiff[j]), denominator));
      }
      a[i] = divdiff[0];
    }

    return a;
  }

  private static boolean isRationalArray(IExpr[] values) {
    for (IExpr value : values) {
      if (!value.isRational()) {
        return false;
      }
    }
    return true;
  }

  /**
   * The divided differences of rational data in rational arithmetic, without the evaluator: the
   * same values as the general loop of {@link #computeDividedDifference(IExpr[], IExpr[],
   * EvalEngine)}.
   */
  private static IExpr[] rationalDividedDifference(final IExpr[] x, final IExpr[] y,
      EvalEngine engine) {
    final int n = x.length;
    final IRational[] divdiff = new IRational[n];
    for (int i = 0; i < n; i++) {
      divdiff[i] = (IRational) y[i];
    }
    final IExpr[] a = new IExpr[n];
    a[0] = divdiff[0];
    for (int i = 1; i < n; i++) {
      for (int j = 0; j < n - i; j++) {
        final IRational denominator = ((IRational) x[j + i]).subtract((IRational) x[j]);
        if (denominator.isZero()) {
          throw new MathIllegalArgumentException(
              LocalizedCoreFormats.DUPLICATED_ABSCISSA_DIVISION_BY_ZERO, x[j]);
        }
        divdiff[j] = divdiff[j + 1].subtract(divdiff[j]).divideBy(denominator);
      }
      a[i] = divdiff[0];
      engine.checkTimeLimit();
    }
    return a;
  }

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.arg1().isList()) {

      final IAST list = (IAST) ast.arg1();
      IExpr x = ast.arg2();
      if (x.isList1()) {
        // the variable given as {x}
        x = x.first();
      }
      BigInteger modulus = BigInteger.ZERO;
      if (ast.argSize() == 3) {
        IExpr options = ast.arg3();
        if (!options.isRuleAST() && !options.isListOfRules()) {
          // Options expected (instead of `1`) beyond position `2` in `3`. An option must be a
          // rule or a list of rules.
          return Errors.printMessage(S.InterpolatingPolynomial, "nonopt",
              F.List(options, F.C2, ast), engine);
        }
        if (OptionTable.reportUnknownOption(ast, 3, engine)) {
          return F.NIL;
        }
        IAST optionList = options.isRuleAST() ? F.List(options) : (IAST) options;
        for (int i = 1; i < optionList.size(); i++) {
          IExpr option = optionList.get(i);
          IExpr value = option.second();
          if (value.isZero()) {
            modulus = BigInteger.ZERO;
          } else if (!value.isInteger() || !((IInteger) value).isPositive()
              || !((IInteger) value).isProbablePrime()) {
            // The value of the option `1` should be a prime number or zero.
            return Errors.printMessage(S.InterpolatingPolynomial, "modp", F.List(option),
                engine);
          } else {
            modulus = ((IInteger) value).toBigNumerator();
          }
        }
      }
      if (modulus.signum() != 0) {
        return modularNewton(list, x, modulus, engine);
      }
      if (list.argSize() > 0 && list.forAll(
          row -> row.isList() && row.argSize() >= 2 && row.first().isList1())) {
        return confluent(list, x, engine);
      }
      int size = list.size();
      if (size > 1) {
        int n = size - 1;
        IExpr[] xv = new IExpr[n];
        IExpr[] yv = new IExpr[n];
        int[] dim = list.isMatrix();

        if (dim != null && dim[1] == 2) {
          if (dim[1] != 2) {
            return F.NIL;
          }
          for (int i = 0; i < n; i++) {
            IAST row = list.getAST(i + 1);
            xv[i] = row.arg1();
            yv[i] = row.arg2();
          }
        } else {
          for (int i = 0; i < n; i++) {
            xv[i] = F.ZZ(i + 1);
            yv[i] = list.get(i + 1);
          }
        }
        try {
          IExpr[] c = new IExpr[n - 1];
          System.arraycopy(xv, 0, c, 0, c.length);
          // see org.hipparchus.analysis.interpolation.DividedDifferenceInterpolator
          IExpr[] a = computeDividedDifference(xv, yv, engine);

          n = c.length;
          IExpr value = a[n];
          for (int i = n - 1; i >= 0; i--) {
            value = F.Plus(a[i], F.Times(F.Subtract(x, c[i]), value));
          }

          return value;
        } catch (MathRuntimeException mrex) {
          return Errors.printMessage(S.InterpolatingPolynomial, mrex, engine);
        }
      }
    }
    return F.NIL;
  }

  /**
   * <code>InterpolatingPolynomial(data, x, Modulus -&gt; p)</code>: the polynomial of the lowest
   * degree through the points modulo the prime <code>p</code>, in the Newton form, with the
   * abscissas and the divided differences reduced to <code>[0, p)</code>.
   *
   * <p>
   * The points are <code>{xi, fi}</code> pairs, the values at <code>1, 2, ...</code>, or points
   * with derivatives <code>{{xi}, fi, fi', fi'', ...}</code>. The abscissas are rational numbers
   * whose denominators are invertible modulo <code>p</code>, the values exact: a rational value is
   * reduced to its residue, a symbolic one is expanded and carried along with the rational or
   * Gaussian rational coefficients of its terms reduced to <code>[0, p)</code>. The (confluent)
   * Newton divided differences are computed modulo <code>p</code> in <code>O(n^2)</code>
   * operations.
   *
   * @param modulus the prime <code>p</code>
   * @return {@link F#NIL} if the data doesn't have this form
   */
  private static @AllowNIL IExpr modularNewton(IAST list, IExpr x, BigInteger modulus,
      EvalEngine engine) {
    if (list.argSize() == 0) {
      return F.NIL;
    }
    // one condition per value or derivative: its node, the index of its point, the order of its
    // derivative and its value
    final boolean withDerivatives = list.forAll(
        row -> row.isList() && row.argSize() >= 2 && row.first().isList1());
    int n = 0;
    for (int i = 1; i < list.size(); i++) {
      n += withDerivatives ? list.get(i).argSize() - 1 : 1;
    }
    BigInteger[] nodes = new BigInteger[n];
    IExpr[] values = new IExpr[n];
    int[] point = new int[n];
    int[] derivative = new int[n];
    int c = 0;
    for (int i = 1; i < list.size(); i++) {
      IExpr row = list.get(i);
      if (withDerivatives) {
        BigInteger node = residue(row.first().first(), modulus);
        for (int k = 0; k < row.argSize() - 1; k++) {
          nodes[c] = node;
          values[c] = reduceModulo(((IAST) row).get(k + 2), modulus, engine);
          point[c] = i;
          derivative[c] = k;
          c++;
        }
      } else if (row.isList()) {
        if (row.argSize() != 2) {
          return F.NIL;
        }
        nodes[c] = residue(row.first(), modulus);
        values[c] = reduceModulo(row.second(), modulus, engine);
        point[c++] = i;
      } else {
        nodes[c] = BigInteger.valueOf(i).mod(modulus);
        values[c] = reduceModulo(row, modulus, engine);
        point[c++] = i;
      }
    }
    for (int j = 0; j < n; j++) {
      if (nodes[j] == null || values[j] == null) {
        // When interpolating data with a prime modulus p, values must be exact and valid modulo p.
        return Errors.printMessage(S.InterpolatingPolynomial, "moddata", F.CEmptyList, engine);
      }
    }
    // the point of each node: two points with the same node modulo p
    Map<BigInteger, Integer> pointOfNode = new HashMap<BigInteger, Integer>();
    for (int i = 0; i < n; i++) {
      Integer previous = pointOfNode.putIfAbsent(nodes[i], point[i]);
      if (previous != null && previous != point[i]) {
        // The abscissas are not distinct.
        return Errors.printMessage(S.InterpolatingPolynomial, "ipdup", F.CEmptyList, engine);
      }
    }
    // the divided differences modulo p; over equal nodes the k-th one is f^(k)/k!
    IExpr[] table = new IExpr[n];
    for (int j = 0; j < n; j++) {
      table[j] = values[j - derivative[j]];
    }
    IExpr[] newton = new IExpr[n];
    newton[0] = table[0];
    BigInteger factorial = BigInteger.ONE;
    for (int level = 1; level < n; level++) {
      // level! modulo p
      factorial = factorial.multiply(BigInteger.valueOf(level)).mod(modulus);
      for (int j = 0; j < n - level; j++) {
        BigInteger divisor;
        IExpr numerator;
        if (point[j] == point[j + level]) {
          divisor = factorial;
          numerator = values[j - derivative[j] + level];
        } else {
          divisor = nodes[j + level].subtract(nodes[j]).mod(modulus);
          numerator = subtract(table[j + 1], table[j], engine);
        }
        if (divisor.signum() == 0) {
          // a point with p or more conditions: p! is zero modulo p
          return F.NIL;
        }
        table[j] = multiplyModulo(numerator, divisor.modInverse(modulus), modulus, engine);
        if (table[j] == null) {
          return F.NIL;
        }
      }
      newton[level] = table[0];
      engine.checkTimeLimit();
    }
    IExpr result = newton[n - 1];
    for (int i = n - 2; i >= 0; i--) {
      result = F.Plus(newton[i], F.Times(F.Subtract(x, F.ZZ(nodes[i])), result));
    }
    return result;
  }

  /** <code>a - b</code>, without the evaluator for two integers. */
  private static IExpr subtract(IExpr a, IExpr b, EvalEngine engine) {
    if (a.isInteger() && b.isInteger()) {
      return ((IInteger) a).subtract((IInteger) b);
    }
    return engine.evaluate(F.Subtract(a, b));
  }

  /**
   * <code>factor * expr</code> reduced modulo <code>p</code> with {@link #reduceModulo}.
   *
   * @return <code>null</code> if a coefficient has no residue
   */
  private static IExpr multiplyModulo(IExpr expr, BigInteger factor, BigInteger modulus,
      EvalEngine engine) {
    if (expr.isInteger()) {
      return F.ZZ(((IInteger) expr).toBigNumerator().multiply(factor).mod(modulus));
    }
    return reduceModulo(F.Times(F.ZZ(factor), expr), modulus, engine);
  }

  /**
   * A value of the data modulo <code>p</code>. A rational number gives its residue; any other exact
   * expression is expanded and the rational or Gaussian rational coefficient of each term is
   * reduced to <code>[0, p)</code> (the real and the imaginary part separately), dropping the terms
   * whose coefficient becomes zero.
   *
   * @return <code>null</code> for an inexact value or a coefficient whose denominator is a multiple
   *         of <code>p</code>
   */
  private static IExpr reduceModulo(IExpr value, BigInteger modulus, EvalEngine engine) {
    if (value.isRational()) {
      BigInteger r = residue(value, modulus);
      return r == null ? null : F.ZZ(r);
    }
    if (!value.isFree(IExpr::isInexactNumber, true)) {
      return null;
    }
    IExpr expanded = engine.evaluate(F.Expand(value));
    if (!expanded.isPlus()) {
      return reduceTerm(expanded, modulus);
    }
    IAST sum = (IAST) expanded;
    IASTAppendable result = F.PlusAlloc(sum.argSize());
    for (int i = 1; i < sum.size(); i++) {
      IExpr term = reduceTerm(sum.get(i), modulus);
      if (term == null) {
        return null;
      }
      if (!term.isZero()) {
        result.append(term);
      }
    }
    return engine.evaluate(result.oneIdentity0());
  }

  /**
   * A term <code>c * rest</code> with its number <code>c</code> reduced modulo <code>p</code>, or
   * <code>null</code>.
   */
  private static IExpr reduceTerm(IExpr term, BigInteger modulus) {
    if (term.isNumber()) {
      return numberModulo(term, modulus);
    }
    if (term.isTimes() && term.first().isNumber()) {
      IExpr c = numberModulo(term.first(), modulus);
      if (c == null) {
        return null;
      }
      if (c.isZero()) {
        return F.C0;
      }
      IExpr rest = ((IAST) term).rest().oneIdentity1();
      return c.isOne() ? rest : F.Times(c, rest);
    }
    return term;
  }

  /**
   * The residue of a rational number, or of the real and imaginary part of a Gaussian rational, or
   * <code>null</code>.
   */
  private static IExpr numberModulo(IExpr number, BigInteger modulus) {
    if (number.isRational()) {
      BigInteger r = residue(number, modulus);
      return r == null ? null : F.ZZ(r);
    }
    if (number instanceof IComplex) {
      BigInteger re = residue(((IComplex) number).re(), modulus);
      BigInteger im = residue(((IComplex) number).im(), modulus);
      if (re == null || im == null) {
        return null;
      }
      return F.complex(F.ZZ(re), F.ZZ(im)).normalize();
    }
    return null;
  }

  /** The residue of the rational number <code>value</code> in <code>[0, p)</code>, or null. */
  private static BigInteger residue(IExpr value, BigInteger modulus) {
    if (value.isInteger()) {
      return ((IInteger) value).toBigNumerator().mod(modulus);
    }
    if (value.isFraction()) {
      IFraction fraction = (IFraction) value;
      BigInteger denominator = fraction.toBigDenominator().mod(modulus);
      if (!denominator.gcd(modulus).equals(BigInteger.ONE)) {
        return null;
      }
      return fraction.toBigNumerator().multiply(denominator.modInverse(modulus)).mod(modulus);
    }
    return null;
  }

  /**
   * The polynomial in <code>x</code> through the points <code>{{x0}, f0, f0', f0'', ...}</code>
   * which also takes the derivatives given at each point, in the Newton form with confluent divided
   * differences: a point with <code>k</code> conditions is a node repeated <code>k</code> times,
   * and the divided difference over <code>j+1</code> equal nodes is the <code>j</code>-th
   * derivative divided by <code>j!</code>.
   *
   * @param data the points with their values and derivatives
   * @param x the variable or the point to evaluate at
   */
  private static IExpr confluent(IAST data, IExpr x, EvalEngine engine) {
    int m = 0;
    for (IExpr row : data) {
      m += row.argSize() - 1;
    }
    // each condition: its node, the index of the point and the order of its derivative
    IExpr[] nodes = new IExpr[m];
    int[] point = new int[m];
    int[] derivative = new int[m];
    IExpr[] value = new IExpr[m];
    int c = 0;
    for (int i = 1; i < data.size(); i++) {
      IAST row = (IAST) data.get(i);
      for (int k = 0; k < row.argSize() - 1; k++) {
        nodes[c] = row.first().first();
        point[c] = i;
        derivative[c] = k;
        value[c] = row.get(k + 2);
        c++;
      }
    }
    for (int i = 0; i < m; i++) {
      for (int j = i + 1; j < m; j++) {
        if (point[i] != point[j] && engine.evaluate(F.Subtract(nodes[j], nodes[i])).isZero()) {
          // two points with the same abscissa
          return F.NIL;
        }
      }
    }
    IExpr[] table = new IExpr[m];
    for (int j = 0; j < m; j++) {
      table[j] = value[j - derivative[j]];
    }
    IExpr[] a = new IExpr[m];
    a[0] = table[0];
    for (int level = 1; level < m; level++) {
      for (int j = 0; j < m - level; j++) {
        if (point[j] == point[j + level]) {
          int first = j - derivative[j];
          table[j] =
              engine.evaluate(F.Divide(value[first + level], F.ZZ(level).factorial()));
        } else {
          table[j] = engine.evaluate(F.Divide(F.Subtract(table[j + 1], table[j]),
              F.Subtract(nodes[j + level], nodes[j])));
        }
      }
      a[level] = table[0];
    }
    IExpr result = a[m - 1];
    for (int i = m - 2; i >= 0; i--) {
      result = F.Plus(a[i], F.Times(F.Subtract(x, nodes[i]), result));
    }
    return result;
  }

  /**
   * Return the coefficients of the Lagrange polynomial form of the interpolation polynomial for the
   * given interpolation points and values.
   *
   * <p>
   * The Lagrange form is defined by
   *
   * <pre>
   * P(x) = sum(i=0..n-1, y[i] * L[i](x))
   * L[i](x) = product(j=0..n-1, j!=i, (x - x[j]) / (x[i] - x[j]))
   * </pre>
   *
   * <p>
   * The computational complexity is O(N^2).
   *
   * @param x Interpolating points array.
   * @param y Interpolating values array.
   * @return the coefficients of the Lagrange form of the interpolation polynomial.
   * @throws MathIllegalArgumentException if the array lengths are different.
   * @throws MathIllegalArgumentException if the number of points is less than 2.
   * @throws MathIllegalArgumentException if {@code x} is not sorted in strictly increasing order.
   */
  private static IExpr getLagrangeFormCoefficients(IExpr[] x, IExpr[] y) {
    final FieldPolynomialFunctionLagrangeForm<IExpr> lagrangeForm =
        new FieldPolynomialFunctionLagrangeForm<>(x, y);
    IExpr[] coefficients = lagrangeForm.getCoefficients();
    return F.List(coefficients);
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_3;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, F.list(F.Rule(S.Modulus, F.C0)));
  }

}
