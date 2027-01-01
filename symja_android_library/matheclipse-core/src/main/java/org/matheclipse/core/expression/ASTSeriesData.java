package org.matheclipse.core.expression;

import org.matheclipse.core.annotation.AllowNIL;
import java.io.Externalizable;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.hipparchus.util.ArithmeticUtils;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.builtin.SeriesFunctions;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.util.OpenIntToIExprHashMap;
import org.matheclipse.core.interfaces.EvalFlags;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.polynomials.TruncatedPowerSeries;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;
import org.matheclipse.core.reflection.system.BellY;
import org.matheclipse.core.series.IndexedSumSeries;
import org.matheclipse.core.series.Lead;
import org.matheclipse.core.series.LeadTerm;
import jakarta.annotation.Nullable;

public class ASTSeriesData extends AbstractAST implements Externalizable {

  /**
   * The largest <code>Abs(m)</code> for which <code>Binomial(u, m)</code> and
   * <code>FactorialPower(u, m)</code> are expanded as a product.
   */
  private static final int MAX_FACTORIAL_POWER = 1000;

  private static int actualMinExponent(ASTSeriesData result) {
    int actualMinExp = Config.INVALID_INT;
    for (int i = result.minExponent(); i < result.truncateOrder(); i++) {
      if (!result.coefficient(i).isZero()) {
        actualMinExp = i;
        break;
      }
    }
    return actualMinExp;
  }

  /**
   * Determine the index distance from the requested expansion order <code>n</code> to the
   * <code>O(...)</code> term of <code>result</code>, measured in units of
   * <code>1/puiseuxDenominator()</code>.
   *
   * <p>
   * A series <code>x^a*(c0+c1*x+c2*x^2+...)</code> can only carry exponents on the lattice
   * <code>a, a+1, a+2, ...</code> - the steps are integers, the offset <code>a</code> is not. All
   * terms with exponent <code>&lt;= n</code> are kept, so the <code>O(...)</code> term sits on the
   * first lattice point beyond <code>n</code>. With denominator <code>d</code> an integer step is
   * <code>d</code> index units, so a term at index <code>i</code> puts that point at
   * <code>n*d + (i mod d)</code>. A residue of <code>0</code> means a term sits at the expansion
   * order itself and the next possible exponent is <code>n+1</code>, i.e. a distance of
   * <code>d</code>.
   *
   * <p>
   * Sums combine several such lattices, and the truncation is the smallest of their next points -
   * hence the minimum over all occupied indices. For an ordinary Taylor series
   * (<code>d == 1</code>) every residue is <code>0</code> and this degenerates to the familiar
   * <code>n+1</code>.
   *
   * <p>
   * The terms are grouped by the fractional part of their exponents. A group whose first exponent
   * is above <code>1</code>, like that of <code>x^(5/3)*Exp(x)</code>, ends on the first multiple of
   * <code>1/q</code> beyond <code>n</code> instead, where <code>q</code> is the denominator of its
   * exponents: <code>O(x^(10/3))</code> to the order <code>3</code>, although its lattice continues
   * with <code>11/3</code>. So <code>x^(5/3)+x^(7/4)</code> to the order <code>2</code> ends at
   * <code>Min(2+1/3, 2+1/4)</code>.
   */
  public int truncationOffset() {
    final int denominator = puiseuxDenominator();
    if (denominator <= 1) {
      return 1;
    }
    int offset = denominator;
    // whether the first term of a class of residues was seen
    final boolean[] seen = new boolean[denominator];
    for (int i = minExponent(); i < truncateOrder(); i++) {
      IExpr coefficient = coefficient(i);
      if (coefficient == null || coefficient.isZero()) {
        continue;
      }
      // floorMod - not %, the indices of a Laurent series are negative
      int residue = Math.floorMod(i, denominator);
      if (residue == 0 || seen[residue]) {
        continue;
      }
      seen[residue] = true;
      // above 1: the grid of the group's own denominator; below: its lattice
      int candidate = i > denominator ? ArithmeticUtils.gcd(residue, denominator) : residue;
      if (candidate < offset) {
        offset = candidate;
        if (offset == 1) {
          break;
        }
      }
    }
    return offset;
  }

  /**
   * Returns the list of coefficients of a polynomial expression with respect to the variables in
   * <code>listOfVariables</code>.
   *
   * @param polynomialExpr a polynomial expression
   * @param listOfVariables a list of variable symbols
   * @return the list of coefficients of the polynomial expression;or {@link F#NIL}
   */
  public static IAST coefficientList(IExpr polynomialExpr, IAST listOfVariables) {
    try {
      ExprPolynomialRing ring = new ExprPolynomialRing(listOfVariables);
      ExprPolynomial poly = ring.create(polynomialExpr, true, false, true);
      if (poly.isZero()) {
        return F.CEmptyList;
      }
      return poly.coefficientList();
    } catch (LimitException le) {
      throw le;
    } catch (RuntimeException ex) {
      Errors.rethrowsInterruptException(ex);
    }
    if (listOfVariables.argSize() > 0) {
      return F.Nest(S.List, polynomialExpr, listOfVariables.argSize());
    }
    return F.NIL;
  }

  /**
   * The series at <code>0</code> of <code>f(..., c*x^k, ...)</code>, in which only the one argument
   * <code>c*x^k</code> depends on <code>x</code>, from the series of <code>f(..., y, ...)</code> at
   * <code>y == 0</code>: the exponents are multiplied by <code>k</code> and <code>y</code> is
   * replaced by <code>c*x^k</code> in the coefficients, which may contain <code>Log(y)</code>.
   * <code>f</code> has the attribute <code>NumericFunction</code>, so <code>c</code> contains no
   * variable bound by <code>f</code>.
   *
   * @return <code>null</code> if the argument is no such monomial or the series in <code>y</code>
   *         has fractional exponents or can't be computed
   */
  private static ASTSeriesData monomialArgumentSeries(final IAST function, IExpr x, final int n,
      final int direction, EvalEngine engine) {
    int position = -1;
    for (int i = 1; i <= function.argSize(); i++) {
      if (!function.get(i).isFree(x)) {
        if (position > 0) {
          return null;
        }
        position = i;
      }
    }
    if (position < 0) {
      return null;
    }
    final IExpr argument = function.get(position);
    IExpr c = F.C1;
    IExpr power = argument;
    if (argument.isTimes()) {
      IASTAppendable constant = F.TimesAlloc(argument.argSize());
      power = null;
      for (IExpr factor : (IAST) argument) {
        if (factor.isFree(x)) {
          constant.append(factor);
        } else if (power == null) {
          power = factor;
        } else {
          return null;
        }
      }
      c = constant.oneIdentity1();
    }
    final int k;
    if (power.equals(x)) {
      k = 1;
    } else if (power.isPower() && power.base().equals(x) && power.exponent().isInteger()) {
      k = power.exponent().toIntDefault();
    } else {
      return null;
    }
    if (k < 1 || k == 1 && c.isOne() || k > 1000 || c.isZero()) {
      return null;
    }
    // the side of y == c*x^k at 0 for the side of x given by the direction
    int yDirection = 0;
    if (direction != 0) {
      int cSign;
      if (c.isPositiveResult()) {
        cSign = 1;
      } else if (c.isNegativeResult()) {
        cSign = -1;
      } else {
        return null;
      }
      int xSign = -direction;
      yDirection = -(cSign * ((k & 1) == 0 ? 1 : xSign));
    }
    ISymbol y = F.Dummy("y");
    IExpr outerFunction = function.setAtCopy(position, y);
    ASTSeriesData outer =
        seriesDataRecursive(outerFunction, y, F.C0, (n + k - 1) / k, yDirection, engine);
    if (outer == null || outer.puiseuxDenominator() != 1) {
      return null;
    }
    ASTSeriesData result = new ASTSeriesData(x, F.C0, outer.minExponent() * k,
        Math.max(outer.truncateOrder() * k, outer.minExponent() * k + 1), 1);
    for (int i = outer.minExponent(); i < outer.truncateOrder(); i++) {
      IExpr coefficient = outer.coefficient(i);
      if (!coefficient.isZero()) {
        engine.checkTimeLimit();
        result.setCoeff(i * k, engine.evaluate(
            F.Times(F.subst(coefficient, y, argument), F.Power(c, F.ZZ(i)))));
      }
    }
    return result;
  }

  /**
   * The power series of <code>HypergeometricPFQ({a1,...},{b1,...},x)</code> at <code>0</code>
   * from the ratios <code>(a1+j)*.../((b1+j)*...*(j+1))</code> of its coefficients.
   *
   * @return <code>null</code> if a coefficient has no finite value
   */
  private static ASTSeriesData hypergeometricPFQSeries(final IAST function, IExpr x, final int n,
      EvalEngine engine) {
    if (!function.arg1().isList() || !function.arg2().isList() || !function.arg1().isFree(x)
        || !function.arg2().isFree(x)) {
      return null;
    }
    ASTSeriesData series = new ASTSeriesData(x, F.C0, 0, n + 1, 1);
    IExpr coefficient = F.C1;
    series.setCoeff(0, coefficient);
    for (int j = 0; j < n; j++) {
      engine.checkTimeLimit();
      final IInteger shift = F.ZZ(j);
      IASTAppendable numerator = F.TimesAlloc(function.arg1().argSize() + 1);
      numerator.append(coefficient);
      for (IExpr a : (IAST) function.arg1()) {
        numerator.append(F.Plus(a, shift));
      }
      IASTAppendable denominator = F.TimesAlloc(function.arg2().argSize() + 1);
      denominator.append(F.ZZ(j + 1));
      for (IExpr b : (IAST) function.arg2()) {
        denominator.append(F.Plus(b, shift));
      }
      IExpr divisor = engine.evaluate(denominator);
      if (divisor.isZero()) {
        return null;
      }
      coefficient = engine.evaluate(F.Times(numerator, F.Power(divisor, F.CN1)));
      if (!coefficient.isSpecialsFree()) {
        return null;
      }
      if (coefficient.isZero()) {
        break;
      }
      series.setCoeff(j + 1, coefficient);
    }
    return series;
  }

  /**
   * The series of a hypergeometric function whose last argument is a function <code>g(x)</code>
   * which vanishes at <code>x0</code>: the power series of the hypergeometric function at
   * <code>0</code> composed with the series of <code>g</code>, or of
   * <code>HypergeometricPFQ({a1,...},{b1,...},x)</code> itself. The repeated derivatives of the
   * composed function grow with every order.
   *
   * @return <code>null</code> if the function has another form
   */
  private static ASTSeriesData hypergeometricCompositionSeries(final IExpr function, IExpr x,
      IExpr x0, final int n, final int direction, EvalEngine engine) {
    if (!function.isAST(S.HypergeometricPFQ, 4) && !function.isAST(S.Hypergeometric2F1, 5)
        && !function.isAST(S.Hypergeometric1F1, 4) && !function.isAST(S.Hypergeometric0F1, 3)) {
      return null;
    }
    final IAST hypergeometric = (IAST) function;
    final int position = hypergeometric.argSize();
    final IExpr argument = hypergeometric.last();
    if (argument.equals(x) && x0.isZero() && hypergeometric.isAST(S.HypergeometricPFQ)) {
      return hypergeometricPFQSeries(hypergeometric, x, n, engine);
    }
    if (argument.equals(x) && x0.isZero() && n >= 0
        && hypergeometric.exists(parameter -> parameter.isNumber(), 1)
        && hypergeometric.copyUntil(position).forAll(parameter -> parameter.isNumber())) {
      // with numbers as parameters the function may have a value in elliptic integrals, Log and
      // others, whose derivatives are singular expressions at 0
      final int numerators = Math.max(position - 2, 0);
      final IASTAppendable upper = F.ListAlloc(numerators);
      for (int i = 1; i <= numerators; i++) {
        upper.append(hypergeometric.get(i));
      }
      return hypergeometricPFQSeries(
          F.HypergeometricPFQ(upper, F.list(hypergeometric.get(position - 1)), x), x, n, engine);
    }
    if (argument.equals(x) || argument.isFree(x)
        || !hypergeometric.setAtCopy(position, F.C0).isFree(x)
        || !engine.evalQuiet(F.subst(argument, x, x0)).isZero()) {
      return null;
    }
    ASTSeriesData inner = seriesDataRecursive(argument, x, x0, n, direction, engine);
    if (inner == null || inner.minExponent() < 0 || inner.puiseuxDenominator() != 1
        || !inner.isCoefficientsFree(x)) {
      return null;
    }
    int k = 0;
    while (k < inner.truncateOrder() && inner.coefficient(k).isZero()) {
      k++;
    }
    if (k == 0 || k >= inner.truncateOrder()) {
      return null;
    }
    IExpr y = F.Dummy("y");
    ASTSeriesData outer = seriesDataRecursive(hypergeometric.setAtCopy(position, y), y, F.C0,
        n / k + 1, 0, engine);
    if (outer == null || outer.puiseuxDenominator() != 1 || outer.minExponent() < 0
        || !outer.isCoefficientsFree(y)) {
      return null;
    }
    return outer.compose(inner);
  }

  private static ASTSeriesData compositionSeries(final IAST function, IExpr x, IExpr x0,
      final int n, final int direction, EvalEngine engine) {
    if (function.argSize() == 1) {
      IExpr arg = function.arg1();
      if (!arg.isFree(x) && !arg.equals(x)) {

        IExpr u0 = engine.evalQuiet(F.subst(arg, x, x0));
        if (u0.isIndeterminate() || u0.isDirectedInfinity()) {
          IExpr dirExpr = direction == 0 ? S.Reals : F.ZZ(direction);
          u0 = engine.evalQuiet(F.Limit(arg, F.Rule(x, x0), F.Rule(S.Direction, dirExpr)));
        }
        ASTSeriesData innerSeries = null;
        final boolean hasSpecials = !u0.isSpecialsFree();
        final boolean hasSum =
            !arg.isFree(y -> y.isAST(S.Sum, 3) || y.isAST(S.Product, 3), false);
        // the value 0 of a sum of powers without a constant term is known without the series
        final boolean isSeriesValue = hasSpecials || (hasSum && u0.isZero());
        if (hasSpecials && n >= 0 && hasSum) {
          // the value of an infinite sum of powers of x-x0 is the constant term of its series
          innerSeries = seriesDataRecursive(arg, x, x0, n, direction, engine);
          if (innerSeries != null && innerSeries.minExponent() >= 0
              && innerSeries.truncateOrder() > 0 && innerSeries.coefficient(0).isFree(x)) {
            u0 = innerSeries.coefficient(0);
          }
        }

        if (u0.isSpecialsFree()) {
          int currentN = n;
          if (innerSeries == null) {
            innerSeries = seriesDataRecursive(arg, x, x0, currentN, direction, engine);
          }

          int probeLimit = Math.max(n, 0) + 12;
          while (innerSeries != null && innerSeries.isOrder() && currentN < probeLimit) {
            currentN += 3;
            innerSeries = seriesDataRecursive(arg, x, x0, currentN, direction, engine);
          }

          if (innerSeries != null) {
            int k = innerSeries.minExponent();
            if (k <= 0) {
              k = 1;
              while (k < innerSeries.truncateOrder() && innerSeries.coefficient(k).isZero()) {
                k++;
              }
            }

            if (k >= innerSeries.truncateOrder()) {
              return constantArgumentSeries(function, u0, innerSeries, x, x0, n, direction, engine);
            }

            if (k > 0) {
              int den = innerSeries.puiseuxDenominator();
              int outerN = (n * den + k - 1) / k;
              outerN = Math.max(outerN, 1) + 2;

              IExpr y = F.Dummy("y");
              IExpr outerFunc = function.setAtCopy(1, y);

              ASTSeriesData outerSeries =
                  seriesDataRecursive(outerFunc, y, u0, outerN, direction, engine);

              if (outerSeries != null && !outerSeries.isCoefficientsFree(y)) {
                // a logarithmic singularity at u0: the coefficients contain Log(y)
                return null;
              }
              if (isSeriesValue && (outerSeries == null || !isAnalyticTerm(outerFunc)
                  && !outerSeries.isCoefficientsFree(S.Derivative))) {
                // a function like Abs(y), whose coefficients Abs'(0) have no value
                return null;
              }
              if (outerSeries != null) {
                int pole = -outerSeries.minExponent();
                if (pole > 0 && outerSeries.puiseuxDenominator() == 1) {
                  // u^(-pole) loses pole*k orders of the inner series u: expand it further
                  ASTSeriesData longer = seriesDataRecursive(arg, x, x0,
                      currentN + pole * ((k + den - 1) / den) + 1, direction, engine);
                  if (longer != null && !longer.isOrder()) {
                    innerSeries = longer;
                  }
                }
                final ASTSeriesData composed = outerSeries.compose(innerSeries);
                final int outerDen = outerSeries.puiseuxDenominator();
                if (composed == null || outerSeries.truncateOrder() > (long) outerN * outerDen) {
                  return composed;
                }
                // the outer series ends early: its O(y-u0)^(t/outerDen) is an
                // O(x-x0)^(k*t/(den*outerDen))
                final long end = Math.floorDiv(
                    (long) k * outerSeries.truncateOrder() * composed.puiseuxDenominator(),
                    (long) den * outerDen);
                return composed.truncatedAt((int) Math.min(end, composed.truncateOrder()));
              }
              if (hasSquareRootBranchPoints(function.head())) {
                // the first term of the argument is enough if f(u)-f(u0) is beyond the order n
                ASTSeriesData series =
                    constantArgumentSeries(function, u0, innerSeries, x, x0, n, direction, engine);
                if (series != null
                    && series.truncateOrder() > (long) n * series.puiseuxDenominator()) {
                  return series;
                }
              }
            }
          }
        }
      }
    }
    return null;
  }

  /** This series without the terms of the index <code>end</code> and above. */
  private ASTSeriesData truncatedAt(int end) {
    if (end >= truncateOrder()) {
      return this;
    }
    final int start = Math.min(minExponent(), end);
    final IASTAppendable coefficients = F.ListAlloc(end - start);
    for (int i = start; i < end; i++) {
      coefficients.append(coefficient(i));
    }
    return new ASTSeriesData(expansionVariable, expansionPoint, coefficients, start, end,
        puiseuxDenominator);
  }

  /** Test if all coefficients are free of <code>y</code>, also as the head of an expression. */
  private boolean isCoefficientsFree(IExpr y) {
    for (int i = minExponent(); i < truncateOrder(); i++) {
      if (!coefficient(i).isFree(y, true)) {
        return false;
      }
    }
    return true;
  }

  /** The limit in milliseconds for the series of a function at a point where it isn't smooth. */
  private static final long OUTER_SERIES_LIMIT = 4000L;

  /**
   * The series of <code>f(u)</code>, where <code>u</code> is <code>u0</code> up to the order of its
   * series <code>inner</code>. If <code>f(y)-f(u0)</code> has the order <code>q</code> at
   * <code>y = u0</code> and <code>u-u0</code> the order <code>m</code>, this is
   * <code>f(u0) + O(x^(m*q))</code>: <code>q</code> is <code>1</code> for a differentiable function
   * and <code>1/2</code> for <code>ArcCos(y)</code> at <code>1</code>.
   *
   * @return <code>null</code> if the order isn't known
   */
  private static ASTSeriesData constantArgumentSeries(final IAST function, IExpr u0,
      ASTSeriesData inner, IExpr x, IExpr x0, final int n, final int direction,
      EvalEngine engine) {
    final IExpr f0 = engine.evalQuiet(function.setAtCopy(1, u0));
    if (!f0.isSpecialsFree()) {
      return null;
    }
    final IExpr y = F.Dummy("y");
    final IAST outer = function.setAtCopy(1, y);
    final IExpr derivative = engine.evalQuiet(F.subst(engine.evalQuiet(F.D(outer, y)), y, u0));
    // the order q of f(y)-f(u0)
    int numerator = 1;
    int denominator = 1;
    if (derivative.isDirectedInfinity() && hasSquareRootBranchPoints(function.head())) {
      denominator = 2;
    } else if (!derivative.isSpecialsFree() || !derivative.isFree(S.Derivative, true)) {
      IExpr expansion = TimeLimits.callOrNil(engine,
          () -> seriesDataRecursive(outer, y, u0, 1, direction, engine),
          MachineProfile.millis(OUTER_SERIES_LIMIT));
      if (!(expansion instanceof ASTSeriesData)) {
        return null;
      }
      ASTSeriesData outerSeries = (ASTSeriesData) expansion;
      if (outerSeries.minExponent() < 0) {
        return null;
      }
      numerator = 0;
      for (int i = 0; i < outerSeries.truncateOrder(); i++) {
        IExpr coefficient = outerSeries.coefficient(i);
        if (!coefficient.isFree(y)) {
          // a logarithm
          return null;
        }
        if (numerator == 0 && i > 0 && !coefficient.isZero()) {
          numerator = i;
        }
      }
      denominator = outerSeries.puiseuxDenominator();
      if (numerator == 0 || numerator > denominator) {
        // the argument is known up to its order only
        numerator = Math.min(outerSeries.truncateOrder(), denominator);
      }
    }
    if (numerator < denominator) {
      // the argument is needed to a higher order
      long needed = (Math.max(n, 0) + 1L) * denominator / numerator + 1;
      ASTSeriesData longer = needed > Short.MAX_VALUE ? null
          : seriesDataRecursive(function.arg1(), x, x0, (int) needed, direction, engine);
      if (longer != null) {
        inner = longer;
      }
    }
    int order = 1;
    while (order < inner.truncateOrder() && inner.coefficient(order).isZero()) {
      order++;
    }
    final int common = ArithmeticUtils.gcd(order * numerator,
        inner.puiseuxDenominator() * denominator);
    final int end = order * numerator / common;
    ASTSeriesData series = new ASTSeriesData(x, x0, f0.isZero() ? end : 0, end,
        inner.puiseuxDenominator() * denominator / common);
    if (!f0.isZero()) {
      series.setCoeff(0, f0);
    }
    return series;
  }

  /**
   * An inverse trigonometric function whose argument is <code>1</code> or <code>-1</code> at
   * <code>x0</code>, or <code>ProductLog</code> with the argument <code>-1/E</code>, as a square
   * root times a function which is analytic there. The derivatives at such a point are infinite.
   * <ul>
   * <li><code>ArcCos(1-t) == Sqrt(2*t)*Hypergeometric2F1(1/2,1/2,3/2,t/2)</code>
   * <li><code>ProductLog((s-1)/E)</code> is a power series in <code>Sqrt(2*s)</code>
   * </ul>
   *
   * @param n the order of the requested series
   * @return {@link F#NIL} if the function has no such branch point at <code>x0</code>
   */
  private static @AllowNIL IExpr squareRootBranchForm(IAST function, IExpr x, IExpr x0, int n,
      EvalEngine engine) {
    final IExpr head = function.head();
    final boolean isReciprocal = head == S.ArcSec || head == S.ArcCsc;
    final boolean isCosine = head == S.ArcCos || head == S.ArcSec;
    if (!isReciprocal && !isCosine && head != S.ArcSin && head != S.ProductLog) {
      return F.NIL;
    }
    final IExpr argument = isReciprocal ? F.Power(function.arg1(), F.CN1) : function.arg1();
    final IExpr value = engine.evalQuiet(F.subst(argument, x, x0));
    if (head == S.ProductLog) {
      if (!engine.evalQuiet(F.Times(S.E, value)).isMinusOne()) {
        return F.NIL;
      }
      return productLogBranchForm(engine.evaluate(F.Expand(F.Plus(F.C1, F.Times(S.E, argument)))),
          n);
    }
    if (!value.isOne() && !value.isMinusOne()) {
      return F.NIL;
    }
    // ArcCos(-u) == Pi-ArcCos(u), ArcSin(u) == Pi/2-ArcCos(u)
    final IExpr t = engine.evaluate(F.Together(
        value.isOne() ? F.Subtract(F.C1, argument) : F.Plus(F.C1, argument)));
    final IExpr arcCos = F.Times(F.Sqrt(F.Times(F.C2, t)),
        F.Hypergeometric2F1(F.C1D2, F.C1D2, F.QQ(3, 2), F.Times(F.C1D2, t)));
    if (value.isOne()) {
      return engine.evaluate(isCosine ? arcCos : F.Subtract(F.CPiHalf, arcCos));
    }
    return engine.evaluate(isCosine ? F.Subtract(S.Pi, arcCos) : F.Subtract(arcCos, F.CPiHalf));
  }

  /**
   * The series in powers of <code>Sqrt(x-x0)</code> without its term of order <code>n+1/2</code>,
   * which is beyond the requested order <code>n</code>.
   */
  private static ASTSeriesData withoutHalfOrder(ASTSeriesData series, int n) {
    final int end = 2 * n + 1;
    if (series == null || series.puiseuxDenominator() != 2 || series.truncateOrder() <= end
        || series.coefficient(end).isZero()) {
      return series;
    }
    final int start = Math.min(series.minExponent(), end);
    IASTAppendable coefficients = F.ListAlloc(end - start);
    for (int i = start; i < end; i++) {
      coefficients.append(series.coefficient(i));
    }
    return new ASTSeriesData(series.expansionVariable(), series.expansionPoint(), coefficients,
        start, end, 2);
  }

  /**
   * <code>ProductLog((s-1)/E)</code> near <code>s == 0</code>: the sum of
   * <code>m(k)*(2*s)^(k/2)</code> up to the order <code>n+1/2</code>, with
   * <code>m(0)==-1, m(1)==1</code>. With <code>p==Sqrt(2*s)</code> the function
   * <code>w==-1+p+...</code> fulfils <code>(1-p^2/2)*(1+w)*w' == -p*w</code>, which determines
   * <code>m(k)</code>.
   */
  private static IExpr productLogBranchForm(IExpr s, int n) {
    final IRational[] m = new IRational[2 * n + 2];
    m[0] = F.CN1;
    m[1] = F.C1;
    // the coefficients of p^k in (1+w)*w', where 1+w starts with m(1)*p
    final IRational[] product = new IRational[m.length];
    product[0] = F.C0;
    product[1] = F.C1;
    for (int k = 2; k < m.length; k++) {
      product[k] = product[k - 2].divideBy(2).subtract(m[k - 1]);
      IRational rest = product[k];
      for (int j = 2; j < k; j++) {
        rest = rest.subtract(m[j].multiply(m[k + 1 - j]).multiply(k + 1 - j));
      }
      m[k] = rest.divideBy(k + 1);
    }
    IASTAppendable even = F.PlusAlloc(n + 1);
    IASTAppendable odd = F.PlusAlloc(n + 1);
    for (int j = 0; j <= n; j++) {
      IExpr power = F.Power(F.Times(F.C2, s), F.ZZ(j));
      even.append(F.Times(m[2 * j], power));
      odd.append(F.Times(m[2 * j + 1], power));
    }
    return EvalEngine.get().evaluate(F.Plus(even, F.Times(F.Sqrt(F.Times(F.C2, s)), odd)));
  }

  /**
   * Test if a function of one argument behaves like a square root at the points where it is finite
   * and its derivative isn't.
   */
  private static boolean hasSquareRootBranchPoints(IExpr head) {
    return head == S.ArcCos || head == S.ArcCosh || head == S.ArcCsc || head == S.ArcCsch
        || head == S.ArcSec || head == S.ArcSech || head == S.ArcSin || head == S.ArcSinh
        || head == S.InverseHaversine || head == S.ProductLog;
  }

  public static ASTSeriesData fromCoefficientMap(IExpr x, IExpr x0, final int n,
      Map<IExpr, IExpr> coefficientMap, IASTAppendable rest) {
    int maxExponent = Config.INVALID_INT;
    for (IExpr exp : coefficientMap.keySet()) {
      int exponent = exp.toIntDefault();
      if (F.isPresent(exponent) && exponent > maxExponent) {
        maxExponent = exponent;
      }
    }

    int truncate = n + 1;
    if (F.isPresent(maxExponent)) {
      truncate = Math.max(truncate, maxExponent + 1);
    }

    ASTSeriesData series = new ASTSeriesData(x, x0, 0, truncate, 1);
    boolean evaled = false;
    for (Map.Entry<IExpr, IExpr> entry : coefficientMap.entrySet()) {
      IExpr coefficient = entry.getValue();
      if (coefficient.isZero()) {
        continue;
      }
      IExpr exp = entry.getKey();
      int exponent = exp.toIntDefault();
      if (F.isNotPresent(exponent)) {
        rest.append(F.Times(coefficient, F.Power(x, exp)));
      } else {
        series.setCoeff(exponent, coefficient);
        evaled = true;
      }
    }
    if (evaled) {
      return series;
    }
    return null;
  }

  // private static ASTSeriesData plusSeriesDataRecursive(final IAST plusAST, IExpr x, IExpr x0,
  // final int n, EvalEngine engine) {
  // Map<IExpr, IExpr> coefficientMap = new HashMap<IExpr, IExpr>();
  // IASTAppendable rest = F.PlusAlloc(4);
  //
  // ASTSeriesData temp = null;
  // if (x0.isZero()) {
  // temp = ASTSeriesData.polynomialSeries(plusAST, x, x0, n, coefficientMap, rest);
  // } else {
  // rest.appendArgs(plusAST);
  // }
  //
  // if (temp != null) {
  // if (rest.size() <= 1) {
  // return temp;
  // }
  // }
  //
  // ASTSeriesData series = null;
  // int start = 1;
  // if (temp != null) {
  // series = temp;
  // } else {
  // if (rest.size() > 1) {
  // series = seriesDataRecursive(rest.arg1(), x, x0, n, engine);
  // if (series == null) {
  // return null;
  // }
  // start = 2;
  // }
  // }
  //
  // if (series != null) {
  // for (int i = start; i < rest.size(); i++) {
  // ASTSeriesData arg = seriesDataRecursive(rest.get(i), x, x0, n, engine);
  // if (arg == null) {
  // return null;
  // }
  // series = series.plusPS(arg);
  // }
  // return series;
  // }
  // return null;
  // }

  /**
   * Calculate the n-th coefficient of the inverse function f^(-1)(x) using the Lagrange-Bürmann
   * inversion theorem. [x^n] f^(-1)(x) = (1/n) * [x^(n-1)] (f(x) / x)^(-n)
   */
  public static IExpr lagrangeBurmannCoefficient(IExpr f, IExpr x, IExpr x0, IExpr n,
      EvalEngine engine) {
    if (!n.isInteger() || !n.isPositive()) {
      return F.NIL;
    }
    int nInt = n.toIntDefault();
    if (nInt == 0) {
      return F.C0;
    }

    if (x0.isZero()) {
      IExpr f0 = engine.evaluate(F.subst(f, x, F.C0));

      // condition 1: f(0) = 0
      if (f0.isZero()) {
        // condition 2: f'(0) != 0
        IExpr df0 = engine.evaluate(F.subst(F.D(f, x), x, F.C0));
        if (df0.isZero()) {
          return F.NIL;
        }

        int targetOrder = nInt - 1;

        // FAST-PATH: Use ASTSeriesData for exact algebraic manipulation
        ASTSeriesData fSeries = ASTSeriesData.seriesDataRecursive(f, x, F.C0, nInt + 1, engine);

        if (fSeries != null) {
          // CLOSED-FORM: combinatorial coefficient via partial Bell polynomials (BellY)
          if (fSeries.puiseuxDenominator() == 1) {
            IExpr bellYCoeff = fSeries.computeBellYLagrangeCoefficient(nInt, engine);
            if (bellYCoeff.isPresent()) {
              return bellYCoeff;
            }
          }

          ASTSeriesData fDivX = fSeries.shift(-fSeries.puiseuxDenominator());

          // Evaluate (f(x)/x)^(-n)
          IExpr innerSeriesExpr = fDivX.powerSeries(F.ZZ(-nInt), engine);

          if (innerSeriesExpr instanceof ASTSeriesData) {
            ASTSeriesData innerSeries = (ASTSeriesData) innerSeriesExpr;
            IExpr innerCoeff = innerSeries.coefficient(targetOrder);
            if (innerCoeff != null) {
              return engine.evaluate(F.Together(F.Times(F.Power(F.ZZ(nInt), F.CN1), innerCoeff)));
            }
          }
        }

        // FALLBACK: If the series generator fails
        IExpr innerFunc = engine.evaluate(F.Power(F.Divide(f, x), F.ZZ(-nInt)));
        IExpr fallbackCoeff =
            engine.evaluate(F.SeriesCoefficient(innerFunc, F.List(x, F.C0, F.ZZ(targetOrder))));
        if (fallbackCoeff.isPresent() && !fallbackCoeff.isAST(S.SeriesCoefficient)) {
          return engine.evaluate(F.Together(F.Times(F.Power(F.ZZ(nInt), F.CN1), fallbackCoeff)));
        }
      }
    }
    return F.NIL;
  }

  private static ASTSeriesData plusSeriesDataRecursive(final IAST plusAST, IExpr x, IExpr x0,
      final int n, final int direction, EvalEngine engine) {
    Map<IExpr, IExpr> coefficientMap = new HashMap<IExpr, IExpr>();
    IASTAppendable rest = F.PlusAlloc(4);

    ASTSeriesData temp = null;
    if (x0.isZero()) {
      try {
        temp = ASTSeriesData.polynomialSeries(plusAST, x, x0, n, coefficientMap, rest);
      } catch (RuntimeException rex) {
        // Exception caught: expression contains non-polynomial terms.
        // The 'rest' appendable is corrupted by the aborted loop, so we must reset it.
        coefficientMap.clear();
        rest = F.PlusAlloc(plusAST.size());
        rest.appendArgs(plusAST);
      }
    } else {
      rest.appendArgs(plusAST);
    }

    if (temp != null) {
      if (rest.size() <= 1) {
        return temp;
      }
    }

    ASTSeriesData series = null;
    int start = 1;
    if (temp != null) {
      series = temp;
    } else {
      if (rest.size() > 1) {
        series = seriesDataRecursive(rest.arg1(), x, x0, n, direction, engine);
        if (series == null) {
          return null;
        }
        start = 2;
      }
    }

    if (series != null) {
      for (int i = start; i < rest.size(); i++) {
        ASTSeriesData arg = seriesDataRecursive(rest.get(i), x, x0, n, direction, engine);
        if (arg == null) {
          return null;
        }
        series = series.plusPS(arg);
      }
      // at an algebraic point the terms of a sum may cancel exactly without evaluating to 0:
      // 1+x^2+x^4 at x == (-1)^(1/3)
      return x0.isZero() ? series
          : zeroAlgebraicLeadingCoefficients(series, new int[1], engine);
    }
    return null;
  }

  private static ASTSeriesData polynomialSeries(final IExpr function, IExpr x, IExpr x0,
      final int n, Map<IExpr, IExpr> coefficientMap) {
    IASTAppendable rest = F.PlusAlloc(4);
    return polynomialSeries(function, x, x0, n, coefficientMap, rest);
  }

  private static ASTSeriesData polynomialSeries(final IExpr function, IExpr x, IExpr x0,
      final int n, Map<IExpr, IExpr> coefficientMap, IASTAppendable rest) {
    coefficientMap = ExprPolynomialRing.create(function, x, coefficientMap, rest);
    if (coefficientMap.size() > 0) {
      return fromCoefficientMap(x, x0, n, coefficientMap, rest);
    }
    return null;
  }

