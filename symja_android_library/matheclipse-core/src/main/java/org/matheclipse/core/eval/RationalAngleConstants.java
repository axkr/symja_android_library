package org.matheclipse.core.eval;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import edu.jas.arith.BigRational;
import edu.jas.poly.AlgebraicNumber;
import edu.jas.poly.AlgebraicNumberRing;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.Monomial;

/**
 * The exact value of a constant which is built from rational numbers, <code>I</code> and the
 * trigonometric functions of rational multiples of <code>Pi</code> with <code>Plus</code>,
 * <code>Times</code> and integer powers, like <code>Cos(Pi/7)-Cos(2*Pi/7)+Cos(3*Pi/7)</code>.
 *
 * <p>
 * Every such function is a rational function of the primitive root of unity
 * <code>z = E^(I*Pi/m)</code>, <code>m</code> the least common multiple of the denominators and 2:
 * <code>Cos(k*Pi/m) == (z^k + z^(2*m-k))/2</code>, <code>Sin(k*Pi/m) == (z^k - z^(2*m-k))/(2*I)</code>
 * and <code>I == z^(m/2)</code>. The constant is a rational function <code>p(z)/q(z)</code>, and
 * its value is the remainder of <code>p*q^(-1)</code> modulo the cyclotomic polynomial of order
 * <code>2*m</code>, the minimal polynomial of <code>z</code>. Its powers <code>1, z, z^2, ...</code>
 * below the degree are linearly independent over the rationals, so the constant is a rational
 * number exactly if the remainder is one. The computation is exact.
 */
public final class RationalAngleConstants {

  /** The largest denominator of a rational multiple of <code>Pi</code> which is used. */
  private static final int MAX_DENOMINATOR = 60;

  /** The largest leaf count of a constant which is evaluated. */
  private static final int MAX_LEAF_COUNT = 400;

  private RationalAngleConstants() {}

  /**
   * The rational <code>r</code> of an argument <code>r*Pi</code> whose denominator is at most
   * <code>maxDenominator</code>, else <code>null</code>.
   */
  public static IRational rationalMultipleOfPi(IExpr arg, int maxDenominator) {
    if (arg == S.Pi) {
      return F.C1;
    }
    if (arg.isTimes() && arg.argSize() == 2 && arg.first().isRational() && arg.second() == S.Pi) {
      IRational r = (IRational) arg.first();
      // toIntDefault() is negative for a denominator outside the int range
      int q = r.denominator().toIntDefault();
      return q > 0 && q <= maxDenominator ? r : null;
    }
    return null;
  }

  private static IRational rationalMultipleOfPi(IExpr arg) {
    return rationalMultipleOfPi(arg, MAX_DENOMINATOR);
  }

  private static boolean isTrigonometric(IExpr expr) {
    return expr.isAST1() && (expr.isAST(S.Sin, 2) || expr.isAST(S.Cos, 2)
        || expr.isAST(S.Tan, 2) || expr.isAST(S.Cot, 2) || expr.isAST(S.Sec, 2)
        || expr.isAST(S.Csc, 2));
  }

  /**
   * Test if <code>expr</code> is built from rational numbers, complex numbers with rational parts,
   * <code>I</code> and trigonometric functions of rational multiples of <code>Pi</code> with
   * <code>Plus</code>, <code>Times</code> and integer powers, with one trigonometric function at
   * least.
   */
  public static boolean isCandidate(IExpr expr) {
    if (expr.leafCount() > MAX_LEAF_COUNT) {
      return false;
    }
    boolean[] trig = new boolean[1];
    boolean[] other = new boolean[1];
    collect(expr, trig, other, new int[] {1});
    return trig[0] && !other[0];
  }

