package org.matheclipse.core.reflection.system;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatRuntimeException;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.functions.WorkingPrecision;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.external.apfloat.ApcomplexSiegelThetaMath;

/**
 * <code>SiegelTheta(W, s)</code> - the Riemann theta function
 * <code>Sum(Exp(Pi*I*(n.W.n + 2*n.s)))</code> over all vectors <code>n</code> of integers, for a
 * symmetric matrix <code>W</code> with a positive definite imaginary part.
 * <code>SiegelTheta({a, b}, W, s)</code> has the characteristics <code>a</code> and
 * <code>b</code>: <code>Sum(Exp(Pi*I*((n+a).W.(n+a) + 2*(n+a).(s+b))))</code>.
 */
public class SiegelTheta extends AbstractFunctionEvaluator {

  /** The largest dimension. */
  private static final int MAX_DIMENSION = 12;

  /** The largest number of digits by which the arguments may enlarge the working precision. */
  private static final double MAX_EXTRA_DIGITS = 2000.0;

  public SiegelTheta() {}

  @Override
  public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
    ast = (IAST) TrainingMethod.dense(ast);
    final IExpr matrix = ast.getAt(ast.argSize() - 1);
    final IExpr vector = ast.last();
    final IExpr characteristics = ast.isAST3() ? ast.arg1() : F.NIL;
    if (!matrix.isList() || !vector.isList()
        || (characteristics.isPresent() && !characteristics.isList())) {
      return F.NIL;
    }
    final int g = vector.argSize();
    if (g < 1 || matrix.argSize() != g || !((IAST) matrix).forAll(row -> isVector(row, g))
        || !isVector(vector, g)
        || (characteristics.isPresent() && (!characteristics.isList2()
            || !isVector(characteristics.first(), g) || !isVector(characteristics.second(), g)))) {
      // Expecting a square matrix and vectors of the same length in `1`.
      return Errors.printMessage(S.SiegelTheta, "dims", F.list(ast), engine);
    }
    if (g > MAX_DIMENSION || !(engine.isNumericMode()
        || ast.has(x -> x.isInexactNumber(), false))) {
      return F.NIL;
    }
    final boolean machine = !engine.isArbitraryMode() && (ast.has(x -> x.isMachineNumber(), false)
        || !ast.has(x -> x.isInexactNumber(), false));
    final int digits = machine ? WorkingPrecision.digits(false, engine)
        : WorkingPrecision.digits(true, engine, flat(ast));
    final Arguments arguments = new Arguments(g);
    for (int i = 0; i < g; i++) {
      for (int j = 0; j < g; j++) {
        arguments.w[i][j] = number(((IAST) matrix).getPart(i + 1, j + 1), digits, engine);
      }
      arguments.s[i] = number(vector.getAt(i + 1), digits, engine);
      if (characteristics.isPresent()) {
        arguments.a[i] = number(((IAST) characteristics).getPart(1, i + 1), digits, engine);
        arguments.b[i] = number(((IAST) characteristics).getPart(2, i + 1), digits, engine);
      }
    }
    if (!arguments.isNumeric()) {
      return F.NIL;
    }
    try {
      if (!arguments.symmetrize(digits) || !arguments.isPositiveDefinite(digits)) {
        // The matrix `1` isn't symmetric with a positive definite imaginary part.
        return Errors.printMessage(S.SiegelTheta, "notsg", F.list(matrix), engine);
      }
      final double extra = arguments.extraDigits();
      if (!(extra <= MAX_EXTRA_DIGITS)) {
        return F.NIL;
      }
      int target = digits + 4;
      ApcomplexSiegelThetaMath theta = null;
      for (int step = 0; step < 4; step++) {
        theta = arguments.theta(target + 5 + (int) Math.ceil(extra), target);
        final int lost = theta.lostDigits();
        if (lost <= target - digits - 2) {
          break;
        }
        // next to a zero
        target = digits + 4 + Math.min(lost, 2 * digits);
      }
      final Apcomplex value = theta.value();
      final boolean real = arguments.isRealSum();
      return machine ? WorkingPrecision.toNumber(value, real, false)
          : WorkingPrecision.round(real ? value.real() : value, digits);
    } catch (ArithmeticException | ApfloatRuntimeException ex) {
      Errors.rethrowsInterruptException(ex);
      return F.NIL;
    }
  }

  private static boolean isVector(IExpr expr, int g) {
    return expr.isList() && expr.argSize() == g && ((IAST) expr).forAll(x -> !x.isList());
  }

  /** All numbers of the arguments. */
  private static IExpr[] flat(IAST ast) {
    final java.util.List<IExpr> numbers = new java.util.ArrayList<>();
    ast.has(x -> {
      if (x.isNumber()) {
        numbers.add(x);
      }
      return false;
    }, false);
    return numbers.toArray(new IExpr[0]);
  }

  /** The value of a numeric expression, or <code>null</code>. */
  private static INumber number(IExpr x, int digits, EvalEngine engine) {
    if (!x.isInexactNumber()) {
      x = engine.evaluate(F.N(x, digits + WorkingPrecision.GUARD_DIGITS));
    }
    return x.isNumber() ? (INumber) x : null;
  }

  /** The arguments as they are given. */
  private static final class Arguments {
    final int g;
    final INumber[][] w;
    final INumber[] s;
    final INumber[] a;
    final INumber[] b;

    Arguments(int g) {
      this.g = g;
      w = new INumber[g][g];
      s = new INumber[g];
      a = new INumber[g];
      b = new INumber[g];
      java.util.Arrays.fill(a, F.C0);
      java.util.Arrays.fill(b, F.C0);
    }

    boolean isNumeric() {
      for (int i = 0; i < g; i++) {
        if (s[i] == null || a[i] == null || b[i] == null) {
          return false;
        }
        for (int j = 0; j < g; j++) {
          if (w[i][j] == null) {
            return false;
          }
        }
      }
      return true;
    }

    /**
     * Take the means of the elements which differ from their mirror images by rounding errors only.
     *
     * @return <code>false</code> if there is another difference
     */
    boolean symmetrize(int digits) {
      double largest = 0.0;
      for (INumber[] row : w) {
        for (INumber x : row) {
          largest = Math.max(largest, x.evalfc().norm());
        }
      }
      for (int i = 0; i < g; i++) {
        for (int j = i + 1; j < g; j++) {
          final INumber difference = (INumber) w[i][j].subtract(w[j][i]);
          if (difference.isZero()) {
            continue;
          }
          if (!(difference.evalfc().norm() <= largest * Math.pow(10.0, 3 - digits))) {
            return false;
          }
          w[i][j] = w[j][i] = (INumber) w[i][j].plus(w[j][i]).times(F.C1D2);
        }
      }
      return true;
    }

    /** The sum in the working precision, see {@link ApcomplexSiegelThetaMath}. */
    ApcomplexSiegelThetaMath theta(int precision, int digits) {
      final Apcomplex[][] matrix = new Apcomplex[g][g];
      final Apcomplex[] vector = new Apcomplex[g];
      final Apcomplex[] shift = new Apcomplex[g];
      for (int i = 0; i < g; i++) {
        for (int j = 0; j < g; j++) {
          matrix[i][j] = WorkingPrecision.apcomplex(w[i][j], precision);
        }
        shift[i] = WorkingPrecision.apcomplex(a[i], precision);
        vector[i] = WorkingPrecision.apcomplex(s[i], precision)
            .add(WorkingPrecision.apcomplex(b[i], precision));
      }
      return new ApcomplexSiegelThetaMath(matrix, vector, shift, precision, digits);
    }

    boolean isPositiveDefinite(int digits) {
      final Apfloat[][] y = new Apfloat[g][g];
      for (int i = 0; i < g; i++) {
        for (int j = 0; j < g; j++) {
          y[i][j] = WorkingPrecision.apcomplex(w[i][j], 2 * digits + 10).imag();
        }
      }
      return ApcomplexSiegelThetaMath.pivots(y) != null;
    }

    /** The digits which the size of the exponents takes away. */
    double extraDigits() {
      final Apfloat[][] y = new Apfloat[g][g];
      double largest = 1.0;
      for (int i = 0; i < g; i++) {
        largest = Math.max(largest, Math.max(s[i].evalfc().norm(),
            Math.max(a[i].evalfc().norm(), b[i].evalfc().norm())));
        for (int j = 0; j < g; j++) {
          largest = Math.max(largest, w[i][j].evalfc().norm());
          y[i][j] = WorkingPrecision.apcomplex(w[i][j], 40).imag();
        }
      }
      final double[] pivots = ApcomplexSiegelThetaMath.pivots(y);
      if (pivots == null) {
        return Double.POSITIVE_INFINITY;
      }
      double least = 1.0;
      for (double d : pivots) {
        least = Math.min(least, d);
      }
      return 3.0 * Math.log10(largest) - 3.0 * Math.log10(least) + g;
    }

    /** Whether the terms of the sum are real or pairs of conjugate numbers. */
    boolean isRealSum() {
      boolean realS = true;
      boolean imaginaryS = true;
      for (int i = 0; i < g; i++) {
        for (int j = 0; j < g; j++) {
          if (!w[i][j].re().isZero()) {
            return false;
          }
        }
        if (!a[i].isZero() || !b[i].isZero()) {
          return false;
        }
        realS &= s[i].im().isZero();
        imaginaryS &= s[i].re().isZero();
      }
      return realS || imaginaryS;
    }
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_3;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
    newSymbol.putMessage(IPatternMatcher.SET, "dims",
        F.stringx("Expecting a square matrix and vectors of the same length in `1`."));
    newSymbol.putMessage(IPatternMatcher.SET, "notsg", F.stringx(
        "The matrix `1` isn't symmetric with a positive definite imaginary part."));
  }
}