  private static ASTSeriesData powerSeriesDataRecursive(final IExpr powerAST, IExpr x, IExpr x0,
      final int n, final int direction, EvalEngine engine) throws ArithmeticException {
    IExpr base = powerAST.base();
    IExpr exponent = powerAST.exponent();

    if (base.isFree(x)) {
      if (exponent.isPower() && exponent.base().equals(x) && exponent.exponent().isRational()) {
        IRational rat = (IRational) exponent.exponent();
        if (rat.isPositive()) {
          int numerator = rat.numerator().toIntDefault();
          int denominator = rat.denominator().toIntDefault();
          if (F.isPresent(denominator)) {
            ASTSeriesData temp =
                seriesDataRecursive(F.Power(base, x), x, x0, n * denominator, direction, engine);
            if (temp != null) {
              ASTSeriesData series = temp;
              if (numerator != 1) {
                series = series.shiftTimes(numerator, F.C1, series.truncateOrder());
              }
              // the expansion ran in u = x^(1/denominator), so the indices already
              // refer to that lattice - only the denominator has to be recorded
              series.reinterpretOnPuiseuxLattice(denominator);
              return series;
            }
          }
          throw new ArithmeticException("Denominator too large for series expansion");
        }
      }
      if (!exponent.isFree(x) && !base.isZero()) {
        ASTSeriesData exp = exponentialSeries(base, exponent, x, x0, n, direction, engine);
        if (exp != null) {
          return exp;
        }
      }
    } else if (!(base instanceof ASTSeriesData)) {
      if (x0.isZero()) {
        Map<IExpr, IExpr> coefficientMap = new HashMap<IExpr, IExpr>();
        ASTSeriesData temp = polynomialSeries(powerAST, x, x0, n, coefficientMap);
        if (temp != null) {
          if (exponent.isFraction()) {
            ASTSeriesData baseSeries =
                polynomialSeries(base, x, x0, n, new HashMap<IExpr, IExpr>());
            if (baseSeries == null) {
              baseSeries = seriesDataRecursive(base, x, x0, n, direction, engine);
            }
            if (baseSeries != null) {
              return timesBranchPhase(temp,
                  branchPhase(baseSeries, (IRational) exponent, x, x0, direction, engine), engine);
            }
          }
          return temp;
        }
      }
    }

    int currentN = n;
    // the lead degree the leading-term primitive sees; 0 if it isn't known
    int predictedLead = 0;
    // A base with a leading term of degree d needs at least d+1 orders before the power's own
    // expansion has anything to work with. The leading-term primitive reports that degree
    // directly as its exponent; this used to be recovered by pattern-matching the rebuilt
    // leading-term expression back apart, which only recognised integer powers of the variable.
    // A symbolic exponent needs no lead degree: a base which vanishes or has a pole at x0 was split
    // off as an irregular power before, the base here starts with a constant term.
    if (x instanceof ISymbol && (exponent.isNumber() || !exponent.isFree(x))) {
      LeadTerm.Normalized normalized = LeadTerm.normalize(base, (ISymbol) x, x0, false);
      if (normalized != null) {
        Lead lead = LeadTerm.structuralLeadTerm(normalized.expr(), normalized.t(), engine);
        if (lead != null) {
          int leadDegree = lead.exponent().toIntDefault();
          if (F.isPresent(leadDegree)) {
            predictedLead = leadDegree;
            if (currentN <= leadDegree) {
              currentN = leadDegree + 1;
            }
          }
        }
      }
    }
    final int[] zeroed = {0};
    ASTSeriesData series = zeroAlgebraicLeadingCoefficients(
        seriesDataRecursive(base, x, x0, currentN, direction, engine), zeroed, engine);

    int probeLimit = Math.max(n, 0) + 12;
    boolean isPole = false;
    while (series != null && series.isOrder()) {
      if (currentN >= probeLimit) {
        if (isPole || !exponent.isNegativeResult()
            || TimeLimits.evaluateOrNil(F.unaryAST1(S.PossibleZeroQ, base),
                MachineProfile.millis(ZERO_TEST_MILLIS)).isTrue()) {
          // 1/0 is ComplexInfinity
          break;
        }
        // a pole needs the leading term, which is x^14/2 for 1-Cos(x^7)
        isPole = true;
        probeLimit += MAX_LEAD_ORDER;
      }
      currentN += Math.max(3, currentN - n - 9);
      series = zeroAlgebraicLeadingCoefficients(
          seriesDataRecursive(base, x, x0, currentN, direction, engine), zeroed, engine);
    }

    if (series != null && series.isOrder() && isPole) {
      // nothing is known about the pole
      return null;
    }
    if (series != null) {
      IRational p = null;
      if (exponent.isRational()) {
        p = (IRational) exponent;
      } else if (exponent.isInteger()) {
        int expInt = exponent.toIntDefault();
        if (F.isPresent(expInt)) {
          p = F.QQ(expInt, 1);
        }
      }

      if (p != null) {
        int d = actualMinExponent(series);
        if (p.isNegative() && series.puiseuxDenominator() == 1 && F.isPresent(d)
            && (zeroed[0] > 0 || d > predictedLead)) {
          // the lead degree d grew, an exact sum at x0 cancelled to zero: (c*w^d+...)^p needs the
          // base up to w^(n-p*d+d)
          int k = p.numerator().negate().toIntDefault();
          if (F.isPresent(k) && p.denominator().isOne()) {
            int needed = n + (k + 1) * d + 1;
            if (currentN < needed) {
              currentN = needed;
              ASTSeriesData longer = zeroAlgebraicLeadingCoefficients(
                  seriesDataRecursive(base, x, x0, currentN, direction, engine), zeroed, engine);
              if (longer != null) {
                series = longer;
              }
            }
          }
        }
        IExpr pExpr = series.powerSeries(p, engine);
        if (pExpr.isNIL() && F.isPresent(d) && d > 0 && p.isPositive()
            && series.puiseuxDenominator() == 1 && p.isGT(F.ZZ(Math.max(n, 0) + 1))) {
          // the leading term is far beyond the order n
          return new ASTSeriesData(x, x0, Math.max(n, 0) + 1, Math.max(n, 0) + 1, 1);
        }

        if (pExpr.isPresent()) {
          final IExpr phase = branchPhase(series, p, x, x0, direction, engine);
          if (pExpr instanceof ASTSeriesData) {
            ASTSeriesData pSeries = (ASTSeriesData) pExpr;

            int pNMin = pSeries.minExponent();
            int pTruncate = pSeries.truncateOrder();
            int pDen = pSeries.puiseuxDenominator();
            int targetTruncate = n * pDen + pSeries.truncationOffset();

            int actualMinExp = Integer.MAX_VALUE;
            for (int i = pNMin; i < pTruncate; i++) {
              if (!pSeries.coefficient(i).isZero()) {
                actualMinExp = i;
                break;
              }
            }
            if (actualMinExp != Integer.MAX_VALUE) {
              targetTruncate = Math.max(targetTruncate, actualMinExp + 1);
            }

            int loopCount = 0;
            while (pTruncate < targetTruncate && loopCount++ < 4) {
              int b = p.denominator().toIntDefault();
              if (b != Config.INVALID_INT && b > 0) {
                int extraBaseTerms = (targetTruncate - pTruncate + b - 1) / b;
                currentN += extraBaseTerms + 2;

                ASTSeriesData series2 =
                    seriesDataRecursive(base, x, x0, currentN, direction, engine);

                if (series2 != null) {
                  IExpr pExpr2 = series2.powerSeries(p, engine);
                  if (pExpr2.isPresent() && pExpr2 instanceof ASTSeriesData) {
                    pSeries = (ASTSeriesData) pExpr2;
                    pNMin = pSeries.minExponent();
                    pTruncate = pSeries.truncateOrder();
                    pDen = pSeries.puiseuxDenominator();
                  }
                } else {
                  break;
                }
              } else {
                break;
              }
            }

            if (pTruncate > targetTruncate) {
              int newNMin = Math.min(pNMin, targetTruncate);
              int capacity = targetTruncate - newNMin;
              IASTAppendable newList = F.ListAlloc(capacity < 0 ? 1 : capacity + 1);

              for (int i = newNMin; i < targetTruncate; i++) {
                newList.append(pSeries.coefficient(i));
              }
              return timesBranchPhase(
                  new ASTSeriesData(x, x0, newList, newNMin, targetTruncate, pDen), phase, engine);
            }

            return timesBranchPhase(pSeries, phase, engine);
          } else {
            int targetTruncate = Math.max(n, 0) + 1;
            ASTSeriesData constSeries = new ASTSeriesData(x, x0, 0, targetTruncate, 1);
            constSeries.setCoeff(0, pExpr);
            return timesBranchPhase(constSeries, phase, engine);
          }
        }
      } else if (exponent.isFree(x) && !exponent.isNumber()
          && !hasValueAt(base, x, x0, engine)) {
        // a base with a removable singularity like Sin(x)/x: its derivatives have no value at x0,
        // the binomial series needs only its series; a base with a value at x0 is expanded faster
        // by the Taylor coefficients
        return onePlusSeriesPower(series, exponent, n, engine);
      } else if (!exponent.isFree(x) && n >= 0) {
        return variableExponentPower(series, base, exponent, currentN, n, direction, engine);
      }
    }
    return null;
  }

  /** The number of further orders in which the leading term of a denominator is searched. */
  private static final int MAX_LEAD_ORDER = 60;

  /** The time for the test if a denominator is zero, before its leading term is searched. */
  private static final long ZERO_TEST_MILLIS = 500;

  /**
   * The series of <code>base^exponent</code> for a base and an exponent which both depend on the
   * variable, as <code>Exp(exponent*Log(base))</code>, see
   * {@link #powerOfSeries(IExpr, EvalEngine)}. A pole of the exponent lowers the order of the
   * product with <code>Log(base)</code>: the base is expanded further once.
   *
   * @param series the series of the base to the order <code>baseN</code>
   * @return <code>null</code> if the product has a pole (an essential singularity) or one of the
   *         series can't be computed
   */
  private static ASTSeriesData variableExponentPower(ASTSeriesData series, IExpr base,
      IExpr exponent, int baseN, final int n, final int direction, EvalEngine engine) {
    final IExpr x = series.expansionVariable;
    final IExpr x0 = series.expansionPoint;
    for (int attempt = 0; attempt < 2; attempt++) {
      ASTSeriesData product = series.exponentTimesLog(exponent, engine);
      if (product == null) {
        return null;
      }
      final int den = product.puiseuxDenominator();
      final int needed = (n + 1) * den;
      if (product.truncateOrder() >= needed) {
        return product.expOfSeries(F.C1, F.Exp(product.coefficient(0)), needed, engine);
      }
      baseN += (needed - product.truncateOrder() + den - 1) / den + 1;
      series = seriesDataRecursive(base, x, x0, baseN, direction, engine);
      if (series == null) {
        return null;
      }
    }
    return null;
  }

  /**
   * Test if <code>expr</code> or one of its factors is a power with an essential singularity at
   * <code>x0</code>, see {@link #hasEssentialExponent(IExpr, IExpr, IExpr, int, int, EvalEngine)}.
   */
  private static boolean hasEssentialFactor(IExpr expr, IExpr x, IExpr x0, final int n,
      final int direction, EvalEngine engine) {
    if (expr.isTimes()) {
      return ((IAST) expr).exists(
          factor -> factor.isPower() && hasEssentialExponent(factor, x, x0, n, direction, engine));
    }
    return expr.isPower() && hasEssentialExponent(expr, x, x0, n, direction, engine);
  }

  /**
   * Test if <code>power</code> is <code>base^g</code> with a constant base and an exponent
   * <code>g</code> with a pole at <code>x0</code>: an essential singularity, which has no power
   * series, or a pole of <code>base</code> whose order is no machine-sized integer.
   */
  private static boolean hasEssentialExponent(IExpr power, IExpr x, IExpr x0, final int n,
      final int direction, EvalEngine engine) {
    IExpr base = power.base();
    IExpr exponent = power.exponent();
    if (exponent.isRational() && exponent.isNegative() && !base.isFree(x)
        && F.isNotPresent(((IRational) exponent).floor().toIntDefault())) {
      // the pole of 1/x^(10^10) is out of the range of the exponents of a series
      return engine.evalQuiet(F.subst(base, x, x0)).isZero();
    }
    if (!base.isFree(x) || base.isZero() || base.isOne() || exponent.isFree(x) || n < 0) {
      return false;
    }
    ASTSeriesData g = seriesDataRecursive(exponent, x, x0, n, direction, engine);
    if (g == null || !g.isFreeOfCoefficients(x)) {
      return false;
    }
    for (int i = g.minExponent(); i < 0 && i < g.truncateOrder(); i++) {
      if (!g.coefficient(i).isZero()) {
        return g.coefficient(i).isSpecialsFree();
      }
    }
    return false;
  }

  /**
   * The series of <code>base^exponent == Exp(exponent*Log(base))</code> for a constant
   * <code>base</code> and an exponent with a power series <code>g</code> at <code>x0</code>, by
   * {@link #expOfSeries(IExpr, IExpr, int, EvalEngine)} instead of the derivatives of the whole
   * expression.
   *
   * @return <code>null</code> if the exponent has no power series at <code>x0</code> with
   *         constant coefficients
   */
  private static ASTSeriesData exponentialSeries(IExpr base, IExpr exponent, IExpr x, IExpr x0,
      final int n, final int direction, EvalEngine engine) {
    if (n < 0) {
      return null;
    }
    ASTSeriesData g = seriesDataRecursive(exponent, x, x0, n, direction, engine);
    if (g == null || g.isOrder()) {
      return null;
    }
    final int den = g.puiseuxDenominator();
    if (g.truncateOrder() < (n + 1) * den) {
      // the exponent lost orders, e.g. by cancellation: expand it further once
      g = seriesDataRecursive(exponent, x, x0, 2 * n + 2 - g.truncateOrder() / den, direction,
          engine);
      if (g == null || g.isOrder() || g.puiseuxDenominator() != den) {
        return null;
      }
    }
    if (!g.isFreeOfCoefficients(x)) {
      return null;
    }
    final IExpr logBase = base.equals(S.E) ? F.C1 : F.Log(base);
    return g.expOfSeries(logBase, F.Power(base, g.coefficient(0)), (n + 1) * den, engine);
  }

  /**
   * <code>factor*sum</code> with the rational content of the sum moved into the factor: the
   * greatest common divisor of the rational coefficients of its terms, or <code>I</code> times the
   * one of the imaginary coefficients, with the sign of the last term.
   */
  private static IExpr withContent(IExpr factor, IExpr sum, EvalEngine engine) {
    if (sum.isPlus()) {
      IAST plus = (IAST) sum;
      boolean imaginary = false;
      IInteger numeratorGCD = F.C0;
      IInteger denominatorLCM = F.C1;
      for (int i = 1; i < plus.size(); i++) {
        IExpr term = plus.get(i);
        IExpr c = term.isNumber() ? term
            : term.isTimes() && term.first().isNumber() ? term.first() : F.C1;
        IRational r;
        if (c.isRational()) {
          r = (IRational) c;
        } else if (c instanceof IComplex && ((IComplex) c).reRational().isZero()) {
          r = ((IComplex) c).imRational();
          if (i == 1) {
            imaginary = true;
          }
        } else {
          return engine.evaluate(F.Times(factor, sum));
        }
        if ((c instanceof IComplex) != imaginary) {
          return engine.evaluate(F.Times(factor, sum));
        }
        numeratorGCD = numeratorGCD.gcd(r.numerator());
        denominatorLCM = denominatorLCM.lcm(r.denominator());
      }
      if (!numeratorGCD.isZero()) {
        IExpr last = plus.last();
        IExpr lastCoefficient = last.isNumber() ? last
            : last.isTimes() && last.first().isNumber() ? last.first() : F.C1;
        IRational lastPart = imaginary ? ((IComplex) lastCoefficient).imRational()
            : (IRational) lastCoefficient;
        IRational content = F.QQ(numeratorGCD, denominatorLCM);
        if (lastPart.isNegative()) {
          content = content.negate();
        }
        IExpr scale = imaginary ? F.CC(F.C0, content) : content;
        if (!scale.isOne()) {
          IExpr reduced = engine.evaluate(F.Expand(F.Times(scale.inverse(), sum)));
          return engine.evaluate(F.Times(factor, scale, reduced));
        }
      }
    }
    return engine.evaluate(F.Times(factor, sum));
  }

  /** The indices from <code>start</code> on of the elements which aren't <code>0</code>. */
  private static int[] nonZeroIndices(IExpr[] values, int start) {
    int[] indices = new int[values.length];
    int size = 0;
    for (int i = start; i < values.length; i++) {
      if (!values[i].isZero()) {
        indices[size++] = i;
      }
    }
    return Arrays.copyOf(indices, size);
  }

  /**
   * The series of <code>value0*Exp(factor*(this-c0))</code>, where <code>c0</code> is the
   * constant term of this series. The coefficients of <code>f = Exp(h)</code> follow from
   * <code>f' == h'*f</code>; scaled by factorials, <code>H(j) == j!*h(j)</code> and
   * <code>F(k) == k!*f(k)</code>, the recurrence is
   * <code>F(k) == Sum(Binomial(k-1,j-1)*H(j)*F(k-j), {j,1,k})</code>: a quadratic number of
   * coefficient operations, with each <code>F(k)</code> an expanded polynomial in the parameters.
   *
   * @param factor the factor of the exponent, <code>1</code> for <code>Exp(this)</code>
   * @param value0 the value of the result at the expansion point, unevaluated
   * @param maxTruncate the result is truncated at this order or the order of this series
   * @return <code>null</code> if this series has a pole or a coefficient which is infinite,
   *         indeterminate or a series
   */
  private ASTSeriesData expOfSeries(IExpr factor, IExpr value0, int maxTruncate,
      EvalEngine engine) {
    final int truncate = Math.min(truncateOrder, maxTruncate);
    if (truncate <= 0) {
      return null;
    }
    if (truncate > Config.MAX_AST_SIZE) {
      ASTElementLimitExceeded.throwIt(truncate);
    }
    for (int i = minExponent; i < truncate; i++) {
      IExpr c = coefficient(i);
      if (i < 0 && !c.isZero() || !c.isSpecialsFree() || c instanceof ASTSeriesData) {
        return null;
      }
    }
    final IExpr[] scaledH = new IExpr[truncate];
    IInteger factorial = F.C1;
    for (int j = 1; j < truncate; j++) {
      engine.checkTimeLimit();
      factorial = factorial.multiply(j);
      IExpr c = coefficient(j);
      scaledH[j] = c.isZero() ? F.C0 : engine.evaluate(F.Times(factorial, factor, c));
    }
    final int[] nonZeroH = nonZeroIndices(scaledH, 1);
    // Binomial(k-1,j-1) for each j with a term in the exponent
    final IInteger[] binomials = new IInteger[nonZeroH.length];
    final IExpr[] scaledF = new IExpr[truncate];
    scaledF[0] = F.C1;
    for (int k = 1; k < truncate; k++) {
      engine.checkTimeLimit();
      IASTAppendable sum = F.PlusAlloc(Math.min(k, nonZeroH.length));
      for (int i = 0; i < nonZeroH.length && nonZeroH[i] <= k; i++) {
        final int j = nonZeroH[i];
        // Binomial(k-1,j-1) from Binomial(k-2,j-1)
        binomials[i] = j == k ? F.C1 : binomials[i].multiply(k - 1).div(k - j);
        if (!scaledF[k - j].isZero()) {
          sum.append(F.Times(binomials[i], scaledH[j], scaledF[k - j]));
        }
      }
      IExpr value = engine.evaluate(sum.oneIdentity0());
      scaledF[k] = value.isNumber() ? value : engine.evaluate(F.Expand(value));
    }
    final IExpr f0 = engine.evaluate(value0);
    ASTSeriesData result =
        new ASTSeriesData(expansionVariable, expansionPoint, 0, truncate, puiseuxDenominator);
    factorial = F.C1;
    for (int k = 0; k < truncate; k++) {
      if (k > 0) {
        factorial = factorial.multiply(k);
      }
      if (!scaledF[k].isZero()) {
        result.setCoeff(k, withContent(F.Times(f0, factorial.inverse()), scaledF[k], engine));
      }
    }
    return result;
  }

  /**
   * <code>true</code> if <code>x0</code> is a finite point and <code>f</code> has a finite value
   * there by substitution.
   */
  private static boolean hasValueAt(IExpr f, IExpr x, IExpr x0, EvalEngine engine) {
    if (x0.isDirectedInfinity() || !x0.isFree(t -> t.isDirectedInfinity(), true)) {
      return false;
    }
    IExpr value = engine.evalQuiet(F.subst(f, x, x0));
    return value.isFree(x) && value.isFree(t -> t.isIndeterminate() || t.isDirectedInfinity(),
        true);
  }

  /**
   * The series of <code>(1+h)^m</code> for a symbolic exponent <code>m</code> by the binomial
   * series <code>Sum(Binomial(m,j)*h^j, {j,0,...})</code>, where <code>series</code> is
   * <code>1+h</code> and <code>h</code> vanishes at the expansion point.
   *
   * @return <code>null</code> if the series doesn't start with a positive constant term
   */
  private static ASTSeriesData onePlusSeriesPower(ASTSeriesData series, IExpr m, int n,
      EvalEngine engine) {
    for (int i = series.minExponent(); i < 0; i++) {
      if (!series.coefficient(i).isZero()) {
        return null;
      }
    }
    IExpr c = series.coefficient(0);
    IExpr cPower = F.C1;
    if (!c.isOne()) {
      // (c+h)^m = c^m*(1+h/c)^m for c > 0
      if (!c.isFree(series.expansionVariable) || !c.isPositiveResult()) {
        return null;
      }
      series = series.times(engine.evaluate(F.Power(c, F.CN1)));
      cPower = engine.evaluate(F.Power(c, m));
    }
    int den = series.puiseuxDenominator();
    int truncate = Math.min(series.truncateOrder(), (Math.max(n, 0) + 1) * den);
    if (truncate <= 0) {
      return null;
    }
    ASTSeriesData h = series.subtract(F.C1);
    ASTSeriesData result =
        new ASTSeriesData(series.expansionVariable, series.expansionPoint, 0, truncate, den);
    result.setCoeff(0, F.C1);
    ASTSeriesData hPower = result.copy();
    IExpr binomial = F.C1;
    // h has the order 1/den at least: h^j vanishes to the truncation order for j >= truncate
    for (int j = 1; j < truncate; j++) {
      engine.checkTimeLimit();
      hPower = hPower.timesPS(h);
      binomial = engine.evaluate(F.Times(binomial, F.Plus(m, F.ZZ(1 - j)), F.QQ(1, j)));
      result = result.plusPS(hPower.times(binomial));
    }
    ASTSeriesData simplified =
        new ASTSeriesData(series.expansionVariable, series.expansionPoint, 0, truncate, den);
    for (int i = 0; i < truncate; i++) {
      simplified.setCoeff(i, engine
          .evaluate(F.Times(cPower, F.Factor(F.Together(result.coefficient(i))))));
    }
    return simplified;
  }

  /**
   * Set the leading coefficients of <code>series</code> which are zero as exact numbers to
   * <code>0</code>, so that a power of the series starts at its true leading term. At a point
   * like <code>(-1)^(1/3)</code> the constant coefficient of <code>1+x^2+x^4</code> is
   * <code>1-(-1)^(1/3)+(-1)^(2/3)</code>, which doesn't evaluate to <code>0</code>.
   */
  private static ASTSeriesData zeroAlgebraicLeadingCoefficients(ASTSeriesData series,
      int[] zeroed, EvalEngine engine) {
    if (series == null) {
      return null;
    }
    ASTSeriesData result = series;
    for (int i = series.minExponent(); i < series.truncateOrder(); i++) {
      IExpr c = series.coefficient(i);
      if (c == null || c.isZero()) {
        continue;
      }
      if (!isExactNumericZero(c, engine) && !isExactRadicalZero(c, engine)) {
        break;
      }
      if (result == series) {
        // the series may be shared: zero the coefficients of a copy
        result = series.copy();
      }
      result.setCoeff(i, F.C0);
      zeroed[0]++;
    }
    return result;
  }

  /**
   * Whether <code>value</code> has a negative power of a sum which is zero although it doesn't
   * evaluate to <code>0</code>: the value of <code>1/(x^2-x+a)</code> at the root
   * <code>(1+Sqrt(1-4*a))/2</code> is no finite number.
   */
  public static boolean hasVanishingDenominator(IExpr value, EvalEngine engine) {
    return value.has(e -> e.isPower() && e.exponent().isNegativeResult() && e.base().isPlus()
        && (isExactRadicalZero(e.base(), engine) || isExactNumericZero(e.base(), engine)), true);
  }

  /**
   * An expression rational in its parameters and in one square root <code>Sqrt(d)</code> of a
   * sum <code>d</code>, brought to the form <code>(a+b*Sqrt(d))/c</code> with <code>a,b,c</code>
   * free of the root: powers of the root are reduced by <code>Sqrt(d)^2==d</code> and the
   * denominator is multiplied by its conjugate. <code>1/(1+Sqrt(1+4*c))+1/(1-Sqrt(1+4*c))</code>
   * is <code>-1/(2*c)</code>.
   *
   * @return {@link F#NIL} if the expression has no such root or several, isn't rational in it or
   *         the reduction takes too long
   */
  public static @AllowNIL IExpr reduceQuadraticRadical(IExpr expr, EvalEngine engine) {
    final IExpr[] radicand = {F.NIL};
    final boolean[] several = {false};
    expr.has(e -> {
      if (e.isPower() && e.base().isPlus() && e.exponent().isFraction()
          && ((IFraction) e.exponent()).denominator().equals(F.C2)) {
        if (radicand[0].isNIL()) {
          radicand[0] = e.base();
        } else if (!radicand[0].equals(e.base())) {
          several[0] = true;
        }
      }
      return false;
    }, true);
    if (radicand[0].isNIL() || several[0] || !radicand[0].isFree(IExpr::isInexactNumber, false)) {
      return F.NIL;
    }
    final IExpr d = radicand[0];
    final ISymbol t = F.Dummy("t");
    final IExpr replaced = expr.replaceAll(e -> {
      if (e.isPower() && e.base().equals(d) && e.exponent().isFraction()
          && ((IFraction) e.exponent()).denominator().equals(F.C2)) {
        return F.Power(t, ((IFraction) e.exponent()).numerator());
      }
      return F.NIL;
    }).orElse(expr);
    if (!replaced.isFree(e -> e.isPower() && !e.exponent().isInteger() && !e.isFree(t), true)) {
      return F.NIL;
    }
    return TimeLimits.callOrNil(engine, () -> {
      IExpr together = engine.evalQuiet(F.Together(replaced));
      IExpr numerator = engine.evalQuiet(F.Numerator(together));
      IExpr denominator = engine.evalQuiet(F.Denominator(together));
      if (!engine.evalTrue(F.PolynomialQ(numerator, t))
          || !engine.evalTrue(F.PolynomialQ(denominator, t))) {
        return F.NIL;
      }
      IExpr modulus = F.Subtract(F.Sqr(t), d);
      IExpr num = engine.evalQuiet(F.PolynomialRemainder(F.Expand(numerator), modulus, t));
      IExpr den = engine.evalQuiet(F.PolynomialRemainder(F.Expand(denominator), modulus, t));
      IExpr denA = engine.evalQuiet(F.Coefficient(den, t, F.C0));
      IExpr denB = engine.evalQuiet(F.Coefficient(den, t, F.C1));
      if (!denB.isZero()) {
        // multiply with the conjugate (denA-denB*t)
        num = engine.evalQuiet(F.PolynomialRemainder(
            F.Expand(F.Times(num, F.Subtract(denA, F.Times(denB, t)))), modulus, t));
        denA = engine.evalQuiet(F.Expand(F.Subtract(F.Sqr(denA), F.Times(F.Sqr(denB), d))));
      }
      if (denA.isZero() || !denA.isFree(t)) {
        return F.NIL;
      }
      IExpr reduced = engine.evalQuiet(F.Together(F.Divide(num, denA)));
      IExpr result = engine.evalQuiet(F.subst(reduced, t, F.Sqrt(d)));
      // Sqrt(1+4*c)/(1+4*c)^2 combines to 1/(1+4*c)^(3/2)
      IExpr best = result;
      IExpr factored = engine.evalQuiet(F.Factor(result));
      if (factored.leafCount() < best.leafCount()) {
        best = factored;
      }
      if (!result.isZero()) {
        // -Sqrt(9-4*c)/(-9+4*c) is 1/Sqrt(9-4*c)
        IExpr inverted =
            engine.evalQuiet(F.Power(F.Together(F.Power(result, F.CN1)), F.CN1));
        if (inverted.isFree(t) && inverted.leafCount() < best.leafCount()) {
          best = inverted;
        }
      }
      return best;
    }, MachineProfile.millis(2000));
  }

  /**
   * An exact expression in parameters with a radical of a parameter, like
   * <code>((1+Sqrt(1-4*a))/2)^2-(1+Sqrt(1-4*a))/2+a</code>, which expands to <code>0</code>. The
   * value of a polynomial at one of its roots written with radicals is such an expression.
   */
  public static boolean isExactRadicalZero(IExpr c, EvalEngine engine) {
    if (c.isTimes()) {
      return ((IAST) c).exists(factor -> isExactRadicalZero(factor, engine));
    }
    if (c.isPower() && c.exponent().isPositiveResult()) {
      return isExactRadicalZero(c.base(), engine);
    }
    if (c.isNumber() || !c.isPlus() || c.isNumericFunction(true)
        || !c.isFree(IExpr::isInexactNumber, false) || !c.has(e -> e.isPower()
            && e.exponent().isFraction() && !e.base().isNumericFunction(true), true)) {
      return false;
    }
    IExpr expanded = engine.evalQuiet(F.Together(F.ExpandAll(c)));
    return expanded.isZero();
  }

  /**
   * An exact numeric expression which isn't a number literal and is zero: a product with a zero
   * factor, a positive power of zero, or a sum whose 50-digit value cancels to less than
   * <code>10^-40</code> of its largest summand. A small value like <code>E^-100</code> isn't zero.
   */
  public static boolean isExactNumericZero(IExpr c, EvalEngine engine) {
    if (c.isNumber() || !c.isNumericFunction(true) || !c.isFree(IExpr::isInexactNumber, false)) {
      return false;
    }
    if (c.isTimes()) {
      return ((IAST) c).exists(factor -> factor.isZero() || isExactNumericZero(factor, engine));
    }
    if (c.isPower()) {
      IExpr base = c.base();
      return (base.isZero() || isExactNumericZero(base, engine))
          && engine.evalQuiet(F.Greater(F.Re(c.exponent()), F.C0)).isTrue();
    }
    if (!c.isPlus()) {
      return false;
    }
    IExpr scale = F.C0;
    for (IExpr term : (IAST) c) {
      IExpr magnitude = engine.evalQuiet(F.N(F.Abs(term), F.ZZ(50)));
      if (!magnitude.isReal()) {
        return false;
      }
      scale = engine.evalQuiet(F.Max(scale, magnitude));
    }
    IExpr value = engine.evalQuiet(F.N(F.Abs(c), F.ZZ(50)));
    return value.isReal() && !scale.isZero() && engine
        .evalQuiet(F.LessEqual(value, F.Times(scale, F.Power(F.C10, F.ZZ(-40))))).isTrue();
  }

  /**
   * The factor <code>(c*w^r)^p/(c^p*w^(r*p))</code> by which <code>base^p</code> differs from the
   * principal power of its leading term <code>c*w^r</code>, <code>w = x-x0</code>. It is
   * <code>1</code> on the right side of the point, and for a positive <code>c</code> with
   * <code>-1 &lt; r &lt;= 1</code>: <code>Sqrt(x^2)</code> is <code>x</code> only for
   * <code>x &gt; 0</code>, its series is written with <code>Sqrt(x^2)/x</code>. A known side (the
   * direction, or the sign of <code>w</code> from the assumptions) gives a constant.
   *
   * @param base the series of the base
   * @param direction <code>-1</code> for <code>w &gt; 0</code>, <code>1</code> for
   *        <code>w &lt; 0</code>, <code>0</code> if not known
   */
  private static IExpr branchPhase(ASTSeriesData base, IRational p, IExpr x, IExpr x0,
      int direction, EvalEngine engine) {
    if (p.isInteger()) {
      return F.C1;
    }
    int lead = actualMinExponent(base);
    if (!F.isPresent(lead)) {
      return F.C1;
    }
    IExpr c = base.coefficient(lead);
    if (!c.isFree(x)) {
      return F.C1;
    }
    if (direction > 0 && !p.denominator().isEven()) {
      // at -Infinity an odd root is the real one
      return F.C1;
    }
    IExpr w = x0.isZero() ? x : engine.evaluate(F.Subtract(x, x0));
    int side = sideOfPoint(w, direction);
    if (side > 0) {
      return F.C1;
    }
    IRational r = F.QQ(lead, base.puiseuxDenominator()).normalize();
    if (side == 0 && c.isPositiveResult() && r.isGT(F.CN1) && !r.isGT(F.C1)) {
      return F.C1;
    }
    if (side < 0) {
      w = F.CN1;
    }
    return engine.evaluate(F.Divide(F.Power(F.Times(c, F.Power(w, r)), p),
        F.Times(F.Power(c, p), F.Power(w, r.multiply(p)))));
  }

  /**
   * The side of the expansion point: <code>1</code> for <code>w &gt; 0</code>, <code>-1</code> for
   * <code>w &lt; 0</code>, <code>0</code> if unknown. It is given by the direction, else by the
   * sign of <code>w</code> from the assumptions.
   *
   * @param w <code>x-x0</code>
   * @param direction <code>-1</code> for <code>w &gt; 0</code>, <code>1</code> for
   *        <code>w &lt; 0</code>, <code>0</code> if not known
   */
  private static int sideOfPoint(IExpr w, int direction) {
    if (direction != 0) {
      return -direction;
    }
    return w.isPositiveResult() ? 1 : w.isNegativeResult() ? -1 : 0;
  }

  private static ASTSeriesData timesBranchPhase(ASTSeriesData series, IExpr phase,
      EvalEngine engine) {
    if (phase.isOne()) {
      return series;
    }
    ASTSeriesData result = series.copy();
    for (int i = series.minExponent(); i < series.truncateOrder(); i++) {
      IExpr coefficient = series.coefficient(i);
      if (!coefficient.isZero()) {
        result.setCoeff(i, engine.evaluate(F.Times(coefficient, phase)));
      }
    }
    return result;
  }

  /**
   * The series of the probed coefficients of <code>ps</code> from its lowest exponent (or
   * <code>startN</code> if no coefficient was set) up to <code>targetN</code>.
   */
  private static ASTSeriesData probedSeries(ASTSeriesData ps, int startN, int targetN) {
    int finalNMin = ps.coefficientMap.isEmpty() ? startN : ps.minExponent();
    ASTSeriesData result = new ASTSeriesData(ps.expansionVariable, ps.expansionPoint, finalNMin,
        targetN + ps.puiseuxDenominator, ps.puiseuxDenominator);
    for (int i = finalNMin; i <= targetN; i++) {
      result.setCoeff(i, ps.coefficient(i));
    }
    return result;
  }

  private static ASTSeriesData seriesCoefficient(final IExpr function, IExpr x, IExpr x0,
      final int n, final int denominator, VariablesSet varSet, EvalEngine engine) {
    int startN = Math.min(n, -10);
    int maxProbe = Math.max(n, 0) + 10;
    int targetN = n;
    ISymbol power = F.Dummy("$$$n");
    IExpr temp = SeriesFunctions.SeriesCoefficient.probe(function, x, x0, power, engine);

    if (temp.isPresent() && temp.isFree(S.SeriesCoefficient, true)) {
      boolean foundNonZero = false;
      ASTSeriesData ps = new ASTSeriesData(x, x0, startN, maxProbe + denominator, denominator);

      for (int i = startN; i <= Math.max(targetN, maxProbe); i++) {
        final IInteger index = F.ZZ(i);
        // a polynomial in y for the coefficient Binomial(y, i) of (1+x)^y
        IExpr coeff = engine.evalQuiet(F.subst(temp,
            y -> y == power ? index
                : y.isAST(S.Binomial, 3) && y.second() == power && !index.isNegative()
                    && !y.first().isNumber() && y.first().isFree(power, true)
                        ? factorialPowerProduct(F.Binomial(y.first(), index), engine)
                        : F.NIL));
        ps.setCoeff(i, coeff);
        if (!coeff.isZero()) {
          foundNonZero = true;
        }

        if (i >= targetN && (foundNonZero || i == maxProbe)) {
          targetN = i;
          break;
        }
      }

      if (!foundNonZero) {
        targetN = n;
      }

      return probedSeries(ps, startN, targetN);

    } else {
      boolean foundNonZero = false;
      boolean evaled = true;
      ASTSeriesData ps = new ASTSeriesData(x, x0, startN, maxProbe + denominator, denominator);

      for (int i = startN; i <= Math.max(targetN, maxProbe); i++) {
        temp = SeriesFunctions.SeriesCoefficient.probe(function, x, x0, F.ZZ(i), engine);

        if (temp.isPresent() && temp.isFree(S.SeriesCoefficient, true)) {
          ps.setCoeff(i, temp);
          if (!temp.isZero()) {
            foundNonZero = true;
          }

          if (i >= targetN && (foundNonZero || i == maxProbe)) {
            targetN = i;
            break;
          }
        } else {
          evaled = false;
          break;
        }
      }
      if (evaled) {
        if (!foundNonZero) {
          targetN = n;
        }
        return probedSeries(ps, startN, targetN);
      }
    }
    return null;
  }

  /**
   * <code>true</code> if <code>expr</code> has a power whose base vanishes or has a pole at the
   * point <code>x0</code> and whose exponent is free of <code>x</code> but no rational number, like
   * <code>x^m</code>, <code>x^Pi</code>, <code>Sin(x)^m</code> or <code>Cot(x)^m</code> at
   * <code>x0 = 0</code>, or <code>x^m</code> and <code>(1+x)^m</code> at an infinite point. Such a
   * power has no Laurent or Puiseux series in
   * <code>x-x0</code> (or <code>1/x</code>). The bodies of <code>Sum</code> and
   * <code>Product</code> are skipped: there an exponent like <code>k^2</code> takes the values of
   * the index.
   */
  public static boolean hasIrregularPower(IExpr expr, IExpr x, IExpr x0, EvalEngine engine) {
    if (!expr.isAST() || expr.isAST(S.Sum) || expr.isAST(S.Product)) {
      return false;
    }
    if (expr.isPower()) {
      IExpr exponent = expr.exponent();
      if (!exponent.isRational() && !exponent.isInexactNumber() && exponent.isFree(x)
          && isIrregularPower(expr, x, x0, engine)) {
        return true;
      }
    }
    IAST ast = (IAST) expr;
    for (int i = 1; i < ast.size(); i++) {
      if (hasIrregularPower(ast.get(i), x, x0, engine)) {
        return true;
      }
    }
    return false;
  }

  /**
   * <code>true</code> if <code>expr</code> is a power whose base vanishes or has a pole at the
   * point <code>x0</code> (also an infinite point), and whose exponent is free of
   * <code>x</code> but no rational number.
   *
   * @see #hasIrregularPower(IExpr, IExpr, IExpr, EvalEngine)
   */
  public static boolean isIrregularPower(IExpr expr, IExpr x, IExpr x0, EvalEngine engine) {
    if (!expr.isPower()) {
      return false;
    }
    IExpr exponent = expr.exponent();
    if (exponent.isRational() || exponent.isInexactNumber() || !exponent.isFree(x)) {
      return false;
    }
    IExpr base = expr.base();
    if (base.isFree(x)) {
      return false;
    }
    if (base.equals(x)) {
      return x0.isZero() || x0.isDirectedInfinity();
    }
    IExpr value = engine.evalQuiet(F.subst(base, x, x0));
    // ComplexInfinity is DirectedInfinity() without arguments
    if (value.isZero() || value.isDirectedInfinity()) {
      return true;
    }
    if (value.isIndeterminate() && !x0.isDirectedInfinity()) {
      // a removable singularity like (1-Cos(x))/x at 0: the leading term of the series decides
      for (int order = 2; order <= 8; order += 6) {
        ASTSeriesData series = seriesDataRecursive(base, x, x0, order, engine);
        if (series == null) {
          return false;
        }
        for (int j = series.minExponent(); j < series.truncateOrder(); j++) {
          if (!series.coefficient(j).isZero()) {
            return j != 0;
          }
        }
      }
    }
    return false;
  }

  @Nullable
  public static ASTSeriesData seriesDataRecursive(final IExpr function, IExpr x, IExpr x0,
      final int n, EvalEngine engine) {
    return seriesDataRecursive(function, x, x0, n, 0, engine);
  }