  /**
   * @param lcm the least common multiple of the denominators which were seen, and 2
   */
  private static void collect(IExpr expr, boolean[] trig, boolean[] other, int[] lcm) {
    if (other[0]) {
      return;
    }
    if (expr.isRational() || expr == S.I) {
      return;
    }
    if (expr instanceof IComplex) {
      IComplex c = (IComplex) expr;
      if (!c.re().isRational() || !c.im().isRational()) {
        other[0] = true;
      }
      return;
    }
    if (isTrigonometric(expr)) {
      IRational r = rationalMultipleOfPi(expr.first());
      if (r == null) {
        other[0] = true;
      } else {
        trig[0] = true;
        lcm[0] = lcm(lcm[0], r.denominator().toIntDefault());
        if (lcm[0] > 2 * MAX_DENOMINATOR) {
          other[0] = true;
        }
      }
      return;
    }
    if (expr.isPlus() || expr.isTimes()) {
      for (IExpr arg : (IAST) expr) {
        collect(arg, trig, other, lcm);
      }
      return;
    }
    if (expr.isPower() && expr.exponent().isInteger()) {
      int k = expr.exponent().toIntDefault();
      if (k == Integer.MIN_VALUE || Math.abs(k) > 32) {
        other[0] = true;
        return;
      }
      collect(expr.base(), trig, other, lcm);
      return;
    }
    other[0] = true;
  }

  private static int lcm(int a, int b) {
    int x = a;
    int y = b;
    while (y != 0) {
      int t = x % y;
      x = y;
      y = t;
    }
    return a / x * b;
  }

  /**
   * The value of <code>expr</code> if it is a rational number.
   *
   * @param expr a constant which {@link #isCandidate(IExpr)} accepts
   * @return the rational value, or {@link F#NIL} if the constant isn't rational, has a pole or isn't
   *         such a constant
   */
  public static @AllowNIL IExpr rationalValue(IExpr expr, EvalEngine engine) {
    IExpr[] form = cyclotomicForm(expr, engine);
    if (form == null) {
      return F.NIL;
    }
    return form[2].isRational() ? form[2] : F.NIL;
  }

  /**
   * The minimal polynomial of <code>expr</code> in <code>x</code>: the product of
   * <code>x - a(z^j)</code> over the distinct conjugates <code>a(z^j)</code>, <code>j</code> prime
   * to <code>2*m</code>, reduced modulo the cyclotomic polynomial. The conjugates which agree are
   * found numerically; the product is only taken if all its coefficients are rational, which holds
   * exactly for the whole orbit of conjugates.
   *
   * @param expr a constant which {@link #isCandidate(IExpr)} accepts
   * @return the minimal polynomial with integer coefficients and a positive leading coefficient, or
   *         {@link F#NIL} if the constant has a pole or isn't such a constant
   */
  public static @AllowNIL IExpr minimalPolynomial(IExpr expr, IExpr x, EvalEngine engine) {
    IExpr[] form = cyclotomicForm(expr, engine);
    if (form == null) {
      return F.NIL;
    }
    final ISymbol z = (ISymbol) form[0];
    final IExpr a = form[2];
    final int order = form[3].toIntDefault();
    IExpr characteristic;
    if (a.isRational()) {
      characteristic = F.Subtract(x, a);
    } else {
      characteristic = conjugateProduct(a, form[1], z, order, x, engine);
      if (characteristic.isNIL()) {
        return F.NIL;
      }
    }
    if (!characteristic.isPolynomial(x) || characteristic.isFree(x)) {
      return F.NIL;
    }
    // integer coefficients without a common factor and a positive leading coefficient
    IExpr numerator = engine.evaluate(F.Expand(F.Numerator(F.Together(characteristic))));
    IExpr coefficients = engine.evaluate(F.CoefficientList(numerator, x));
    if (!coefficients.isList() || coefficients.argSize() < 2
        || !((IAST) coefficients).forAll(IExpr::isInteger)) {
      return F.NIL;
    }
    IExpr content = engine.evaluate(F.Apply(S.GCD, coefficients));
    if (coefficients.last().isNegativeResult()) {
      content = content.negate();
    }
    return engine.evaluate(F.Expand(F.Divide(numerator, content)));
  }

