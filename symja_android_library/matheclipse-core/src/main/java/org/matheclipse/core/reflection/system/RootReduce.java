package org.matheclipse.core.reflection.system;

import java.math.BigInteger;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.RootsFunctions;
import org.matheclipse.core.numbertheory.AlgebraicNumberField;

import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

public class RootReduce extends AbstractFunctionEvaluator {

  /** The number of bits of the largest index of a root in a sum. */
  private static final int MAX_ROOT_BITS = 7;

  /** The largest degree of the polynomial of a product of rational powers of rational numbers. */
  private static final int MAX_ROOT_DEGREE = 1000;

  /** Is it a product of roots whose power with an exponent up to the largest degree is rational? */
  private static boolean isProductOfRoots(IExpr x) {
    BigInteger degree = BigInteger.ONE;
    for (IExpr factor : x.isTimes() ? (IAST) x : F.Times(x)) {
      if (!factor.isPower() || !factor.base().isRational() || !factor.exponent().isFraction()) {
        return false;
      }
      final BigInteger index = ((IFraction) factor.exponent()).toBigDenominator();
      degree = degree.divide(degree.gcd(index)).multiply(index);
      if (degree.bitLength() > 31 || degree.intValue() > MAX_ROOT_DEGREE) {
        return false;
      }
    }
    return true;
  }

  /** {@inheritDoc} */
  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    final IExpr arg1 = ast.arg1();
    IAST list = CompareUtil.threadListLogicEquationOperators(arg1, ast, 1);
    if (list.isPresent()) {
      return list;
    }

    // Fast path: already a Root object. The 3-argument form is canonical and returned as-is; the
    // 2-argument form is normalized to Root[f, k, 0] so that RootReduce always emits the same form
    // as the general path below. Symja implements only the real-first root ordering, so Root[f, k]
    // and Root[f, k, 0] denote the same root (see Root#evaluate).
    if (arg1.isAST(S.Root, 4)) {
      return arg1;
    }
    if (arg1.isAST(S.Root, 3)) {
      IAST root = (IAST) arg1;
      return F.ternaryAST3(S.Root, root.arg1(), root.arg2(), F.C0);
    }

    // Fast path: rational numbers are trivially algebraic
    if (arg1.isRational()) {
      return arg1;
    }

    IExpr withoutPoles = withoutHiddenPoles(arg1, engine);
    if (withoutPoles.isPresent()) {
      return withoutPoles;
    }

    // 1/(p1 + p2) with a rational p1 and a square root p2 is a quadratic number: 1/(1+Sqrt(2)) is
    // -1+Sqrt(2). The sum of two different square roots has degree 4 and gets its Root object below.
    if (arg1.isPowerReciprocal()) {
      IExpr base = arg1.base();
      if (base.isPlus() && base.size() == 3) {
        IExpr p1 = base.first();
        IExpr p2 = base.second();
        if (p1.isRational() && p2.isFactorSqrtExpr()) {
          IRational denominator = (IRational) S.Subtract.of(engine, F.Sqr(p1), F.Sqr(p2));
          IAST numerator = F.Subtract(p1, p2);
          return F.Divide(numerator, denominator);
        }
      }
    }