  @Nullable
  public static ASTSeriesData seriesDataRecursive(final IExpr function, IExpr x, IExpr x0,
      final int n, final int direction, EvalEngine engine) {
    final int denominator = 1;
    ASTSeriesData result = null;
    // the end of a product's series and its denominator, from timesSeriesDataRecursive
    final int[] productBound = {Config.INVALID_INT, 0};
    IExpr quotient = F.NIL;

    if (hasIrregularPower(function, x, x0, engine)) {
      // the coefficients would depend on the value of the exponent
      return null;
    }
    if (function.isFree(x) || function.equals(x)) {
      if (x0.isZero() || function.isFree(x)) {
        Map<IExpr, IExpr> coefficientMap = new HashMap<IExpr, IExpr>();
        result = polynomialSeries(function, x, x0, n, coefficientMap);
      } else {
        ASTSeriesData series = new ASTSeriesData(x, x0, 0, n + 1, 1);
        series.setCoeff(0, x0);
        series.setCoeff(1, F.C1);
        result = series;
      }
    } else if (function.isPlus()) {
      result = plusSeriesDataRecursive((IAST) function, x, x0, n, direction, engine);
      if (result == null && ((IAST) function)
          .exists(term -> hasEssentialFactor(term, x, x0, n, direction, engine))) {
        return null;
      }
    } else if (function.isTimes()) {
      final ASTSeriesData scaled =
          SeriesFunctions.exponentialIntegralProduct((IAST) function, x, x0, n, engine);
      if (scaled != null) {
        return scaled;
      }
      Optional<IExpr[]> numeratorDenominatorParts = AlgebraUtil.fractionalParts(function, false);
      if (numeratorDenominatorParts.isPresent()) {
        IExpr[] parts = numeratorDenominatorParts.get();
        boolean isExpansionNeeded = true;
        if (x0.isZero() && denominator == 1 && n >= 0
            && degreeBound(function, x) > 4L * n + 64) {
          // the expanded numerator and denominator would have a much higher degree than needed
          IRational[] coefficients =
              TruncatedPowerSeries.truncatedPowerSeries(function, x, n, engine);
          if (coefficients != null) {
            isExpansionNeeded = false;
            ASTSeriesData truncated = new ASTSeriesData(x, x0, 0, n + 1, 1);
            boolean nonZero = false;
            for (int i = 0; i <= n; i++) {
              if (!coefficients[i].isZero()) {
                truncated.setCoeff(i, coefficients[i]);
                nonZero = true;
              }
            }
            // a series which vanishes up to the order keeps the order of its leading term
            result = nonZero ? truncated : null;
          }
        }
        if (result == null && isExpansionNeeded && x0.isZero() && parts[0].isPolynomial(x)
            && parts[1].isPolynomial(x)) {
          IExpr sd = AlgebraUtil.polynomialTaylorSeries(parts, x, x0, n, denominator);
          if (sd.isPresent()) {
            result = (ASTSeriesData) sd;
          }
        }
      }
      if (result == null) {
        result = timesSeriesDataRecursive((IAST) function, x, x0, n, direction, engine,
            productBound);
        if (result == null && hasEssentialFactor(function, x, x0, n, direction, engine)) {
          // a factor like Exp(-1/x^2) has an essential singularity
          return null;
        }
      }
    } else if (function.isPower()) {
      result = powerSeriesDataRecursive(function, x, x0, n, direction, engine);
      if (result == null && hasEssentialFactor(function, x, x0, n, direction, engine)) {
        // the Taylor coefficients of a flat function like Exp(-1/x^2) are limits which don't
        // describe it in the complex plane
        return null;
      }
    } else if (function.isAST(S.Gamma, 2)) {
      IExpr arg = function.first();
      IExpr limit = engine.evalQuiet(F.subst(arg, x, x0));
      if (limit.isIndeterminate() || limit.isDirectedInfinity()) {
        limit = engine.evalQuiet(F.Limit(arg, F.Rule(x, x0)));
      }

      if (limit.isInteger() && (limit.isNegativeResult() || limit.isZero())) {
        int k = limit.toIntDefault();
        if (F.isPresent(k)) {
          int absK = Math.abs(k);

          IASTAppendable denom = F.TimesAlloc(absK + 1);
          for (int i = 0; i <= absK; i++) {
            denom.append(F.Plus(arg, F.ZZ(i)));
          }

          IExpr rewritten = engine.evaluate(F.Divide(F.Gamma(F.Plus(arg, F.ZZ(absK + 1))), denom));
          result = seriesDataRecursive(rewritten, x, x0, n, direction, engine);
        }
      }

      if (result == null && !arg.isFree(x) && !arg.equals(x)) {
        ASTSeriesData compSeries = compositionSeries((IAST) function, x, x0, n, direction, engine);
        if (compSeries != null) {
          result = compSeries;
        }
      }
    } else if (function.isLog() && function.first().equals(x) && x0.isZero() && n >= 0) {
      result = new ASTSeriesData(x, x0, F.list(function), 0, n + 1, 1);
    } else if (function.isLog() && x0.isZero() && n >= 0
        && (quotient = logarithmOfMonomial(function.first(), x, engine)).isPresent()) {
      // Log(2*Sqrt(x)) is the constant term Log(2)+Log(x)/2
      result = new ASTSeriesData(x, x0, F.list(quotient), 0, n + 1, 1);
    } else if (function.isAST(S.Sum, 3) && n >= 0) {
      // the terms vanish to an order growing with the index: only finitely many are needed
      result = IndexedSumSeries.sumSeries((IAST) function, x, x0, n, direction, engine);
      if (result == null && IndexedSumSeries.hasIndexedPower((IAST) function, x, n, direction,
          engine)) {
        // the series of the summand depends on the value of the index
        return null;
      }
    } else if (function.isAST(S.Product, 3) && n >= 0) {
      // the factors are 1 up to an order growing with the index: only finitely many are needed
      result = IndexedSumSeries.productSeries((IAST) function, x, x0, n, direction, engine);
      if (result == null && IndexedSumSeries.hasIndexedPower((IAST) function, x, n, direction,
          engine)) {
        // the series of the factor depends on the value of the index
        return null;
      }
    } else if (isFactorialPower(function) && !function.first().isFree(x)) {
      IExpr product = factorialPowerProduct((IAST) function, engine);
      if (product.isPresent()) {
        return seriesDataRecursive(product, x, x0, n, direction, engine);
      }
    } else if (function.isAST2() && (quotient =
        factorialPowerQuotient((IAST) function, x, x0, engine)).isPresent()) {
      return seriesDataRecursive(quotient, x, x0, n, direction, engine);
    } else if (function.isAST(S.QBinomial, 4) && function.first().isInteger()
        && !function.first().isNegative() && function.second().isInteger()
        && (quotient = engine.evalQuiet(F.FunctionExpand(function))).isFree(S.QBinomial, true)
        && (quotient.isFree(S.QPochhammer, true)
            || engine.evalQuiet(F.subst(function.getAt(3), x, x0)).isZero())) {
      // a polynomial in the third argument; the quotient of q-Pochhammer symbols, which stands for
      // a very large first argument, is 0/0 at other points than 0
      return seriesDataRecursive(quotient, x, x0, n, direction, engine);
    } else if ((quotient = qFactorialPolynomial(function, x, x0, engine)).isPresent()) {
      return seriesDataRecursive(quotient, x, x0, n, direction, engine);
    } else if (function.isAST(S.QPochhammer, 3) && n >= 0
        && (result = qPochhammerSeries((IAST) function, x, x0, n, direction, engine)) != null) {
      // the infinite product truncated where its factors are 1 up to the order n
    } else if (function.isAST(S.EllipticTheta, 4) && n >= 0
        && (result = ellipticThetaSeries((IAST) function, x, x0, n, direction, engine)) != null) {
      // the q-series truncated where its terms are beyond the order n
    } else if (function.isAST2() && n >= 0 && function.first().isInteger()
        && (result = specialFunctionSeries((IAST) function, x, x0, n, direction, engine)) != null) {
      // from the power series of the function: its derivatives at 0 are no closed forms
    } else if (n >= 0 && (result = logarithmicIntegralSeries((IAST) function, x, x0, n, direction,
        engine)) != null) {
      // the power series with the logarithm of the argument
    } else if (n >= 0 && (result = logarithmicSeriesAtOne((IAST) function, x, x0, n, direction,
        engine)) != null) {
      // the power series with the logarithm of the distance of the argument to 1
    } else if (n >= 0 && (result = nomeSeries((IAST) function, x, x0, n, direction,
        engine)) != null) {
      // the power series with rational coefficients
    } else if (function.isAST1() && n >= 0 && !function.first().isFree(x)
        && (result = arcTangentConstantSeries((IAST) function, x, x0, n, direction,
            engine)) != null) {
      // an inverse tangent whose argument vanishes or diverges at the point
    } else if (function.isAST1() && n >= 0 && !function.first().isFree(x)
        && (quotient = squareRootBranchForm((IAST) function, x, x0, n, engine)).isPresent()) {
      // expanded at a branch point where the function behaves like a square root
      return withoutHalfOrder(seriesDataRecursive(quotient, x, x0, n, direction, engine), n);
    } else if (function.isAST1() && n >= 0 && !function.first().isFree(x) && (result =
        logarithmicBranchSeries((IAST) function, x, x0, n, direction, engine)) != null) {
      // expanded at a logarithmic branch point of the argument
    } else if (function.isAST1() && !function.first().isFree(x) && !function.first().equals(x)) {
      IExpr head = function.head();
      if (head.isBuiltInSymbol()) {
        ASTSeriesData compSeries = compositionSeries((IAST) function, x, x0, n, direction, engine);
        if (compSeries != null) {
          result = compSeries;
        }
      }
    }

    if (result == null && denominator == 1 && n >= 0) {
      result = hypergeometricCompositionSeries(function, x, x0, n, direction, engine);
    }
    if (result == null) {
      result = simpleSeries(function, x, x0, n, denominator, direction, engine);
    }
    if (result == null) {
      result = poleQuotientSeries(function, x, x0, n, direction, engine);
    }
    if (result == null && x0.isZero() && n >= 0 && function.isAST()
        && function.head().isBuiltInSymbol()
        && ((IBuiltInSymbol) function.head()).hasNumericFunctionAttribute()) {
      result = monomialArgumentSeries((IAST) function, x, n, direction, engine);
    }

    if (result != null) {
      int pDen = result.puiseuxDenominator();
      int targetTruncate = n * pDen + result.truncationOffset();
      if (pDen > 1 && x0.isZero()) {
        if (F.isPresent(productBound[0]) && productBound[1] == pDen) {
          // a product ends where its power of x or the rest of its factors ends
          targetTruncate = productBound[0];
        } else if (function.isPlus()) {
          // the summands have their own ends already, and a sum ends at the first of them
          targetTruncate = result.truncateOrder();
        }
      }

      int actualMinExp = actualMinExponent(result);
      if (F.isPresent(actualMinExp)) {
        targetTruncate = Math.max(targetTruncate, actualMinExp + 1);
      }
      // no term beyond the order n is kept but the leading one
      for (int i = n * pDen + 1; i < targetTruncate && i < result.truncateOrder(); i++) {
        if (i != actualMinExp && !result.coefficient(i).isZero()) {
          targetTruncate = i;
          break;
        }
      }

      if (result.truncateOrder() > targetTruncate) {
        int pNMin = result.minExponent();
        int newNMin = Math.min(pNMin, targetTruncate);
        int capacity = targetTruncate - newNMin;
        IASTAppendable newList = F.ListAlloc(capacity < 0 ? 1 : capacity + 1);
        for (int i = newNMin; i < targetTruncate; i++) {
          newList.append(result.coefficient(i));
        }
        return new ASTSeriesData(result.expansionVariable(), result.expansionPoint(), newList,
            newNMin, targetTruncate, pDen);
      }
    }
    return result;
  }

  /**
   * <code>true</code> for a hyperbolic function whose argument has a logarithm of <code>x</code>.
   */
  public static boolean isHyperbolicOfLogarithm(IExpr f, IExpr x) {
    return f.isAST1()
        && (f.isAST(S.Sinh) || f.isAST(S.Cosh) || f.isAST(S.Tanh) || f.isAST(S.Coth)
            || f.isAST(S.Sech) || f.isAST(S.Csch))
        && !f.first().isFree(e -> e.isLog() && !e.isFree(x), true);
  }

  /**
   * <code>true</code> for <code>Binomial(u, m)</code>, <code>FactorialPower(u, m)</code> and
   * <code>FactorialPower(u, m, h)</code> with an integer <code>m</code>, which are polynomials in
   * <code>u</code> or their reciprocals.
   */
  public static boolean isFactorialPower(IExpr expr) {
    return (expr.isAST(S.Binomial, 3) || expr.isAST(S.FactorialPower, 3)
        || expr.isAST(S.FactorialPower, 4)) && expr.second().isInteger();
  }

  /**
   * The product <code>u*(u-h)*...*(u-(m-1)*h)</code> for <code>FactorialPower(u, m, h)</code> with
   * an integer <code>m &gt;= 0</code> and the default <code>h = 1</code>, divided by
   * <code>m!</code> for <code>Binomial(u, m)</code>. For <code>m &lt; 0</code> it is
   * <code>1/((u+h)*...*(u-m*h))</code>, and <code>0</code> for the binomial coefficient.
   *
   * @param function an expression with {@link #isFactorialPower(IExpr)}
   * @return {@link F#NIL} if the product has too many factors
   */
  public static @AllowNIL IExpr factorialPowerProduct(final IAST function, EvalEngine engine) {
    final int m = function.arg2().toIntDefault();
    if (F.isNotPresent(m) || Math.abs(m) > MAX_FACTORIAL_POWER) {
      return F.NIL;
    }
    final boolean isBinomial = function.isAST(S.Binomial);
    if (isBinomial && m < 0) {
      return F.C0;
    }
    final IExpr u = function.arg1();
    final IExpr step = function.argSize() == 3 ? function.arg3() : F.C1;
    final int factors = Math.abs(m);
    IASTAppendable product = F.TimesAlloc(factors + 1);
    for (int i = 0; i < factors; i++) {
      product.append(F.Plus(u, F.Times(F.ZZ(m < 0 ? i + 1 : -i), step)));
    }
    if (isBinomial) {
      product.append(F.Power(AbstractIntegerSym.factorial(m), F.CN1));
    }
    IExpr result = product.oneIdentity1();
    return engine.evaluate(m < 0 ? F.Power(result, F.CN1) : result);
  }

  /**
   * <code>Gamma(1+u)/Gamma(1+u-v)</code> for <code>FactorialPower(u, v)</code>, divided by
   * <code>Gamma(1+v)</code> for <code>Binomial(u, v)</code>, if <code>v</code> depends on
   * <code>x</code> and <code>1/Gamma(1+u-v)</code> vanishes at <code>x = x0</code>: the derivative
   * of the function is a product <code>0*ComplexInfinity</code> there.
   *
   * @return {@link F#NIL} for other functions or points
   */
  public static @AllowNIL IExpr factorialPowerQuotient(final IAST function, IExpr x, IExpr x0,
      EvalEngine engine) {
    final boolean isBinomial = function.isAST(S.Binomial, 3);
    if (!isBinomial && !function.isAST(S.FactorialPower, 3) || function.arg2().isFree(x)
        || !x0.isSpecialsFree()) {
      return F.NIL;
    }
    final IExpr u = engine.evaluate(F.Plus(F.C1, function.arg1()));
    final IExpr w = engine.evaluate(F.Subtract(u, function.arg2()));
    if (!isGammaPole(w, x, x0, engine) || isGammaPole(u, x, x0, engine)) {
      return F.NIL;
    }
    IExpr divisor = F.Gamma(w);
    if (isBinomial) {
      divisor = F.Times(divisor, F.Gamma(F.Plus(F.C1, function.arg2())));
    }
    return F.Divide(F.Gamma(u), divisor);
  }

  /** Test if <code>z</code> is <code>0</code> or a negative integer at <code>x = x0</code>. */
  private static boolean isGammaPole(IExpr z, IExpr x, IExpr x0, EvalEngine engine) {
    IExpr value = engine.evalQuiet(F.subst(z, x, x0));
    return value.isInteger() && !value.isPositive();
  }

  /**
   * <code>expr</code> with the functions <code>Binomial</code> and <code>FactorialPower</code> of
   * <code>x</code> as products of linear terms ({@link #factorialPowerProduct(IAST, EvalEngine)})
   * or quotients of <code>Gamma</code> functions
   * ({@link #factorialPowerQuotient(IAST, IExpr, IExpr, EvalEngine)}).
   */
  public static IExpr replaceFactorialPowers(IExpr expr, IExpr x, IExpr x0, EvalEngine engine) {
    return engine.evaluate(F.subst(expr, sub -> {
      if (isFactorialPower(sub)) {
        return sub.first().isFree(x, true) ? F.NIL : factorialPowerProduct((IAST) sub, engine);
      }
      return sub.isAST2() ? factorialPowerQuotient((IAST) sub, x, x0, engine) : F.NIL;
    }));
  }

  /**
   * The series of <code>Tan(u)</code> or another trigonometric or hyperbolic function at one of
   * its poles, as a quotient of the series of entire functions of <code>u</code>.
   *
   * @return <code>null</code> if the function is no such function or <code>u</code> is not at a
   *         pole at the expansion point
   */
  private static ASTSeriesData poleQuotientSeries(final IExpr function, IExpr x, IExpr x0,
      final int n, final int direction, EvalEngine engine) {
    if (!function.isAST1() || function.first().isFree(x)) {
      return null;
    }
    final IExpr u = function.first();
    final IExpr head = function.head();
    IExpr numerator = F.C1;
    final IExpr denominator;
    if (head == S.Tan) {
      numerator = F.Sin(u);
      denominator = F.Cos(u);
    } else if (head == S.Cot) {
      numerator = F.Cos(u);
      denominator = F.Sin(u);
    } else if (head == S.Sec) {
      denominator = F.Cos(u);
    } else if (head == S.Csc) {
      denominator = F.Sin(u);
    } else if (head == S.Tanh) {
      numerator = F.Sinh(u);
      denominator = F.Cosh(u);
    } else if (head == S.Coth) {
      numerator = F.Cosh(u);
      denominator = F.Sinh(u);
    } else if (head == S.Sech) {
      denominator = F.Cosh(u);
    } else if (head == S.Csch) {
      denominator = F.Sinh(u);
    } else {
      return null;
    }
    final IExpr point = engine.evalQuiet(F.subst(u, x, x0));
    if (!point.isSpecialsFree()
        || !engine.evalQuiet(F.unaryAST1(head, point)).isDirectedInfinity()) {
      return null;
    }
    // F.Power and F.Times aren't evaluated, which would write the quotient as the function again
    final IExpr reciprocal = F.Power(denominator, F.CN1);
    return seriesDataRecursive(numerator.isOne() ? reciprocal : F.Times(numerator, reciprocal), x,
        x0, n, direction, engine);
  }

  /**
   * <code>QFactorial(m, q)</code> for an integer <code>m >= 0</code> and <code>QGamma(m, q)</code>
   * for an integer <code>m >= 1</code> with <code>x</code> in <code>q</code> as a polynomial in
   * <code>q</code>, or as a quotient of q-Pochhammer symbols for a large <code>m</code> at
   * <code>q == 0</code>; the quotient is <code>0/0</code> at <code>q == 1</code>.
   *
   * @return {@link F#NIL} for another function
   */
  private static @AllowNIL IExpr qFactorialPolynomial(IExpr function, IExpr x, IExpr x0,
      EvalEngine engine) {
    final boolean isGamma = function.isAST(S.QGamma, 3);
    if (!isGamma && !function.isAST(S.QFactorial, 3) || !function.first().isInteger()
        || function.second().isFree(x)) {
      return F.NIL;
    }
    final IInteger m = isGamma ? ((IInteger) function.first()).dec() : (IInteger) function.first();
    if (m.isNegative()) {
      return F.NIL;
    }
    final IExpr q = function.second();
    final IExpr polynomial =
        engine.evalQuiet(F.FunctionExpand(F.binaryAST2(S.QFactorial, m, q)));
    return polynomial.isFree(S.QFactorial, true) && (polynomial.isFree(S.QPochhammer, true)
        || engine.evalQuiet(F.subst(q, x, x0)).isZero()) ? polynomial : F.NIL;
  }

  /**
   * The series of the infinite product <code>QPochhammer(a, q) == Product(1 - a*q^k, {k, 0, Infinity})</code>
   * where <code>q</code> vanishes at the expansion point: the factor <code>1 - a*q^k</code> is
   * <code>1 + O(x^(m+1))</code> once the order of <code>a*q^k</code> exceeds <code>m</code>, so
   * only the factors before it are multiplied. If <code>a</code> has a pole, the first factors have
   * poles too and all factors are expanded to the order <code>m = n</code> plus the sum of these
   * pole orders. Symbolic coefficients are factored.
   *
   * <p>
   * If <code>q</code> is free of <code>x</code> and <code>a</code> vanishes at the point, the
   * series is the composition with the power series in <code>a</code>, see
   * {@link #qPochhammerSumSeries(IExpr, IExpr, IExpr, IExpr, int, int, EvalEngine)}.
   *
   * @return <code>null</code> if <code>q</code> doesn't vanish at the point
   */
  private static ASTSeriesData qPochhammerSeries(final IAST function, IExpr x, IExpr x0,
      final int n, final int direction, EvalEngine engine) {
    final IExpr a = function.arg1();
    final IExpr q = function.arg2();
    if (q.isFree(x)) {
      return qPochhammerSumSeries(a, q, x, x0, n, direction, engine);
    }
    ASTSeriesData qSeries = seriesDataRecursive(q, x, x0, n, direction, engine);
    if (qSeries == null || qSeries.puiseuxDenominator() != 1) {
      return null;
    }
    int leadQ = actualMinExponent(qSeries);
    if (!F.isPresent(leadQ) || leadQ < 1) {
      return null;
    }
    ASTSeriesData aSeries = seriesDataRecursive(a, x, x0, n, direction, engine);
    if (aSeries == null || aSeries.puiseuxDenominator() != 1) {
      return null;
    }
    int leadA = actualMinExponent(aSeries);
    if (!F.isPresent(leadA)) {
      // a vanishes up to the order n
      leadA = n + 1;
    }
    // the orders of the poles of the factors 1 - a*q^k
    long poleOrders = 0;
    for (long order = leadA; order < 0; order += leadQ) {
      poleOrders -= order;
    }
    if (n + poleOrders > Integer.MAX_VALUE / 2) {
      return null;
    }
    final int m = (int) (n + poleOrders);
    ASTSeriesData result = null;
    for (int k = 0; leadA + (long) k * leadQ <= m; k++) {
      engine.checkTimeLimit();
      IExpr factor = engine.evaluate(F.Subtract(F.C1, F.Times(a, F.Power(q, F.ZZ(k)))));
      if (factor.isZero()) {
        // a*q^k == 1: the product vanishes
        return seriesDataRecursive(F.C0, x, x0, n, direction, engine);
      }
      ASTSeriesData factorSeries = seriesDataRecursive(factor, x, x0, m, direction, engine);
      if (factorSeries == null) {
        return null;
      }
      result = result == null ? factorSeries : result.timesPS(factorSeries);
    }
    if (result == null) {
      // every factor is 1 up to the order n
      return seriesDataRecursive(F.C1, x, x0, n, direction, engine);
    }
    return factorCoefficients(result, n, engine);
  }

  /**
   * The series of <code>QPochhammer(a, q)</code> where <code>q</code> is free of <code>x</code>
   * and <code>a</code> vanishes at the expansion point, by the power series
   * <code>QPochhammer(a, q) == Sum((-1)^k*q^(k*(k-1)/2)/QPochhammer(q, q, k)*a^k, {k, 0, Infinity})</code>
   * which holds for <code>|q| &lt; 1</code> and as a formal series in <code>q</code>.
   *
   * @return <code>null</code> if <code>a</code> doesn't vanish at the point or a number
   *         <code>q</code> isn't inside the unit circle
   */
  private static ASTSeriesData qPochhammerSumSeries(final IExpr a, final IExpr q, IExpr x,
      IExpr x0, final int n, final int direction, EvalEngine engine) {
    if (q.isNumericFunction(true) && !engine.evalQuiet(F.Less(F.Abs(q), F.C1)).isTrue()) {
      return null;
    }
    ASTSeriesData aSeries = seriesDataRecursive(a, x, x0, n, direction, engine);
    if (aSeries == null || aSeries.puiseuxDenominator() != 1) {
      return null;
    }
    int leadA = actualMinExponent(aSeries);
    if (!F.isPresent(leadA)) {
      // a vanishes up to the order n
      return seriesDataRecursive(F.C1, x, x0, n, direction, engine);
    }
    if (leadA < 1) {
      return null;
    }
    ASTSeriesData result = seriesDataRecursive(F.C1, x, x0, n, direction, engine);
    if (result == null) {
      return null;
    }
    ASTSeriesData aPower = null;
    IExpr c = F.C1;
    for (int k = 1; (long) k * leadA <= n; k++) {
      engine.checkTimeLimit();
      // c(k) == -q^(k-1)/(1-q^k)*c(k-1)
      c = engine.evaluate(F.Times(F.CN1, F.Power(q, F.ZZ(k - 1)),
          F.Power(F.Subtract(F.C1, F.Power(q, F.ZZ(k))), F.CN1), c));
      aPower = aPower == null ? aSeries : aPower.timesPS(aSeries);
      ASTSeriesData term = aPower.times(c);
      if (term == null) {
        // the coefficient has no series in x
        return null;
      }
      result = result.plusPS(term);
    }
    return factorCoefficients(result, n, engine);
  }

  /**
   * The series of <code>EllipticTheta(a, z, q)</code> where <code>z</code> is free of
   * <code>x</code> and the nome <code>q</code> vanishes at the expansion point, from the q-series
   * <ul>
   * <li><code>EllipticTheta(1, z, q) == 2*q^(1/4)*Sum((-1)^k*q^(k*(k+1))*Sin((2*k+1)*z), {k, 0, Infinity})</code></li>
   * <li><code>EllipticTheta(2, z, q) == 2*q^(1/4)*Sum(q^(k*(k+1))*Cos((2*k+1)*z), {k, 0, Infinity})</code></li>
   * <li><code>EllipticTheta(3, z, q) == 1 + 2*Sum(q^(k^2)*Cos(2*k*z), {k, 1, Infinity})</code></li>
   * <li><code>EllipticTheta(4, z, q) == 1 + 2*Sum((-1)^k*q^(k^2)*Cos(2*k*z), {k, 1, Infinity})</code></li>
   * </ul>
   * truncated after the last term whose order is at most <code>n</code>.
   *
   * @return <code>null</code> if <code>q</code> doesn't vanish at the point
   */
  private static ASTSeriesData ellipticThetaSeries(final IAST function, IExpr x, IExpr x0,
      final int n, final int direction, EvalEngine engine) {
    final int a = function.arg1().toIntDefault();
    final IExpr z = function.arg2();
    final IExpr q = function.arg3();
    if (a < 1 || a > 4 || !z.isFree(x) || q.isFree(x)) {
      return null;
    }
    ASTSeriesData qSeries = seriesDataRecursive(q, x, x0, n, direction, engine);
    if (qSeries == null) {
      return null;
    }
    // the order of q is leadQ/den, a term q^m is beyond the order n if leadQ*m > n*den
    final long den = qSeries.puiseuxDenominator();
    final long bound = n * den;
    int leadQ = actualMinExponent(qSeries);
    if (!F.isPresent(leadQ) || leadQ < 1) {
      return null;
    }
    final IASTAppendable sum = F.PlusAlloc(8);
    if (a >= 3) {
      sum.append(F.C1);
      for (long k = 1; leadQ * k * k <= bound; k++) {
        engine.checkTimeLimit();
        IExpr sign = a == 4 && (k & 1L) == 1L ? F.CN2 : F.C2;
        sum.append(F.Times(sign, F.Power(q, F.ZZ(k * k)), F.Cos(F.Times(F.ZZ(2 * k), z))));
      }
    } else {
      for (long k = 0; leadQ * k * (k + 1) <= bound; k++) {
        engine.checkTimeLimit();
        IExpr sign = a == 1 && (k & 1L) == 1L ? F.CN1 : F.C1;
        IExpr angle = F.Times(F.ZZ(2 * k + 1), z);
        sum.append(F.Times(sign, F.Power(q, F.ZZ(k * (k + 1))),
            a == 1 ? F.Sin(angle) : F.Cos(angle)));
      }
    }
    IExpr qSum = engine.evaluate(sum);
    if (a <= 2) {
      qSum = engine.evaluate(F.Times(F.C2, F.Power(q, F.C1D4), qSum));
    }
    return seriesDataRecursive(qSum, x, x0, n, direction, engine);
  }

  /** Factors the symbolic coefficients of <code>series</code> up to the order <code>n</code>. */
  private static ASTSeriesData factorCoefficients(ASTSeriesData series, final int n,
      EvalEngine engine) {
    for (int i = series.minExponent(); i <= n && i < series.truncateOrder(); i++) {
      IExpr coefficient = series.coefficient(i);
      if (!coefficient.isNumber()) {
        series.setCoeff(i, engine.evaluate(F.Factor(coefficient)));
      }
    }
    return series;
  }

  /**
   * The series of <code>ArcCot(u)</code>, <code>ArcTan(1/u)</code>, <code>ArcCoth(u)</code> and
   * <code>ArcTanh(1/u)</code> where <code>u</code> vanishes:
   * <code>ArcCot(u) == Pi/2*u*Sqrt(u^-2) - ArcTan(u)</code> and
   * <code>ArcCoth(u) == -Pi/2*u*Sqrt(-u^-2) + ArcTanh(u)</code>. The constant takes the sign of
   * the leading term <code>c*w^r</code> of <code>u</code>, <code>w = x-x0</code>: a constant for a
   * known side of the point or an even <code>r</code>, else <code>x*Sqrt(x^-2)</code> for
   * <code>ArcTan(1/x)</code>.
   *
   * @return <code>null</code> for another function, or if <code>u</code> doesn't vanish
   */
  private static ASTSeriesData arcTangentConstantSeries(final IAST function, IExpr x, IExpr x0,
      final int n, final int direction, EvalEngine engine) {
    final IExpr head = function.head();
    final boolean circular = head == S.ArcTan || head == S.ArcCot;
    if (!circular && head != S.ArcTanh && head != S.ArcCoth) {
      return null;
    }
    final IExpr u = head == S.ArcCot || head == S.ArcCoth ? function.arg1()
        : engine.evaluate(F.Power(function.arg1(), F.CN1));
    if (!engine.evalQuiet(F.subst(u, x, x0)).isZero()) {
      return null;
    }
    ASTSeriesData inner = seriesDataRecursive(u, x, x0, n, direction, engine);
    if (inner == null) {
      return null;
    }
    int lead = actualMinExponent(inner);
    if (!F.isPresent(lead) || lead <= 0) {
      return null;
    }
    IExpr c = inner.coefficient(lead);
    if (!c.isFree(x)) {
      return null;
    }
    IRational r = F.QQ(lead, inner.puiseuxDenominator()).normalize();
    IExpr w = x0.isZero() ? x : engine.evaluate(F.Subtract(x, x0));
    int side = sideOfPoint(w, direction);
    IExpr m = engine.evaluate(F.Times(c, F.Power(side != 0 ? F.ZZ(side) : w, r)));
    // u*Sqrt(u^-2) is 1 or -1 by the sign of Re(u), also for a complex u
    IExpr constant = circular ? F.Times(F.C1D2, S.Pi, m, F.Sqrt(F.Power(m, F.CN2)))
        : F.Times(F.CN1D2, S.Pi, m, F.Sqrt(F.Negate(F.Power(m, F.CN2))));
    final ASTSeriesData series = arcTangentOfVanishing(inner, circular, engine);
    series.setCoeff(0, engine.evaluate(constant));
    return series;
  }

  /**
   * The series of <code>Log(g)</code>, <code>ArcTanh(g)</code> and <code>ArcCoth(g)</code> at a
   * point where the argument of a logarithm vanishes: <code>g -&gt; 0</code> for <code>Log</code>,
   * <code>g -&gt; &plusmn;1</code> for the other two, which are rewritten to their logarithms. On a
   * known side of the point also of <code>Log(g)</code> where <code>g</code> is unbounded.
   *
   * <p>
   * With <code>g = c*w^r*(1+h)</code>, <code>w = x-x0</code> and <code>h -&gt; 0</code> the series
   * is <code>Log(c*w^r)+Log(1+h)</code>; the logarithm stays in the constant coefficient, and is
   * written as <code>Log(c)+r*Log(w)</code> where that holds on both sides of the point.
   *
   * @return <code>null</code> if the argument has no such branch point at <code>x0</code>
   */
  private static ASTSeriesData logarithmicBranchSeries(final IAST function, IExpr x, IExpr x0,
      final int n, final int direction, EvalEngine engine) {
    final boolean isLog = function.isLog();
    if (!isLog && !function.isAST(S.ArcTanh, 2) && !function.isAST(S.ArcCoth, 2)) {
      return null;
    }
    final IExpr g = function.arg1();
    IExpr g0 = engine.evalQuiet(F.subst(g, x, x0));
    final boolean unbounded = g0.isIndeterminate() || g0.isDirectedInfinity();
    if (unbounded && (!isLog || direction == 0 || x0.isDirectedInfinity())) {
      return null;
    }
    if (!isLog) {
      if (!g0.isOne() && !g0.isMinusOne()) {
        return null;
      }
      IExpr u = function.isAST(S.ArcTanh, 2) ? g : F.Power(g, F.CN1);
      IExpr logs = engine.evaluate(
          F.Times(F.C1D2, F.Subtract(F.Log(F.Plus(F.C1, u)), F.Log(F.Subtract(F.C1, u)))));
      ASTSeriesData series = seriesDataRecursive(logs, x, x0, n, direction, engine);
      if (series != null && series.minExponent() <= 0 && series.truncateOrder() > 0) {
        series.setCoeff(0, engine.evaluate(F.Expand(series.coefficient(0))));
      }
      return series;
    }
    if (!unbounded && !g0.isZero() || g.equals(x)) {
      return null;
    }

    // the leading term c*w^(lead/den) of the argument
    int order = n + 1;
    ASTSeriesData inner = seriesDataRecursive(g, x, x0, order, direction, engine);
    final int probeLimit = n + 12;
    while (inner != null && order < probeLimit && leadingIndex(inner) == Integer.MAX_VALUE) {
      order += 3;
      inner = seriesDataRecursive(g, x, x0, order, direction, engine);
    }
    if (inner == null) {
      return null;
    }
    int lead = leadingIndex(inner);
    if (lead == Integer.MAX_VALUE || (unbounded ? lead == 0 : lead <= 0)) {
      return null;
    }
    final int den = inner.puiseuxDenominator();
    // the factor 1+h loses lead/den orders of the argument
    order = n + Math.max(0, (lead + den - 1) / den);
    inner = seriesDataRecursive(g, x, x0, order, direction, engine);
    if (inner == null || leadingIndex(inner) != lead || inner.puiseuxDenominator() != den) {
      return null;
    }
    final IExpr c = inner.coefficient(lead);
    if (!c.isFree(x)) {
      return null;
    }
    if (unbounded && !c.isPositiveResult() && !isRealSeries(inner)) {
      // Log(c*(1+h)) with a negative c jumps by 2*Pi*I with the sign of the imaginary part of h
      return null;
    }
    final int truncate = inner.truncateOrder() - lead;
    // h(k), the coefficients of g/(c*w^(lead/den))-1
    final IExpr[] h = new IExpr[Math.max(truncate, 1)];
    for (int k = 1; k < truncate; k++) {
      final IExpr coefficient = inner.coefficient(k + lead);
      h[k] = coefficient.isZero() ? F.C0 : engine.evaluate(F.Expand(F.Divide(coefficient, c)));
    }
    final ASTSeriesData result = logarithmOfUnit(h, x, x0, truncate, den, engine);
    IExpr w = x0.isZero() ? x : engine.evaluate(F.Subtract(x, x0));
    IRational r = den == 1 ? F.ZZ(lead) : F.QQ(lead, den).normalize();
    int side = sideOfPoint(w, direction);
    // Log(c*w^r) is Log(c)+r*Log(w) on both sides of the point only for a positive c and
    // -1 < r <= 1: Log(x^2) is not 2*Log(x) and Log(1/x) is not -Log(x) for a negative x. On a
    // known side w^r is a positive number times 1 or (-1)^r.
    IExpr logOfLeadingTerm;
    if (side > 0 || (c.isPositiveResult() && r.isGT(F.CN1) && !r.isGT(F.C1))) {
      logOfLeadingTerm = engine.evaluate(F.Plus(F.Log(c), F.Times(r, F.Log(w))));
    } else if (side < 0) {
      logOfLeadingTerm = engine.evaluate(
          F.Plus(F.Log(F.Times(c, F.Power(F.CN1, r))), F.Times(r, F.Log(F.Negate(w)))));
    } else {
      logOfLeadingTerm = engine.evaluate(F.Log(F.Times(c, F.Power(w, r))));
    }
    result.setCoeff(0, engine.evaluate(F.Plus(result.coefficient(0), logOfLeadingTerm)));
    return result;
  }