  /**
   * The product of <code>x - a(z^j)</code> over the distinct conjugates of <code>a(z)</code>,
   * computed in the field of the <code>order</code>-th roots of unity.
   *
   * @return the product, a polynomial in <code>x</code> with rational coefficients, or
   *         {@link F#NIL} if a coefficient isn't rational, so that conjugates were wrongly taken
   *         for equal or distinct
   */
  private static @AllowNIL IExpr conjugateProduct(IExpr a, IExpr cyclotomic, ISymbol z, int order,
      IExpr x, EvalEngine engine) {
    GenPolynomial<BigRational> aPolynomial;
    GenPolynomial<BigRational> modulus;
    try {
      JASConvert<BigRational> jas = new JASConvert<BigRational>(F.list(z), BigRational.ZERO);
      aPolynomial = jas.expr2JAS(a, false);
      modulus = jas.expr2JAS(cyclotomic, false);
    } catch (JASConversionException e) {
      return F.NIL;
    }
    if (aPolynomial == null || modulus == null) {
      return F.NIL;
    }
    AlgebraicNumberRing<BigRational> field = new AlgebraicNumberRing<BigRational>(modulus, true);
    GenPolynomialRing<AlgebraicNumber<BigRational>> xRing =
        new GenPolynomialRing<AlgebraicNumber<BigRational>>(field, 1);
    GenPolynomial<AlgebraicNumber<BigRational>> xVariable = xRing.univariate(0);
    GenPolynomial<AlgebraicNumber<BigRational>> product = xRing.getONE();
    java.util.List<double[]> seen = new java.util.ArrayList<double[]>();
    for (int j = 1; j < order; j++) {
      if (java.math.BigInteger.valueOf(j).gcd(java.math.BigInteger.valueOf(order))
          .intValue() != 1) {
        continue;
      }
      engine.checkTimeLimit();
      // a(z^j) modulo the cyclotomic polynomial
      GenPolynomial<BigRational> substituted = aPolynomial.ring.getZERO();
      for (Monomial<BigRational> monomial : aPolynomial) {
        long exponent = monomial.exponent().getVal(0) * j % order;
        substituted = substituted.sum(monomial.coefficient(), ExpVector.create(1, 0, exponent));
      }
      AlgebraicNumber<BigRational> conjugate =
          new AlgebraicNumber<BigRational>(field, substituted);
      // its value at z == E^(2*Pi*I/order)
      double re = 0.0;
      double im = 0.0;
      for (Monomial<BigRational> monomial : conjugate.getVal()) {
        double angle = 2.0 * Math.PI * monomial.exponent().getVal(0) / order;
        double c = monomial.coefficient().doubleValue();
        re += c * Math.cos(angle);
        im += c * Math.sin(angle);
      }
      double norm = Math.max(1.0, Math.hypot(re, im));
      boolean known = false;
      for (double[] v : seen) {
        if (Math.hypot(v[0] - re, v[1] - im) < 1.0e-9 * norm) {
          known = true;
          break;
        }
      }
      if (known) {
        continue;
      }
      seen.add(new double[] {re, im});
      product = product.multiply(xVariable.subtract(conjugate));
    }
    IASTAppendable result = F.PlusAlloc(product.length());
    for (Monomial<AlgebraicNumber<BigRational>> monomial : product) {
      GenPolynomial<BigRational> value = monomial.coefficient().getVal();
      if (!value.isConstant()) {
        return F.NIL;
      }
      BigRational c = value.leadingBaseCoefficient();
      result.append(F.Times(F.Divide(F.ZZ(c.numerator()), F.ZZ(c.denominator())),
          F.Power(x, F.ZZ(monomial.exponent().getVal(0)))));
    }
    return engine.evaluate(result);
  }