    // General path: use MinimalPolynomial to produce Root[poly, k, 0]
    try {
      // Only attempt if the expression is numeric (no free symbolic variables)
      // i.e. it's a closed-form algebraic number expression
      // the slot of the polynomial of a Root object is no variable of the number
      if (!arg1.isNumericFunction(true) && !AlgebraicNumberField.isObject(arg1)) {
        // has symbolic variables - there's nothing to reduce, so RootReduce is the identity here
        return arg1;
      }

      if (!arg1.isFree(x -> x.isPower() && x.exponent().isFraction()
          && ((IFraction) x.exponent()).toBigDenominator().bitLength() > MAX_ROOT_BITS, true)
          && !isProductOfRoots(arg1)) {
        // the minimal polynomial of 10^(1/100000) isn't factored
        return arg1;
      }

      // Step 1: compute the minimal polynomial as a pure Function of Slot(1)
      IExpr minPoly = S.MinimalPolynomial.of(engine, arg1);
      if (minPoly.isAST(S.MinimalPolynomial)) {
        // no minimal polynomial, like for a transcendental number: nothing to reduce
        return arg1;
      }
      if (minPoly.isNIL() || minPoly.equals(arg1)) {
        return F.NIL;
      }

      // Step 2: build the polynomial p[x] from the pure function using a fresh variable
      ISymbol x = F.$s("$rrVar");
      IExpr appliedX = F.unaryAST1(minPoly, x);
      IExpr polyInX = engine.evaluate(appliedX);
      if (polyInX.isNIL()) {
        // minPoly may already be in x form if MinimalPolynomial returned poly, not Function
        polyInX = minPoly;
      }

      // Step 3: determine degree – if degree 1, the algebraic number is rational
      IExpr degree = engine.evaluate(F.Exponent(polyInX, x));
      if (F.C1.equals(degree)) {
        // Degree 1 → rational, solve directly: return -c0/c1
        IExpr c1 = S.Coefficient.of(engine, polyInX, x, F.C1);
        IExpr c0 = S.Coefficient.of(engine, polyInX, x, F.C0);
        return engine.evaluate(F.Divide(F.Negate(c0), c1));
      }

      // Step 5: numerically evaluate the input expression
      IExpr numericArg1 = S.N.of(engine, arg1);
      if (!numericArg1.isNumber()) {
        return F.NIL;
      }
      if (F.C2.equals(degree)) {
        final IExpr quadratic =
            quadraticNumber(arg1, polyInX, x, (INumber) numericArg1, engine);
        if (quadratic.isPresent()) {
          return quadratic;
        }
      }

      // Steps 4, 6 and 7: pick the root of the minimal polynomial which is closest to the
      // numerical value of the input and return it as a Root[] object
      return nearestRootObject(polyInX, x, minPoly, numericArg1, 1e-6, engine);

    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * A quadratic number, a root of <code>a*x^2+b*x+c</code>, in the form
   * <code>(p+q*Sqrt(d))/r</code>, or <code>(p+q*I*Sqrt(d))/r</code> for a negative discriminant,
   * with integers <code>p</code>, <code>q</code>, a square-free positive <code>d</code> and a
   * positive <code>r</code> without a common factor: <code>3/(2+Sqrt(6))</code> is
   * <code>(-6+3*Sqrt(6))/2</code>.
   *
   * @param number the algebraic number
   * @param polynomial the minimal polynomial in <code>x</code>, of degree 2
   * @param value the machine value of the number, which sets the working precision
   * @return {@link F#NIL} if the coefficients are not rational or the root could not be decided
   */
  private static @AllowNIL IExpr quadraticNumber(final IExpr number, final IExpr polynomial,
      final ISymbol x, final INumber value, final EvalEngine engine) {
    final IExpr a = S.Coefficient.of(engine, polynomial, x, F.C2);
    final IExpr b = S.Coefficient.of(engine, polynomial, x, F.C1);
    final IExpr c = S.Coefficient.of(engine, polynomial, x, F.C0);
    if (!(a instanceof IRational) || !(b instanceof IRational) || !(c instanceof IRational)
        || a.isZero()) {
      return F.NIL;
    }
    // integer coefficients with a positive leading one
    IInteger common = ((IRational) a).denominator().lcm(((IRational) b).denominator())
        .lcm(((IRational) c).denominator());
    if (((IRational) a).isNegative()) {
      common = common.negate();
    }
    final IInteger aa = (IInteger) ((IRational) a).multiply(common);
    final IInteger bb = (IInteger) ((IRational) b).multiply(common);
    final IInteger cc = (IInteger) ((IRational) c).multiply(common);
    final IInteger discriminant = bb.multiply(bb).subtract(aa.multiply(cc).multiply(F.C4));
    if (discriminant.isZero()) {
      return F.NIL;
    }
    final boolean real = discriminant.isPositive();
    // Sqrt(Abs(discriminant)) == s*Sqrt(d) with a square-free d
    final IExpr root = engine.evaluate(F.Sqrt(discriminant.abs()));
    final IInteger s;
    final IInteger d;
    if (root.isTimes() && root.argSize() == 2 && root.first().isInteger()
        && root.second().isSqrt() && root.second().base().isInteger()) {
      s = (IInteger) root.first();
      d = (IInteger) root.second().base();
    } else if (root.isSqrt() && root.base().isInteger()) {
      s = F.C1;
      d = (IInteger) root.base();
    } else {
      return F.NIL;
    }
    final IInteger twiceA = aa.multiply(F.C2);
    // the root with +s has the larger real part, or the positive imaginary part
    final int sign = quadraticRootSign(number, value, bb, twiceA, s, d, real, engine);
    if (sign == 0) {
      return F.NIL;
    }
    final IInteger q = sign > 0 ? s : s.negate();
    final IInteger g = bb.gcd(s).gcd(twiceA);
    final IInteger p = bb.negate().div(g);
    final IInteger r = twiceA.div(g);
    final IExpr sum = real ? F.Plus(p, F.Times(q.div(g), F.Sqrt(d)))
        : F.Plus(p, F.Times(q.div(g), F.CI, F.Sqrt(d)));
    return r.isOne() ? sum : F.Times(F.QQ(F.C1, r), sum);
  }

  /**
   * The sign of the square root in the root <code>(-b+-s*Sqrt(d))/(2*a)</code> which equals the
   * number. The number minus the midpoint <code>-b/(2*a)</code> is exactly <code>+-delta</code>,
   * or <code>+-I*delta</code> for a negative discriminant, with
   * <code>delta=s*Sqrt(d)/(2*a)</code>. It is evaluated with enough digits to resolve
   * <code>delta</code> against the size of the number, and only a quotient by <code>delta</code>
   * near <code>1</code> or <code>-1</code> is accepted; otherwise the precision is raised.
   *
   * @return <code>1</code> or <code>-1</code>, or <code>0</code> if it could not be decided
   */
  private static int quadraticRootSign(final IExpr number, final INumber value,
      final IInteger b, final IInteger twiceA, final IInteger s, final IInteger d,
      final boolean real, final EvalEngine engine) {
    final double log10Value = Math.log10(Math.max(1.0, value.abs().evalf()));
    final double log10Delta = log10(s) + 0.5 * log10(d) - log10(twiceA);
    if (!Double.isFinite(log10Value) || !Double.isFinite(log10Delta)) {
      return 0;
    }
    final IExpr midpoint = F.QQ(b.negate(), twiceA);
    final IExpr delta = F.Times(F.QQ(s, twiceA), F.Sqrt(d));
    final IExpr quotient =
        F.Divide(F.Subtract(number, midpoint), real ? delta : F.Times(F.CI, delta));
    long digits = Math.max(30L, (long) Math.ceil(log10Value - log10Delta) + 30L);
    for (int i = 0; i < 4 && digits <= 4000L; i++, digits *= 2) {
      engine.checkTimeLimit();
      final IExpr ratio = engine.evalQuiet(F.N(quotient, F.ZZ(digits)));
      if (ratio.isNumber()) {
        final double re = ((INumber) ratio).reDoubleValue();
        final double im = ((INumber) ratio).imDoubleValue();
        if (Math.abs(im) < 0.25) {
          if (Math.abs(re - 1.0) < 0.25) {
            return 1;
          }
          if (Math.abs(re + 1.0) < 0.25) {
            return -1;
          }
        }
      }
    }
    return 0;
  }

  /** An estimate of <code>Log10(n)</code> of a positive integer, also for a very large one. */
  private static double log10(final IInteger n) {
    final long bits = n.bitLength();
    if (bits < 1000L) {
      return Math.log10(n.doubleValue());
    }
    final long shift = bits - 60L;
    return Math.log10(n.shiftRight((int) shift).doubleValue()) + shift * Math.log10(2.0);
  }

  /**
   * The expression with its negative powers of a base which is 0 only after it is reduced, as
   * <code>1/((1+Sqrt(5))^2-6-2*Sqrt(5))</code>: there is no algebraic number for it.
   *
   * @return {@link F#NIL} if there is no such power
   */
  private static IExpr withoutHiddenPoles(IExpr expr, EvalEngine engine) {
    boolean[] found = new boolean[1];
    IExpr replaced = expr.replaceAll(x -> {
      if (x.isPower() && x.exponent().isNegative() && x.base().isPlus()
          && x.base().isNumericFunction(true)
          && Math.abs(engine.evalQuiet(F.N(F.Abs(x.base()))).evalfNaN()) < 1.0e-10
          && engine.evaluate(F.RootReduce(x.base())).isZero()) {
        found[0] = true;
        // Infinite expression `1` encountered.
        Errors.printMessage(S.Power, "infy", F.List(x), engine);
        return S.ComplexInfinity;
      }
      return F.NIL;
    }).orElse(expr);
    return found[0] ? engine.evaluate(replaced) : F.NIL;
  }

  /**
   * Determine the root of the univariate polynomial <code>polyInX</code> which lies closest to
   * <code>numericValue</code> and return it as a <code>Root[f, k, 0]</code> object.
   *
   * <p>
   * The roots are ordered: real roots first (ascending), then the complex roots (real part
   * ascending, imaginary part ascending). This has to agree with the sort in
   * {@link ToRadicals#rootToRadicals(IAST, EvalEngine)} so that the resulting
   * <code>Root[..., k, 0]</code> expands back to the same algebraic number.
   *
   * @param polyInX a univariate polynomial in <code>x</code>
   * @param x the variable of <code>polyInX</code>
   * @param pureFunction the same polynomial as a pure function of <code>Slot1</code>, or
   *        {@link F#NIL} to let this method build it from <code>polyInX</code>
   * @param numericValue the numerical value which selects the root
   * @param tolerance the maximum accepted distance between <code>numericValue</code> and the
   *        selected root
   * @param engine the evaluation engine
   * @return the <code>Root[f, k, 0]</code> object or {@link F#NIL} if no root is close enough
   */
  public static IExpr nearestRootObject(IExpr polyInX, ISymbol x, IExpr pureFunction,
      IExpr numericValue, double tolerance, EvalEngine engine) {
    try {
      // Step 4: compute numerical roots of the polynomial
      IAST rootsList = RootsFunctions.numericRoots(polyInX, F.list(x), engine);
      if (rootsList.isNIL()) {
        return F.NIL;
      }
      // the machine roots of a polynomial of a high degree with large coefficients can be off
      // by more than the tolerance; the polynomial is a minimal polynomial and square free
      IExpr coefficients = engine.evaluate(F.CoefficientList(polyInX, x));
      if (coefficients.isList() && ((IAST) coefficients).forAll(IExpr::isRational)) {
        IAST refined = NSolve.refinedRootValues((IAST) coefficients, rootsList, engine);
        if (refined.isPresent()) {
          rootsList = refined;
        }
      }

      // Step 4b: reorder roots to match WMA's k-indexing used by Root[f, k, 0]:
      // real roots first (ascending), then complex roots (Re ascending, Im ascending).
      // This must agree with the sort in ToRadicals.rootToRadicals so that the resulting
      // Root[..., k, 0] expands back to the same algebraic number.
      final int nRoots = rootsList.argSize();
      double[] reVals = new double[nRoots];
      double[] imVals = new double[nRoots];
      Integer[] order = new Integer[nRoots];
      boolean canSort = true;
      for (int i = 0; i < nRoots; i++) {
        IExpr rootI = rootsList.get(i + 1);
        try {
          reVals[i] = rootI.re().evalfNaN();
          imVals[i] = rootI.im().evalfNaN();
          if (Double.isNaN(reVals[i]) || Double.isNaN(imVals[i])) {
            canSort = false;
            break;
          }
        } catch (RuntimeException ex) {
          canSort = false;
          break;
        }
        order[i] = i;
      }
      if (canSort) {
        ToRadicals.sortRootOrder(order, reVals, imVals);
      }

      // Step 6: find the root index k (1-based) whose numeric value is closest to the given value,
      // using the sorted ordering so k matches WMA's Root[f, k, 0] convention.
      double re1 = numericValue.re().evalfNaN();
      double im1 = numericValue.im().evalfNaN();
      if (Double.isNaN(re1) || Double.isNaN(im1)) {
        return F.NIL;
      }
      double minDist = Double.MAX_VALUE;
      int bestK = -1;
      for (int idx = 0; idx < nRoots; idx++) {
        int origIndex = canSort ? order[idx] : idx;
        IExpr rootK = rootsList.get(origIndex + 1);
        double re2 = rootK.re().evalfNaN();
        double im2 = rootK.im().evalfNaN();
        if (Double.isNaN(re2) || Double.isNaN(im2)) {
          return F.NIL;
        }
        double dist = Math.hypot(re1 - re2, im1 - im2);
        if (dist < minDist) {
          minDist = dist;
          bestK = idx + 1; // 1-based index into sorted order
        }
      }

      if (bestK < 1 || minDist > tolerance) {
        return F.NIL;
      }

      // Step 7: build and return Root[pure_function, k, 0]. The trailing 0 marks
      // WMA's "real-first" ordering convention; quadratic Root expressions will
      // auto-evaluate via Root.evaluate to their radical form.
      IExpr function = pureFunction;
      if (function.isNIL()) {
        function = F.Function(F.subst(polyInX, x, F.Slot1));
      }
      return F.ternaryAST3(S.Root, function, F.ZZ(bestK), F.C0);

    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }


  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {}
}