  /**
   * The series of <code>-ArcTan(u)</code> or <code>ArcTanh(u)</code> for a series <code>u</code>
   * with positive exponents only. The derivative <code>u' == (1+u^2)*ArcTan(u)'</code> gives every
   * coefficient from those before it:
   * <code>k*a(k) == k*u(k) - Sum(j*a(j)*q(k-j), {j, 1, k-1})</code> with <code>q == u^2</code>, and
   * with the other sign of <code>q</code> for <code>ArcTanh</code>.
   *
   * @param circular <code>true</code> for <code>-ArcTan(u)</code>
   */
  private static ASTSeriesData arcTangentOfVanishing(ASTSeriesData u, boolean circular,
      EvalEngine engine) {
    final int truncate = u.truncateOrder();
    final ASTSeriesData series =
        new ASTSeriesData(u.expansionVariable, u.expansionPoint, 0, truncate, u.puiseuxDenominator);
    final IExpr[] square = new IExpr[Math.max(truncate, 1)];
    final IExpr[] arc = new IExpr[square.length];
    for (int k = 1; k < truncate; k++) {
      engine.checkTimeLimit();
      final IASTAppendable products = F.PlusAlloc(k);
      final IASTAppendable sum = F.PlusAlloc(k);
      sum.append(u.coefficient(k));
      for (int j = 1; j < k; j++) {
        if (!u.coefficient(j).isZero() && !u.coefficient(k - j).isZero()) {
          products.append(F.Times(u.coefficient(j), u.coefficient(k - j)));
        }
        if (!arc[j].isZero() && !square[k - j].isZero()) {
          sum.append(F.Times(F.QQ(circular ? -j : j, k), arc[j], square[k - j]));
        }
      }
      square[k] = products.isEmpty() ? F.C0 : engine.evaluate(F.Expand(products));
      arc[k] = engine.evaluate(F.Expand(sum));
      if (!arc[k].isZero()) {
        series.setCoeff(k, circular ? engine.evaluate(F.Expand(F.Negate(arc[k]))) : arc[k]);
      }
    }
    return series;
  }

  /**
   * The series of <code>Log(1+h)</code> for <code>h = h(1)*w+h(2)*w^2+...</code>. The derivative
   * <code>h' == (1+h)*Log(1+h)'</code> gives every coefficient from those before it:
   * <code>k*l(k) == k*h(k) - Sum(j*l(j)*h(k-j), {j, 1, k-1})</code>.
   */
  private static ASTSeriesData logarithmOfUnit(IExpr[] h, IExpr x, IExpr x0, int truncate, int den,
      EvalEngine engine) {
    final ASTSeriesData series = new ASTSeriesData(x, x0, 0, truncate, den);
    final IExpr[] log = new IExpr[h.length];
    for (int k = 1; k < truncate; k++) {
      engine.checkTimeLimit();
      final IASTAppendable sum = F.PlusAlloc(k);
      sum.append(h[k]);
      for (int j = 1; j < k; j++) {
        if (!log[j].isZero() && !h[k - j].isZero()) {
          sum.append(F.Times(F.QQ(-j, k), log[j], h[k - j]));
        }
      }
      log[k] = engine.evaluate(F.Expand(sum));
      if (!log[k].isZero()) {
        series.setCoeff(k, log[k]);
      }
    }
    return series;
  }

  /** Whether all coefficients of the series are real numbers. */
  private static boolean isRealSeries(ASTSeriesData series) {
    for (int i = series.minExponent(); i < series.truncateOrder(); i++) {
      if (!series.coefficient(i).isRealResult()) {
        return false;
      }
    }
    return true;
  }

  /**
   * The series at <code>0</code> of <code>StruveH(m, x)</code> for an integer
   * <code>m &gt;= 0</code>, and of <code>ExpIntegralE(m, x)</code> for an integer
   * <code>m &gt;= 1</code>:
   *
   * <pre>
   * StruveH(m, x) == Sum((-1)^k*(x/2)^(2*k+m+1)/(Gamma(k+3/2)*Gamma(k+m+3/2)), {k,0,Infinity})
   * ExpIntegralE(m, x) == (-x)^(m-1)/(m-1)!*(PolyGamma(0,m)-Log(x))
   *                       - Sum((-x)^k/(k!*(1-m+k)), {k,0,Infinity}, k != m-1)
   * </pre>
   *
   * @return <code>null</code> for another function
   */
  private static ASTSeriesData specialFunctionSeries(IAST function, IExpr x, IExpr x0, int n,
      int direction, EvalEngine engine) {
    final IExpr argument = function.second();
    if (argument.equals(x)) {
      return x0.isZero() ? specialFunctionSeriesAtZero(function, x, n, engine) : null;
    }
    if (argument.isFree(x) || !engine.evalQuiet(F.subst(argument, x, x0)).isZero()) {
      return null;
    }
    ASTSeriesData inner = seriesDataRecursive(argument, x, x0, n, direction, engine);
    if (inner == null || inner.minExponent() <= 0 && !inner.coefficient(0).isZero()) {
      return null;
    }
    final int m = function.first().toIntDefault();
    if (function.isAST(S.KelvinKer, 3) || function.isAST(S.KelvinKei, 3)) {
      // the terms of the series in g with the logarithm of g
      final int terms = m < 0 ? -1 : powersUpToOrder(inner, n);
      if (terms < 0) {
        return null;
      }
      ISymbol y = F.Dummy("y");
      ASTSeriesData outer = specialFunctionSeriesAtZero(function.setAtCopy(2, y), y,
          Math.max(terms, 0), engine);
      if (outer == null) {
        return null;
      }
      return seriesDataRecursive(engine.evaluate(F.subst(outer.normal(false), y, argument)), x, x0,
          n, direction, engine);
    }
    if (function.isAST(S.ExpIntegralE, 3) && m >= 1 && m < 1000) {
      // ExpIntegralE(m, g(x)) with g -> 0: the terms of the power series in g, of which the one
      // of the order m-1 has the logarithm of g.
      final int terms = powersUpToOrder(inner, n);
      if (terms < 0) {
        return null;
      }
      IASTAppendable sum = F.PlusAlloc(terms + 2);
      for (int k = 0; k <= terms; k++) {
        IExpr power = F.Power(argument, F.ZZ(k));
        if (k == m - 1) {
          sum.append(F.Times(F.Power(F.CN1, F.ZZ(k)), F.Power(F.Factorial(F.ZZ(k)), F.CN1), power,
              F.Subtract(F.PolyGamma(F.C0, F.ZZ(m)), F.Log(argument))));
        } else {
          sum.append(F.Times(F.Power(F.CN1, F.ZZ(k + 1)),
              F.Power(F.Times(F.Factorial(F.ZZ(k)), F.ZZ(1 - m + k)), F.CN1), power));
        }
      }
      return seriesDataRecursive(engine.evaluate(sum), x, x0, n, direction, engine);
    }
    if (!function.isAST(S.StruveH, 3) && !function.isAST(S.BesselJ, 3)
        && !function.isAST(S.BesselI, 3)) {
      return null;
    }
    // StruveH(m, g(x)), BesselJ(m, g(x)), BesselI(m, g(x)) with g -> 0: the power series with the
    // series of g in it
    ISymbol y = F.Dummy("y");
    ASTSeriesData outer = specialFunctionSeriesAtZero(function.setAtCopy(2, y), y,
        Math.max(n, 1) * inner.puiseuxDenominator(), engine);
    return outer == null ? null : outer.compose(inner);
  }

  /**
   * The series of <code>CosIntegral(g)</code>, <code>CoshIntegral(g)</code>,
   * <code>ExpIntegralEi(g)</code>, <code>Gamma(-m, g)</code>, <code>BesselY(m, g)</code> and
   * <code>BesselK(m, g)</code> at a point where <code>g</code> vanishes, and of <code>LogIntegral(g)</code> where <code>g</code> is
   * <code>1</code>. They have a logarithm of the argument:
   *
   * <pre>
   * CosIntegral(x) == EulerGamma + Log(x) + Sum((-1)^k*x^(2*k)/(2*k*(2*k)!), {k,1,Infinity})
   * Gamma(-m, x) == x^(-m)*ExpIntegralE(m+1, x)
   * LogIntegral(x) == ExpIntegralEi(Log(x))
   * </pre>
   *
   * @return <code>null</code> for another function or another point
   */
  private static ASTSeriesData logarithmicIntegralSeries(IAST function, IExpr x, IExpr x0, int n,
      int direction, EvalEngine engine) {
    final boolean cos = function.isAST(S.CosIntegral, 2);
    final boolean cosh = function.isAST(S.CoshIntegral, 2);
    final boolean li = function.isAST(S.LogIntegral, 2);
    final boolean ei = li || function.isAST(S.ExpIntegralEi, 2);
    final int m = function.isAST2() ? function.first().toIntDefault() : Config.INVALID_INT;
    final boolean gamma = function.isAST(S.Gamma, 3) && m <= 0 && m > -1000 && F.isPresent(m);
    final boolean besselY = function.isAST(S.BesselY, 3) && m < 1000 && m > -1000;
    final boolean besselK = function.isAST(S.BesselK, 3) && m < 1000 && m > -1000;
    if (!cos && !cosh && !ei && !gamma && !besselY && !besselK) {
      return null;
    }
    final IExpr g = li ? engine.evaluate(F.Log(function.arg1())) : function.last();
    if (g.isFree(x) || !engine.evalQuiet(F.subst(g, x, x0)).isZero()) {
      return null;
    }
    final ASTSeriesData inner = seriesDataRecursive(g, x, x0, n + 1, direction, engine);
    final int terms = inner == null ? -1 : powersUpToOrder(inner, n);
    if (terms < 0) {
      return null;
    }
    final int lead = leadingIndex(inner);
    if (gamma) {
      return togetherLogarithmicCoefficients(
          seriesDataRecursive(F.Times(F.Power(g, F.ZZ(m)), F.ExpIntegralE(F.ZZ(1 - m), g)), x, x0,
              n, direction, engine),
          engine);
    }
    final IASTAppendable sum = F.PlusAlloc(terms + 4);
    if (besselY || besselK) {
      if (besselK) {
        besselKTerms(Math.abs(m), g, terms, sum);
      } else {
        besselYTerms(m, g, terms, sum);
      }
      return togetherLogarithmicCoefficients(
          seriesDataRecursive(engine.evaluate(sum), x, x0, n, direction, engine), engine);
    }
    sum.append(F.Log(g));
    for (int k = ei ? 1 : 2; k <= terms; k += ei ? 1 : 2) {
      final IExpr term =
          F.Times(F.fraction(java.math.BigInteger.ONE, F.ZZ(k).factorial().multiply(k)
              .toBigNumerator()), F.Power(g, F.ZZ(k)));
      sum.append(cos && (k & 2) != 0 ? F.Negate(term) : term);
    }
    final ASTSeriesData result =
        seriesDataRecursive(engine.evaluate(sum), x, x0, n, direction, engine);
    if (result == null) {
      return null;
    }
    IExpr constant = S.EulerGamma;
    if (ei) {
      // the value on the negative axis is the mean of the two sides of the branch cut
      final IExpr w = x0.isZero() ? x : F.Subtract(x, x0);
      final IExpr leadingTerm = engine.evaluate(
          F.Times(inner.coefficient(lead), F.Power(w, F.QQ(lead, inner.puiseuxDenominator()))));
      if (lead >= inner.puiseuxDenominator() || !inner.coefficient(lead).isPositiveResult()) {
        constant = F.Plus(constant, F.Times(F.CNI, S.Pi,
            F.Floor(F.Divide(F.Plus(S.Pi, F.Arg(leadingTerm)), F.Times(F.C2, S.Pi)))));
      } // else a root like x^(1/3) is never on the branch cut
      if (direction != 0) {
        final IExpr side = engine
            .evaluate(F.Greater(F.subst(leadingTerm, x, F.Plus(x0, F.ZZ(-direction))), F.C0));
        if (side.isTrue()) {
          constant = S.EulerGamma;
        }
      }
    }
    result.setCoeff(0, engine.evaluate(F.Plus(constant, result.coefficient(0))));
    return result;
  }

  /**
   * The series of <code>PolyLog(s, g)</code> for an integer <code>s &gt;= 2</code>, of
   * <code>EllipticK(g)</code> and of <code>EllipticE(g)</code> at a point where <code>g</code> is
   * <code>1</code>. They have the logarithm of <code>1-g</code>:
   *
   * <pre>
   * PolyLog(s, E^u) == u^(s-1)/(s-1)!*(HarmonicNumber(s-1)-Log(-u))
   *                    + Sum(Zeta(s-k)*u^k/k!, {k,0,Infinity}, k != s-1)
   * EllipticK(1-u) == Sum((Pochhammer(1/2,k)/k!)^2*u^k*(d(k)-Log(u)/2), {k,0,Infinity})
   * EllipticE(1-u) == 1 + Sum(Pochhammer(1/2,k)*Pochhammer(3/2,k)/(2*k!*(k+1)!)*u^(k+1)
   *                           *(d(k)-1/((2*k+1)*(2*k+2))-Log(u)/2), {k,0,Infinity})
   * d(k) == PolyGamma(0,1+k)-PolyGamma(0,1/2+k)
   * </pre>
   *
   * @return <code>null</code> for another function or another point
   */
  private static ASTSeriesData logarithmicSeriesAtOne(IAST function, IExpr x, IExpr x0, int n,
      int direction, EvalEngine engine) {
    final int s = function.isAST(S.PolyLog, 3) ? function.first().toIntDefault() : 0;
    final boolean polyLog = s >= 2 && s < 1000;
    final boolean k = function.isAST(S.EllipticK, 2);
    if (!polyLog && !k && !function.isAST(S.EllipticE, 2)) {
      return null;
    }
    final IExpr g = function.last();
    if (g.isFree(x) || !engine.evalQuiet(F.subst(g, x, x0)).isOne()) {
      return null;
    }
    final IExpr distance = engine.evaluate(F.Subtract(F.C1, g));
    final IExpr u = polyLog ? F.Log(g) : distance;
    final ASTSeriesData inner = seriesDataRecursive(u, x, x0, n + 1, direction, engine);
    final int terms = inner == null ? -1 : powersUpToOrder(inner, n);
    if (terms < 0) {
      return null;
    }
    final IASTAppendable sum = F.PlusAlloc(terms + 2);
    if (polyLog) {
      for (int i = 0; i <= terms; i++) {
        final IExpr factor = F.Times(F.Power(F.Factorial(F.ZZ(i)), F.CN1), F.Power(u, F.ZZ(i)));
        // Log(-u) with the branch of Log(1-g): -u/(1-g) is 1 at the point
        sum.append(F.Times(factor, i == s - 1
            ? F.Subtract(F.HarmonicNumber(F.ZZ(i)),
                F.Plus(F.Log(distance), F.Log(F.Divide(F.Negate(u), distance))))
            : F.Zeta(F.ZZ(s - i))));
      }
    } else {
      final IExpr halfLog = F.Times(F.CN1D2, F.Log(distance));
      if (!k) {
        sum.append(F.C1);
      }
      // d(0) == 2*Log(2), d(i+1) == d(i) - 1/((i+1)*(2*i+1))
      IRational rational = F.C0;
      IRational factor = k ? F.C1 : F.C1D2;
      for (int i = 0; i <= (k ? terms : terms - 1); i++) {
        final IRational d =
            k ? rational : rational.subtract(F.QQ(1, (2L * i + 1) * (2L * i + 2)));
        sum.append(F.Times(factor, F.Power(distance, F.ZZ(k ? i : i + 1)),
            F.Plus(F.Times(F.C2, F.Log(F.C2)), d, halfLog)));
        rational = rational.subtract(F.QQ(1, (i + 1L) * (2L * i + 1)));
        factor = factor.multiply(k ? F.QQ((2L * i + 1) * (2L * i + 1), 4L * (i + 1) * (i + 1))
            : F.QQ((2L * i + 1) * (2L * i + 3), 4L * (i + 1) * (i + 2)));
      }
    }
    return togetherLogarithmicCoefficients(
        seriesDataRecursive(engine.evaluate(sum), x, x0, n, direction, engine), engine);
  }

  /**
   * The series of <code>EllipticNomeQ(g)</code> and <code>InverseEllipticNomeQ(g)</code> at a point
   * where <code>g</code> vanishes. With <code>c(k) == (Pochhammer(1/2,k)/k!)^2</code> and
   * <code>r(k) == Sum(1/((j+1)*(2*j+1)), {j,0,k-1})</code>:
   *
   * <pre>
   * EllipticNomeQ(m) == m/16*E^(2*Sum(c(k)*r(k)*m^k, {k,0,Infinity})/Sum(c(k)*m^k, {k,0,Infinity}))
   * InverseEllipticNomeQ(q) == 16*q*Product((1+q^(2*k))/(1+q^(2*k-1)), {k,1,Infinity})^8
   * </pre>
   *
   * @return <code>null</code> for another function or another point
   */
  private static ASTSeriesData nomeSeries(IAST function, IExpr x, IExpr x0, int n, int direction,
      EvalEngine engine) {
    final boolean nome = function.isAST(S.EllipticNomeQ, 2);
    if (!nome && !function.isAST(S.InverseEllipticNomeQ, 2)) {
      return null;
    }
    final IExpr g = function.first();
    if (g.isFree(x) || !engine.evalQuiet(F.subst(g, x, x0)).isZero()) {
      return null;
    }
    final ASTSeriesData inner = seriesDataRecursive(g, x, x0, n, direction, engine);
    final int terms = inner == null ? -1 : powersUpToOrder(inner, n);
    if (terms < 0) {
      return null;
    }
    final IRational[] coefficients =
        nome ? nomeCoefficients(terms, engine) : inverseNomeCoefficients(terms, engine);
    final IASTAppendable sum = F.PlusAlloc(terms);
    for (int k = 1; k <= terms; k++) {
      engine.checkTimeLimit();
      sum.append(F.Times(coefficients[k], F.Power(g, F.ZZ(k))));
    }
    return seriesDataRecursive(engine.evaluate(sum), x, x0, n, direction, engine);
  }

  /** The coefficients of <code>m^0,...,m^n</code> of <code>EllipticNomeQ(m)</code>. */
  private static IRational[] nomeCoefficients(int n, EvalEngine engine) {
    // l == 2*Sum(c(k)*r(k)*m^k)/Sum(c(k)*m^k) by the division of the series
    final IRational[] c = new IRational[n + 1];
    final IRational[] l = new IRational[n + 1];
    IRational r = F.C0;
    for (int k = 0; k <= n; k++) {
      engine.checkTimeLimit();
      c[k] = k == 0 ? F.C1
          : c[k - 1].multiply(F.QQ((2L * k - 1) * (2L * k - 1), 4L * k * k));
      IRational sum = c[k].multiply(r).multiply(F.C2);
      for (int j = 0; j < k; j++) {
        sum = sum.subtract(l[j].multiply(c[k - j]));
      }
      l[k] = sum;
      r = r.add(F.QQ(1, (k + 1L) * (2L * k + 1)));
    }
    // e == E^l: k*e(k) == Sum(j*l(j)*e(k-j), {j,1,k})
    final IRational[] e = new IRational[n + 1];
    final IRational[] result = new IRational[n + 1];
    result[0] = F.C0;
    for (int k = 0; k < n; k++) {
      engine.checkTimeLimit();
      IRational sum = k == 0 ? F.C1 : F.C0;
      for (int j = 1; j <= k; j++) {
        sum = sum.add(l[j].multiply(F.QQ(j, k)).multiply(e[k - j]));
      }
      e[k] = sum;
      result[k + 1] = sum.multiply(F.QQ(1, 16));
    }
    return result;
  }

  /** The coefficients of <code>q^0,...,q^n</code> of <code>InverseEllipticNomeQ(q)</code>. */
  private static IRational[] inverseNomeCoefficients(int n, EvalEngine engine) {
    final BigInteger[] p = new BigInteger[n + 1];
    java.util.Arrays.fill(p, BigInteger.ZERO);
    p[0] = BigInteger.ONE;
    for (int k = 1; k <= n; k++) {
      engine.checkTimeLimit();
      for (int i = 0; i < 8; i++) {
        if (k % 2 == 0) {
          for (int j = n; j >= k; j--) {
            p[j] = p[j].add(p[j - k]);
          }
        } else {
          for (int j = k; j <= n; j++) {
            p[j] = p[j].subtract(p[j - k]);
          }
        }
      }
    }
    final IRational[] result = new IRational[n + 1];
    result[0] = F.C0;
    for (int k = 1; k <= n; k++) {
      result[k] = F.ZZ(p[k - 1].shiftLeft(4));
    }
    return result;
  }

  /** Write the coefficients with a logarithm over a common denominator. */
  private static ASTSeriesData togetherLogarithmicCoefficients(ASTSeriesData series,
      EvalEngine engine) {
    if (series != null) {
      for (int i = series.minExponent(); i < series.truncateOrder(); i++) {
        final IExpr c = series.coefficient(i);
        if (!c.isFree(S.Log, true)) {
          series.setCoeff(i, engine.evaluate(F.Together(F.Expand(c))));
        }
      }
    }
    return series;
  }

  /**
   * <code>Log(c*x^r)</code> with a root of <code>x</code> as <code>Log(c)+r*Log(x)</code>, which
   * holds in the complex plane for a positive <code>c</code> and <code>-1 &lt; r &lt; 1</code>.
   *
   * @return {@link F#NIL} for any other argument
   */
  private static @AllowNIL IExpr logarithmOfMonomial(IExpr arg, IExpr x, EvalEngine engine) {
    IExpr c = F.C1;
    IExpr power = arg;
    if (arg.isTimes()) {
      final IAST factors = (IAST) arg;
      final int position = factors.indexOf(factor -> !factor.isFree(x));
      if (position <= 0) {
        return F.NIL;
      }
      power = factors.get(position);
      c = factors.removeAtCopy(position).oneIdentity1();
    }
    final IExpr r = power.isPower() && power.base().equals(x) ? power.exponent() : F.NIL;
    if (!r.isFraction() || r.greater(F.C1).isTrue() || !r.greater(F.CN1).isTrue() || !c.isFree(x)
        || !(c.isOne() || c.isPositiveResult())) {
      return F.NIL;
    }
    return engine.evaluate(F.Plus(F.Log(c), F.Times(r, F.Log(x))));
  }

  /**
   * Append the terms of <code>BesselY(m, g)</code> up to the power <code>g^n</code> (DLMF 10.8.1).
   */
  private static void besselYTerms(int m, IExpr g, int n, IASTAppendable sum) {
    final int order = Math.abs(m);
    final IExpr sign = m < 0 && (order & 1) == 1 ? F.CN1 : F.C1;
    final IExpr half = F.Times(F.C1D2, g);
    for (int k = 0; k < order && 2 * k - order <= n; k++) {
      sum.append(F.Times(F.CN1, sign, F.Power(S.Pi, F.CN1), F.Factorial(F.ZZ(order - k - 1)),
          F.Power(F.Factorial(F.ZZ(k)), F.CN1), F.Power(half, F.ZZ(2 * k - order))));
    }
    for (int k = 0; 2 * k + order <= n; k++) {
      sum.append(F.Times((k & 1) == 0 ? sign : F.Negate(sign), F.Power(S.Pi, F.CN1),
          F.Power(F.Times(F.Factorial(F.ZZ(k)), F.Factorial(F.ZZ(k + order))), F.CN1),
          F.Power(half, F.ZZ(2 * k + order)),
          F.Subtract(F.Times(F.C2, F.Subtract(F.Log(g), F.Log(F.C2))),
              F.Plus(F.PolyGamma(F.C0, F.ZZ(k + 1)), F.PolyGamma(F.C0, F.ZZ(k + order + 1))))));
    }
  }

  /**
   * Append the terms of <code>BesselK(m, g)</code> for <code>m &gt;= 0</code> up to the power
   * <code>g^n</code> (DLMF 10.31.1).
   */
  private static void besselKTerms(int m, IExpr g, int n, IASTAppendable sum) {
    final IExpr half = F.Times(F.C1D2, g);
    for (int k = 0; k < m && 2 * k - m <= n; k++) {
      sum.append(F.Times((k & 1) == 0 ? F.C1D2 : F.CN1D2, F.Factorial(F.ZZ(m - k - 1)),
          F.Power(F.Factorial(F.ZZ(k)), F.CN1), F.Power(half, F.ZZ(2 * k - m))));
    }
    for (int k = 0; 2 * k + m <= n; k++) {
      sum.append(F.Times((m & 1) == 0 ? F.C1D2 : F.CN1D2,
          F.Power(F.Times(F.Factorial(F.ZZ(k)), F.Factorial(F.ZZ(k + m))), F.CN1),
          F.Power(half, F.ZZ(2 * k + m)),
          F.Subtract(
              F.Plus(F.PolyGamma(F.C0, F.ZZ(k + 1)), F.PolyGamma(F.C0, F.ZZ(k + m + 1))),
              F.Times(F.C2, F.Subtract(F.Log(g), F.Log(F.C2))))));
    }
  }

  private static ASTSeriesData specialFunctionSeriesAtZero(IAST function, IExpr x, int n,
      EvalEngine engine) {
    final int m = function.first().toIntDefault();
    if (function.isAST(S.StruveH, 3) && m >= 0 && m < 1000) {
      ASTSeriesData series = new ASTSeriesData(x, F.C0, 0, n + 1, 1);
      for (int k = 0; 2 * k + m + 1 <= n; k++) {
        final int power = 2 * k + m + 1;
        IExpr coefficient = F.Times(F.Power(F.CN1, F.ZZ(k)), F.Power(F.C2, F.ZZ(-power)),
            F.Power(F.Times(F.Gamma(F.QQ(2 * k + 3, 2)), F.Gamma(F.QQ(2 * (k + m) + 3, 2))),
                F.CN1));
        series.setCoeff(power, engine.evaluate(coefficient));
      }
      return series;
    }
    final boolean besselJ = function.isAST(S.BesselJ, 3);
    if ((besselJ || function.isAST(S.BesselI, 3)) && m > -1000 && m < 1000) {
      // BesselJ(m, x) == Sum((-1)^k*(x/2)^(2*k+m)/(k!*(k+m)!), {k,0,Infinity}) and BesselI(m, x)
      // the same without (-1)^k; BesselJ(-m, x) == (-1)^m*BesselJ(m, x), BesselI(-m, x) ==
      // BesselI(m, x)
      final int order = Math.abs(m);
      final boolean negate = besselJ && m < 0 && (order & 1) == 1;
      ASTSeriesData series = new ASTSeriesData(x, F.C0, 0, n + 1, 1);
      for (int k = 0; 2 * k + order <= n; k++) {
        final int power = 2 * k + order;
        IExpr coefficient = F.Times(F.Power(F.C2, F.ZZ(-power)),
            F.Power(F.Times(F.Factorial(F.ZZ(k)), F.Factorial(F.ZZ(k + order))), F.CN1));
        if (besselJ && (k & 1) == 1) {
          coefficient = F.Negate(coefficient);
        }
        if (negate) {
          coefficient = F.Negate(coefficient);
        }
        series.setCoeff(power, engine.evaluate(coefficient));
      }
      return series;
    }
    if (function.isAST(S.ExpIntegralE, 3) && m >= 1 && m < 1000) {
      ASTSeriesData series = new ASTSeriesData(x, F.C0, 0, n + 1, 1);
      for (int k = 0; k <= n; k++) {
        IExpr coefficient;
        if (k == m - 1) {
          coefficient = F.Times(F.Power(F.CN1, F.ZZ(k)), F.Power(F.Factorial(F.ZZ(k)), F.CN1),
              F.Subtract(F.PolyGamma(F.C0, F.ZZ(m)), F.Log(x)));
        } else {
          coefficient = F.Times(F.Power(F.CN1, F.ZZ(k + 1)),
              F.Power(F.Times(F.Factorial(F.ZZ(k)), F.ZZ(1 - m + k)), F.CN1));
        }
        series.setCoeff(k, engine.evaluate(coefficient));
      }
      return series;
    }
    final boolean ker = function.isAST(S.KelvinKer, 3);
    if ((ker || function.isAST(S.KelvinKei, 3)) && m >= 0 && m < 1000) {
      return kelvinKSeriesAtZero(ker, m, x, n, engine);
    }
    return null;
  }

  /**
   * The series at <code>0</code> of <code>KelvinKer(m, x)</code> and <code>KelvinKei(m, x)</code>
   * for an integer <code>m &gt;= 0</code>, with <code>u = x/2</code>,
   * <code>a(k) = (3*m+2*k)*Pi/4</code> and <code>f = Cos</code> for <code>KelvinKer</code>,
   * <code>f = -Sin</code> for <code>KelvinKei</code>:
   *
   * <pre>
   * 1/2*Sum((m-k-1)!/k!*f(a(k))*u^(2*k-m), {k,0,m-1})
   *   + Sum(((PolyGamma(0,k+1)+PolyGamma(0,m+k+1))/2-Log(u))*g(a(k))*u^(2*k+m)/(k!*(m+k)!), {k,0,Infinity})
   *   + Pi/4*Sum(h(a(k))*u^(2*k+m)/(k!*(m+k)!), {k,0,Infinity})
   * </pre>
   *
   * where <code>g = Cos, h = Sin</code> for <code>KelvinKer</code> and
   * <code>g = Sin, h = -Cos</code> for <code>KelvinKei</code>.
   */
  private static ASTSeriesData kelvinKSeriesAtZero(boolean ker, int m, IExpr x, int n,
      EvalEngine engine) {
    ASTSeriesData series = new ASTSeriesData(x, F.C0, Math.min(-m, n), n + 1, 1);
    final IExpr logU = F.Subtract(F.Log(x), F.Log(F.C2));
    for (int k = 0; 2 * k - m <= n; k++) {
      engine.checkTimeLimit();
      final IExpr angle = F.Times(F.QQ(3 * m + 2 * k, 4), S.Pi);
      final IExpr cos = F.Cos(angle);
      final IExpr sin = F.Sin(angle);
      if (k < m) {
        series.addCoeff(2 * k - m,
            F.Times(ker ? F.C1D2 : F.CN1D2, F.Factorial(F.ZZ(m - k - 1)),
                F.Power(F.Factorial(F.ZZ(k)), F.CN1), ker ? cos : sin,
                F.Power(F.C2, F.ZZ(m - 2 * k))),
            engine);
      }
      final int power = 2 * k + m;
      if (power <= n) {
        final IExpr digamma = F.Times(F.C1D2,
            F.Plus(F.PolyGamma(F.C0, F.ZZ(k + 1)), F.PolyGamma(F.C0, F.ZZ(m + k + 1))));
        final IExpr sum = F.Plus(F.Times(F.Subtract(digamma, logU), ker ? cos : sin),
            F.Times(F.C1D4, S.Pi, ker ? sin : F.Negate(cos)));
        series.addCoeff(power,
            F.Expand(F.Times(sum, F.Power(F.C2, F.ZZ(-power)),
                F.Power(F.Times(F.Factorial(F.ZZ(k)), F.Factorial(F.ZZ(m + k))), F.CN1))),
            engine);
      }
    }
    return series;
  }

  /**
   * The largest <code>k</code> for which the power <code>g^k</code> has a term up to the order
   * <code>n</code>, where <code>series</code> is the series of <code>g</code>.
   *
   * @return <code>-1</code> if <code>g</code> doesn't vanish or <code>k</code> is too large
   */
  private static int powersUpToOrder(ASTSeriesData series, int n) {
    final int lead = leadingIndex(series);
    if (lead == Integer.MAX_VALUE || lead <= 0) {
      return -1;
    }
    final long terms = ((long) n * series.puiseuxDenominator() + lead - 1) / lead;
    return terms < 1000 ? (int) terms : -1;
  }

  /** Index of the first non-vanishing coefficient, or {@link Integer#MAX_VALUE}. */
  private static int leadingIndex(ASTSeriesData series) {
    for (int i = series.minExponent(); i < series.truncateOrder(); i++) {
      if (!series.coefficient(i).isZero()) {
        return i;
      }
    }
    return Integer.MAX_VALUE;
  }

  /**
   * Integer power with non-negative exponent for small values.
   */
  private static int ipow(int base, int exp) {
    int r = 1;
    for (int i = 0; i < exp; i++) {
      r *= base;
    }
    return r;
  }

  /**
   * The magnitude coefficient of the Puiseux branch-point expansion of the inverse trigonometric
   * functions: <code>b_k = (2k)! / ((2k+1) * 8^k * (k!)^2)</code>.
   */
  private static IExpr arcBMagnitude(int k, EvalEngine engine) {
    return engine.evaluate(F.Divide(F.Factorial(F.ZZ(2L * k)),
        F.Times(F.ZZ(2L * k + 1), F.Power(F.ZZ(8), F.ZZ(k)), F.Sqr(F.Factorial(F.ZZ(k))))));
  }

  /**
   * Expand the eight inverse (hyperbolic) trigonometric functions at their algebraic/logarithmic
   * branch points.
   *
   * <p>
   * Family A (<code>ArcSin</code>/<code>ArcCos</code> at &plusmn;1, <code>ArcSinh</code> at
   * &plusmn;I, <code>ArcCosh</code> at &plusmn;1) emits a Puiseux series with denominator 2. Family
   * B (<code>ArcTan</code>/<code>ArcCot</code> at &plusmn;I,
   * <code>ArcTanh</code>/<code>ArcCoth</code> at &plusmn;1) emits a <code>Log[x-x0]</code> term
   * plus a regular series. The branch discriminator
   * <code>(-1)^Floor[(Pi/2 - Arg[x-x0])/(2 Pi)]</code> (or the equivalent <code>Sqrt</code>-ratio /
   * <code>Pi*Floor[...]</code> form) is kept symbolic to match the different analytic sheets.
   *
   * @param function the unary <code>Arc*</code> expression
   * @param x the expansion variable
   * @param x0 the expansion point (must coincide with a branch point of the head)
   * @param n the requested truncation order
   * @param engine the evaluation engine
   * @return the branch expansion as an {@link IExpr}, or {@link F#NIL} if not applicable
   */
  public static IExpr arcBranchSeries(final IAST function, IExpr x, IExpr x0, final int n,
      EvalEngine engine) {
    if (n < 0 || !function.isAST1()) {
      return F.NIL;
    }
    IExpr headExpr = function.head();
    if (!(headExpr instanceof IBuiltInSymbol)) {
      return F.NIL;
    }
    IExpr arg = function.arg1();
    if (arg.isFree(x)) {
      return F.NIL;
    }
    // Only support arguments that are linear in x with slope 1 (i.e. arg == x + const), so the
    // local variable (arg - u0) coincides with the SeriesData basis (x - x0).
    IExpr[] lin = arg.linear(x);
    if (lin != null && lin[1].isNegativeResult()
        && (headExpr == S.ArcSin || headExpr == S.ArcCos)) {
      // ArcSin(u) == -ArcSin(-u) and ArcCos(u) == Pi - ArcCos(-u)
      IExpr series = arcBranchSeries(
          F.unaryAST1(headExpr, engine.evaluate(F.Negate(arg))), x, x0, n, engine);
      if (series.isNIL()) {
        return F.NIL;
      }
      return headExpr == S.ArcSin ? F.Negate(series) : F.Subtract(S.Pi, series);
    }
    if (lin != null && !lin[1].isOne() && lin[1].isPositiveResult()) {
      return scaledArcBranchSeries(headExpr, arg, lin[1], x, x0, n, engine);
    }
    if (lin == null || !lin[1].isOne()) {
      return F.NIL;
    }
    IExpr u0 = engine.evaluate(F.subst(arg, x, x0));
    int id = ((IBuiltInSymbol) headExpr).ordinal();
    switch (id) {
      case ID.ArcSin:
      case ID.ArcCos:
        if (u0.isOne() || u0.isMinusOne()) {
          return arcSinCosBranch(id == ID.ArcSin, arg, x, x0, u0.isOne() ? 1 : -1, n, engine);
        }
        return F.NIL;
      case ID.ArcCosh:
        if (u0.isOne() || u0.isMinusOne()) {
          return arcCoshBranch(arg, x, x0, u0.isOne() ? 1 : -1, n, engine);
        }
        return F.NIL;
      case ID.ArcSinh:
        if (u0.equals(F.CI) || u0.equals(F.CNI)) {
          return arcSinhBranch(arg, x, x0, u0.equals(F.CI) ? 1 : -1, n, engine);
        }
        return F.NIL;
      case ID.ArcTanh:
      case ID.ArcCoth:
        if (u0.isOne() || u0.isMinusOne()) {
          return arcTanhCothBranch(id == ID.ArcTanh, arg, x, x0, u0.isOne() ? 1 : -1, n, engine);
        }
        return F.NIL;
      case ID.ArcTan:
      case ID.ArcCot:
        if (u0.equals(F.CI) || u0.equals(F.CNI)) {
          return arcTanCotBranch(id == ID.ArcTan, arg, x, x0, u0.equals(F.CI) ? 1 : -1, n, engine);
        }
        return F.NIL;
      default:
        return F.NIL;
    }
  }

  /**
   * The branch expansion for the argument <code>arg == u0 + slope*(x-x0)</code> with a positive
   * <code>slope</code>: the one of <code>u0 + t</code> at <code>t == 0</code>, with
   * <code>t^(i/d) == slope^(i/d)*(x-x0)^(i/d)</code>.
   *
   * @return {@link F#NIL} if there is no such expansion or if it has a logarithm
   */
  private static @AllowNIL IExpr scaledArcBranchSeries(IExpr head, IExpr arg, IExpr slope, IExpr x,
      IExpr x0, int n, EvalEngine engine) {
    final ISymbol t = F.Dummy("t");
    final IExpr u0 = engine.evaluate(F.subst(arg, x, x0));
    IExpr series =
        arcBranchSeries(F.unaryAST1(head, engine.evaluate(F.Plus(u0, t))), t, F.C0, n, engine);
    if (!(series instanceof ASTSeriesData)) {
      return F.NIL;
    }
    final ASTSeriesData unscaled = (ASTSeriesData) series;
    final int denominator = unscaled.puiseuxDenominator();
    final IExpr scaled = engine.evaluate(F.Times(slope, F.Subtract(x, x0)));
    ASTSeriesData result = new ASTSeriesData(x, x0, unscaled.minExponent(),
        unscaled.truncateOrder(), denominator);
    for (int i = unscaled.minExponent(); i < unscaled.truncateOrder(); i++) {
      IExpr coefficient = unscaled.coefficient(i);
      if (!coefficient.isZero()) {
        result.setCoeff(i, engine.evaluate(
            F.Times(F.subst(coefficient, t, scaled), F.Power(slope, F.QQ(i, denominator)))));
      }
    }
    return result;
  }