  /**
   * The constant as a polynomial <code>a(z)</code> of the primitive root of unity, reduced modulo
   * the cyclotomic polynomial.
   *
   * @return <code>{z, Cyclotomic(2*m, z), a(z), 2*m}</code>, or <code>null</code> if the constant has a
   *         pole or isn't such a constant
   */
  private static IExpr[] cyclotomicForm(IExpr expr, EvalEngine engine) {
    boolean[] trig = new boolean[1];
    boolean[] other = new boolean[1];
    int[] lcm = new int[] {2};
    collect(expr, trig, other, lcm);
    if (!trig[0] || other[0]) {
      return null;
    }
    final int m = lcm[0];
    final ISymbol z = F.Dummy("z");
    final IExpr imaginaryUnit = F.Power(z, F.ZZ(m / 2));
    IExpr inZ = expr.replaceAll(e -> {
      if (e == S.I) {
        return imaginaryUnit;
      }
      if (e instanceof IComplex) {
        IComplex c = (IComplex) e;
        return F.Plus(c.re(), F.Times(c.im(), imaginaryUnit));
      }
      if (isTrigonometric(e)) {
        IRational r = rationalMultipleOfPi(e.first());
        // r*Pi == k*Pi/m with 0 <= k < 2*m
        IInteger kk = r.multiply(F.ZZ(m)).numerator().mod(F.ZZ(2L * m));
        int k = kk.toIntDefault();
        IExpr zk = F.Power(z, F.ZZ(k));
        IExpr zMinusK = F.Power(z, F.ZZ((2 * m - k) % (2 * m)));
        IExpr cos = F.Times(F.C1D2, F.Plus(zk, zMinusK));
        // Sin(u) == (z^k - z^(-k))/(2*I) == -I*(z^k - z^(-k))/2
        IExpr sin = F.Times(F.CN1D2, imaginaryUnit, F.Subtract(zk, zMinusK));
        if (e.isAST(S.Cos)) {
          return cos;
        }
        if (e.isAST(S.Sin)) {
          return sin;
        }
        if (e.isAST(S.Tan)) {
          return F.Divide(sin, cos);
        }
        if (e.isAST(S.Cot)) {
          return F.Divide(cos, sin);
        }
        if (e.isAST(S.Sec)) {
          return F.Power(cos, F.CN1);
        }
        return F.Power(sin, F.CN1);
      }
      return F.NIL;
    }).orElse(expr);
    IExpr together = engine.evaluate(F.Together(inZ));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    final IInteger order = F.ZZ(2L * m);
    IExpr cyclotomic = engine.evaluate(F.binaryAST2(S.Cyclotomic, order, z));
    if (!numerator.isPolynomial(z) || !denominator.isPolynomial(z)) {
      return null;
    }
    engine.checkTimeLimit();
    IExpr denominatorRemainder =
        engine.evaluate(F.PolynomialRemainder(denominator, cyclotomic, z));
    if (denominatorRemainder.isZero()) {
      // a pole, like Tan(Pi/2)
      return null;
    }
    IExpr numeratorRemainder =
        engine.evaluate(F.PolynomialRemainder(F.Expand(numerator), cyclotomic, z));
    if (numeratorRemainder.isZero()) {
      return new IExpr[] {z, cyclotomic, F.C0, order};
    }
    if (denominatorRemainder.isRational()) {
      return new IExpr[] {z, cyclotomic,
          engine.evaluate(F.Expand(F.Divide(numeratorRemainder, denominatorRemainder))), order};
    }
    // the inverse of the denominator modulo the cyclotomic polynomial: s*q + t*c == g with a
    // rational g, since the cyclotomic polynomial is irreducible and doesn't divide q
    IExpr gcd = engine
        .evaluate(F.ternaryAST3(S.PolynomialExtendedGCD, denominatorRemainder, cyclotomic, z));
    if (!gcd.isList2() || !gcd.first().isRational() || gcd.first().isZero()
        || !gcd.second().isList2()) {
      return null;
    }
    IExpr s = engine.evaluate(F.Divide(gcd.second().first(), gcd.first()));
    if (!s.isPolynomial(z) || !engine.evaluate(F.PolynomialRemainder(
        F.Expand(F.Subtract(F.Times(s, denominatorRemainder), F.C1)), cyclotomic, z)).isZero()) {
      // not the inverse
      return null;
    }
    IExpr value = engine.evaluate(
        F.PolynomialRemainder(F.Expand(F.Times(numeratorRemainder, s)), cyclotomic, z));
    return value.isPolynomial(z) ? new IExpr[] {z, cyclotomic, value, order} : null;
  }
}