  /**
   * Family A branch expansion of <code>ArcSin</code>/<code>ArcCos</code> at
   * <code>s = &plusmn;1</code>.
   */
  private static IExpr arcSinCosBranch(boolean isSin, IExpr arg, IExpr x, IExpr x0, int s, int n,
      EvalEngine engine) {
    final int den = 2;
    final int truncate = 2 * n + 1;
    IExpr basisSqrt = F.Sqrt(F.Subtract(x, x0)); // Sqrt[x - x0]
    IExpr discNum = F.Sqrt(F.Subtract(F.C1, F.Times(F.ZZ(s), arg))); // Sqrt[1 - s*arg]
    IExpr ratio = F.Times(discNum, F.Power(basisSqrt, F.CN1));
    IExpr sqrt2 = F.Sqrt(F.C2);

    IASTAppendable list = F.ListAlloc(truncate);
    IExpr c0;
    if (isSin) {
      c0 = engine.evaluate(F.Times(F.ZZ(s), F.C1D2, S.Pi)); // s*Pi/2
    } else {
      c0 = engine.evaluate(F.Times(F.QQ(1 - s, 2), S.Pi)); // (1-s)/2 * Pi
    }
    list.append(c0);
    for (int idx = 1; idx <= 2 * n - 1; idx++) {
      if ((idx & 1) == 0) {
        list.append(F.C0);
        continue;
      }
      int k = (idx - 1) / 2;
      IExpr bk = arcBMagnitude(k, engine);
      int signFactor = ipow(-s, k + 1); // (-s)^(k+1)
      if (!isSin) {
        signFactor = -signFactor;
      }
      IExpr coeff = engine.evaluate(F.Times(F.ZZ(signFactor), sqrt2, bk, ratio));
      list.append(coeff);
    }
    return new ASTSeriesData(x, x0, list, 0, truncate, den);
  }

  /**
   * Family A branch expansion of <code>ArcCosh</code> at the real branch points
   * <code>&plusmn;1</code>. At <code>+1</code> the function is real on the basis side, giving a
   * clean Puiseux series. At <code>-1</code> the reduction <code>ArcCosh[x] = I*ArcCos[x]</code> is
   * used (the constant factor <code>I</code> is folded into the coefficients).
   */
  private static IExpr arcCoshBranch(IExpr arg, IExpr x, IExpr x0, int s, int n,
      EvalEngine engine) {
    if (s == -1) {
      // ArcCosh[x] = I*ArcCos[x] in a neighbourhood of -1
      IExpr arcCos = arcSinCosBranch(false, arg, x, x0, -1, n, engine);
      return F.Times(F.CI, arcCos);
    }
    final int den = 2;
    final int truncate = 2 * n + 1;
    IExpr invSqrt2 = F.Power(F.C2, F.CN1D2); // 1/Sqrt[2]
    IASTAppendable list = F.ListAlloc(truncate);
    for (int idx = 1; idx <= 2 * n - 1; idx++) {
      if ((idx & 1) == 0) {
        list.append(F.C0);
        continue;
      }
      int k = (idx - 1) / 2;
      IExpr bk = arcBMagnitude(k, engine);
      IExpr rational = engine.evaluate(F.Times(F.C2, bk, F.ZZ(ipow(-1, k))));
      IExpr coeff = engine.evaluate(F.Times(rational, invSqrt2));
      list.append(coeff);
    }
    return new ASTSeriesData(x, x0, list, 1, truncate, den);
  }

  /**
   * Family A branch expansion of <code>ArcSinh</code> at the complex branch points
   * <code>sigma*I</code> using the reduction <code>ArcSinh[x] = -I*ArcSin[I*x]</code>. The branch
   * discriminator <code>(-1)^Floor[(Pi/2 - Arg[x-x0])/(2 Pi)]</code> stays symbolic, with
   * <code>3*Pi/2</code> at <code>-I</code>.
   */
  private static IExpr arcSinhBranch(IExpr arg, IExpr x, IExpr x0, int sigma, int n,
      EvalEngine engine) {
    final int den = 2;
    final int truncate = 2 * n + 1;
    // sigma=+1 (x0=I): leadFactor = 1+I, unit = I
    // sigma=-1 (x0=-I): leadFactor = -1+I, unit = -I
    IExpr unit = (sigma == 1) ? F.CI : F.CNI;
    IExpr leadFactor = (sigma == 1) ? F.Plus(F.C1, F.CI) : F.Plus(F.CN1, F.CI);
    IASTAppendable list = F.ListAlloc(truncate);
    for (int idx = 1; idx <= 2 * n - 1; idx++) {
      if ((idx & 1) == 0) {
        list.append(F.C0);
        continue;
      }
      int k = (idx - 1) / 2;
      IExpr bk = arcBMagnitude(k, engine);
      IExpr coeff = engine.evaluate(F.Times(leadFactor, bk, F.Power(unit, F.ZZ(k))));
      list.append(coeff);
    }
    ASTSeriesData series = new ASTSeriesData(x, x0, list, 1, truncate, den);
    // Sqrt(k*w) == Sqrt(k)*Sqrt(w)*(-1)^Floor((Pi-Arg(k)-Arg(w))/(2*Pi)) with k == 2*sigma*I
    IExpr disc = F.Power(F.CN1, F.Floor(F.Divide(
        F.Subtract(F.Times(F.QQ(2 - sigma, 2), S.Pi), F.Arg(F.Subtract(x, x0))),
        F.Times(F.C2, S.Pi))));
    // inner constant: sigma=+1 -> -Pi/2 ; sigma=-1 -> +Pi/2
    IExpr innerConst = F.Times(F.ZZ(-sigma), F.C1D2, S.Pi);
    return F.Times(F.CNI, F.Plus(innerConst, F.Times(disc, series)));
  }

  /**
   * The regular Taylor coefficient of the inverse-hyperbolic-tangent family at a real branch point:
   * <code>1/(k*2^(k+1))</code>, optionally with the alternating sign <code>(-1)^(k-1)</code>.
   */
  private static IExpr arcLogCoeff(int k, boolean alternating, EvalEngine engine) {
    IExpr mag = F.Divide(F.C1, F.Times(F.ZZ(k), F.Power(F.C2, F.ZZ(k + 1))));
    if (alternating) {
      mag = F.Times(F.ZZ(ipow(-1, k - 1)), mag);
    }
    return engine.evaluate(mag);
  }

  /**
   * Family B branch expansion of <code>ArcTanh</code>/<code>ArcCoth</code> at the real branch
   * points <code>&plusmn;1</code>.
   *
   * <p>
   * <code>ArcTanh@-1</code> and <code>ArcCoth@1</code> are real on the basis side and give a clean
   * <code>Log[x-x0]</code> term plus a regular series. <code>ArcTanh@1</code> and
   * <code>ArcCoth@-1</code> need the logarithmic sheet resolved and are wrapped as
   * <code>-I*(... Pi*Floor[...] ... + SeriesData[...])</code>; the precise <code>Floor</code>.
   */
  private static IExpr arcTanhCothBranch(boolean isTanh, IExpr arg, IExpr x, IExpr x0, int s, int n,
      EvalEngine engine) {
    IExpr w = F.Subtract(x, x0); // x - x0
    boolean wrapper = (isTanh && s == 1) || (!isTanh && s == -1);
    // the regular log term Log(1+x)/Log(1-x) alternates only when expanded as Log(2+u), i.e. at +1
    boolean alternating = (s == 1);

    if (!wrapper) {
      // ----- clean real form: ArcTanh@-1 / ArcCoth@1 -----
      // singular Log sign: ArcTanh@-1 -> +1/2*Log(w); ArcCoth@1 -> -1/2*Log(w)
      int singLogSign = isTanh ? 1 : -1;
      // regular constant: ArcTanh@-1 -> -1/2*Log2 ; ArcCoth@1 -> +1/2*Log2
      int regConstSign = isTanh ? -1 : 1;
      IExpr c0 = F.Times(F.C1D2,
          F.Plus(F.Times(F.ZZ(regConstSign), F.Log(F.C2)), F.Times(F.ZZ(singLogSign), F.Log(w))));
      IASTAppendable list = F.ListAlloc(n + 1);
      list.append(c0);
      for (int k = 1; k <= n; k++) {
        list.append(arcLogCoeff(k, alternating, engine));
      }
      return new ASTSeriesData(x, x0, list, 0, n + 1, 1);
    }

    IASTAppendable list = F.ListAlloc(n + 1);
    if (isTanh) {
      // ----- ArcTanh@1 : -I*(Pi*Floor[-1/2*Arg[x-1]/Pi] + SeriesData[...]) -----
      // c0 = (Pi + I*Log[2] - I*Log[w])/2
      IExpr c0 =
          F.Times(F.C1D2, F.Plus(S.Pi, F.Times(F.CI, F.Log(F.C2)), F.Times(F.CNI, F.Log(w))));
      list.append(c0);
      for (int k = 1; k <= n; k++) {
        list.append(engine.evaluate(F.Times(F.CI, arcLogCoeff(k, alternating, engine))));
      }
      ASTSeriesData series = new ASTSeriesData(x, x0, list, 0, n + 1, 1);
      IExpr piFloor = F.Times(S.Pi, F.Floor(F.Times(F.CN1D2, F.Arg(w), F.Power(S.Pi, F.CN1))));
      return F.Times(F.CNI, F.Plus(piFloor, series));
    }

    // ----- ArcCoth@-1 : -I*( -(Pi*Floor[(Pi - Arg[1/x] - Arg[w])/(2 Pi)])
    // - Pi*Floor[Arg[(1+x)/x]/(2 Pi)] + SeriesData[...] ) -----
    // c0 = (-Pi - I*Log[2] + I*Log[w])/2
    IExpr c0 = F.Times(F.C1D2,
        F.Plus(F.Negate(S.Pi), F.Times(F.CNI, F.Log(F.C2)), F.Times(F.CI, F.Log(w))));
    list.append(c0);
    for (int k = 1; k <= n; k++) {
      // non-alternating magnitude B_k, times I
      list.append(engine.evaluate(F.Times(F.CI, arcLogCoeff(k, false, engine))));
    }
    ASTSeriesData series = new ASTSeriesData(x, x0, list, 0, n + 1, 1);
    IExpr floor1Arg = F.Divide(F.Plus(S.Pi, F.Negate(F.Arg(F.Power(x, F.CN1))), F.Negate(F.Arg(w))),
        F.Times(F.C2, S.Pi));
    IExpr floor1 = F.Negate(F.Times(S.Pi, F.Floor(floor1Arg)));
    IExpr floor2 = F.Times(F.CN1, S.Pi,
        F.Floor(F.Divide(F.Arg(F.Divide(F.Plus(F.C1, x), x)), F.Times(F.C2, S.Pi))));
    return F.Times(F.CNI, F.Plus(floor1, floor2, series));
  }

  /**
   * Family B branch expansion of <code>ArcTan</code>/<code>ArcCot</code> at the complex branch
   * points <code>&plusmn;I</code> using the reductions <code>ArcTan[x] = -I*ArcTanh[I*x]</code> and
   * <code>ArcCot[x] = -I*ArcCoth[I*x]</code>. The singular term is <code>Log[x-x0]</code> and the
   * logarithmic sheet is captured by an additive <code>Pi*Floor[...]</code> term (no outer
   * <code>-I</code>).
   *
   * <p>
   * With <code>w = x-sigma*I</code> the logarithms of <code>ArcTan(x) ==
   * I/2*(Log(1-I*x)-Log(1+I*x))</code> and <code>ArcCot(x) == I/2*(Log((x-I)/x)-Log((x+I)/x))</code>
   * whose argument vanishes are <code>Log(sigma*I*w)</code> and <code>Log(w/x)</code>.
   */
  private static IExpr arcTanCotBranch(boolean isTan, IExpr arg, IExpr x, IExpr x0, int sigma,
      int n, EvalEngine engine) {
    IExpr w = F.Subtract(x, x0); // x - sigma*I
    // the sign of the logarithm: ArcTan at I and ArcCot at -I: s = 1, else s = -1
    final int s = isTan ? sigma : -sigma;
    final IExpr unit = sigma == 1 ? F.CI : F.CNI;
    IASTAppendable list = F.ListAlloc(n + 1);
    // c0 = (Pi + 2*s*I*Log[2] - 2*s*I*Log[w])/4
    IExpr c0 = F.Times(F.C1D4,
        F.Plus(S.Pi, F.Times(F.ZZ(2 * s), F.CI, F.Log(F.C2)),
            F.Times(F.ZZ(-2 * s), F.CI, F.Log(w))));
    list.append(c0);
    for (int k = 1; k <= n; k++) {
      IExpr mag = F.Divide(F.C1, F.Times(F.ZZ(k), F.Power(F.C2, F.ZZ(k + 1))));
      // c_k = -+(sigma*I)^(k+1)/(k*2^(k+1))
      list.append(
          engine.evaluate(F.Times(isTan ? F.CN1 : F.C1, F.Power(unit, F.ZZ(k + 1)), mag)));
    }
    ASTSeriesData series = new ASTSeriesData(x, x0, list, 0, n + 1, 1);
    if (isTan) {
      // Pi*Floor[(Pi/2 - Arg[w])/(2 Pi)] at I and -Pi*Floor[(3*Pi/2 - Arg[w])/(2 Pi)] at -I
      IExpr piFloor = F.Times(F.ZZ(s), S.Pi, F.Floor(F.Divide(
          F.Subtract(F.Times(F.QQ(2 - sigma, 2), S.Pi), F.Arg(w)), F.Times(F.C2, S.Pi))));
      return F.Plus(piFloor, series);
    }
    // -+Pi*Floor[(Pi - Arg[1/x] - Arg[w])/(2 Pi)] at +-I
    IExpr floorArg = F.Divide(F.Plus(S.Pi, F.Negate(F.Arg(F.Power(x, F.CN1))), F.Negate(F.Arg(w))),
        F.Times(F.C2, S.Pi));
    return F.Plus(F.Times(F.ZZ(s), S.Pi, F.Floor(floorArg)), series);
  }

  /**
   * <code>true</code> for an unevaluated <code>Series(f, {x, x0, n})</code> or
   * <code>Series(f, x -&gt; x0)</code> in the variable <code>x</code>.
   */
  private static boolean isUnevaluatedSeries(IExpr expr, IExpr x) {
    if (expr.isAST(S.Series, 3)) {
      IExpr iterator = expr.second();
      return (iterator.isList3() || iterator.isRuleAST()) && iterator.first().equals(x);
    }
    return false;
  }

  public static ASTSeriesData simpleSeries(final IExpr function, IExpr x, IExpr x0, final int n,
      final int denominator, EvalEngine engine) {
    return simpleSeries(function, x, x0, n, denominator, 0, engine);
  }

  public static ASTSeriesData simpleSeries(final IExpr function, IExpr x, IExpr x0, final int n,
      final int denominator, final int direction, EvalEngine engine) {
    if (!function.isFree(S.Series)) {
      // a series in x which stayed unevaluated is expanded as the function it is a series of;
      // differentiating through its iterator would only pile up unevaluated derivatives
      IExpr unwrapped =
          F.subst(function, y -> isUnevaluatedSeries(y, x) ? y.first() : F.NIL);
      if (!unwrapped.equals(function)) {
        return denominator == 1 ? seriesDataRecursive(unwrapped, x, x0, n, direction, engine)
            : simpleSeries(unwrapped, x, x0, n, denominator, direction, engine);
      }
    }
    if (differsNextToPoint(function, x, x0, direction, engine)) {
      // a jump or a pole hidden by the value at the point, like Floor(-x^2) or Zeta(2, x) at
      // 0: the derivatives at the point don't describe the function next to it
      return null;
    }
    VariablesSet varSet = new VariablesSet(function);
    varSet.add(x);
    varSet.addVarList(x0);
    ASTSeriesData sd = seriesCoefficient(function, x, x0, n, denominator, varSet, engine);
    if (sd != null) {
      return sd;
    }
    return taylorSeries(function, x, x0, n, denominator, varSet, direction, engine);
  }

  /**
   * <code>true</code> if the numeric value of <code>function</code> at the numeric point
   * <code>x0</code> differs from its values at a distance of about <code>10^-12</code> on the side
   * given by the direction, or on both sides for the direction <code>0</code>. Points and values
   * which aren't numbers give <code>false</code>.
   *
   * @param direction <code>-1</code> for <code>x &gt; x0</code>, <code>1</code> for
   *        <code>x &lt; x0</code>, <code>0</code> for both sides
   */
  private static boolean differsNextToPoint(final IExpr function, IExpr x, IExpr x0,
      final int direction, EvalEngine engine) {
    if (!x0.isNumber() || function.isFree(x)) {
      return false;
    }
    final IExpr value = engine.evalQuiet(F.N(F.subst(function, x, x0)));
    if (!value.isNumber()) {
      return false;
    }
    final double scale;
    final double valueAbs;
    try {
      scale = Math.max(1.0, ((INumber) x0).evalfc().norm());
      valueAbs = ((INumber) value).evalfc().norm();
    } catch (RuntimeException rex) {
      return false;
    }
    final double h = 1.0e-12 * scale;
    for (int side = -1; side <= 1; side += 2) {
      if (direction != 0 && side != -direction) {
        continue;
      }
      IExpr near = engine.evalQuiet(F.N(F.subst(function, x, F.Plus(x0, F.num(side * h)))));
      if (!near.isNumber()) {
        if (!near.isSpecialsFree()) {
          return true;
        }
        continue;
      }
      try {
        double difference = ((INumber) near).evalfc().subtract(((INumber) value).evalfc()).norm();
        if (!(difference <= 1.0e-6 * (1.0 + valueAbs))) {
          return true;
        }
      } catch (RuntimeException rex) {
        // no decision for this side
      }
    }
    return false;
  }

  /**
   * A power <code>0^a</code> or a function like <code>Gamma(a, 0)</code>, <code>BesselJ(a, 0)</code>
   * with a symbolic <code>a</code>: the function has a factor <code>x^a</code> at <code>0</code>
   * and no power series there.
   */
  private static boolean isUndecidedAtZero(IExpr expr) {
    if (expr.isPower()) {
      return expr.base().isZero() && !expr.exponent().isNumericFunction(true);
    }
    return expr.isAST2() && expr.second().isZero() && !expr.first().isNumericFunction(true)
        && (expr.isAST(S.Gamma) || expr.isAST(S.BesselJ) || expr.isAST(S.BesselI)
            || expr.isAST(S.BesselY) || expr.isAST(S.BesselK));
  }

  private static ASTSeriesData taylorSeries(final IExpr function, IExpr x, IExpr x0, final int n,
      int denominator, VariablesSet varSet, final int direction, EvalEngine engine) {
    int maxProbe = Math.max(n, 0) + 10;
    int targetN = n;
    java.util.List<IExpr> coeffs = new java.util.ArrayList<>();
    IExpr derivedFunction = function;
    boolean foundNonZero = false;

    for (int i = 0; i <= Math.max(targetN, maxProbe); i++) {
      IExpr functionPart = engine.evalQuiet(F.subst(derivedFunction, x, x0));

      if (!functionPart.isSpecialsFree()) {
        IExpr dirExpr = direction == 0 ? S.Reals : F.ZZ(direction);
        IExpr limitPart =
            engine.evalQuiet(F.Limit(derivedFunction, F.Rule(x, x0), F.Rule(S.Direction, dirExpr)));

        if (limitPart.isSpecialsFree() && limitPart.isFree(S.Limit, true)) {
          functionPart = limitPart;
        } else if (foundNonZero && !limitPart.isFree(S.Limit, true)) {
          // an unevaluated Limit isn't a coefficient: the series ends before it
          targetN = i - 1;
          break;
        } else {
          // the function may be singular at x0, as BesselY(2,3*x) at 0, and a series of
          // unevaluated coefficients would hide that
          return null;
        }
      }

      IExpr coefficient =
          engine.evalQuiet(F.Times(F.Power(AbstractIntegerSym.factorial(i), F.CN1), functionPart));

      if (coefficient.isIndeterminate() || !coefficient.isFree(S.DirectedInfinity)
          || !coefficient.isFree(S.Indeterminate)
          || (coefficient.has(ASTSeriesData::isUndecidedAtZero, true)
              && !function.has(ASTSeriesData::isUndecidedAtZero, true))) {
        return null;
      }

      coeffs.add(coefficient);
      if (!coefficient.isZero()) {
        foundNonZero = true;
      }

      if (i >= targetN && (foundNonZero || i == maxProbe)) {
        targetN = i;
        break;
      }

      derivedFunction = engine.evalQuiet(F.D(derivedFunction, x));
      if (!derivedFunction.isFree(S.D, true) && function.isFree(S.D, true)) {
        // an unevaluated derivative, for example of an unevaluated Product, isn't a function
        // of x any more: substituting the point into D(f(x), x) gives no coefficient
        return null;
      }
    }

    if (!foundNonZero) {
      targetN = n;
    }

    ASTSeriesData ps = new ASTSeriesData(x, x0, 0, targetN + denominator, denominator);
    for (int i = 0; i <= targetN && i < coeffs.size(); i++) {
      ps.setCoeff(i, coeffs.get(i));
    }
    return ps;
  }

  private static ASTSeriesData timesSeriesDataRecursive(IAST timesAST, IExpr x, IExpr x0,
      final int n, final int direction, EvalEngine engine, int[] productBound) {
    IASTAppendable rest = F.TimesAlloc(4);
    Map<IExpr, IExpr> coefficientMap = new LinkedHashMap<IExpr, IExpr>();

    if (x0.isZero()) {
      coefficientMap = ExprPolynomialRing.createTimes(timesAST, x, coefficientMap, rest);
    } else {
      rest.appendArgs(timesAST);
    }

    int shift = 0;
    IExpr coefficient = F.C1;
    if (coefficientMap.size() == 1) {
      shift = coefficientMap.keySet().iterator().next().toIntDefault(0);
      if (shift != 0) {
        coefficient = coefficientMap.values().iterator().next();
        timesAST = rest;
      }
    }

    if (rest.size() <= 1) {
      return ASTSeriesData.fromCoefficientMap(x, x0, n, coefficientMap, rest);
    }

    // a factor x^shift with shift > 0 lowers the order the other factors are needed to: the
    // product of x^820 and 40 other factors to the order 20 needs these only to the order 0 (the
    // poles of the other factors are compensated below); a Puiseux series is expanded to n+|shift|
    // as productBound() needs it
    final int fullOrder = n + Math.abs(shift);
    int ni = shift > 0 ? Math.max(n - shift, 0) : fullOrder;
    final int reducedOrder = ni;
    boolean useFullOrder = true;
    java.util.List<ASTSeriesData> factors = new java.util.ArrayList<>();
    int maxDen = 1;
    for (int i = 1; i < timesAST.size(); i++) {
      ASTSeriesData arg = seriesDataRecursive(timesAST.get(i), x, x0, ni, direction, engine);
      if (arg == null) {
        if (ni == reducedOrder) {
          return null;
        }
        // a factor like ArcCos(1-x^9) is only known up to its branch point term
        useFullOrder = false;
        ni = reducedOrder;
        factors.clear();
        maxDen = 1;
        i = 0;
        continue;
      }
      factors.add(arg);
      maxDen = ArithmeticUtils.lcm(maxDen, arg.puiseuxDenominator());
      if (maxDen != 1 && ni != fullOrder && useFullOrder) {
        // start again with the full order
        ni = fullOrder;
        factors.clear();
        maxDen = 1;
        i = 0;
      }
    }

    int totalNMin = 0;
    for (ASTSeriesData factor : factors) {
      totalNMin += factor.minExponent() * (maxDen / factor.puiseuxDenominator());
    }

    int targetTruncate = ni * maxDen + 1;
    java.util.List<ASTSeriesData> revalFactors = new java.util.ArrayList<>();

    for (int i = 0; i < factors.size(); i++) {
      ASTSeriesData arg = factors.get(i);
      int scale = maxDen / arg.puiseuxDenominator();
      int otherNMins = totalNMin - (arg.minExponent() * scale);

      int neededScaledTruncate = targetTruncate - otherNMins;
      int currentScaledTruncate = arg.truncateOrder() * scale;

      if (currentScaledTruncate < neededScaledTruncate) {
        int missing = neededScaledTruncate - currentScaledTruncate;
        int extraNInt = (missing + maxDen - 1) / maxDen;

        ASTSeriesData newArg =
            seriesDataRecursive(timesAST.get(i + 1), x, x0, ni + extraNInt, direction, engine);
        if (newArg != null) {
          revalFactors.add(newArg);
        } else {
          revalFactors.add(arg);
        }
      } else {
        revalFactors.add(arg);
      }
    }

    ASTSeriesData series = revalFactors.get(0);
    for (int i = 1; i < revalFactors.size(); i++) {
      series = series.timesPS(revalFactors.get(i));
    }

    if (shift != 0) {
      int indexShift = shift * series.puiseuxDenominator();
      series = series.shift(indexShift, coefficient, series.truncateOrder() + indexShift);
    }

    if (x0.isZero() && series.puiseuxDenominator() > 1 && useFullOrder) {
      productBound[0] = productBound(timesAST, revalFactors, shift, x, x0, n,
          series.puiseuxDenominator());
      productBound[1] = series.puiseuxDenominator();
    }
    return series;
  }

  /**
   * The end of the Puiseux series of a product at <code>0</code>, in units of
   * <code>1/pDen</code>: the product is <code>x^q*g</code>, where <code>x^q</code> collects the
   * powers of <code>x</code> and the leading powers of the other factors, and <code>g</code> is the
   * product of the other factors divided by their leading powers. It ends where the first of the
   * two ends: <code>x*(1+x^(2/3))</code> to the order <code>3</code> at <code>Min(4, 11/3+1)</code>,
   * <code>x^(2/3)*Sin(x) == x^(5/3)*(Sin(x)/x)</code> at <code>Min(10/3, 4+5/3)</code>.
   *
   * @param factors the series of the factors of <code>timesAST</code>, to an order of at least
   *        <code>n</code>
   * @param shift the integer power of <code>x</code> taken out of the product
   * @return {@link Config#INVALID_INT} if a factor has no leading term or the end isn't a multiple
   *         of <code>1/pDen</code>
   */
  private static int productBound(IAST timesAST, java.util.List<ASTSeriesData> factors, int shift,
      IExpr x, IExpr x0, int n, int pDen) {
    IRational q = F.ZZ(shift);
    java.util.List<ASTSeriesData> rest = new java.util.ArrayList<>();
    for (int i = 0; i < factors.size(); i++) {
      IExpr factor = timesAST.get(i + 1);
      if (factor.equals(x)) {
        q = q.add(F.C1);
        continue;
      }
      if (factor.isPower() && factor.base().equals(x) && factor.exponent().isRational()) {
        q = q.add((IRational) factor.exponent());
        continue;
      }
      if (factor.isFree(x)) {
        continue;
      }
      ASTSeriesData series = factors.get(i);
      int lead = actualMinExponent(series);
      if (!F.isPresent(lead)) {
        return Config.INVALID_INT;
      }
      q = q.add(F.QQ(lead, series.puiseuxDenominator()));
      // the factor divided by its leading power, which starts with x^0
      rest.add(series.shift(-lead));
    }
    // a pole x^q with q < 0 lowers the order of the product: the rest is needed to the order n-q,
    // as far as its series was computed; the end of x^q below caps the end of the product
    int restN = q.isNegative() ? n + q.negate().ceilFraction().toIntDefault(0) : n;
    IRational restOrder = null;
    for (ASTSeriesData series : rest) {
      IRational order = truncation(series, restN);
      if (restOrder == null || order.isLT(restOrder)) {
        restOrder = order;
      }
    }
    if (restOrder == null) {
      return Config.INVALID_INT;
    }
    IRational target = restOrder.add(q);
    IRational powerOrder = truncation(monomial(q, x, x0, n), n);
    if (powerOrder.isLT(target)) {
      target = powerOrder;
    }
    IRational scaled = target.multiply(F.ZZ(pDen));
    return scaled.isInteger() ? scaled.toIntDefault() : Config.INVALID_INT;
  }

  /** The series <code>x^q</code>, computed beyond the order <code>n</code>. */
  private static ASTSeriesData monomial(IRational q, IExpr x, IExpr x0, int n) {
    int d = q.denominator().toIntDefault();
    int index = q.numerator().toIntDefault();
    ASTSeriesData series =
        new ASTSeriesData(x, x0, index, Math.max(index + 1, (n + 2) * d), d);
    series.setCoeff(index, F.C1);
    return series;
  }

  /**
   * Where the series ends when it is expanded to the order <code>n</code>, as an exponent of
   * <code>x</code>: the rule of {@link #truncationOffset()}, but not before the leading term and
   * not beyond the terms already computed.
   */
  private static IRational truncation(ASTSeriesData series, int n) {
    int d = series.puiseuxDenominator();
    int target = n * d + series.truncationOffset();
    int lead = actualMinExponent(series);
    if (F.isPresent(lead)) {
      target = Math.max(target, lead + 1);
    }
    return F.QQ(Math.min(target, series.truncateOrder()), d);
  }

  /**
   * Multiply this Puiseux series by (expansionVariable)^(p/q), producing a new SeriesData with
   * adjusted exponent indices and Puiseux denominator.
   *
   * @param p numerator of the rational exponent
   * @param q denominator of the rational exponent (must be > 0)
   * @return the product as a new ASTSeriesData
   */
  private ASTSeriesData timesPuiseux(int p, int q) {
    int newDen = ArithmeticUtils.lcm(puiseuxDenominator, q);
    int scaleDen = newDen / puiseuxDenominator;
    int scaleQ = newDen / q;
    int shift = p * scaleQ;

    // O(x^(t/q1)) * x^(p/q) is exactly O(x^(t/q1 + p/q)), whatever the two denominators are: the
    // finer lattice contains the coarser one, so every stored exponent lands on a lattice point and
    // the exponents in between are the zeros the coarser denominator already asserted.
    int newMin = minExponent * scaleDen + shift;
    int newTruncate = truncateOrder * scaleDen + shift;

    if (newTruncate <= newMin) {
      // an empty coefficient range: the product is the pure O() term at the new truncation order,
      // which is an answer rather than a failure
      newMin = newTruncate;
    }

    ASTSeriesData result =
        new ASTSeriesData(expansionVariable, expansionPoint, newMin, newTruncate, newDen);
    for (int k = minExponent; k < exponentBound; k++) {
      int newK = k * scaleDen + shift;
      if (newK < newTruncate) {
        IExpr c = coefficient(k);
        if (c != null && !c.isZero()) {
          result.setCoeff(newK, c);
        }
      }
    }
    return result;
  }


  OpenIntToIExprHashMap<IExpr> coefficientMap;
  private int truncateOrder;
  private IExpr expansionVariable;
  private IExpr expansionPoint;
  private int minExponent;
  private int exponentBound;
  private int puiseuxDenominator;

  public ASTSeriesData() {
    super();
    truncateOrder = 0;
    puiseuxDenominator = 1;
  }

  public ASTSeriesData(IExpr x, IExpr x0, IAST coefficients, final int nMin, final int truncate,
      final int denominator) {
    this(x, x0, nMin, nMin, truncate, denominator, new OpenIntToIExprHashMap<IExpr>());
    final int size = coefficients.size();
    for (int i = 0; i < size - 1; i++) {
      int index = nMin + i;
      if (index >= truncate) {
        break;
      }
      setCoeff(index, coefficients.get(i + 1));
    }
  }

  public ASTSeriesData(IExpr x, IExpr x0, int nMin, int truncate, int denominator) {
    this(x, x0, nMin, nMin, truncate, denominator, new OpenIntToIExprHashMap<IExpr>());
  }

  public ASTSeriesData(IExpr x, IExpr x0, int nMin, int nMax, int truncate, int denominator,
      OpenIntToIExprHashMap<IExpr> vals) {
    super();
    this.coefficientMap = vals;
    this.expansionVariable = x;
    this.expansionPoint = x0;
    this.minExponent = nMin;
    this.exponentBound = nMax;
    this.truncateOrder = truncate;

    if (this.coefficientMap.isEmpty() && this.minExponent > this.truncateOrder) {
      this.minExponent = this.truncateOrder;
      this.exponentBound = this.truncateOrder;
    }

    this.puiseuxDenominator = denominator;
  }

  @Override
  public final IExpr arg1() {
    return expansionVariable;
  }

  @Override
  public final IExpr arg2() {
    return expansionPoint;
  }

  @Override
  public final IAST arg3() {
    int capacity = exponentBound - minExponent;
    if (capacity <= 0) {
      capacity = 4;
    }
    return F.mapRange(minExponent, exponentBound, i -> coefficient(i));
  }

  @Override
  public final IInteger arg4() {
    return F.ZZ(minExponent);
  }

  @Override
  public final IInteger arg5() {
    return F.ZZ(truncateOrder);
  }

  @Override
  public final IInteger arg6() {
    return F.ZZ(puiseuxDenominator);
  }

  @Override
  public int argSize() {
    return 6;
  }

  @Override
  public IAST clone() {
    return new ASTSeriesData(expansionVariable, expansionPoint, minExponent, exponentBound,
        truncateOrder, puiseuxDenominator, new OpenIntToIExprHashMap<IExpr>(coefficientMap));
  }

  public IExpr coefficient(int k) {
    if (k < minExponent || k >= exponentBound) {
      return F.C0;
    }
    IExpr coefficient = coefficientMap.get(k);
    if (coefficient == null) {
      return F.C0;
    }
    return coefficient;
  }

  /**
   * <code>true</code> if the leading coefficient <code>lead</code> contains a sum and all
   * coefficients from <code>from</code> on are rational functions of symbols: the leading
   * coefficient is a denominator in every coefficient of a reciprocal or a power, whose fractions
   * have to be combined step by step, or they grow with the order.
   */
  private boolean isTogetherNeeded(IExpr lead, int from) {
    if (lead.isFree(IExpr::isPlus, false)) {
      return false;
    }
    for (int k = from; k < truncateOrder; k++) {
      if (!coefficient(k).isRationalFunctionShape(e -> e.isSymbol() || e.isRational())) {
        return false;
      }
    }
    return true;
  }

  /**
   * This series with every coefficient which is a rational function of symbols with a sum in a
   * denominator put over a common denominator: <code>(1-a)*(1/(1-a)^2-a/(1-a)^2)</code> becomes
   * <code>1</code>.
   *
   * @return this series if no coefficient changes
   */
  public ASTSeriesData togetherRationalCoefficients(EvalEngine engine) {
    ASTSeriesData result = this;
    for (int k = minExponent; k < truncateOrder; k++) {
      IExpr c = coefficient(k);
      if (c.isNumber() || c.isFree(e -> e.isPower() && e.exponent().isNegativeResult()
          && !e.base().isFree(IExpr::isPlus, false), false)) {
        continue;
      }
      if (!c.isRationalFunctionShape(e -> e.isSymbol() || e.isRational())) {
        continue;
      }
      engine.checkTimeLimit();
      IExpr together = engine.evaluate(F.Together(c));
      if (!together.equals(c)) {
        if (result == this) {
          result = (ASTSeriesData) clone();
        }
        result.setCoeff(k, together);
      }
    }
    return result;
  }

  /**
   * <code>true</code> if no coefficient below the truncation order contains <code>symbol</code>.
   */
  public boolean isFreeOfCoefficients(IExpr symbol) {
    for (int k = minExponent; k < truncateOrder; k++) {
      if (!coefficient(k).isFree(symbol)) {
        return false;
      }
    }
    return true;
  }

  /**
   * 
   * @return
   */
  /**
   * Test if all the non-zero coefficients with the exponent indices <code>from</code> to
   * <code>to - 1</code> belong to integer powers of the expansion variable.
   */
  private boolean onIntegerExponents(int from, int to) {
    for (int i = from; i < to; i++) {
      if (Math.floorMod(i, puiseuxDenominator) != 0) {
        IExpr coefficient = coefficient(i);
        if (coefficient != null && !coefficient.isZero()) {
          return false;
        }
      }
    }
    return true;
  }

  public IAST coefficientList() {
    final int startIndex = Math.min(0, minExponent);
    final int endIndex = exponentBound;
    final int den = puiseuxDenominator;
    // a term with a fractional exponent is a coefficient of the integer power below it, as in the
    // normal form of the series
    if (expansionPoint.isZero() && (den == 1 || onIntegerExponents(startIndex, endIndex))) {
      if (den > 1) {
        // the terms with fractional exponents vanish: the list holds the coefficients of the
        // integer powers x^0, x^1, ...
        IASTAppendable coefficientList = F.ListAlloc(4 + (endIndex - startIndex) / den);
        for (int i = Math.floorDiv(startIndex, den) * den; i < endIndex; i += den) {
          coefficientList.append(coefficient(i));
        }
        return coefficientList;
      }
      int capacity = endIndex - startIndex;
      if (capacity < 4) {
        capacity = 4;
      }
      IASTAppendable coefficientList = F.ListAlloc(capacity);

      for (int i = startIndex; i < endIndex; i++) {
        coefficientList.append(coefficient(i));
      }
      return coefficientList;
    }
    IAST listOfVariables = F.List(expansionVariable);
    IExpr polynomialExpr = normal(false);
    if (polynomialExpr.isAST() && !polynomialExpr.isFree(expansionVariable, true)) {
      polynomialExpr = F.evalExpandAll(polynomialExpr);
    }
    return coefficientList(polynomialExpr, listOfVariables);
  }

  @Override
  public int compareTo(final IExpr rhsExpr) {
    if (rhsExpr instanceof ASTSeriesData) {
      ASTSeriesData rhs = (ASTSeriesData) rhsExpr;
      int cp = expansionVariable.compareTo(rhs.expansionVariable);
      if (cp != 0) {
        return cp;
      }
      cp = expansionPoint.compareTo(rhs.expansionPoint);
      if (cp != 0) {
        return cp;
      }
      cp = exponentBound - rhs.exponentBound;
      if (cp != 0) {
        if (cp < 0) {
          return -1;
        }
        return 1;
      }
      cp = minExponent - rhs.minExponent;
      if (cp != 0) {
        if (cp < 0) {
          return -1;
        }
        return 1;
      }
      cp = puiseuxDenominator - rhs.puiseuxDenominator;
      if (cp != 0) {
        if (cp < 0) {
          return -1;
        }
        return 1;
      }
      return super.compareTo(rhsExpr);
    }
    return IExpr.compareHierarchy(this, rhsExpr);
  }

  /**
   * An upper bound of the degree in <code>x</code> of the numerator and the denominator of the
   * unexpanded rational function <code>f</code>, summed up.
   *
   * @return <code>-1</code> if <code>f</code> isn't built from sums, products and integer powers
   */
  private static long degreeBound(IExpr f, IExpr x) {
    if (f.isFree(x)) {
      return 0;
    }
    if (f.equals(x)) {
      return 1;
    }
    if (f.isPlus() || f.isTimes()) {
      long sum = 0;
      long max = 0;
      for (IExpr arg : (IAST) f) {
        long d = degreeBound(arg, x);
        if (d < 0) {
          return -1;
        }
        sum = Math.min(sum + d, Long.MAX_VALUE / 4);
        max = Math.max(max, d);
      }
      return f.isTimes() ? sum : max;
    }
    if (f.isPower() && f.exponent().isInteger()) {
      long e = Math.abs((long) f.exponent().toIntDefault());
      long d = degreeBound(f.base(), x);
      if (d < 0 || e > Integer.MAX_VALUE) {
        return -1;
      }
      return d > Long.MAX_VALUE / 4 / Math.max(e, 1) ? Long.MAX_VALUE / 4 : d * e;
    }
    return -1;
  }

  /**
   * The series of <code>f(this)</code>: the series of <code>f(y)</code> at the constant term of
   * this series, composed with this series.
   *
   * @param f the function, applied to a dummy variable
   * @return <code>null</code> if this series has a pole, or the series of <code>f</code> can't be
   *         computed or contains a logarithm of the dummy variable
   */
  public ASTSeriesData functionOfSeries(java.util.function.Function<IExpr, IExpr> f,
      EvalEngine engine) {
    for (int i = minExponent; i < 0; i++) {
      if (!coefficient(i).isZero()) {
        return null;
      }
    }
    final IExpr u0 = coefficient(0);
    int k = 1;
    while (k < truncateOrder && coefficient(k).isZero()) {
      k++;
    }
    if (k >= truncateOrder) {
      ASTSeriesData constant =
          new ASTSeriesData(expansionVariable, expansionPoint, 0, truncateOrder, puiseuxDenominator);
      constant.setCoeff(0, engine.evaluate(f.apply(u0)));
      return constant;
    }
    // (this - u0)^j is of the order k*j: the outer terms up to the truncation order are needed
    final int outerN = (truncateOrder + k - 1) / k;
    ISymbol y = F.Dummy("y");
    ASTSeriesData outer =
        seriesDataRecursive(engine.evaluate(f.apply(y)), y, u0, outerN, 0, engine);
    if (outer == null || !outer.isFreeOfCoefficients(y)) {
      return null;
    }
    return outer.compose(this);
  }

  /**
   * The series of <code>this^exponent</code> as <code>Exp(exponent*Log(this))</code>, for an
   * exponent which is no rational number: an inexact number, a symbol, an expression in the
   * variable of this series or a series in the same variable at the same point. If this series
   * vanishes at the point, the exponent has to vanish there too, and the coefficients contain
   * powers of <code>Log(x-x0)</code>.
   *
   * @return {@link F#NIL} if this series has a pole, vanishes at the point with an exponent which
   *         doesn't, or the series can't be computed
   */
  public @AllowNIL IExpr powerOfSeries(IExpr exponent, EvalEngine engine) {
    ASTSeriesData product = exponentTimesLog(exponent, engine);
    if (product == null) {
      return F.NIL;
    }
    ASTSeriesData result =
        product.expOfSeries(F.C1, F.Exp(product.coefficient(0)), product.truncateOrder, engine);
    if (result == null) {
      return F.NIL;
    }
    // the binomial coefficients of a constant exponent are products of its shifts
    final boolean binomial = exponent.isFree(expansionVariable);
    for (int i = result.minExponent; i < result.truncateOrder; i++) {
      engine.checkTimeLimit();
      IExpr c = result.coefficient(i);
      if (!c.isNumber() && !c.isZero()) {
        result.setCoeff(i,
            engine.evaluate(binomial ? F.Factor(F.Together(c)) : F.Expand(c)));
      }
    }
    return result.togetherRationalCoefficients(engine);
  }

  /**
   * The series of <code>exponent*Log(this)</code>, see {@link #powerOfSeries(IExpr, EvalEngine)}.
   *
   * @return <code>null</code> if this series has a pole, vanishes at the point with an exponent
   *         which doesn't, or the series can't be computed
   */
  private ASTSeriesData exponentTimesLog(IExpr exponent, EvalEngine engine) {
    int lead = minExponent;
    while (lead < truncateOrder && coefficient(lead).isZero()) {
      lead++;
    }
    if (lead >= truncateOrder || lead < 0 || lead > 0 && (exponent.isFree(expansionVariable)
        || expansionPoint.isInfinity() || expansionPoint.isNegativeInfinity())) {
      // a power of the variable with a constant exponent isn't a series in integer powers
      return null;
    }
    ASTSeriesData exponentSeries;
    if (exponent instanceof ASTSeriesData) {
      exponentSeries = (ASTSeriesData) exponent;
      if (!exponentSeries.expansionVariable.equals(expansionVariable)
          || !exponentSeries.expansionPoint.equals(expansionPoint)) {
        return null;
      }
    } else if (exponent.isFree(expansionVariable)) {
      exponentSeries = new ASTSeriesData(expansionVariable, expansionPoint, 0, truncateOrder,
          puiseuxDenominator);
      exponentSeries.setCoeff(0, exponent);
    } else {
      final int order = (truncateOrder + puiseuxDenominator - 1) / puiseuxDenominator;
      exponentSeries =
          seriesDataRecursive(exponent, expansionVariable, expansionPoint, order, 0, engine);
      if (exponentSeries == null) {
        return null;
      }
    }
    for (int i = exponentSeries.minExponent; i < exponentSeries.truncateOrder; i++) {
      if (!exponentSeries.coefficient(i).isSpecialsFree()) {
        // an infinite or indeterminate exponent has no power series
        return null;
      }
    }
    final ASTSeriesData log;
    if (lead > 0) {
      // Log(c*t^q*(1+...)) == q*Log(t) + Log(c) + Log(1+...) for t = x-x0; the exponent has to
      // vanish at the point, so that its product with Log(t) does
      if (!exponentSeries.coefficient(0).isZero()) {
        return null;
      }
      for (int i = exponentSeries.minExponent; i < 0; i++) {
        if (!exponentSeries.coefficient(i).isZero()) {
          return null;
        }
      }
      IExpr c = coefficient(lead);
      ASTSeriesData unit = shift(-lead, engine.evaluate(F.Power(c, F.CN1)), truncateOrder - lead);
      log = unit.functionOfSeries(F::Log, engine);
      if (log == null) {
        return null;
      }
      IExpr t = expansionPoint.isZero() ? expansionVariable
          : F.Subtract(expansionVariable, expansionPoint);
      log.setCoeff(0, engine.evaluate(F.Plus(log.coefficient(0),
          F.Times(F.QQ(lead, puiseuxDenominator), F.Log(t)), F.Log(c))));
    } else {
      log = functionOfSeries(F::Log, engine);
      if (log == null) {
        return null;
      }
    }
    return exponentSeries.timesPS(log);
  }

  public ASTSeriesData compose(ASTSeriesData series2) {
    return compose(series2, series2.truncateOrder, null);
  }

  /**
   * This series at an infinite point as a series at <code>0</code> in the reciprocal of the
   * variable: the index <code>i</code> stands for <code>x^(-i)</code>. The coefficients stay as they
   * are.
   */
  private ASTSeriesData inReciprocalVariable() {
    return new ASTSeriesData(expansionVariable, F.C0, minExponent, exponentBound, truncateOrder,
        puiseuxDenominator, new OpenIntToIExprHashMap<IExpr>(coefficientMap));
  }

  /**
   * <code>true</code> if the leading term of this series is a negative power of the small variable
   * <code>x-x0</code> or <code>1/x</code>.
   */
  private boolean isUnbounded() {
    final int lead = actualMinExponent(this);
    return F.isPresent(lead) && lead < 0;
  }

  /**
   * The coefficient <code>c</code> of a term with <code>argument</code> in place of the expansion
   * variable, <code>c</code> itself if it is free of the variable.
   *
   * @return <code>null</code> if the result isn't a series or free of the variable
   */
  private IExpr substitutedCoefficient(IExpr c, ASTSeriesData argument, EvalEngine engine) {
    if (argument == null) {
      return c;
    }
    if (c.isFree(expansionVariable)) {
      // f /. x -> g has already replaced the variable
      return c.isFree(y -> y instanceof ASTSeriesData, true) ? c : engine.evaluate(c);
    }
    final IExpr substituted = engine.evaluate(F.subst(c, expansionVariable, argument));
    return substituted instanceof ASTSeriesData
        || substituted.isFree(y -> y instanceof ASTSeriesData, true) ? substituted : null;
  }

  /**
   * The composition with a single term <code>c*x^(k/d)</code>, a rational <code>c</code> and
   * <code>k &gt; 0</code>: the coefficients move to the multiples of <code>k</code>.
   *
   * @param term the inner series without its constant term
   * @param truncate the result is truncated at this order or a lower one
   * @return <code>null</code> if <code>term</code> has another form
   */
  private ASTSeriesData composeMonomial(ASTSeriesData term, int truncate, EvalEngine engine) {
    final int k = term.minExponent;
    if (puiseuxDenominator != 1 || k <= 0 || term.coefficientMap.size() != 1
        || !term.coefficient(k).isRational()) {
      return null;
    }
    final IExpr c = term.coefficient(k);
    // (c*x^k+O(x)^t)^n == c^n*x^(n*k)+O(x)^((n-1)*k+t)
    long order = truncate;
    for (int n = minExponent; n < exponentBound; n++) {
      final IExpr coefficient = coefficient(n);
      if (coefficient instanceof ASTSeriesData) {
        return null;
      }
      if (n != 0 && !coefficient.isZero()) {
        order = Math.min(order, (n - 1L) * k + term.truncateOrder);
      }
    }
    if (order < Integer.MIN_VALUE || (long) minExponent * k < Integer.MIN_VALUE) {
      return null;
    }
    ASTSeriesData series = new ASTSeriesData(term.expansionVariable, term.expansionPoint, 0,
        (int) order, term.puiseuxDenominator);
    for (int n = minExponent; n < exponentBound && (long) n * k < order; n++) {
      final IExpr coefficient = coefficient(n);
      if (!coefficient.isZero()) {
        series.setCoeff(n * k, c.isOne() ? coefficient
            : engine.evaluate(F.Times(coefficient, F.Power(c, F.ZZ(n)))));
      }
    }
    return series;
  }

  /**
   * The composition of this series with <code>series2</code>, whose sum starts with the order
   * <code>truncate</code>: every term <code>c*(series2-x0)^p</code> lowers it to its own order.
   *
   * @param argument the series for the variable in the coefficients, like <code>Log(x)</code>;
   *        <code>null</code> to keep the coefficients
   */
  private ASTSeriesData compose(ASTSeriesData series2, int truncate, ASTSeriesData argument) {
    EvalEngine engine = EvalEngine.get();
    IExpr coeff0 = series2.coefficient(0);
    if (!coeff0.equals(expansionPoint)) {
      Errors.printMessage(S.SeriesData, "error", F.List("Constant " + coeff0 + " of series "
          + series2 + " unequals point " + expansionPoint + " of series " + this));
      return null;
    }
    ASTSeriesData series = new ASTSeriesData(series2.expansionVariable, series2.expansionPoint, 0,
        truncate, series2.puiseuxDenominator);
    ASTSeriesData x0Term;
    if (expansionPoint.isZero()) {
      x0Term = series2;
    } else {
      x0Term = series2.subtract(expansionPoint);
    }
    if (argument == null) {
      ASTSeriesData monomialSeries = composeMonomial(x0Term, truncate, engine);
      if (monomialSeries != null) {
        return monomialSeries;
      }
    }
    for (int n = minExponent; n < exponentBound; n++) {
      IExpr temp = substitutedCoefficient(coefficient(n), argument, engine);
      if (temp == null) {
        return null;
      }
      if (!temp.isZero()) {
        IRational p =
            puiseuxDenominator == 1 ? F.QQ(n, 1) : F.QQ(n, puiseuxDenominator).normalize();
        IExpr sExpr = x0Term.powerSeries(p, engine);
        if (sExpr instanceof ASTSeriesData) {
          ASTSeriesData s = (ASTSeriesData) sExpr;
          s = s.times(temp);
          series = series.plusPS(s);
        } else if (sExpr.isPresent()) {
          ASTSeriesData constSeries = new ASTSeriesData(series2.expansionVariable,
              series2.expansionPoint, 0, truncate, series2.puiseuxDenominator);
          if (temp instanceof ASTSeriesData) {
            constSeries = ((ASTSeriesData) temp).times(sExpr);
          } else {
            constSeries.setCoeff(0, engine.evaluate(F.Times(sExpr, temp)));
          }
          series = series.plusPS(constSeries);
        }
      }
    }

    return series;
  }

  /**
   * Compose this (outer) series with the given inner {@code series2}, mirroring
   * {@code ComposeSeries} truncation semantics.
   *
   * <p>
   * This differs from {@link #compose(ASTSeriesData)} only in the truncation order: when the inner
   * series has a leading exponent {@code v > 1}, the substitution {@code y -> g} stretches the
   * outer remainder {@code O(y^outerTruncate)} to a lower effective order than straightforward
   * arithmetic keeps. Truncates the composed series at order {@code outerTruncate + (v - 1)} in the
   * inner series' (integer) exponent units, for {@code v == 1} at {@code outerTruncate}; Puiseux
   * series at the order of the outer remainder.
   *
   * <p>
   * This is intended for the user-facing {@code ComposeSeries} built-in only, where the outer
   * series carries a fixed, user-supplied truncation order. The internal composition path used
   * while expanding {@code Series(f(g(x)), ...)} must keep the full precision and therefore calls
   * {@link #compose(ASTSeriesData)} directly.
   */
  public ASTSeriesData composeCapped(ASTSeriesData series2) {
    if (expansionPoint.isDirectedInfinity()) {
      return series2.isUnbounded()
          ? inReciprocalVariable().composeCapped(series2.inverse(), series2)
          : null;
    }
    return composeCapped(series2, series2);
  }

  private ASTSeriesData composeCapped(ASTSeriesData series2, ASTSeriesData argument) {
    ASTSeriesData series = compose(series2, series2.truncateOrder, argument);
    if (series == null) {
      return null;
    }
    ASTSeriesData x0Term = expansionPoint.isZero() ? series2 : series2.subtract(expansionPoint);
    int v = x0Term.minExponent;
    while (v < x0Term.truncateOrder && x0Term.coefficient(v).isZero()) {
      v++;
    }
    if (v >= x0Term.truncateOrder || v < 1) {
      return series;
    }
    if (puiseuxDenominator != 1 || series2.puiseuxDenominator != 1
        || series.puiseuxDenominator != 1) {
      // the remainder O(x)^(truncateOrder/d1) of this series with x ~ y^(v/d2)
      long bound = Math.floorDiv((long) truncateOrder * v * series.puiseuxDenominator,
          (long) puiseuxDenominator * series2.puiseuxDenominator);
      return bound < series.truncateOrder ? series.cappedAt((int) bound) : series;
    }
    // the remainder of this series: O(x)^n is O(y)^(n+v-1), for v == 1 O(y)^n; never beyond the
    // exact O(y)^(n*v), which is lower for a Laurent series with n < 1
    int newTruncate = (int) Math.min((long) truncateOrder + (v - 1), (long) truncateOrder * v);
    if (newTruncate < series.truncateOrder) {
      return series.cappedAt(newTruncate);
    }
    return series;
  }

  /**
   * A copy of this series with the smaller truncation order <code>newTruncate</code>: the
   * coefficients from <code>newTruncate</code> on are dropped.
   */
  private ASTSeriesData cappedAt(int newTruncate) {
    int newMin = Math.min(minExponent, newTruncate);
    ASTSeriesData capped = new ASTSeriesData(expansionVariable, expansionPoint, newMin,
        newTruncate, puiseuxDenominator);
    for (int i = minExponent; i < newTruncate; i++) {
      IExpr c = coefficient(i);
      if (c != null && !c.isZero()) {
        capped.setCoeff(i, c);
      }
    }
    return capped;
  }

  /**
   * The series <code>f(g)</code> of this series <code>f</code> in which the expansion variable is
   * replaced by the series <code>g</code>, as in <code>f /. x -> g</code>. For the valuation
   * <code>v</code> of <code>g - x0</code> the remainder <code>O(x)^n</code> of <code>f</code> is
   * taken as <code>O(y)^(n+v-1)</code>, the order of {@link #composeCapped(ASTSeriesData)}, and as
   * <code>O(y)^(n*v)</code> for Puiseux series.
   *
   * @param inner the series <code>g</code>; it must tend to the expansion point of this series
   * @return <code>null</code> if <code>g</code> doesn't tend to the expansion point of this series
   */
  public ASTSeriesData composeSubstituted(ASTSeriesData inner) {
    if (expansionPoint.isDirectedInfinity()) {
      return inner.isUnbounded()
          ? inReciprocalVariable().composeSubstituted(inner.inverse(), inner)
          : null;
    }
    return composeSubstituted(inner, inner);
  }

  private ASTSeriesData composeSubstituted(ASTSeriesData inner, ASTSeriesData argument) {
    if (inner.minExponent < 0 || !inner.coefficient(0).equals(expansionPoint)) {
      return null;
    }
    int v = 1;
    while (v < inner.truncateOrder && inner.coefficient(v).isZero()) {
      v++;
    }
    if (v >= inner.truncateOrder) {
      return null;
    }
    // the remainder O(x)^(truncateOrder/d1) of this series in the units 1/d2 of the inner series:
    // a power (x-x0)^p keeps the relative order of the inner series, which may reach further than
    // the inner series itself, x^2 with x == t+t^2+O(t)^5 is t^2+2*t^3+t^4+O(t)^6
    long outer = Math.floorDiv((long) truncateOrder * v, puiseuxDenominator);
    int truncate = (int) Math.max(inner.truncateOrder, Math.min(outer, Integer.MAX_VALUE / 2));
    ASTSeriesData series = compose(inner, truncate, argument);
    if (series == null) {
      return null;
    }
    long bound;
    if (puiseuxDenominator == 1 && inner.puiseuxDenominator == 1
        && series.puiseuxDenominator == 1) {
      // O(x)^n is O(y)^(n+v-1), as in ComposeSeries, but never beyond the exact O(y)^(n*v)
      bound = Math.min((long) truncateOrder + v - 1, (long) truncateOrder * v);
    } else {
      // O(x)^(truncateOrder/d1) of this series with x ~ y^(v/d2)
      long numerator = (long) truncateOrder * v * series.puiseuxDenominator;
      long denominator = (long) puiseuxDenominator * inner.puiseuxDenominator;
      bound = Math.floorDiv(numerator, denominator);
    }
    if (bound < series.truncateOrder) {
      return series.cappedAt((int) bound);
    }
    return series;
  }

  private IExpr computeGeneralLagrangeCoefficient(int n, ASTSeriesData fDivX, EvalEngine engine) {
    ASTSeriesData fDivXPowerNeg = fDivX.powerSeries(-n);
    IExpr lagrangeCoefficient =
        engine.evaluate(F.Together(F.ExpandAll(fDivXPowerNeg.coefficient(n - 1).divide(F.ZZ(n)))));
    return lagrangeCoefficient;
  }

  /**
   * Calculate the <code>n</code>-th coefficient <code>b_n</code> of the compositional inverse
   * (series reversion) <code>f^(-1)(x)</code> in closed form using the partial Bell polynomials
   * ({@link BellY}).
   *
   * <p>
   * With <code>f(x) = Sum_{i&gt;=1} a_i x^i</code> (<code>a_1 != 0</code>) the Lagrange-Bürmann
   * inversion theorem gives <code>b_n = (1/n) [x^(n-1)] (x/f(x))^n</code>. Writing
   * <code>x/f(x) = (1/a_1) (1 + Sum_{j&gt;=1} d_j x^j)^(-1)</code> with
   * <code>d_j = a_{j+1}/a_1</code> and expanding <code>(1 + h(x))^(-n)</code> with Faà di Bruno's
   * formula yields the closed form:
   *
   * <pre>
   * b_n = 1 / (n * a_1^n * (n-1)!)
   *       * Sum_{k=1..n-1} (-1)^k * (n+k-1)!/(n-1)! * BellY(n-1, k, {1!*d_1, 2!*d_2, ...})
   * </pre>
   *
   * @param n the (positive) coefficient index
   * @param engine the evaluation engine
   * @return the closed-form coefficient or {@link F#NIL} if it can't be computed
   */
  private IExpr computeBellYLagrangeCoefficient(int n, EvalEngine engine) {
    IExpr a1 = getCoeffSafe(1);
    if (a1.isZero()) {
      return F.NIL;
    }
    if (n == 1) {
      return engine.evaluate(a1.inverse());
    }

    final IExpr a1Inverse = engine.evaluate(a1.inverse());
    final int m = n - 1;
    IASTAppendable sum = F.PlusAlloc(m);
    for (int k = 1; k <= m; k++) {
      final int varsSize = m - k + 1;
      IASTAppendable vars = F.ListAlloc(varsSize);
      for (int j = 1; j <= varsSize; j++) {
        // j! * d_j = j! * a_{j+1} / a_1
        IExpr dj = engine.evaluate(F.Times(F.Factorial(F.ZZ(j)), getCoeffSafe(j + 1), a1Inverse));
        vars.append(dj);
      }
      IExpr bell = BellY.bellY(m, k, vars, F.NIL, engine);
      if (!bell.isZero()) {
        // F^(k)(0) = (-1)^k * (n+k-1)! / (n-1)! for F(u) = (1+u)^(-n)
        IExpr fDerivative = F.Times(F.Power(F.CN1, F.ZZ(k)),
            F.Divide(F.Factorial(F.ZZ(n + k - 1)), F.Factorial(F.ZZ(n - 1))));
        sum.append(F.Times(fDerivative, bell));
      }
    }

    IExpr prefactor =
        F.Power(F.Times(F.ZZ(n), F.Power(a1, F.ZZ(n)), F.Factorial(F.ZZ(n - 1))), F.CN1);
    return engine.evaluate(F.Together(F.ExpandAll(F.Times(prefactor, sum))));
  }

  private IExpr computeLagrangeCoefficient(int n, ASTSeriesData fDivXAST, EvalEngine engine) {
    if (n == 1) {
      return getCoeffSafe(1).inverse();
    }
    // Closed-form combinatorial coefficient via partial Bell polynomials (BellY).
    IExpr bellYCoefficient = computeBellYLagrangeCoefficient(n, engine);
    if (bellYCoefficient.isPresent()) {
      return bellYCoefficient;
    }
    // Fallback: generic (f(x)/x)^(-n) power-series based computation.
    return computeGeneralLagrangeCoefficient(n, fDivXAST, engine);
  }

  @Override
  public ASTSeriesData copy() {
    return new ASTSeriesData(expansionVariable, expansionPoint, minExponent, exponentBound,
        truncateOrder, puiseuxDenominator, new OpenIntToIExprHashMap<IExpr>(coefficientMap));
  }

  @Override
  public IASTAppendable copyAppendable() {
    // An appendable copy is asked for in order to write into it, and a series cannot hold
    // arbitrary contents: the coefficients are a map rather than a list. So the copy has to be
    // the plain expression this series is equivalent to, exactly as setAtCopy() below falls back
    // to it for the same reason. Answering NIL instead broke the contract every caller assumes -
    // Operate, Map, MapAll, Rest, Most, Append, Prepend, Delete and Insert all wrote into the
    // result without testing it and leaked the NIL into an expression.
    return toPlainAST().copyAppendable();
  }

  /**
   * The plain expression this series is equivalent to,
   * <code>SeriesData(variable, point, coefficients, min, order, denominator)</code>.
   *
   * <p>
   * A series answers a {@link #size()} of seven and serves every one of those positions from
   * {@link #get(int)}, so the generic parts of the engine treat it as an ordinary six argument
   * expression - they apply a new head to it, replace an argument, sort it. It cannot actually hold
   * the result of any of those: the coefficients are a map rather than a list, and the last three
   * arguments are machine integers. Where a write does not fit, the series gives up being a series
   * rather than refusing the write, and this is what it becomes.
   */
  public IASTMutable toPlainAST() {
    return F.function(head(), arg1(), arg2(), arg3(), arg4(), arg5(), F.ZZ(puiseuxDenominator));
  }

  /**
   * A copy with one element replaced.
   *
   * <p>
   * The inherited version copies and writes into the copy, and a series copy is another series,
   * which throws for anything it cannot store - an {@code IndexOutOfBoundsException} escaping from
   * <code>Apply(0, SeriesData(...))</code> and <code>Total(SeriesData(...))</code> among others.
   * Replacing the head, or an argument with something of the wrong kind, simply means the answer is
   * no longer a series.
   */
  @Override
  public IASTMutable setAtCopy(int i, IExpr expr) {
    if (i > 0 && i < size()) {
      try {
        ASTSeriesData series = copy();
        series.set(i, expr);
        return series;
      } catch (IndexOutOfBoundsException iobe) {
        // does not fit the series representation, fall through to the plain expression
      }
    }
    IASTMutable plain = toPlainAST();
    plain.set(i, expr);
    return plain;
  }

  @Override
  public IASTAppendable copyAppendable(int additionalCapacity) {
    return toPlainAST().copyAppendable(additionalCapacity);
  }

  /** The largest degree in the logarithm for which a coefficient is integrated. */
  private static final int MAX_LOG_DEGREE = 64;

  /** Add <code>value</code> to the coefficient at <code>index</code>, below the order term. */
  private void addCoeff(int index, IExpr value, EvalEngine engine) {
    if (index < truncateOrder) {
      final IExpr old = coefficient(index);
      final IExpr sum = engine.evaluate(old.isZero() ? value : F.Plus(old, value));
      if (!old.isZero() || !sum.isZero()) {
        setCoeff(index, sum);
      }
    }
  }

  /** <code>x-x0</code> at a finite point and <code>x</code> at infinity. */
  private IExpr localVariable(EvalEngine engine) {
    return expansionPoint.isZero() || expansionPoint.isDirectedInfinity() ? expansionVariable
        : engine.evaluate(F.Subtract(expansionVariable, expansionPoint));
  }

  /**
   * <code>w*D(c, w)</code> for a coefficient <code>c</code> which depends on
   * <code>w = x-x0</code> (<code>w = x</code> at infinity) only by logarithms like
   * <code>Log(w)</code> or <code>Log(3*w^2)</code>, so that the result depends on <code>w</code> in
   * the same way: <code>2*Log(w)</code> for <code>Log(w)^2</code>. The derivative of
   * <code>c*w^p</code> is <code>(p*c + w*D(c, w))*w^(p-1)</code>. A sector of the plane like
   * <code>Floor(Arg(w)/(2*Pi))</code> is a constant.
   *
   * @return {@link F#NIL} for another dependency on <code>w</code>
   */
  private @AllowNIL IExpr scaledLogDerivative(IExpr c, EvalEngine engine) {
    if (c.isFree(expansionVariable)) {
      return F.C0;
    }
    final ISymbol w = F.Dummy("w");
    IExpr local = c;
    if (expansionPoint.isDirectedInfinity() || expansionPoint.isZero()) {
      local = F.subst(c, expansionVariable, w);
    } else {
      local = engine.evaluate(F.subst(c, expansionVariable, F.Plus(w, expansionPoint)));
    }
    final java.util.Map<IExpr, IExpr> sectors = new HashMap<IExpr, IExpr>();
    local = F.subst(local, y -> {
      if ((y.isAST(S.Floor) || y.isAST(S.Arg)) && !y.isFree(w)) {
        return sectors.computeIfAbsent(y, key -> F.Dummy("s" + sectors.size() + "$"));
      }
      return F.NIL;
    });
    if (!isLogarithmic(local, w)) {
      return F.NIL;
    }
    IExpr derivative = engine.evaluate(F.Expand(F.Times(w, F.D(local, w))));
    if (!isLogarithmic(derivative, w)) {
      return F.NIL;
    }
    for (java.util.Map.Entry<IExpr, IExpr> sector : sectors.entrySet()) {
      derivative = F.subst(derivative, sector.getValue(), sector.getKey());
    }
    return engine.evaluate(F.subst(derivative, w, localVariable(engine)));
  }

  /** <code>true</code> if <code>w</code> is only in the arguments of logarithms. */
  private static boolean isLogarithmic(IExpr expr, IExpr w) {
    if (expr.isLog() || expr.isFree(w, true)) {
      return true;
    }
    return expr.isAST() && !expr.equals(w) && expr.head().isFree(w, true)
        && ((IAST) expr).forAll(arg -> isLogarithmic(arg, w));
  }

  /** <code>D(c, y)</code> where the logarithms with the expansion variable are constants. */
  private IExpr partialDerivative(IExpr c, IExpr y, EvalEngine engine) {
    final java.util.Map<IExpr, IExpr> logs = new HashMap<IExpr, IExpr>();
    final IExpr constant =
        F.subst(c, e -> !e.isAST() || e.isFree(expansionVariable) || !(e.isLog()
            || e.isAST(S.Floor) || e.isAST(S.Arg)) ? F.NIL
                : logs.computeIfAbsent(e, key -> F.Dummy("l" + logs.size() + "$")));
    IExpr derivative = engine.evaluate(F.D(constant, y));
    for (java.util.Map.Entry<IExpr, IExpr> log : logs.entrySet()) {
      derivative = F.subst(derivative, log.getValue(), log.getKey());
    }
    return engine.evaluate(derivative);
  }

  /**
   * The coefficient <code>q</code> with <code>Integrate(c*w^e, w) == q*w^(e+1)</code> for a
   * coefficient <code>c</code> with logarithms of <code>w</code>, see
   * {@link #scaledLogDerivative(IExpr, EvalEngine)}: <code>(e+1)*q + w*D(q, w) == c</code>.
   *
   * @return {@link F#NIL} if <code>c</code> isn't a polynomial in the logarithms
   */
  private @AllowNIL IExpr integratedCoefficient(IExpr c, IExpr e, EvalEngine engine) {
    final IExpr m = engine.evaluate(F.Plus(e, F.C1));
    if (c.isFree(expansionVariable)) {
      return m.isZero() ? F.Times(c, F.Log(localVariable(engine))) : F.Divide(c, m);
    }
    if (!m.isZero()) {
      IASTAppendable sum = F.PlusAlloc(4);
      IExpr derivative = c;
      for (int k = 1; k <= MAX_LOG_DEGREE; k++) {
        sum.append(F.Times(F.ZZ((k & 1) == 0 ? -1 : 1), derivative, F.Power(m, F.ZZ(-k))));
        derivative = scaledLogDerivative(derivative, engine);
        if (derivative.isNIL()) {
          return F.NIL;
        }
        if (derivative.isZero()) {
          return F.Expand(sum);
        }
      }
      return F.NIL;
    }
    // Integrate(p(l)/w, w) == Integrate(p(l), l)/s for a logarithm l with w*D(l, w) == s
    final IExpr[] log = {null};
    final ISymbol l = F.Dummy("l");
    final IExpr polynomial = F.subst(c, y -> {
      if (y.isLog() && !y.isFree(expansionVariable) && (log[0] == null || log[0].equals(y))) {
        log[0] = y;
        return l;
      }
      return F.NIL;
    });
    if (log[0] == null || !polynomial.isFree(expansionVariable) || !polynomial.isPolynomial(l)) {
      return F.NIL;
    }
    final IExpr slope = scaledLogDerivative(log[0], engine);
    if (slope.isNIL() || slope.isZero() || !slope.isFree(expansionVariable)) {
      return F.NIL;
    }
    final IExpr integral = engine.evaluate(F.Integrate(polynomial, l));
    if (!integral.isFree(S.Integrate, true)) {
      return F.NIL;
    }
    return F.Divide(F.subst(integral, l, log[0]), slope);
  }

  /**
   * A series without coefficients, whose exponent bounds are those of this series moved by
   * <code>shift</code> indices.
   */
  private ASTSeriesData shiftedOrder(int shift) {
    return new ASTSeriesData(expansionVariable, expansionPoint, minExponent + shift,
        minExponent + shift, truncateOrder + shift, puiseuxDenominator,
        new OpenIntToIExprHashMap<IExpr>());
  }

  /**
   * Differentiation of a power series.
   *
   * @param x the variable
   */
  public ASTSeriesData derive(IExpr x) {
    EvalEngine engine = EvalEngine.get();
    if (this.expansionVariable.equals(x)) {
      if (truncateOrder >= minExponent) {
        // a power (x-x0)^p becomes p*(x-x0)^(p-1); at infinity the index i is the exponent of 1/x
        final boolean atInfinity = expansionPoint.isDirectedInfinity();
        final int shift = atInfinity ? puiseuxDenominator : -puiseuxDenominator;
        ASTSeriesData series = shiftedOrder(shift);
        for (int i = minExponent; i < exponentBound; i++) {
          IExpr coeff = this.coefficient(i);
          if (coeff != null && !coeff.isZero()) {
            final IExpr p = F.QQ(atInfinity ? -i : i, puiseuxDenominator).normalize();
            IExpr shifted = F.Times(coeff, p);
            if (!coeff.isFree(x)) {
              final IExpr scaled = scaledLogDerivative(coeff, engine);
              if (scaled.isPresent()) {
                shifted = F.Plus(shifted, scaled);
              } else {
                series.addCoeff(i, F.D(coeff, x), engine);
              }
            }
            series.addCoeff(i + shift, shifted, engine);
          }
        }
        return series;
      }
      return new ASTSeriesData(x, expansionPoint, 0, 0, puiseuxDenominator);
    } else {
      // Check if the expansion point depends on x.
      IExpr dx0 = expansionPoint.isFree(x, true) ? F.C0 : engine.evaluate(F.D(expansionPoint, x));

      if (dx0.isZero()) {
        // Expansion point is free of x — only differentiate the coefficients.
        ASTSeriesData result = new ASTSeriesData(expansionVariable, expansionPoint, minExponent,
            exponentBound, truncateOrder, puiseuxDenominator, new OpenIntToIExprHashMap<IExpr>());
        boolean hasNonZero = false;
        for (int i = minExponent; i < exponentBound; i++) {
          IExpr coeff = this.coefficient(i);
          if (coeff != null && !coeff.isZero()) {
            IExpr dCoeff = engine.evaluate(F.D(coeff, x));
            result.setCoeff(i, dCoeff);
            if (!dCoeff.isZero()) {
              hasNonZero = true;
            }
          }
        }
        if (!hasNonZero) {
          ASTSeriesData zeroSeries = new ASTSeriesData(expansionVariable, expansionPoint, 0,
              truncateOrder, puiseuxDenominator);
          zeroSeries.setCoeff(0, F.C0);
          return zeroSeries;
        }
        return result;
      }

      // Expansion point depends on x — apply the full chain rule:
      // d/dx[ c_i * (t - x0(x))^(i/den) ]
      // = D(c_i, x) * (t-x0)^(i/den)
      // - c_i * (i/den) * D(x0,x) * (t-x0)^((i-den)/den)
      //
      // The shift-down (second) term reduces the effective truncation by one Puiseux
      // step: we would need the coefficient c_{nmax} to complete the term at index
      // nmax-1 in the output, but that coefficient is part of the O() remainder.
      int newTrunc = truncateOrder - puiseuxDenominator;
      int newMin = minExponent - puiseuxDenominator;

      // Degenerate: no room left — return a pure O() remainder.
      if (newTrunc <= newMin) {
        return new ASTSeriesData(expansionVariable, expansionPoint, newTrunc, newTrunc,
            puiseuxDenominator);
      }

      // Start with an empty series; setCoeff() will track minExponent/exponentBound.
      ASTSeriesData result = new ASTSeriesData(expansionVariable, expansionPoint, newMin, newMin,
          newTrunc, puiseuxDenominator, new OpenIntToIExprHashMap<IExpr>());

      for (int i = minExponent; i < exponentBound; i++) {
        IExpr coeff = this.coefficient(i);
        if (coeff == null || coeff.isZero()) {
          continue;
        }

        // Term 1: D(c_i, x) at index i — only if i is still within the new truncation. A logarithm
        // of t-x0(x) in the coefficient is differentiated in the second term.
        final IExpr scaled = scaledLogDerivative(coeff, engine);
        if (i < newTrunc) {
          IExpr dCoeff = engine.evaluate(scaled.isPresent() ? partialDerivative(coeff, x, engine)
              : F.D(coeff, x));
          if (!isEffectivelyZero(dCoeff)) {
            IExpr existing = result.coefficient(i);
            IExpr combined =
                isEffectivelyZero(existing) ? dCoeff : engine.evaluate(F.Plus(existing, dCoeff));
            result.setCoeff(i, combined);
          }
        }

        // Term 2: -c_i * (i/den) * D(x0,x) at shifted index i-den.
        int shiftedIdx = i - puiseuxDenominator;
        IExpr multiplier =
            puiseuxDenominator == 1 ? F.ZZ(i) : F.QQ(i, puiseuxDenominator).normalize();
        IExpr chainTerm = engine.evaluate(F.Times(F.CN1, dx0,
            F.Plus(F.Times(coeff, multiplier), scaled.orElse(F.C0))));
        if (!isEffectivelyZero(chainTerm)) {
          IExpr existing = result.coefficient(shiftedIdx);
          IExpr combined = isEffectivelyZero(existing) ? chainTerm
              : engine.evaluate(F.Plus(existing, chainTerm));
          result.setCoeff(shiftedIdx, combined);
        }
      }

      // If all terms cancelled (e.g. Taylor series around x0(x)), return the canonical
      // empty O() series at the new truncation
      if (isEffectivelyZero(result)) {
        return new ASTSeriesData(expansionVariable, expansionPoint, newTrunc, newTrunc,
            puiseuxDenominator);
      }
      return result;
    }

  }

  /**
   * Division of two power series, with the assumption that the second one is invertible. If the
   * second series is not invertible, it tries to find the leading exponent of each series and
   * perform the division accordingly, which may still succeed if the leading coefficient of the
   * divisor is a unit.
   * 
   * @param ps the divisor power series
   * @return the quotient power series, or throws ArithmeticException if the division cannot be
   *         performed due to non-unit
   */
  public ASTSeriesData dividePS(ASTSeriesData ps) throws ArithmeticException {
    if (ps.isNonZero()) {
      ASTSeriesData inverse = timesPS(ps.inverse());
      if (inverse != null) {
        return inverse;
      }
    }

    // Find the actual leading (minimum non-zero) exponent of each series
    int m = minExponent;
    while (m < exponentBound && coefficient(m).isZero()) {
      m++;
    }
    int n = ps.minExponent;
    while (n < ps.exponentBound && ps.coefficient(n).isZero()) {
      n++;
    }

    if (n >= ps.exponentBound) {
      throw new ArithmeticException("division by zero series");
    }
    if (m >= exponentBound) {
      return new ASTSeriesData(expansionVariable, expansionPoint, 0, 1, puiseuxDenominator);
    }
    if (!ps.coefficient(n).isUnit()) {
      throw new ArithmeticException(
          "division by non unit coefficient " + ps.coefficient(n) + ", n = " + n);
    }
    ASTSeriesData st, sps, q, sq;
    if (m == 0) {
      st = this;
    } else {
      st = this.shift(-m);
    }
    if (n == 0) {
      sps = ps;
    } else {
      sps = ps.shift(-n);
    }
    q = st.timesPS(sps.inverse());
    if (m == n) {
      sq = q;
    } else {
      sq = q.shift(m - n);
    }
    return sq;
  }


  @Override
  public boolean equals(final Object obj) {
    if (obj instanceof ASTSeriesData) {
      if (obj == this) {
        return true;
      }
      ASTSeriesData that = (ASTSeriesData) obj;
      if (!expansionVariable.equals(that.expansionVariable)) {
        return false;
      }
      if (!expansionPoint.equals(that.expansionPoint)) {
        return false;
      }
      if (minExponent != that.minExponent) {
        return false;
      }
      if (puiseuxDenominator != that.puiseuxDenominator) {
        return false;
      }
      if (truncateOrder != that.truncateOrder) {
        return false;
      }
      if (coefficientMap.equals(that.coefficientMap)) {
        return true;
      }
      // the longer of the two coefficient ranges: 1+O(x)^4 isn't 1+x+O(x)^4
      final int bound = Math.max(exponentBound, that.exponentBound);
      for (int i = minExponent; i < bound; i++) {
        if (!coefficient(i).equals(that.coefficient(i))) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  @Override
  public IExpr evalEvaluate(EvalEngine engine) {
    return F.NIL;
  }

  @Override
  public IExpr evaluate(EvalEngine engine) {
    if (expansionVariable instanceof ASTSeriesData) {
      // f /. x -> g with a series g: the composition f(g)
      ASTSeriesData outer = new ASTSeriesData(F.Dummy("x"), expansionPoint, minExponent,
          exponentBound, truncateOrder, puiseuxDenominator,
          new OpenIntToIExprHashMap<IExpr>(coefficientMap));
      return outer.composeOrMessage((ASTSeriesData) expansionVariable, this, engine);
    }
    if (expansionVariable.isNumber()) {
      // a number like 2 or 1.5
      return valueAtNumber(expansionVariable, engine);
    }
    if (expansionVariable.isPlus() || expansionVariable.isTimes() || expansionVariable.isList()
        || expansionVariable.isNumericFunction(true)) {
      // f /. x -> 3*y, a list or a constant like Pi or Sqrt(2)
      // First argument `1` is not a valid variable.
      Errors.printMessage(S.SeriesData, "sdatv", F.list(expansionVariable), engine);
    }
    return evaluateCoefficients(engine);
  }

  /**
   * This series with evaluated coefficients: a replacement like <code>series /. a -> 2</code>
   * writes into them.
   *
   * @return {@link F#NIL} if no coefficient changes
   */
  private @AllowNIL IExpr evaluateCoefficients(EvalEngine engine) {
    ASTSeriesData result = null;
    for (int i = minExponent; i < exponentBound; i++) {
      final IExpr c = coefficient(i);
      if (c.isAST() || c.isSymbol()) {
        final IExpr value = engine.evaluateNIL(c);
        if (value.isPresent()) {
          if (result == null) {
            result = copy();
          }
          result.setCoeff(i, value);
        }
      }
    }
    if (result != null && puiseuxDenominator == 1
        && !result.isFreeOfCoefficients(expansionVariable)) {
      return result.withoutNestedSeries();
    }
    return result == null ? F.NIL : result;
  }

  /**
   * This series, with the coefficients which are series in the same variable at the same point
   * multiplied by their power and added: <code>x + a*x^2 + O(x)^3</code> for
   * <code>a == 1 + O(x)</code> is <code>x + x^2 + O(x)^3</code>.
   */
  private ASTSeriesData withoutNestedSeries() {
    ASTSeriesData plain = copy();
    ASTSeriesData sum = null;
    for (int i = minExponent; i < exponentBound; i++) {
      final IExpr c = coefficient(i);
      if (c instanceof ASTSeriesData && ((ASTSeriesData) c).puiseuxDenominator == 1
          && ((ASTSeriesData) c).expansionVariable.equals(expansionVariable)
          && ((ASTSeriesData) c).expansionPoint.equals(expansionPoint)) {
        plain.setCoeff(i, F.C0);
        final ASTSeriesData term = ((ASTSeriesData) c).shift(i);
        sum = sum == null ? term : sum.plusPS(term);
      }
    }
    return sum == null ? this : plain.plusPS(sum);
  }

  /**
   * The value of this series about the point <code>0</code> with the number <code>value</code>
   * substituted for its variable. At <code>1</code> every power of the variable is 1 and the value
   * is the sum of the coefficients; at <code>0</code> each term <code>c*0^k</code> and the order
   * term <code>0^n</code> are evaluated, so a constant term gives <code>Indeterminate</code>.
   * Anywhere else, or about another point, the truncated series has no value: a message is printed
   * and the result is <code>Indeterminate</code>.
   */
  private IExpr valueAtNumber(IExpr value, EvalEngine engine) {
    if (expansionPoint.isZero() && value.isNumber()) {
      if (value.isZero()) {
        IASTAppendable sum = F.PlusAlloc(coefficientMap.size() + 1);
        for (int i = minExponent; i < exponentBound; i++) {
          IExpr c = coefficient(i);
          if (!c.isZero()) {
            sum.append(F.Times(c, F.Power(value, F.QQ(i, puiseuxDenominator))));
          }
        }
        sum.append(F.Power(value, F.QQ(truncateOrder, puiseuxDenominator)));
        return engine.evaluate(sum.oneIdentity0());
      }
      if (value.isOne()) {
        IASTAppendable sum = F.PlusAlloc(coefficientMap.size());
        for (int i = minExponent; i < exponentBound; i++) {
          IExpr c = coefficient(i);
          if (!c.isZero()) {
            sum.append(c);
          }
        }
        IExpr total = sum.oneIdentity0();
        // an inexact 1.0 gives an inexact value
        return engine.evaluate(value.isInexactNumber() ? F.Times(total, value) : total);
      }
    }
    // Attempt to evaluate a series at the number `1`. Returning Indeterminate.
    Errors.printMessage(S.SeriesData, "ssdn", F.List(value), engine);
    return S.Indeterminate;
  }

  /**
   * The composition of this series (in a dummy variable) with the series <code>inner</code>, see
   * {@link #composeSubstituted(ASTSeriesData)}. If the constant term of <code>inner</code> isn't
   * the expansion point of this series a message is printed.
   *
   * @param whole the series with <code>inner</code> as its variable, for the message
   * @return {@link F#NIL} if the series can't be composed
   */
  public @AllowNIL IExpr composeOrMessage(ASTSeriesData inner, IExpr whole, EvalEngine engine) {
    ASTSeriesData composed = composeSubstituted(inner);
    if (composed != null) {
      return composed;
    }
    if (expansionPoint.isDirectedInfinity() ? !inner.isUnbounded()
        : inner.minExponent < 0 || !inner.coefficient(0).equals(expansionPoint)) {
      // The constant term of series `1` does not match the expansion point of `2`.
      Errors.printMessage(S.SeriesData, "scmp", F.list(inner, whole), engine);
    }
    return F.NIL;
  }

  public IExpr expansionPoint() {
    return expansionPoint;
  }

  public IExpr expansionVariable() {
    return expansionVariable;
  }

  public int exponentBound() {
    return exponentBound;
  }

  @Override
  public String fullFormString() {
    // Explicitly build the string to guarantee strict InputForm/FullForm propagation,
    // avoiding the intermediate toSeriesData() AST which can be intercepted by OutputForm rules.
    StringBuilder buf = new StringBuilder();
    buf.append("SeriesData(");
    buf.append(expansionVariable.fullFormString()).append(",");
    buf.append(expansionPoint.fullFormString()).append(",");
    buf.append(arg3().fullFormString()).append(",");
    buf.append(minExponent).append(",");
    buf.append(truncateOrder).append(",");
    buf.append(puiseuxDenominator).append(")");
    return buf.toString();
  }


  @Override
  public IExpr get(int location) {
    if (location >= 0 && location <= 7) {
      switch (location) {
        case 0:
          return head();
        case 1:
          return arg1();
        case 2:
          return arg2();
        case 3:
          return arg3();
        case 4:
          return arg4();
        case 5:
          return arg5();
        case 6:
          return F.ZZ(puiseuxDenominator);
      }
    }
    throw new IndexOutOfBoundsException("Index: " + Integer.valueOf(location) + ", Size: 1");
  }

  private IExpr getCoeffSafe(int index) {
    IExpr c = coefficient(index);
    return c == null ? F.C0 : c;
  }

  @Override
  public IAST getItems(int[] items, int length, int offset) {
    IAST result = normal(false);
    return result.getItems(items, length, offset);
  }

  @Override
  public int hashCode() {
    if (hashValue == 0 && expansionPoint != null) {
      // like equals(): the nonzero coefficients only, a stored 0 is the same as a missing one
      int hash = expansionPoint.hashCode() + 31 * truncateOrder;
      if (coefficientMap != null) {
        for (int i = minExponent; i < exponentBound; i++) {
          IExpr coefficient = coefficient(i);
          if (!coefficient.isZero()) {
            hash = 31 * hash + (i ^ coefficient.hashCode());
          }
        }
      }
      hashValue = hash;
    }
    return hashValue;
  }

  @Override
  public IExpr head() {
    return S.SeriesData;
  }

  @Override
  public int hierarchy() {
    return SERIESID;
  }

  /**
   * Integration of a power series term by term.
   *
   * @param x the variable
   * @return <code>null</code> if the expansion point depends on <code>x</code>, or a coefficient
   *         depends on the expansion variable <code>x</code> by something else than a polynomial of
   *         logarithms
   */
  public ASTSeriesData integrate(IExpr x) {
    EvalEngine engine = EvalEngine.get();
    if (this.expansionVariable.equals(x)) {
      // at infinity the index i is the exponent of 1/x
      final boolean atInfinity = expansionPoint.isDirectedInfinity();
      final int shift = atInfinity ? -puiseuxDenominator : puiseuxDenominator;
      // pure O(...) terms shift their bounds
      ASTSeriesData series = shiftedOrder(shift);

      for (int i = minExponent; i < exponentBound; i++) {
        IExpr coeff = this.coefficient(i);
        if (coeff != null && !coeff.isZero()) {
          final IExpr integrated = integratedCoefficient(coeff,
              F.QQ(atInfinity ? -i : i, puiseuxDenominator).normalize(), engine);
          if (integrated.isNIL()) {
            return null;
          }
          series.setCoeff(i + shift, engine.evaluate(integrated));
        }
      }
      return series;
    }
    if (!expansionPoint.isFree(x, true) || !expansionVariable.isFree(x, true)) {
      return null;
    }
    // Integrate the series coefficients with respect to another variable
    ASTSeriesData resultSeries = new ASTSeriesData(expansionVariable(), expansionPoint(),
        minExponent(), truncateOrder(), puiseuxDenominator());
    for (int i = minExponent(); i < truncateOrder(); i++) {
      IExpr coeff = coefficient(i);
      if (coeff.isZero()) {
        resultSeries.setCoeff(i, F.C0);
      } else {
        resultSeries.setCoeff(i, engine.evaluate(F.Integrate(coeff, x)));
      }
    }
    return resultSeries;
  }

  @Override
  public ASTSeriesData inverse() {
    int actualNMin = minExponent;
    while (actualNMin < exponentBound && coefficient(actualNMin).isZero()) {
      actualNMin++;
    }

    if (actualNMin >= exponentBound) {
      throw new ArgumentTypeException("infy", F.List(F.C0));
    }

    IExpr leadingCoeff = coefficient(actualNMin);
    IExpr d = leadingCoeff.inverse();

    int newNMin = -actualNMin;
    int newTruncate = truncateOrder - 2 * actualNMin;
    int numTerms = newTruncate - newNMin; // = truncateOrder - actualNMin

    ASTSeriesData result = new ASTSeriesData(expansionVariable, expansionPoint, newNMin,
        newTruncate, puiseuxDenominator);
    final boolean together = isTogetherNeeded(leadingCoeff, actualNMin);
    final EvalEngine engine = EvalEngine.get();

    for (int i = 0; i < numTerms; i++) {
      if (i == 0) {
        result.setCoeff(newNMin, d);
      } else {
        final int row = i;
        // the terms are collected and added up once
        final int lowest = actualNMin;
        IExpr c = F.eval(F.intSum(k -> {
          int sourceIndex = lowest + row - k;
          return sourceIndex < truncateOrder
              ? result.coefficient(newNMin + k).multiply(coefficient(sourceIndex))
              : F.C0;
        }, 0, i - 1, false));
        c = c.multiply(d.negate());
        if (together && !c.isNumber()) {
          engine.checkTimeLimit();
          c = engine.evaluate(F.Together(c));
        }
        int targetIndex = newNMin + i;
        if (targetIndex < newTruncate) {
          result.setCoeff(targetIndex, c);
        }
      }
    }
    return result;
  }

  @Override
  public boolean isAST0() {
    return false;
  }

  @Override
  public boolean isAST1() {
    return false;
  }

  @Override
  public boolean isAST2() {
    return false;
  }

  @Override
  public boolean isAST3() {
    return false;
  }

  /**
   * Returns {@code true} if {@code value} is the integer zero or is an {@link ASTSeriesData} whose
   * coefficient map is entirely zero (i.e. a pure O() remainder). Used to guard {@link #setCoeff}
   * and the chain-rule differentiation branch so that cancellations that collapse a nested series
   * to an empty SeriesData are treated the same as exact zero.
   */
  private static boolean isEffectivelyZero(IExpr value) {
    if (value.isZero()) {
      return true;
    }
    if (value instanceof ASTSeriesData) {
      return ((ASTSeriesData) value).isProbableZero();
    }
    return false;
  }

  public boolean isNonZero() {
    for (int i = minExponent; i < exponentBound; i++) {
      if (!coefficient(i).isZero()) {
        return true;
      }
    }
    return false;
  }


  @Override
  public boolean isOrder() {
    for (int i = minExponent; i < exponentBound; i++) {
      IExpr expr = coefficient(i);
      if (!expr.isZero()) {
        return false;
      }
    }
    return true;
  }

  public boolean isProbableZero() {
    if (coefficientMap.size() == 0) {
      return true;
    }
    for (int i = minExponent; i < exponentBound; i++) {
      if (!coefficient(i).isZero()) {
        return false;
      }
    }
    return true;
  }

  /**
   * Get the leading (lowest order) non-zero term of this series, i.e.
   * <code>coefficient * (x - x0) ^ p</code> for the smallest exponent <code>p</code> with a
   * non-zero coefficient.
   *
   * <p>
   * For the expansion points <code>Infinity</code> and <code>-Infinity</code> the exponents count
   * the powers of <code>1 / x</code>, therefore the resulting term is
   * <code>coefficient * x ^ (-p)</code> in that case.
   *
   * @return {@link F#NIL} if all computed coefficients of this series are zero
   */
  public IExpr leadingTerm() {
    int n = minExponent;
    while (n < exponentBound && coefficient(n).isZero()) {
      n++;
    }
    if (n >= exponentBound) {
      return F.NIL;
    }
    IExpr coefficient = coefficient(n);
    IExpr power = (puiseuxDenominator == 1) ? F.ZZ(n) : F.QQ(n, puiseuxDenominator).normalize();
    EvalEngine engine = EvalEngine.get();
    if (expansionPoint.isInfinity() || expansionPoint.isNegativeInfinity()) {
      return engine.evaluate(F.Times(coefficient, F.Power(expansionVariable, power.negate())));
    }
    IExpr variablePart =
        expansionPoint.isZero() ? expansionVariable : F.Subtract(expansionVariable, expansionPoint);
    return engine.evaluate(F.Times(coefficient, F.Power(variablePart, power)));
  }

  public int minExponent() {
    return minExponent;
  }

  @Override
  public ASTSeriesData negate() {
    ASTSeriesData series = copy();
    for (int i = minExponent; i < exponentBound; i++) {
      series.setCoeff(i, coefficient(i).negate());
    }
    return series;
  }

  /**
   * Normalizes the series data to a polynomial-like expression.
   * 
   * @param nilIfUnevaluated parameter has no effect for this class
   */
  @Override
  public IASTMutable normal(boolean nilIfUnevaluated) {
    IExpr x = expansionVariable();
    IExpr x0 = expansionPoint();
    int nMin = minExponent();
    int nMax = truncateOrder();
    int denominator = puiseuxDenominator();
    int size = nMax - nMin;
    if (size < 4) {
      size = 4;
    }
    IExpr base;
    if (x0.isInfinity() || x0.isNegativeInfinity()) {
      base = F.Power(x, F.CN1);
    } else if (x0.isZero()) {
      base = x;
    } else {
      base = F.Subtract(x, x0);
    }

    IASTAppendable result = F.PlusAlloc(size);
    EvalEngine engine = EvalEngine.get();

    for (int i = nMin; i < nMax; i++) {
      IExpr expr = coefficient(i);
      if (!expr.isZero()) {
        INumber exp;
        if (denominator == 1) {
          exp = F.ZZ(i);
        } else {
          exp = F.QQ(i, denominator).normalize();
        }
        // for x -> Infinity a root is written as 1/Sqrt(x), not as Sqrt(1/x)
        IExpr pow = x0.isInfinity() && !exp.isInteger() ? x.power(exp.negate()) : base.power(exp);

        if (expr instanceof ASTSeriesData) {
          expr = ((ASTSeriesData) expr).normal(false);
        } else if (expr.isAST()) {
          // pass `false` here: a coefficient with nothing to normalize (for example the symbolic
          // Taylor coefficient `f'(0)`) would be returned as NIL for `nilIfUnevaluated == true` and
          // NIL must not be passed to `engine.evaluate()`
          expr = engine.evaluate(expr.normal(false));
        }

        result.append(F.Times(expr, pow));
      }
    }
    return result;
  }


  @Override
  public ASTSeriesData plus(IExpr b) {
    ASTSeriesData result = plusExpr(b);
    if (result != null) {
      return result;
    }
    // Fallback: the expression depends on the expansion variable but could not be expanded into a
    // series (e.g. a non-polynomial term). Keep the legacy behavior of folding it into the constant
    // coefficient.
    IExpr value = F.eval(coefficient(0).plus(b));
    ASTSeriesData series = copy();
    if (value.isZero()) {
      series.setZero(0);
    } else {
      series.setCoeff(0, value);
    }
    return series;
  }

  /**
   * Add the expression {@code b} to this series. In contrast to {@link #plus(IExpr)}, expressions
   * which depend on the expansion variable (for example a polynomial term like <code>x</code> or
   * <code>x^2</code>) are expanded into a series and added coefficient-wise, so the terms are
   * folded into the corresponding powers of the series instead of the constant coefficient.
   *
   * @param b the expression to add
   * @return the resulting series or {@code null} if {@code b} depends on the expansion variable but
   *         cannot be expanded into a series.
   */
  public ASTSeriesData plusExpr(IExpr b) {
    if (b instanceof ASTSeriesData) {
      return combineSeries((ASTSeriesData) b, false);
    }
    if (b.isZero()) {
      return this;
    }
    if (b.isFree(expansionVariable)) {
      IExpr value = F.eval(coefficient(0).plus(b));
      ASTSeriesData series = copy();
      if (value.isZero()) {
        series.setZero(0);
      } else {
        series.setCoeff(0, value);
      }
      return series;
    }
    if (b.has(e -> e.isComparatorFunction() || e.isBooleanFunction() || e.isAST(S.Inequality),
        true)) {
      // a relation in the expansion variable, also a multiple of it, is no term of the series
      return null;
    }
    if (b.has(e -> e instanceof ASTSeriesData, true) || !isAnalyticTerm(b)
        || hasExponentialOfPolynomialAtInfinity(b)) {
      // E^SeriesData(...) at an essential singularity stays a summand of its own
      return null;
    }
    ASTSeriesData bSeries = expansionPoint.isDirectedInfinity() //
        ? seriesAtInfinity(b, EvalEngine.get())
        : seriesDataRecursive(b, expansionVariable, expansionPoint, truncateOrder,
            EvalEngine.get());
    if (bSeries == null) {
      return null;
    }
    return plusPS(bSeries);
  }

  /**
   * The equation <code>lhs == rhs</code> beside this series in a sum, with each side which depends
   * on the expansion variable expanded into a series one order beyond this series, so that its
   * <code>Normal()</code> keeps the terms of the order of this series.
   *
   * @param equation the equation summand
   * @return the equation with expanded sides, or {@link F#NIL} if it isn't an equation in the
   *         expansion variable at a finite point or no side can be expanded
   */
  public @AllowNIL IExpr equationWithSeriesSides(IExpr equation, EvalEngine engine) {
    if (!equation.isAST(S.Equal, 3) || equation.isFree(expansionVariable)
        || expansionPoint.isDirectedInfinity() || puiseuxDenominator != 1
        || equation.has(e -> e instanceof ASTSeriesData, true)) {
      return F.NIL;
    }
    IExpr[] sides = new IExpr[2];
    boolean expanded = false;
    for (int i = 0; i < 2; i++) {
      IExpr side = equation.getAt(i + 1);
      sides[i] = side;
      if (!side.isFree(expansionVariable) && isAnalyticTerm(side)) {
        // seriesDataRecursive(..., n, ...) truncates at the power n+1
        ASTSeriesData series = seriesDataRecursive(side, expansionVariable, expansionPoint,
            truncateOrder, engine);
        if (series != null) {
          sides[i] = series;
          expanded = true;
        }
      }
    }
    return expanded ? F.Equal(sides[0], sides[1]) : F.NIL;
  }

  /**
   * Expand {@code b} at this series' infinite expansion point. seriesDataRecursive() expands around
   * a finite point only (at an infinite point it would write the expansion point itself into the
   * constant coefficient), so substitute <code>x -&gt; 1/x</code>, expand at zero and re-tag the
   * result with the infinite point, the same way <code>Series()</code> does it.
   *
   * @return {@code null} if {@code b} can't be expanded, or if the expansion only consists of
   *         unevaluated limits (for example of an undefined function <code>f(1/x)</code>)
   */
  private ASTSeriesData seriesAtInfinity(IExpr b, EvalEngine engine) {
    int direction;
    if (expansionPoint.isInfinity()) {
      direction = -1;
    } else if (expansionPoint.isNegativeInfinity()) {
      direction = 1;
    } else {
      return null;
    }
    IExpr function =
        engine.evaluate(F.subst(b, expansionVariable, F.Power(expansionVariable, F.CN1)));
    // truncateOrder counts steps of 1/puiseuxDenominator, the expansion of b whole powers
    int order =
        Math.max(0, Math.floorDiv(truncateOrder + puiseuxDenominator - 1, puiseuxDenominator));
    ASTSeriesData series =
        seriesDataRecursive(function, expansionVariable, F.C0, order, direction, engine);
    if (series == null || !series.arg3().isFree(S.Limit)) {
      return null;
    }
    return new ASTSeriesData(expansionVariable, expansionPoint, series.arg3(), series.minExponent(),
        series.truncateOrder(), series.puiseuxDenominator());
  }

  /**
   * Test if the term {@code b} may be expanded into a series and combined coefficient-wise.
   *
   * <p>
   * A branch discriminator such as <code>Pi*Floor[(Pi/2 - Arg[x - x0])/(2*Pi)]</code> -- which
   * <code>Series</code> emits alongside the expansion of the inverse trigonometric functions -- is
   * piecewise constant, so expanding it collapses it to its value at the expansion point and the
   * branch information is lost. Such terms must stay an explicit member of the enclosing
   * <code>Plus</code> or <code>Times</code>.
   *
   * @param b a summand or factor which depends on the expansion variable
   * @return {@code false} if {@code b} selects a branch and must not be expanded
   */
  /**
   * <code>true</code> for a series at an infinite point and an expression with a factor
   * <code>E^p(x)</code> for a non-constant polynomial <code>p</code>: it has an essential
   * singularity at infinity and no power series there, so it stays outside of the series, as in
   * <code>E^(-x^2)*SeriesData(...)</code>.
   */
  private boolean hasExponentialOfPolynomialAtInfinity(IExpr b) {
    return expansionPoint.isDirectedInfinity()
        && b.has(e -> e.isPower() && e.base().isE() && !e.exponent().isFree(expansionVariable)
            && e.exponent().isPolynomial(expansionVariable), true);
  }

  private static boolean isAnalyticTerm(IExpr b) {
    return b.isFreeAST(head -> head == S.Floor //
        || head == S.Ceiling //
        || head == S.Round //
        || head == S.IntegerPart //
        || head == S.Arg //
        || head == S.Sign //
        || head == S.UnitStep //
        || head == S.Boole //
        || head == S.Piecewise //
        || head == S.KroneckerDelta //
        || head == S.Mod //
        || head == S.Quotient //
        || head == S.Abs //
        || head == S.Re //
        || head == S.Im //
        || head == S.Conjugate);
  }

  /**
   * <code>true</code> if <code>that</code> series has the same expansion variable and expansion
   * point as this series, so that both can be combined term by term.
   */
  public boolean isCompatible(ASTSeriesData that) {
    return expansionVariable.equals(that.expansionVariable)
        && expansionPoint.equals(that.expansionPoint);
  }

  /**
   * The sum or product of this series and <code>that</code> series. Series in the same variable
   * about the same point combine term by term. Series in different variables nest: the series in
   * the canonically first variable is the outer series and the other one, if it doesn't involve
   * that variable, is a constant coefficient of it.
   *
   * @param times <code>true</code> for the product, <code>false</code> for the sum
   * @return <code>null</code> if the two series can't be combined, for example series in the same
   *         variable about different points
   */
  public ASTSeriesData combineSeries(ASTSeriesData that, boolean times) {
    if (isCompatible(that)) {
      return times ? timesPS(that) : plusPS(that);
    }
    if (expansionVariable.equals(that.expansionVariable)) {
      return null;
    }
    ASTSeriesData outer = this;
    ASTSeriesData inner = that;
    if (that.expansionVariable.compareTo(expansionVariable) < 0) {
      outer = that;
      inner = this;
    }
    final IExpr x = outer.expansionVariable;
    if (!inner.expansionPoint.isFree(x) || !inner.isFreeOfCoefficients(x)) {
      return null;
    }
    if (times) {
      ASTSeriesData series = outer.copy();
      for (int i = outer.minExponent; i < outer.exponentBound; i++) {
        IExpr c = outer.coefficient(i);
        if (!c.isZero()) {
          series.setNestedCoeff(i, F.eval(F.Times(c, inner)));
        }
      }
      return series;
    }
    ASTSeriesData series = outer.copy();
    if (outer.truncateOrder > 0) {
      series.setNestedCoeff(0, F.eval(F.Plus(outer.coefficient(0), inner)));
    }
    return series;
  }

  /**
   * Set the coefficient of index <code>k</code>, where a series in another variable without any
   * coefficient, like <code>O(y)</code>, is kept: it isn't zero but an unknown term of its order.
   */
  private void setNestedCoeff(int k, IExpr value) {
    if (k >= truncateOrder) {
      return;
    }
    if (value instanceof ASTSeriesData && value.isFree(expansionVariable)) {
      coefficientMap.put(k, value);
      if (coefficientMap.size() == 1) {
        minExponent = k;
        exponentBound = k + 1;
      } else if (k < minExponent) {
        minExponent = k;
      } else if (k >= exponentBound) {
        exponentBound = k + 1;
      }
      return;
    }
    setCoeff(k, value);
  }

  public ASTSeriesData plusPS(ASTSeriesData that) {
    return plusSubtractPS(that, false);
  }

  /**
   * The sum (or, if <code>subtract</code>, the difference) of this series and <code>that</code>
   * series over the common Puiseux denominator, truncated at the lower truncation order.
   */
  private ASTSeriesData plusSubtractPS(ASTSeriesData that, boolean subtract) {
    int newDenominator = ArithmeticUtils.lcm(puiseuxDenominator, that.puiseuxDenominator);
    int scaleA = newDenominator / puiseuxDenominator;
    int scaleB = newDenominator / that.puiseuxDenominator;

    int n1 = minExponent * scaleA;
    int n2 = that.minExponent * scaleB;
    int minSize = Math.min(n1, n2);

    int t1 = truncateOrder * scaleA;
    int t2 = that.truncateOrder * scaleB;
    int newPower = Math.min(t1, t2);

    ASTSeriesData series =
        new ASTSeriesData(expansionVariable, expansionPoint, minSize, newPower, newDenominator);

    for (int i = minSize; i < newPower; i++) {
      IExpr cA = F.C0;
      if (i % scaleA == 0) {
        cA = this.coefficient(i / scaleA);
      }
      IExpr cB = F.C0;
      if (i % scaleB == 0) {
        cB = that.coefficient(i / scaleB);
      }
      IExpr sum = F.eval(subtract ? F.Subtract(cA, cB) : F.Plus(cA, cB));
      if (!sum.isZero()) {
        series.setCoeff(i, sum);
      }
    }
    return series;
  }

  public IExpr powerSeries(IRational p, EvalEngine engine) {
    if (p.isZero()) {
      ASTSeriesData series = new ASTSeriesData(expansionVariable, expansionPoint, 0, truncateOrder,
          puiseuxDenominator);
      series.setCoeff(0, F.C1);
      return series;
    }
    if (p.isOne()) {
      return this;
    }

    int actualNMin = minExponent;
    while (actualNMin < truncateOrder) {
      IExpr c = coefficient(actualNMin);
      if (c != null && !c.isZero())
        break;
      actualNMin++;
    }

    if (actualNMin >= truncateOrder) {
      if (p.isPositive()) {
        // all known coefficients vanish - the series is the pure order term O(x^t) with
        // t == truncateOrder/puiseuxDenominator, and (O(x^t))^p == O(x^(t*p))
        int numer = p.numerator().toIntDefault();
        int denom = p.denominator().toIntDefault();
        if (F.isPresent(numer) && F.isPresent(denom)) {
          long scaledTruncate = (long) truncateOrder * numer;
          long scaledDenominator = (long) puiseuxDenominator * denom;
          if (Math.abs(scaledTruncate) <= Integer.MAX_VALUE
              && scaledDenominator <= Integer.MAX_VALUE) {
            return new ASTSeriesData(expansionVariable, expansionPoint, (int) scaledTruncate,
                (int) scaledTruncate, (int) scaledDenominator).reducePuiseuxDenominator();
          }
        }
        return new ASTSeriesData(expansionVariable, expansionPoint, 0, truncateOrder,
            puiseuxDenominator);
      } else {
        Errors.printMessage(S.Power, "infy", F.List(F.C0), engine);
        return S.ComplexInfinity;
      }
    }

    IExpr cMin = coefficient(actualNMin);
    final int b = p.denominator().toIntDefault();
    if (!F.isPresent(b)) {
      return F.NIL;
    }
    // the numerator shifts only the exponents of a series without a constant term, the
    // coefficients are computed with the exact exponent p
    final BigInteger shift = p.numerator().toBigNumerator()
        .multiply(BigInteger.valueOf(actualNMin));

    final int newDenominator;
    final int newNMin;
    final int newTruncate;
    try {
      newDenominator = Math.multiplyExact(puiseuxDenominator, b);
      newNMin = shift.intValueExact();
      newTruncate =
          Math.addExact(newNMin, Math.multiplyExact(truncateOrder - actualNMin, b));
    } catch (ArithmeticException ae) {
      // the exponents of the power are no machine-sized integers
      return F.NIL;
    }

    ASTSeriesData result =
        new ASTSeriesData(expansionVariable, expansionPoint, newNMin, newTruncate, newDenominator);

    int numTerms = truncateOrder - actualNMin;
    if (numTerms <= 0) {
      return result;
    }

    IExpr[] c = new IExpr[numTerms];
    c[0] = F.C1;
    final boolean together = isTogetherNeeded(cMin, actualNMin);

    // the normalized coefficients a(j)/a(0) of the series, computed once
    IExpr[] normalized = new IExpr[numTerms];
    normalized[0] = F.C1;
    for (int j = 1; j < numTerms; j++) {
      IExpr coeff = getCoeffSafe(actualNMin + j);
      normalized[j] = coeff.isZero() ? F.C0
          : engine.evaluate(together ? F.Together(F.Divide(coeff, cMin)) : F.Divide(coeff, cMin));
    }
    final int[] nonZero = nonZeroIndices(normalized, 1);
    for (int k = 1; k < numTerms; k++) {
      // the terms are collected and added up once
      IASTAppendable ck = F.PlusAlloc(Math.min(k, nonZero.length));
      for (int i = 0; i < nonZero.length && nonZero[i] <= k; i++) {
        final int j = nonZero[i];
        if (!c[k - j].isZero()) {
          ck.append(F.Times(p.multiply(F.ZZ(j)).subtract(F.ZZ(k - j)), normalized[j], c[k - j]));
        }
      }
      c[k] = ck.argSize() == 0 ? F.C0
          : engine.evaluate(F.Divide(engine.evaluate(ck.oneIdentity0()), F.ZZ(k)));
      if (together && !c[k].isNumber()) {
        c[k] = engine.evaluate(F.Together(c[k]));
      } else if (!c[k].isNumber()) {
        // every c[k] is a sum of products of the earlier ones: expanded as they come, they stay
        // small, while the nested form expands into a sum exponential in k at the end
        c[k] = engine.evaluate(F.Expand(c[k]));
      }
      engine.checkTimeLimit();
    }

    IExpr cMinPower = engine.evaluate(F.Power(cMin, p));
    for (int k = 0; k < numTerms; k++) {
      if (c[k] == null || c[k].isZero()) {
        continue;
      }
      int newIndex = newNMin + k * b;
      // Expand() distributes the leading factor `cMinPower` over the inner sum so that equal-base
      // powers cancel (e.g. f(0)^2 * (.../f(0)^2)), yielding fully simplified coefficients instead
      // of an unexpanded product such as
      // 1/2*f(0)^2*((2*f'(0)^2)/f(0)^2+(2*f''(0))/f(0)).
      // A number c[k] has nothing to distribute over, and Expand would split a power of a sum
      // in cMinPower: (-1+u)^(3/2) would become -Sqrt(-1+u)+u*Sqrt(-1+u).
      result.setCoeff(newIndex, c[k].isNumber() ? engine.evaluate(F.Times(cMinPower, c[k]))
          : engine.evaluate(together ? F.Together(F.Times(cMinPower, c[k]))
              : F.Expand(F.Times(cMinPower, c[k]))));
    }

    if (b > 1) {
      // f(x)^(a/b) stays on the integer lattice whenever the leading exponent is a multiple of b -
      // e.g. Sqrt(x) at x==1 - so drop the denominator which isn't needed
      return result.reducePuiseuxDenominator();
    }
    return result;
  }

  /** <code>true</code> if this series has no coefficient, like <code>O(x)^n</code>. */
  public boolean isEmptySeries() {
    return coefficientMap.size() == 0;
  }

  /**
   * A rational power <code>p</code> of a series without any coefficient, like
   * <code>O(x)^n</code>: the series without coefficients of the order <code>n*p</code>.
   *
   * @return {@link F#NIL} if this series has a coefficient or <code>p</code> is no non-zero
   *         rational number
   */
  public @AllowNIL IExpr powerOfEmptySeries(IExpr p) {
    if (coefficientMap.size() != 0 || !p.isRational() || p.isZero()
        || (expansionPoint.isDirectedInfinity() && !p.isPositive())) {
      return F.NIL;
    }
    IRational exponent = (IRational) p;
    long pNumerator = exponent.numerator().toLongDefault(Long.MIN_VALUE);
    long pDenominator = exponent.denominator().toLongDefault(Long.MIN_VALUE);
    if (pNumerator == Long.MIN_VALUE || pDenominator <= 0) {
      return F.NIL;
    }
    long numerator;
    long denominator;
    try {
      numerator = Math.multiplyExact((long) truncateOrder, pNumerator);
      denominator = Math.multiplyExact((long) puiseuxDenominator, pDenominator);
    } catch (ArithmeticException ae) {
      return F.NIL;
    }
    if (numerator == Long.MIN_VALUE) {
      return F.NIL;
    }
    long gcd = ArithmeticUtils.gcd(Math.abs(numerator), denominator);
    if (gcd > 1) {
      numerator /= gcd;
      denominator /= gcd;
    }
    if (Math.abs(numerator) > Integer.MAX_VALUE || denominator > Integer.MAX_VALUE) {
      return F.NIL;
    }
    int order = (int) numerator;
    return new ASTSeriesData(expansionVariable, expansionPoint, order, order, (int) denominator);
  }

  public ASTSeriesData powerSeries(final long n) {
    IExpr result = powerSeries(F.ZZ(n), EvalEngine.get());
    if (result instanceof ASTSeriesData) {
      return (ASTSeriesData) result;
    }
    return new ASTSeriesData(expansionVariable, expansionPoint, 0, truncateOrder,
        puiseuxDenominator);
  }

  public int puiseuxDenominator() {
    return puiseuxDenominator;
  }

  /**
   * Reduce a Puiseux denominator which is finer than the exponent lattice actually occupied by this
   * series.
   *
   * <p>
   * Operations like <code>Power</code> multiply the denominator <code>d</code> by the denominator
   * of the exponent even if the result stays on a coarser lattice - e.g. <code>Sqrt(x)</code>
   * expanded at <code>x==1</code> is analytic and yields
   * <code>SeriesData(x,1,{1,0,1/2,0,-1/8,0,1/16},0,8,2)
   * </code>, a Taylor series padded with zeros. Dividing all exponent indices and the denominator
   * by their greatest common divisor <code>g</code> restores the canonical form
   * <code>SeriesData(x,1,{1,1/2,-1/8,1/16},0,4,1)</code>.
   *
   * <p>
   * The truncation order is rounded up, because <code>O(x^(t/d))</code> on the reduced lattice
   * becomes the next representable exponent <code>O(x^ceiling(t/g)/(d/g))</code>.
   *
   * @return a series with the smallest possible Puiseux denominator, or <code>this</code> if the
   *         denominator is already minimal
   */
  public ASTSeriesData reducePuiseuxDenominator() {
    if (puiseuxDenominator <= 1) {
      return this;
    }
    // the O(...) term has to stay where it is: a coarser denominator which rounded it up would
    // claim terms which weren't computed
    int gcd = ArithmeticUtils.gcd(puiseuxDenominator, Math.abs(truncateOrder));
    if (gcd <= 1) {
      return this;
    }
    int firstNonZero = Config.INVALID_INT;
    for (int i = minExponent; i < truncateOrder; i++) {
      IExpr coefficient = coefficient(i);
      if (coefficient != null && !coefficient.isZero()) {
        if (F.isNotPresent(firstNonZero)) {
          firstNonZero = i;
        }
        // gcd(g, 0) == g, so an exponent index of 0 imposes no restriction
        gcd = ArithmeticUtils.gcd(gcd, Math.abs(i));
        if (gcd == 1) {
          return this;
        }
      }
    }
    if (F.isNotPresent(firstNonZero)) {
      // pure O(...) term: only the two lattice bounds have to stay representable
      gcd = ArithmeticUtils.gcd(gcd, Math.abs(minExponent));
      gcd = ArithmeticUtils.gcd(gcd, Math.abs(truncateOrder));
      if (gcd <= 1) {
        return this;
      }
      return new ASTSeriesData(expansionVariable, expansionPoint, minExponent / gcd,
          truncateOrder / gcd, puiseuxDenominator / gcd);
    }
    if (gcd <= 1) {
      return this;
    }
    final int newTruncate = truncateOrder / gcd;
    ASTSeriesData result = new ASTSeriesData(expansionVariable, expansionPoint, firstNonZero / gcd,
        newTruncate, puiseuxDenominator / gcd);
    for (int i = firstNonZero; i < truncateOrder; i += gcd) {
      IExpr coefficient = coefficient(i);
      if (coefficient != null && !coefficient.isZero()) {
        result.setCoeff(i / gcd, coefficient);
      }
    }
    return result;
  }

  @Override
  public void readExternal(ObjectInput objectInput) throws IOException, ClassNotFoundException {
    // only the flags which cannot be recomputed are persisted; masking also undoes the sign
    // extension of readShort()
    this.fEvalFlags = objectInput.readShort() & EvalFlags.Mask.PERSISTENT;

    int size = objectInput.readInt();
    IExpr[] array = new IExpr[size];
    for (int i = 0; i < size; i++) {
      array[i] = (IExpr) objectInput.readObject();
    }
    expansionVariable = array[1];
    expansionPoint = array[2];
    minExponent = array[4].toIntDefault(0);
    truncateOrder = array[5].toIntDefault(0);
    puiseuxDenominator = array[6].toIntDefault(0);
    coefficientMap = new OpenIntToIExprHashMap<IExpr>();
    IAST list = (IAST) array[3];
    int listSize = list.size();
    for (int i = 1; i < listSize; i++) {
      setCoeff(i + minExponent - 1, list.get(i));
    }
  }

  @Override
  public IAST removeO() {
    return normal(false);
  }

  /**
   * The series <code>x = g(q)</code> of the inverse function of this series <code>q = f(x)</code>.
   * If <code>f</code> has a pole at the expansion point, <code>g</code> is a series at
   * <code>q = Infinity</code>: the inverse of <code>1/x+x</code> at <code>0</code> starts with
   * <code>1/q</code>.
   *
   * @param variable the variable <code>q</code> of the inverse series
   * @return {@link F#NIL} if the series has no term which determines an inverse, or a coefficient
   *         which depends on the expansion variable, like <code>Log(x)</code>
   */
  public @AllowNIL IExpr reversion(IExpr variable, EvalEngine engine) {
    for (int i = minExponent; i < truncateOrder; i++) {
      if (!coefficient(i).isFree(expansionVariable, true)) {
        return F.NIL;
      }
    }
    int lead = minExponent;
    while (lead < truncateOrder && coefficient(lead).isZero()) {
      lead++;
    }
    final boolean pole = lead < 0;
    final boolean atInfinity = expansionPoint.isDirectedInfinity();
    if (!pole && !atInfinity) {
      return regularReversion(variable, engine);
    }
    if (atInfinity && !expansionPoint.isInfinity() && !expansionPoint.isNegativeInfinity()) {
      return F.NIL;
    }
    final boolean negative = expansionPoint.isNegativeInfinity();
    if (negative && puiseuxDenominator != 1) {
      return F.NIL;
    }
    // t = x-x0, or the positive t = 1/x or t = -1/x at infinity, as a series in q, or in 1/q at a
    // pole of f
    ASTSeriesData local =
        new ASTSeriesData(expansionVariable, F.C0, lead, truncateOrder, puiseuxDenominator);
    for (int i = lead; i < truncateOrder; i++) {
      final IExpr c = getCoeffSafe(i);
      local.setCoeff(i, negative && i % 2 != 0 ? engine.evaluate(F.Negate(c)) : c);
    }
    final IExpr reversed =
        (pole ? local.inverse() : local).regularReversion(variable, engine);
    if (!(reversed instanceof ASTSeriesData)) {
      return F.NIL;
    }
    ASTSeriesData inverse = (ASTSeriesData) reversed;
    if (atInfinity && inverse.puiseuxDenominator > 1
        && engine.evalTrue(F.Less(local.leadingVariableCoefficient(), F.C0))) {
      // q is negative, where the roots of q and 1/q have different branches
      return F.NIL;
    }
    if (atInfinity) {
      inverse = inverse.inverse();
    }
    final ASTSeriesData result = new ASTSeriesData(variable,
        pole ? F.CInfinity : inverse.expansionPoint, inverse.minExponent, inverse.truncateOrder,
        inverse.puiseuxDenominator);
    for (int i = inverse.minExponent; i < inverse.truncateOrder; i++) {
      final IExpr c = inverse.getCoeffSafe(i);
      result.setCoeff(i, negative ? engine.evaluate(F.Negate(c)) : c);
    }
    if (!atInfinity && !expansionPoint.isZero()) {
      result.setCoeff(0, expansionPoint);
    }
    return result;
  }

  /** The first coefficient, except the constant one, which isn't zero. */
  private IExpr leadingVariableCoefficient() {
    for (int i = minExponent; i < truncateOrder; i++) {
      if (i != 0 && !coefficient(i).isZero()) {
        return coefficient(i);
      }
    }
    return F.C0;
  }

  /** The inverse of a series without a pole at a finite expansion point. */
  private @AllowNIL IExpr regularReversion(IExpr variable, EvalEngine engine) {
    IExpr constantTerm = getCoeffSafe(0);

    int k = 1;
    while (k < truncateOrder) {
      IExpr c = coefficient(k);
      if (c != null && !c.isZero())
        break;
      k++;
    }

    if (k >= truncateOrder)
      return F.NIL;

    int availableTerms = truncateOrder - k;
    if (availableTerms <= 0)
      return F.NIL;

    int gTruncate = availableTerms + 1;

    ASTSeriesData hSeries = new ASTSeriesData(expansionVariable, F.C0, k, truncateOrder, 1);
    for (int i = k; i < truncateOrder; i++) {
      hSeries.setCoeff(i, getCoeffSafe(i));
    }

    ASTSeriesData gSeries;
    if (k == 1) {
      gSeries = hSeries;
    } else {
      IExpr gExpr = hSeries.powerSeries(F.QQ(1, k), engine);
      if (!gExpr.isPresent() || !(gExpr instanceof ASTSeriesData)) {
        return F.NIL;
      }
      ASTSeriesData gPower = (ASTSeriesData) gExpr;

      // h(x)^(1/k) has integer exponents again, but it may still be stored on a finer lattice -
      // the coefficient of x^i sits at index i*denominator, which is i*k only if nothing was
      // reduced
      final int gDenominator = gPower.puiseuxDenominator();
      gSeries = new ASTSeriesData(expansionVariable, F.C0, 1, gTruncate, 1);
      for (int i = 1; i < gTruncate; i++) {
        IExpr c = gPower.coefficient(i * gDenominator);
        gSeries.setCoeff(i, c == null ? F.C0 : c);
      }
    }

    ASTSeriesData gInv = new ASTSeriesData(expansionVariable, F.C0, 1, gTruncate, 1);
    gInv.setCoeff(0, F.C0);

    ASTSeriesData fDivX = new ASTSeriesData(expansionVariable, F.C0, 0, gTruncate, 1);
    for (int i = 1; i < gTruncate; i++) {
      IExpr c = gSeries.coefficient(i);
      fDivX.setCoeff(i - 1, c == null ? F.C0 : c);
    }

    for (int n = 1; n < gTruncate; n++) {
      IExpr lagrangeCoeff = gSeries.computeLagrangeCoefficient(n, fDivX, engine);
      gInv.setCoeff(n, lagrangeCoeff == null ? F.C0 : lagrangeCoeff);
    }

    ASTSeriesData pSeries;
    if (puiseuxDenominator == 1) {
      pSeries = gInv;
    } else {
      ASTSeriesData pExpr = gInv.powerSeries(puiseuxDenominator);
      if (!pExpr.isPresent()) {
        return F.NIL;
      }
      pSeries = pExpr;
    }

    // the inverse is a series in powers of (variable - constantTerm)
    ASTSeriesData result = new ASTSeriesData(variable, constantTerm, pSeries.minExponent,
        pSeries.truncateOrder, k);
    for (int i = pSeries.minExponent; i < pSeries.truncateOrder; i++) {
      IExpr c = pSeries.coefficient(i);
      result.setCoeff(i, c == null ? F.C0 : c);
    }

    IExpr c0 = pSeries.coefficient(0);
    IExpr newConstant = engine.evaluate(F.Plus(expansionPoint, c0 == null ? F.C0 : c0));
    result.setCoeff(0, newConstant);

    return result;
  }

  @Override
  public IExpr set(int location, IExpr object) {
    hashValue = 0;
    clearEvalEpoch();
    IExpr result;
    switch (location) {
      case 1:
        result = expansionVariable;
        expansionVariable = object;
        return result;
      case 2:
        result = expansionPoint;
        expansionPoint = object;
        return result;
      case 3:
        if (!object.isList()) {
          throw new IndexOutOfBoundsException(
              "SeriesData: Index[" + Integer.valueOf(location) + "] expects list of data.");
        }
        result = arg3();
        final int from = minExponent;
        coefficientMap = new OpenIntToIExprHashMap<IExpr>();
        exponentBound = from;
        for (int i = 1; i < ((IAST) object).size() && from + i - 1 < truncateOrder; i++) {
          final IExpr c = ((IAST) object).get(i);
          if (!c.isZero()) {
            coefficientMap.put(from + i - 1, c);
            exponentBound = from + i;
          }
        }
        return result;
      case 4:
        result = F.ZZ(minExponent);
        minExponent = object.toIntDefault();
        if (F.isNotPresent(minExponent)) {
          throw new IndexOutOfBoundsException(
              "SeriesData: Index[" + Integer.valueOf(location) + "] expects machine size integer.");
        }
        return result;
      case 5:
        result = F.ZZ(truncateOrder);
        truncateOrder = object.toIntDefault();
        if (F.isNotPresent(truncateOrder)) {
          throw new IndexOutOfBoundsException(
              "SeriesData: Index[" + Integer.valueOf(location) + "] expects machine size integer.");
        }
        return result;
      case 6:
        result = F.ZZ(puiseuxDenominator);
        puiseuxDenominator = object.toIntDefault();
        if (F.isNotPresent(puiseuxDenominator)) {
          throw new IndexOutOfBoundsException(
              "SeriesData: Index[" + Integer.valueOf(location) + "] expects machine size integer.");
        }
        return result;
      default:
        throw new IndexOutOfBoundsException("Index: " + Integer.valueOf(location));
    }
  }

  public void setCoeff(int k, IExpr value) {
    if (k >= truncateOrder) {
      return;
    }
    if (isEffectivelyZero(value)) {
      // The new combined value cancelled to zero — remove any existing entry at k.
      if (coefficientMap.containsKey(k)) {
        setZero(k);
      }
      return;
    }
    coefficientMap.put(k, value);
    if (coefficientMap.size() == 1) {
      minExponent = k;
      exponentBound = k + 1;
    } else {
      if (k < minExponent) {
        minExponent = k;
      } else if (k >= exponentBound) {
        exponentBound = k + 1;
      }
    }
  }

  /**
   * Reinterpret the stored coefficients as living on a Puiseux lattice with this denominator, so
   * that index <code>i</code> now means <code>x^(i/denominator)</code> rather than
   * <code>x^i</code>.
   *
   * <p>
   * The indices are deliberately NOT rescaled: the caller expanded in a variable that already
   * stands for <code>x^(1/denominator)</code>, so the stored indices are correct in the new lattice
   * and rescaling them would square the substitution. This is why the method is private - used as a
   * general setter on a series that was genuinely expanded in <code>x</code>, it would silently
   * change the meaning of every coefficient.
   */
  private void reinterpretOnPuiseuxLattice(int denominator) {
    this.puiseuxDenominator = denominator;
  }

  /**
   * Sets the coefficient of the k-th term to zero, and updates the minExponent and exponentBound
   * accordingly.
   * 
   * @param k the index of the term to set to zero
   */
  public void setZero(int k) {
    if (coefficientMap.containsKey(k)) {
      coefficientMap.remove(k);
      if (coefficientMap.isEmpty()) {
        minExponent = truncateOrder;
        exponentBound = truncateOrder;
      } else {
        if (k == minExponent) {
          int newMin = minExponent + 1;
          while (newMin < exponentBound && !coefficientMap.containsKey(newMin)) {
            newMin++;
          }
          minExponent = newMin;
        }
        if (k == exponentBound - 1) {
          int newMax = exponentBound - 2;
          while (newMax >= minExponent && !coefficientMap.containsKey(newMax)) {
            newMax--;
          }
          exponentBound = newMax + 1;
        }
      }
    }
  }

  /** The elementary functions which {@link #unaryFunction} maps over a series. */
  private static final java.util.Set<IExpr> UNARY_SERIES_FUNCTIONS = java.util.Set.of(S.Sin,
      S.Cos, S.Tan, S.Cot, S.Sec, S.Csc, S.Sinh, S.Cosh, S.Tanh, S.Coth, S.Sech, S.Csch,
      S.ArcSin, S.ArcTan, S.ArcSinh, S.ArcTanh, S.Log, S.Erf, S.Sinc);

  /**
   * An elementary function <code>f(s)</code> of the series <code>s</code>, which is a series in the
   * same variable: with <code>s == s0 + t</code> and <code>t</code> of a positive order,
   * <code>f(s) == Sum(f^(k)(s0)/k!*t^k)</code>. The order of the result is the lowest order of the
   * terms <code>t^k</code> with a non-zero coefficient, so <code>Cos(x + 2*x^2 + O(x)^4)</code>
   * is known up to <code>O(x)^5</code>. <code>Log</code> of a series with a leading term
   * <code>c*x^m</code> has <code>Log(c*x^m)</code> in its constant coefficient, written as
   * <code>Log(c) + m*Log(x)</code> where that holds for a negative <code>x</code> too.
   *
   * @return {@link F#NIL} if <code>head</code> isn't one of the elementary functions, or the
   *         series has a pole at the expansion point
   */
  public static IExpr unaryFunction(IExpr head, ASTSeriesData series, EvalEngine engine) {
    if (!UNARY_SERIES_FUNCTIONS.contains(head)) {
      return F.NIL;
    }
    return composeFunction(head, arg -> F.unaryAST1(head, arg), series, false, engine);
  }

  /** Functions of a series which stay unevaluated, because they aren't analytic. */
  private static final java.util.Set<IExpr> NON_ANALYTIC_FUNCTIONS = java.util.Set.of(S.Plus,
      S.Times, S.Power, S.HeavisideTheta, S.FractionalPart, S.RealAbs, S.RealSign, S.Max, S.Min,
      S.Clip, S.UnitBox, S.UnitTriangle, S.Ramp, S.SquareWave, S.TriangleWave, S.SawtoothWave,
      S.Chop, S.Rationalize, S.N, S.Unitize, S.Positive, S.Negative, S.NonNegative,
      S.NonPositive, S.HeavisideLambda, S.HeavisidePi, S.DiracDelta, S.DiscreteDelta);

  /**
   * A numeric function <code>f(a1, ..., s)</code> whose last argument is a series <code>s</code>
   * and whose other arguments are free of the series variable: the series of
   * <code>f(a1, ..., z)</code> about the constant term of <code>s</code>, composed with
   * <code>s</code>.
   *
   * @return {@link F#NIL} if <code>f</code> isn't analytic there, or its series can't be found
   */
  public static @AllowNIL IExpr functionOfSeries(IAST ast, EvalEngine engine) {
    final IExpr head = ast.head();
    if (ast.argSize() < 1 || ast.argSize() > 2 || !(ast.last() instanceof ASTSeriesData)
        || !head.isBuiltInSymbol() || NON_ANALYTIC_FUNCTIONS.contains(head)
        || !((ISymbol) head).hasNumericFunctionAttribute()) {
      return F.NIL;
    }
    final ASTSeriesData series = (ASTSeriesData) ast.last();
    if (ast.argSize() == 2 && (ast.arg1() instanceof ASTSeriesData
        || !ast.arg1().isFree(series.expansionVariable))) {
      return F.NIL;
    }
    if (!isAnalyticTerm(ast.setAtCopy(ast.argSize(), series.expansionVariable))) {
      return F.NIL;
    }
    return composeFunction(head, arg -> ast.setAtCopy(ast.argSize(), arg), series, true, engine);
  }

  /**
   * The function <code>call(s)</code> of the series <code>s</code>, see
   * {@link #unaryFunction(IExpr, ASTSeriesData, EvalEngine)}.
   *
   * @param valueRequired <code>true</code> if the value of <code>call</code> at the constant term
   *        must be free of <code>head</code>; a function which isn't elementary is only expanded
   *        where it evaluates
   */
  private static @AllowNIL IExpr composeFunction(IExpr head,
      java.util.function.Function<IExpr, IExpr> call, ASTSeriesData series, boolean valueRequired,
      EvalEngine engine) {
    int lead = series.minExponent;
    while (lead < series.truncateOrder && series.coefficient(lead).isZero()) {
      lead++;
    }
    if (lead >= series.truncateOrder) {
      // nothing is known about the series
      return F.NIL;
    }
    IExpr logTerm = F.C0;
    ASTSeriesData s = series;
    if (head == S.Log && lead != 0) {
      // Log(c*x^m*(1+u)) == Log(c) + m*Log(x) + Log(1+u)
      IExpr c = series.coefficient(lead);
      IExpr x = series.expansionVariable;
      IExpr x0 = series.expansionPoint;
      IRational m = F.QQ(lead, series.puiseuxDenominator).normalize();
      if (x0.isInfinity()) {
        // Log(c*x^-m) with a positive x
        logTerm = F.Plus(F.Log(c), F.Times(m.negate(), F.Log(x)));
      } else if (x0.isDirectedInfinity()) {
        return F.NIL;
      } else {
        IExpr w = x0.isZero() ? x : engine.evaluate(F.Subtract(x, x0));
        int side = sideOfPoint(w, 0);
        if (side > 0 || (c.isPositiveResult() && m.isGT(F.CN1) && !m.isGT(F.C1))) {
          logTerm = F.Plus(F.Log(c), F.Times(m, F.Log(w)));
        } else if (side < 0) {
          logTerm = F.Plus(F.Log(F.Times(c, F.Power(F.CN1, m))),
              F.Times(m, F.Log(F.Negate(w))));
        } else {
          // Log(x^2) is not 2*Log(x) and Log(1/x) is not -Log(x) for a negative x
          logTerm = F.Log(F.Times(c, F.Power(w, m)));
        }
      }
      s = series.shift(-lead).times(F.Power(c, F.CN1));
      s.setCoeff(0, F.C1);
      lead = 0;
    }
    if (lead < 0) {
      return F.NIL;
    }
    final IExpr s0 = s.coefficient(0);
    // t = s - s0 from its leading index v on
    int v = 1;
    while (v < s.truncateOrder && s.coefficient(v).isZero()) {
      v++;
    }
    final IExpr y = F.Dummy("y");
    if (v >= s.truncateOrder) {
      ASTSeriesData constant =
          new ASTSeriesData(s.expansionVariable, s.expansionPoint, 0, s.truncateOrder,
              s.puiseuxDenominator);
      IExpr value = engine.evaluate(F.Plus(logTerm, call.apply(s0)));
      if (!value.isFreeOfInfinityOrIndeterminate() || (valueRequired && !value.isFree(head))) {
        return F.NIL;
      }
      if (!value.isZero()) {
        constant.setCoeff(0, value);
      }
      return constant;
    }
    ASTSeriesData t = new ASTSeriesData(s.expansionVariable, s.expansionPoint, v,
        s.truncateOrder, s.puiseuxDenominator);
    for (int i = v; i < s.truncateOrder; i++) {
      IExpr coefficient = s.coefficient(i);
      if (!coefficient.isZero()) {
        t.setCoeff(i, coefficient);
      }
    }
    // the terms t^k with (k+1)*v beyond the order of t can't change the result
    final int outerN = (s.truncateOrder + v - 1) / v + 1;
    ASTSeriesData outer = seriesDataRecursive(call.apply(y), y, s0, outerN, 0, engine);
    if (outer == null || outer.puiseuxDenominator != 1 || outer.truncateOrder <= outerN
        || (outer.minExponent < 0 && head == S.Log)) {
      return F.NIL;
    }
    for (int k = outer.minExponent; k < outer.exponentBound; k++) {
      IExpr a = outer.coefficient(k);
      if (!a.isFree(y) || !a.isFree(S.Derivative, true) || !a.isFree(S.DiracDelta, true)
          || !a.isFreeOfInfinityOrIndeterminate()) {
        // the series of f at the point isn't a plain Taylor or Laurent series
        return F.NIL;
      }
    }
    // the first neglected term of the outer series
    ASTSeriesData result = new ASTSeriesData(s.expansionVariable, s.expansionPoint, 0,
        (outerN + 1) * v, s.puiseuxDenominator);
    IExpr c0 = engine.evaluate(F.Plus(logTerm, outer.coefficient(0)));
    if (!c0.isZero()) {
      result.setCoeff(0, c0);
    }
    if (outer.minExponent < 0) {
      // the poles of f at the constant term: the negative powers of t
      ASTSeriesData tInverse = t.inverse();
      ASTSeriesData inversePower = tInverse;
      for (int k = -1; k >= outer.minExponent; k--) {
        engine.checkTimeLimit();
        if (k < -1) {
          inversePower = inversePower.timesPS(tInverse);
        }
        IExpr a = outer.coefficient(k);
        if (!a.isZero()) {
          result = result.plusPS(inversePower.times(a));
        }
      }
    }
    ASTSeriesData power = t;
    for (int k = 1; k <= outerN; k++) {
      engine.checkTimeLimit();
      if (k > 1) {
        power = power.timesPS(t);
      }
      IExpr a = outer.coefficient(k);
      if (!a.isZero()) {
        result = result.plusPS(power.times(a));
      }
    }
    return result;
  }

  public ASTSeriesData shift(int shift) {
    ASTSeriesData series = new ASTSeriesData(this.expansionVariable, this.expansionPoint,
        this.minExponent + shift, truncateOrder + shift, puiseuxDenominator);
    for (int i = this.minExponent; i < this.exponentBound; i++) {
      series.setCoeff(i + shift, this.coefficient(i));
    }
    return series;
  }

  public ASTSeriesData shift(int shift, IExpr coefficient, int power) {
    ASTSeriesData series = new ASTSeriesData(this.expansionVariable, this.expansionPoint,
        this.minExponent + shift, power, puiseuxDenominator);
    for (int i = this.minExponent; i < this.exponentBound; i++) {
      series.setCoeff(i + shift, this.coefficient(i).times(coefficient));
    }
    return series;
  }

  public ASTSeriesData shiftTimes(int shift, IExpr coefficient, int power) {
    int newMinExponent = this.minExponent * shift;
    int newPower = power * shift;
    ASTSeriesData series = new ASTSeriesData(this.expansionVariable, this.expansionPoint,
        newMinExponent, newPower, puiseuxDenominator);
    for (int i = this.minExponent; i < this.exponentBound; i++) {
      series.setCoeff(i * shift, this.coefficient(i).times(coefficient));
    }
    return series;
  }


  @Override
  public int size() {
    return 7;
  }

  /** From this number of coefficients on a product of rational series is computed in integers. */
  private static final int RATIONAL_PRODUCT_SIZE = 16;

  /**
   * Set the coefficients of the product of two series with rational coefficients in
   * <code>product</code>. The coefficients of a factor are brought to a common denominator: the sums
   * are sums of integers, and each coefficient of the product is reduced once.
   *
   * @param scaleA the factor of the exponents of <code>a</code> in the product
   * @param scaleB the factor of the exponents of <code>b</code> in the product
   * @return <code>false</code> if a coefficient isn't rational or the series are short
   */
  private static boolean rationalProduct(ASTSeriesData a, int scaleA, ASTSeriesData b, int scaleB,
      ASTSeriesData product) {
    if (Math.min(a.coefficientMap.size(), b.coefficientMap.size()) < RATIONAL_PRODUCT_SIZE) {
      return false;
    }
    final BigInteger[] numeratorsA = new BigInteger[a.exponentBound - a.minExponent];
    final BigInteger denominatorA = a.commonDenominator(numeratorsA);
    if (denominatorA == null) {
      return false;
    }
    final BigInteger[] numeratorsB = new BigInteger[b.exponentBound - b.minExponent];
    final BigInteger denominatorB = b.commonDenominator(numeratorsB);
    if (denominatorB == null) {
      return false;
    }
    final EvalEngine engine = EvalEngine.get();
    final int start = a.minExponent * scaleA + b.minExponent * scaleB;
    final BigInteger[] sums = new BigInteger[Math.max(0, product.truncateOrder - start)];
    for (int i = 0; i < numeratorsA.length; i++) {
      if (numeratorsA[i] == null) {
        continue;
      }
      engine.checkTimeLimit();
      for (int j = 0; j < numeratorsB.length; j++) {
        final int index = i * scaleA + j * scaleB;
        if (index >= sums.length) {
          break;
        }
        if (numeratorsB[j] != null) {
          final BigInteger term = numeratorsA[i].multiply(numeratorsB[j]);
          sums[index] = sums[index] == null ? term : sums[index].add(term);
        }
      }
    }
    final BigInteger denominator = denominatorA.multiply(denominatorB);
    for (int i = 0; i < sums.length; i++) {
      if (sums[i] != null && sums[i].signum() != 0) {
        engine.checkTimeLimit();
        product.setCoeff(start + i, F.QQ(sums[i], denominator).normalize());
      }
    }
    return true;
  }

  /**
   * The least common denominator of the coefficients.
   *
   * @param numerators set to the numerators over the common denominator, <code>null</code> for
   *        <code>0</code>
   * @return <code>null</code> if a coefficient isn't rational
   */
  private BigInteger commonDenominator(BigInteger[] numerators) {
    BigInteger denominator = BigInteger.ONE;
    for (int i = 0; i < numerators.length; i++) {
      final IExpr coefficient = coefficient(minExponent + i);
      if (!coefficient.isRational()) {
        return null;
      }
      final BigInteger d = ((IRational) coefficient).toBigDenominator();
      denominator = denominator.multiply(d.divide(denominator.gcd(d)));
    }
    for (int i = 0; i < numerators.length; i++) {
      final IRational coefficient = (IRational) coefficient(minExponent + i);
      if (!coefficient.isZero()) {
        numerators[i] =
            coefficient.toBigNumerator().multiply(denominator.divide(coefficient.toBigDenominator()));
      }
    }
    return denominator;
  }

  public ASTSeriesData sqrPS() {
    int newPower = truncateOrder + minExponent;
    int minSize = minExponent + minExponent;
    ASTSeriesData series =
        new ASTSeriesData(expansionVariable, expansionPoint, minSize, newPower, puiseuxDenominator);
    if (rationalProduct(this, 1, this, 1, series)) {
      return series;
    }
    for (int n = minSize; n < newPower; n++) {
      IASTAppendable sum = F.PlusAlloc(n - minSize + 1);
      for (int k = this.minExponent; k < this.exponentBound; k++) {
        int j = n - k;
        if (j >= this.minExponent && j < this.truncateOrder) {
          sum.append(F.Times(this.coefficient(k), this.coefficient(j)));
        }
      }
      IExpr value = F.eval(sum);
      if (!value.isZero()) {
        series.setCoeff(n, value);
      }
    }
    return series;
  }

  @Override
  public ASTSeriesData subtract(IExpr b) {
    if (b instanceof ASTSeriesData) {
      ASTSeriesData difference = combineSeries(((ASTSeriesData) b).negate(), false);
      return difference != null ? difference : subtractPS((ASTSeriesData) b);
    }
    if (b.isZero()) {
      return this;
    }
    if (!b.isFree(expansionVariable)) {
      ASTSeriesData bSeries = seriesDataRecursive(b, expansionVariable, expansionPoint,
          truncateOrder, EvalEngine.get());
      if (bSeries != null) {
        return subtractPS(bSeries);
      }
    }
    final IExpr constant = coefficient(0);
    // the difference of two equal sums with nested radicals isn't always evaluated to 0
    IExpr value = constant.equals(b) ? F.C0 : F.eval(constant.subtract(b));
    ASTSeriesData series = copy();
    if (value.isZero()) {
      series.setZero(0);
    } else {
      series.setCoeff(0, value);
    }
    return series;
  }

  public ASTSeriesData subtractPS(ASTSeriesData b) {
    return plusSubtractPS(b, true);
  }

  /**
   * Determines whether multiplying this series by the factor {@code b} can be folded into the
   * coefficients (i.e. {@code b} acts as a scalar w.r.t. the expansion variable, or is a
   * <code>x^rational</code> Puiseux shift around 0). Factors that depend on the expansion variable
   * in any other way (e.g. a branch discriminator <code>(-1)^Floor[...Arg[x-x0]...]</code>) must be
   * kept as an explicit symbolic product instead.
   *
   * @param b the multiplicative factor
   * @return {@code true} if the factor may be distributed into the coefficients
   */
  public boolean isScalarTimesFactor(IExpr b) {
    if (b instanceof ASTSeriesData) {
      // series * series is handled by timesPS
      return true;
    }
    if (b.isFree(expansionVariable, true)) {
      return true;
    }
    if (expansionPoint.isZero()) {
      if (b.equals(expansionVariable)) {
        return true;
      }
      if (b.isPower() && b.base().equals(expansionVariable) && b.exponent().isRational()) {
        return true;
      }
    }
    return false;
  }

  @Override
  public ASTSeriesData times(IExpr b) {
    if (b instanceof ASTSeriesData) {
      ASTSeriesData product = combineSeries((ASTSeriesData) b, true);
      return product != null ? product : timesPS((ASTSeriesData) b);
    }
    if (b.isOne()) {
      return this;
    }
    if (expansionPoint.isZero()) {
      if (b.isPower()) {
        IExpr base = b.base();
        IExpr exponent = b.exponent();
        if (base.equals(expansionVariable)) {
          if (exponent.isFraction()) {
            IFraction frac = (IFraction) exponent;
            int p = frac.toBigNumerator().intValueExact(); // may throw for huge p
            int q = frac.toBigDenominator().intValueExact();
            if (q > 0) {
              ASTSeriesData result = timesPuiseux(p, q);
              if (result != null) {
                return result;
              }
            }
          } else if (exponent.isInteger()) {
            int n = exponent.toIntDefault();
            if (n != Config.INVALID_INT) {
              ASTSeriesData result = timesPuiseux(n, 1);
              if (result != null) {
                return result;
              }
            }
          }
        }
      } else if (b.isSymbol() && b.equals(expansionVariable)) {
        // b = x ≡ x^1
        ASTSeriesData result = timesPuiseux(1, 1);
        if (result != null) {
          return result;
        }
      }
    }

    // General case: multiply every coefficient by b (b is a scalar w.r.t. the variable)
    ASTSeriesData series = copy();
    for (int i = minExponent; i < exponentBound; i++) {
      series.setCoeff(i, this.coefficient(i).times(b));
    }
    return series;
  }

  /**
   * Multiply this series by the expression {@code b}. In contrast to {@link #times(IExpr)}, a
   * factor which depends on the expansion variable in a way the Puiseux shift cannot express (for
   * example <code>Sin(x)</code> or <code>1+x</code>) is expanded into a series and multiplied
   * coefficient-wise, instead of being kept as a symbolic product.
   *
   * @param b the multiplicative factor
   * @return the resulting series or {@code null} if {@code b} depends on the expansion variable but
   *         cannot be expanded into a series
   */
  public ASTSeriesData timesExpr(IExpr b) {
    if (b instanceof ASTSeriesData) {
      return combineSeries((ASTSeriesData) b, true);
    }
    if (b.isOne()) {
      return this;
    }
    if (isScalarTimesFactor(b)) {
      return times(b);
    }
    if (b.has(e -> e instanceof ASTSeriesData, true)) {
      // E^SeriesData(...) at an essential singularity: expanding it gives the factor itself
      return null;
    }
    if (!isAnalyticTerm(b) || hasExponentialOfPolynomialAtInfinity(b)) {
      return null;
    }
    ASTSeriesData bSeries = expansionPoint.isDirectedInfinity() //
        ? seriesAtInfinity(b, EvalEngine.get())
        : seriesDataRecursive(b, expansionVariable, expansionPoint, truncateOrder,
            EvalEngine.get());
    if (bSeries == null) {
      return null;
    }
    return timesPS(bSeries);
  }

  public ASTSeriesData timesPS(ASTSeriesData b) {
    if (this.equals(b)) {
      return sqrPS();
    }
    int newDenominator = ArithmeticUtils.lcm(puiseuxDenominator, b.puiseuxDenominator);
    int scaleA = newDenominator / puiseuxDenominator;
    int scaleB = newDenominator / b.puiseuxDenominator;

    int t1 = truncateOrder * scaleA;
    int t2 = b.truncateOrder * scaleB;
    int n1 = minExponent * scaleA;
    int n2 = b.minExponent * scaleB;

    int newPower = Math.min(t1 + n2, t2 + n1);
    int minSize = n1 + n2;

    ASTSeriesData series =
        new ASTSeriesData(expansionVariable, expansionPoint, minSize, newPower, newDenominator);

    if (rationalProduct(this, scaleA, b, scaleB, series)) {
      return series;
    }
    for (int n = minSize; n < newPower; n++) {
      IASTAppendable sum = F.PlusAlloc(n - minSize + 1);
      for (int k = this.minExponent; k < this.exponentBound; k++) {
        int i = k * scaleA;
        int j = n - i;
        if (j >= n2 && j < t2 && (j % scaleB == 0)) {
          int kb = j / scaleB;
          sum.append(F.Times(this.coefficient(k), b.coefficient(kb)));
        }
      }
      IExpr value = F.eval(sum);
      if (!value.isZero()) {
        series.setCoeff(n, value);
      }
    }
    return series;
  }

  @Override
  public IExpr[] toArray() {
    IExpr[] result = new IExpr[7];
    result[0] = head();
    result[1] = arg1();
    result[2] = arg2();
    result[3] = arg3();
    result[4] = arg4();
    result[5] = arg5();
    result[6] = get(6);
    return result;
  }

  public IAST toSeriesData() {
    int capacity = exponentBound - minExponent;
    IASTAppendable coefficientList = F.ListAlloc(capacity > 0 ? capacity : 4);

    for (int i = minExponent; i < exponentBound; i++) {
      IExpr coeff = coefficient(i);
      // Recursively convert inner multivariate coefficients to pure AST nodes
      if (coeff instanceof ASTSeriesData) {
        coefficientList.append(((ASTSeriesData) coeff).toSeriesData());
      } else {
        coefficientList.append(coeff);
      }
    }

    return F.SeriesData(expansionVariable, expansionPoint, coefficientList, F.ZZ(minExponent),
        F.ZZ(truncateOrder), F.ZZ(puiseuxDenominator));
  }

  public int truncateOrder() {
    return truncateOrder;
  }

  @Override
  public void writeExternal(ObjectOutput objectOutput) throws IOException {
    // only the flags which cannot be recomputed are persisted
    objectOutput.writeShort(fEvalFlags & EvalFlags.Mask.PERSISTENT);
    int size = size();
    objectOutput.writeInt(size);
    for (int i = 0; i < size; i++) {
      objectOutput.writeObject(get(i));
    }
  }

  private Object writeReplace() {
    return optional();
  }

}
