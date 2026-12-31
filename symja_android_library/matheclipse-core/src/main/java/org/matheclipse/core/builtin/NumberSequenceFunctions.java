package org.matheclipse.core.builtin;

import java.math.BigInteger;
import org.apfloat.Apfloat;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.client.ParserConfig;

/**
 * Number theory functions on integers and rationals: <code>AlternatingFactorial</code>,
 * <code>AlternatingHarmonicNumber</code>, <code>Fibonorial</code>, <code>FareySequence</code>,
 * <code>PascalBinomial</code>, <code>MixedFractionParts</code>, <code>RealExponent</code>,
 * <code>RootOfUnityQ</code>, <code>ContinuedFractionK</code> and the inert
 * <code>MixedRadixQuantity</code>.
 */
public final class NumberSequenceFunctions {

  /** The largest argument of the functions which multiply or add that many terms. */
  private static final int MAX_TERMS = 100_000;

  private static class Initializer {

    private static void init() {
      S.AlternatingFactorial.setEvaluator(new AlternatingFactorial());
      S.AlternatingHarmonicNumber.setEvaluator(new AlternatingHarmonicNumber());
      S.Fibonorial.setEvaluator(new Fibonorial());
      S.FareySequence.setEvaluator(new FareySequence());
      S.PascalBinomial.setEvaluator(new PascalBinomial());
      S.MixedFractionParts.setEvaluator(new MixedFractionParts());
      S.RealExponent.setEvaluator(new RealExponent());
      S.RootOfUnityQ.setEvaluator(new RootOfUnityQ());
      S.ContinuedFractionK.setEvaluator(new ContinuedFractionK());
      S.MixedRadixQuantity.setEvaluator(new MixedRadixQuantity());
    }
  }

  /** <code>n</code> if <code>expr</code> is an integer in <code>0..MAX_TERMS</code>, else -1. */
  private static int termCount(IExpr expr) {
    int n = expr.toIntDefault();
    return n >= 0 && n <= MAX_TERMS ? n : -1;
  }

  /** <code>AlternatingFactorial(n)</code> - <code>n! - (n-1)! + (n-2)! - ... ± 1!</code>. */
  private static final class AlternatingFactorial extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isInteger() && ast.arg1().isNegative()) {
        // the Gamma function terms of the closed form have poles at the negative integers
        return F.CComplexInfinity;
      }
      int n = termCount(ast.arg1());
      if (n < 0) {
        return F.NIL;
      }
      BigInteger factorial = BigInteger.ONE;
      BigInteger result = BigInteger.ZERO;
      for (int k = 1; k <= n; k++) {
        engine.checkTimeLimit();
        factorial = factorial.multiply(BigInteger.valueOf(k));
        result = factorial.subtract(result);
      }
      return F.ZZ(result);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   * <code>AlternatingHarmonicNumber(n)</code>, <code>AlternatingHarmonicNumber(n, r)</code> -
   * <code>1 - 1/2^r + 1/3^r - ... ± 1/n^r</code>. For <code>n = Infinity</code> it is
   * <code>Log(2)</code> for <code>r = 1</code> and <code>(1 - 2^(1-r)) Zeta(r)</code> otherwise.
   */
  private static final class AlternatingHarmonicNumber extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr r = ast.isAST2() ? ast.arg2() : F.C1;
      if (ast.arg1().isInfinity()) {
        if (r.isOne()) {
          return F.Log(F.C2);
        }
        if (r.isReal() && r.isPositiveResult()) {
          return F.Times(F.Subtract(F.C1, F.Power(F.C2, F.Subtract(F.C1, r))), F.Zeta(r));
        }
        return F.NIL;
      }
      int n = termCount(ast.arg1());
      if (n < 0 || !r.isNumber()) {
        return F.NIL;
      }
      IASTAppendable sum = F.PlusAlloc(n);
      for (int k = 1; k <= n; k++) {
        engine.checkTimeLimit();
        IExpr term = F.Power(F.ZZ(k), F.Negate(r));
        sum.append(k % 2 == 0 ? F.Negate(term) : term);
      }
      return n == 0 ? F.C0 : sum;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /** <code>Fibonorial(n)</code> - <code>Fibonacci(1) Fibonacci(2) ... Fibonacci(n)</code>. */
  private static final class Fibonorial extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int n = termCount(ast.arg1());
      if (n < 0) {
        return F.NIL;
      }
      BigInteger previous = BigInteger.ZERO;
      BigInteger fibonacci = BigInteger.ONE;
      BigInteger product = BigInteger.ONE;
      for (int k = 1; k <= n; k++) {
        engine.checkTimeLimit();
        product = product.multiply(fibonacci);
        BigInteger next = fibonacci.add(previous);
        previous = fibonacci;
        fibonacci = next;
      }
      return F.ZZ(product);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   * <code>FareySequence(n)</code> - the fractions between <code>0</code> and <code>1</code> with
   * denominators up to <code>n</code>, in increasing order. <code>FareySequence(n, k)</code> - the
   * <code>k</code>-th of them.
   */
  private static final class FareySequence extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int n = ast.arg1().toIntDefault();
      if (n <= 0) {
        if (ast.arg1().isInteger()) {
          // Positive machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(S.FareySequence, "intpm", ast, 1, engine);
        }
        return F.NIL;
      }
      int rank = -1;
      if (ast.isAST2()) {
        rank = ast.arg2().toIntDefault();
        if (rank <= 0) {
          return F.NIL;
        }
      } else if ((long) n * n > 3L * MAX_TERMS) {
        // the sequence has about 3*n^2/Pi^2 terms
        return F.NIL;
      }
      // the neighbors a/b < c/d give the next term (k c - a)/(k d - b) with k = (n + b) div d
      long a = 0;
      long b = 1;
      long c = 1;
      long d = n;
      IASTAppendable terms = F.ListAlloc();
      terms.append(F.C0);
      int count = 1;
      if (rank == 1) {
        return F.C0;
      }
      while (c <= n) {
        engine.checkTimeLimit();
        long k = (n + b) / d;
        long c2 = k * c - a;
        long d2 = k * d - b;
        a = c;
        b = d;
        c = c2;
        d = d2;
        count++;
        IExpr term = F.QQ(a, b);
        if (rank > 0) {
          if (count == rank) {
            return term;
          }
        } else {
          terms.append(term);
        }
      }
      return rank > 0 ? F.NIL : terms;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>PascalBinomial(n, k)</code> - the binomial coefficient continued as Pascal's triangle:
   * <code>0</code> for a negative integer <code>k</code>, otherwise <code>Binomial(n, k)</code>.
   */
  private static final class PascalBinomial extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr k = ast.arg2();
      if (k.isInteger() && k.isNegative()) {
        // left of the triangle the value is the exact 0, also for an inexact n
        return F.C0;
      }
      IExpr binomial = engine.evaluate(F.Binomial(n, k));
      return binomial.isAST(S.Binomial) ? F.NIL : binomial;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   * <code>MixedFractionParts(x)</code> - <code>{IntegerPart(x), FractionalPart(x)}</code> of a
   * number.
   */
  private static final class MixedFractionParts extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr x = ast.arg1();
      if (!x.isNumber() && !x.isNumericFunction(true)) {
        return F.NIL;
      }
      return F.list(engine.evaluate(F.IntegerPart(x)), engine.evaluate(F.FractionalPart(x)));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /**
   * <code>RealExponent(x)</code>, <code>RealExponent(x, b)</code> - <code>Log(b, Abs(x))</code>
   * as a machine number, with <code>b = 10</code> by default; <code>-Infinity</code> for
   * <code>0</code>.
   */
  private static final class RealExponent extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      double base = 10.0;
      if (ast.isAST2()) {
        if (!ast.arg2().isRealResult()) {
          return F.NIL;
        }
        base = ast.arg2().evalf();
        if (!(base > 1.0) || Double.isInfinite(base)) {
          return F.NIL;
        }
      }
      IExpr x = ast.arg1();
      if (x.isZero()) {
        return F.CNInfinity;
      }
      if (!x.isNumericFunction(true)) {
        return F.NIL;
      }
      IExpr magnitude = engine.evalN(F.Abs(x));
      if (!magnitude.isReal()) {
        return F.NIL;
      }
      double value = magnitude.evalf();
      if (value == 0.0) {
        return F.CNInfinity;
      }
      if (!(value > 0.0) || Double.isInfinite(value)) {
        return F.NIL;
      }
      double exponent = base == 10.0 ? Math.log10(value) : Math.log(value) / Math.log(base);
      return F.num(exponent);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /**
   * <code>RootOfUnityQ(z)</code> - <code>True</code> if the exact number <code>z</code> is a root
   * of unity, i.e. if its minimal polynomial is a cyclotomic polynomial.
   */
  private static final class RootOfUnityQ extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      if (z.isOne() || z.isMinusOne()) {
        return S.True;
      }
      if (!z.isNumericFunction(true) || z.isInexactNumber() || z.has(x -> x.isInexactNumber(),
          true)) {
        return S.False;
      }
      // a root of unity has absolute value 1
      IExpr absolute = engine.evalN(F.Abs(z));
      if (!absolute.isReal() || Math.abs(absolute.evalf() - 1.0) > 1.0e-8) {
        return S.False;
      }
      ISymbol t = F.Dummy("t");
      IExpr minimal = engine.evaluate(F.binaryAST2(S.MinimalPolynomial, z, t));
      if (!minimal.isPolynomial(t)) {
        return S.False;
      }
      IExpr degreeExpr = engine.evaluate(F.Exponent(minimal, t));
      int degree = degreeExpr.toIntDefault();
      if (degree <= 0) {
        return S.False;
      }
      // EulerPhi(n) >= Sqrt(n/2), so n <= 2 degree^2
      long bound = 2L * degree * degree + 2;
      for (int n = 1; n <= bound; n++) {
        engine.checkTimeLimit();
        if (engine.evaluate(F.EulerPhi(F.ZZ(n))).toIntDefault() != degree) {
          continue;
        }
        IExpr difference =
            engine.evaluate(F.Expand(F.Subtract(minimal, F.binaryAST2(S.Cyclotomic, F.ZZ(n), t))));
        if (difference.isZero()) {
          return S.True;
        }
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>ContinuedFractionK(g, {k, kmin, kmax})</code> -
   * <code>1/(g(kmin) + 1/(g(kmin+1) + ...))</code>;
   * <code>ContinuedFractionK(f, g, {k, kmin, kmax})</code> -
   * <code>f(kmin)/(g(kmin) + f(kmin+1)/(g(kmin+1) + ...))</code>. With finite integer bounds the
   * fraction is evaluated from the inside out; with constant positive <code>f</code> and
   * <code>g</code> and an infinite upper bound it is the positive fixed point of
   * <code>x = f/(g + x)</code>.
   */
  private static final class ContinuedFractionK extends AbstractCoreFunctionEvaluator {

    /**
     * Whether <code>f/(g + f/(g + ...))</code> has the value <code>2*f/(g + Sqrt(g^2 + 4*f))</code>:
     * generically for symbolic terms, for exact real numbers if <code>g</code> isn't zero and the
     * discriminant isn't negative. For a negative <code>g</code> the root has the other sign.
     */
    private static boolean isConvergent(IExpr f, IExpr g, EvalEngine engine) {
      if (!f.isFree(x -> x.isInexactNumber() || x.isIndeterminate() || x.isDirectedInfinity(), false)
          || !g.isFree(x -> x.isInexactNumber() || x.isIndeterminate() || x.isDirectedInfinity(),
              false)) {
        return false;
      }
      if (f.isNumericFunction(true) && g.isNumericFunction(true)) {
        return f.isRealResult() && (g.isPositiveResult() || g.isNegativeResult()) && engine
            .evaluate(F.GreaterEqual(F.Plus(F.Sqr(g), F.Times(F.C4, f)), F.C0)).isTrue();
      }
      return !g.isZero();
    }

    /**
     * <code>f/(g(m)+f/(g(m+1)+...))</code> with <code>g(k) == a*k+b</code>: by the recurrence
     * <code>I(n-1,z)-I(n+1,z) == 2*n/z*I(n,z)</code> of the Bessel functions it is
     * <code>Sqrt(f)*BesselI(n+1,z)/BesselI(n,z)</code> for <code>z == 2*Sqrt(f)/a</code> and
     * <code>n == m-1+b/a</code>, with <code>BesselJ</code> for a negative <code>f</code>.
     */
    private static @AllowNIL IExpr besselQuotient(IExpr numerator, IExpr denominator, ISymbol k,
        IExpr from, EvalEngine engine) {
      final IExpr f = engine.evaluate(numerator);
      final IExpr[] linear = engine.evaluate(F.Expand(denominator)).linear(k);
      if (linear == null || linear[1].isZero() || !linear[0].isFree(k) || !linear[1].isFree(k)
          || f.isZero() || !from.isFree(k)
          || !F.List(f, linear[0], linear[1], from).isFree(
              x -> x.isInexactNumber() || x.isIndeterminate() || x.isDirectedInfinity(), false)) {
        return F.NIL;
      }
      IExpr a = linear[1];
      IExpr b = linear[0];
      IExpr sign = F.C1;
      if (a.isNegativeResult()) {
        a = F.Negate(a);
        b = F.Negate(b);
        sign = F.CN1;
      }
      final boolean negative = f.isNegativeResult();
      final IExpr root = engine.evaluate(F.Sqrt(negative ? F.Negate(f) : f));
      final IExpr n = engine.evaluate(F.Plus(from, F.CN1, F.Together(F.Divide(b, a))));
      final IExpr z = engine.evaluate(F.Divide(F.Times(F.C2, root), a));
      final IExpr next = engine.evaluate(F.Plus(n, F.C1));
      final IExpr value = negative
          ? F.Times(F.CN1, sign, root, F.BesselJ(next, z), F.Power(F.BesselJ(n, z), F.CN1))
          : F.Times(sign, root, F.BesselI(next, z), F.Power(F.BesselI(n, z), F.CN1));
      IExpr result = engine.evaluate(value);
      if (result.isFree(x -> x == S.BesselI || x == S.BesselJ, true)) {
        // Csch(1)*(Cosh(1)-Sinh(1)) for an order 1/2
        result = engine.evaluate(F.Simplify(result));
      }
      return result.isIndeterminate() || result.isDirectedInfinity() ? F.NIL : result;
    }

    /** The largest shift <code>m</code> in {@link #errorFunctionQuotient}. */
    private static final int MAX_SHIFT = 50;

    /** The milliseconds in which a quotient of hypergeometric functions is simplified. */
    private static final long QUOTIENT_MILLIS = 3000L;

    /**
     * The value of a continued fraction with rational terms, whose numerators are a polynomial of
     * the first or second degree in the index and whose denominators are linear or constant. It is
     * the logarithmic derivative of a hypergeometric function: the recurrence of the convergents is
     * the one of its derivatives. Only a value in elementary functions and error functions is
     * returned, and only if the convergents tend to it.
     */
    private static @AllowNIL IExpr hypergeometricQuotient(IExpr numerator, IExpr denominator,
        ISymbol k, IExpr from, EvalEngine engine) {
      final IExpr[] linear = engine.evaluate(F.Expand(denominator)).linear(k);
      final IExpr expanded = engine.evaluate(F.Expand(numerator));
      if (linear == null || !linear[0].isRational() || !linear[1].isRational() || !from.isInteger()
          || !expanded.isPolynomial(k)) {
        return F.NIL;
      }
      final IExpr coefficients = engine.evaluate(F.CoefficientList(expanded, k));
      if (!coefficients.isList() || coefficients.argSize() < 2 || coefficients.argSize() > 3
          || !((IAST) coefficients).forAll(x -> x.isRational())) {
        return F.NIL;
      }
      IRational d = (IRational) linear[0];
      IRational b = (IRational) linear[1];
      final boolean negate = b.isZero() ? d.isNegative() : b.isNegative();
      if (negate) {
        d = d.negate();
        b = b.negate();
      }
      final IRational delta = d;
      final IRational beta = b;
      final IExpr value = TimeLimits.callOrNil(engine, () -> {
        if (coefficients.argSize() == 3) {
          return beta.isZero() ? F.NIL
              : gaussQuotient((IAST) coefficients, delta, beta, from, engine);
        }
        return beta.isZero() ? errorFunctionQuotient((IAST) coefficients, delta, from, engine)
            : kummerQuotient((IAST) coefficients, delta, beta, from, engine);
      }, QUOTIENT_MILLIS);
      if (value.isNIL() || !value.isNumericFunction(true) || !value.isFree(
          x -> x == S.Hypergeometric1F1 || x == S.Hypergeometric2F1 || x == S.Gamma, true)) {
        return F.NIL;
      }
      final IExpr result = negate ? engine.evaluate(F.Negate(value)) : value;
      final IExpr convergent = numericValue(numerator, denominator, k, (IInteger) from,
          ParserConfig.MACHINE_PRECISION, engine);
      final IExpr number = engine.evalN(result, 20L);
      if (!convergent.isReal() || !number.isReal()) {
        return F.NIL;
      }
      final double x = ((IReal) convergent).doubleValue();
      return Math.abs(x - ((IReal) number).doubleValue()) <= 1.0E-12 * Math.abs(x) ? result
          : F.NIL;
    }

    /**
     * <code>a_k == alpha*(k+c)</code> with a constant denominator <code>d > 0</code>: for
     * <code>I(m) == Integrate(t^m*Exp(-d*t/alpha-t^2/(2*alpha)), {t,0,Infinity})</code> integration
     * by parts gives <code>I(m+1) == alpha*m*I(m-1)-d*I(m)</code>, and the value is
     * <code>I(m+1)/I(m)</code> with <code>m == from-1+c</code>.
     */
    private static @AllowNIL IExpr errorFunctionQuotient(IAST coefficients, IRational d, IExpr from,
        EvalEngine engine) {
      final IRational alpha = (IRational) coefficients.arg2();
      final int m = engine
          .evaluate(
              F.Plus(from, F.CN1, F.Divide(coefficients.arg1(), alpha)))
          .toIntDefault();
      if (!alpha.isPositive() || !d.isPositive() || F.isNotPresent(m) || m < 0 || m > MAX_SHIFT) {
        return F.NIL;
      }
      final ISymbol i = F.Dummy("i");
      // I(m) == p+q*I(0)
      IExpr previous = i;
      IExpr current = engine.evaluate(F.Subtract(alpha, F.Times(d, i)));
      for (int n = 1; n <= m; n++) {
        final IExpr next = engine.evaluate(F.Expand(
            F.Subtract(F.Times(alpha, F.ZZ(n), previous), F.Times(d, current))));
        previous = current;
        current = next;
      }
      final IExpr first = engine.evaluate(F.Times(F.Sqrt(F.Times(F.C1D2, S.Pi, alpha)),
          F.Exp(F.Divide(F.Sqr(d), F.Times(F.C2, alpha))),
          F.Erfc(F.Divide(d, F.Sqrt(F.Times(F.C2, alpha))))));
      final IExpr quotient = engine.evaluate(F.Apart(F.Divide(current, previous), i));
      return engine.evaluate(F.xreplace(quotient, i, first));
    }

    /**
     * <code>a_k == alpha*(k+c)</code> and <code>b_k == beta*k+d</code>: with
     * <code>z == alpha/beta^2</code>, <code>a == from+c</code>, <code>b == from+d/beta+z</code> the
     * derivatives of <code>y == Hypergeometric1F1(a,b,z)</code> satisfy
     * <code>z*y''+(b-z)*y'-a*y == 0</code> and its derivatives, and the value is
     * <code>beta*z*y'/y</code>.
     */
    private static @AllowNIL IExpr kummerQuotient(IAST coefficients, IRational d, IRational beta,
        IExpr from, EvalEngine engine) {
      final IExpr alpha = coefficients.arg2();
      final IExpr z = engine.evaluate(F.Divide(alpha, F.Sqr(beta)));
      final IExpr a = engine.evaluate(F.Plus(from, F.Divide(coefficients.arg1(), alpha)));
      final IExpr b = engine.evaluate(F.Plus(from, F.Divide(d, beta), z));
      if (isPole(a) || isPole(b)) {
        return F.NIL;
      }
      return engine.evaluate(F.Simplify(F.Times(beta, z, a, F.Power(b, F.CN1),
          F.Hypergeometric1F1(F.Plus(a, F.C1), F.Plus(b, F.C1), z),
          F.Power(F.Hypergeometric1F1(a, b, z), F.CN1))));
    }

    /**
     * <code>a_k == alpha*(k+p)*(k+q)</code> and <code>b_k == beta*k+d</code>: with the root
     * <code>z < 1/2</code> of <code>z*(1-z)/(1-2*z)^2 == alpha/beta^2</code>, <code>a == from+p</code>,
     * <code>b == from+q</code> and <code>c == (from+d/beta)*(1-2*z)+(a+b+1)*z</code> the derivatives
     * of <code>y == Hypergeometric2F1(a,b,c,z)</code> satisfy
     * <code>z*(1-z)*y''+(c-(a+b+1)*z)*y'-a*b*y == 0</code> and its derivatives, and the value is
     * <code>beta/(1-2*z)*z*(1-z)*y'/y</code>.
     */
    private static @AllowNIL IExpr gaussQuotient(IAST coefficients, IRational d, IRational beta,
        IExpr from, EvalEngine engine) {
      final IExpr alpha = coefficients.arg3();
      final IExpr discriminant =
          engine.evaluate(F.Plus(F.C1, F.Divide(F.Times(F.C4, alpha), F.Sqr(beta))));
      // the zeros -p and -q
      final IExpr p = engine.evaluate(F.Divide(coefficients.arg2(), F.Times(F.C2, alpha)));
      final IExpr root = engine
          .evaluate(F.Sqrt(F.Subtract(F.Sqr(p), F.Divide(coefficients.arg1(), alpha))));
      if (!discriminant.isPositive() || !root.isRational()) {
        return F.NIL;
      }
      final IExpr a = engine.evaluate(F.Plus(from, p, root));
      final IExpr b = engine.evaluate(F.Subtract(F.Plus(from, p), root));
      // 1-2*z
      final IExpr w = engine.evaluate(F.Power(discriminant, F.CN1D2));
      final IExpr z = engine.evaluate(F.Times(F.C1D2, F.Subtract(F.C1, w)));
      final IExpr c = engine.evaluate(F.Expand(F.Plus(
          F.Times(F.Plus(from, F.Divide(d, beta)), w), F.Times(F.Plus(a, b, F.C1), z))));
      if (!c.isRational() || isPole(a) || isPole(b) || isPole(c)) {
        return F.NIL;
      }
      final ISymbol x = F.Dummy("x");
      final IExpr y = engine.evaluate(F.FunctionExpand(F.Hypergeometric2F1(a, b, c, x)));
      if (!y.isFree(S.Hypergeometric2F1, true)) {
        return F.NIL;
      }
      final IExpr quotient = engine.evaluate(F.Simplify(F.Divide(F.D(y, x), y)));
      // Cos(2*angle) == 1-2*z for the angle ArcSin(Sqrt(z)), which is imaginary for z < 0
      final boolean negative = alpha.isNegative();
      final IExpr tangent = engine.evaluate(F.Divide(
          F.Times(F.C2, F.Sqrt(negative ? F.Negate(alpha) : alpha)), beta));
      final IExpr angle = engine.evaluate(negative ? F.Times(F.C1D2, F.CI, F.ArcTanh(tangent))
          : F.Times(F.C1D2, F.ArcTan(tangent)));
      final IExpr arcSin = engine.evaluate(F.ArcSin(F.Sqrt(x)));
      final IExpr value =
          F.xreplace(F.subst(quotient, u -> u.equals(arcSin) ? angle : F.NIL), x, z);
      return engine.evaluate(F.Simplify(
          F.Times(beta, F.Power(w, F.CN1), z, F.Subtract(F.C1, z), value)));
    }

    /** Whether the parameter of a hypergeometric function is a negative integer or zero. */
    private static boolean isPole(IExpr parameter) {
      return parameter.isInteger() && !parameter.isPositive();
    }

    /** The largest number of convergents of a numeric value. */
    private static final int MAX_CONVERGENTS = 20_000;

    /**
     * The numeric value of an infinite continued fraction with real terms: its convergents, until
     * three of them in succession agree in the digits of the engine.
     *
     * @return {@link F#NIL} if a term isn't a real number or the convergents don't settle
     */
    private static @AllowNIL IExpr numericValue(IExpr numerator, IExpr denominator, ISymbol k,
        IInteger from, long workingDigits, EvalEngine engine) {
      final boolean machine = workingDigits <= ParserConfig.MACHINE_PRECISION;
      final long digits = machine ? 17L : workingDigits;
      final long precision = digits + 15L;
      Apfloat p0 = Apfloat.ONE;
      Apfloat q0 = Apfloat.ZERO;
      Apfloat p1 = Apfloat.ZERO;
      Apfloat q1 = Apfloat.ONE;
      Apfloat last = null;
      int settled = 0;
      for (int i = 0; i < MAX_CONVERGENTS; i++) {
        engine.checkTimeLimit();
        final IInteger index = from.add(F.ZZ(i));
        final IExpr f = engine.evalN(F.subst(numerator, k, index), precision);
        final IExpr g = engine.evalN(F.subst(denominator, k, index), precision);
        if (!f.isReal() || !g.isReal()) {
          return F.NIL;
        }
        final Apfloat fValue = ((IReal) f).apfloatValue().precision(precision);
        final Apfloat gValue = ((IReal) g).apfloatValue().precision(precision);
        if (fValue.signum() == 0) {
          return F.NIL;
        }
        final Apfloat p = gValue.multiply(p1).add(fValue.multiply(p0)).precision(precision);
        final Apfloat q = gValue.multiply(q1).add(fValue.multiply(q0)).precision(precision);
        p0 = p1;
        q0 = q1;
        p1 = p;
        q1 = q;
        if (q.signum() == 0) {
          settled = 0;
          last = null;
          continue;
        }
        final Apfloat value = p.divide(q);
        if (last != null && value.equalDigits(last) >= digits + 2L) {
          settled++;
          if (settled == 3) {
            return machine ? F.num(value.doubleValue()) : F.num(value.precision(digits));
          }
        } else {
          settled = 0;
        }
        last = value;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() < 2 || ast.argSize() > 3) {
        return engine.checkBuiltinArgsSize(ast, this);
      }
      final IExpr iterator = ast.last();
      if (!iterator.isList() || iterator.argSize() < 2 || iterator.argSize() > 3
          || !iterator.first().isSymbol()) {
        // Argument `1` at position `2` does not have the correct form for an iterator.
        return Errors.printMessage(S.ContinuedFractionK, "itform",
            F.List(iterator, F.ZZ(ast.argSize())), engine);
      }
      final ISymbol k = (ISymbol) iterator.first();
      final IExpr numerator = ast.isAST3() ? ast.arg1() : F.C1;
      final IExpr denominator = ast.isAST3() ? ast.arg2() : ast.arg1();
      IExpr kmin = iterator.argSize() == 3 ? engine.evaluate(iterator.second()) : F.C1;
      IExpr kmax = engine.evaluate(iterator.last());
      if (kmax.isInfinity()) {
        if (numerator.isFree(k) && denominator.isFree(k)) {
          IExpr f = engine.evaluate(numerator);
          IExpr g = engine.evaluate(denominator);
          if (f.isPositiveResult() && g.isPositiveResult()) {
            // x = f/(g + x), the positive root of x^2 + g x - f = 0
            final IExpr root = engine.evaluate(F.Times(F.C1D2,
                F.Plus(F.Negate(g), F.Sqrt(F.Plus(F.Sqr(g), F.Times(F.C4, f))))));
            // -1+Sqrt(2) rather than 1/2*(-2+2*Sqrt(2)), but 1/2*(-1+Sqrt(5)) as it is
            final IExpr expanded = engine.evaluate(F.Expand(root));
            return expanded.leafCount() < root.leafCount() ? expanded : root;
          }
          if (f.isZero() && !g.isZero()) {
            return F.C0;
          }
          if (isConvergent(f, g, engine)) {
            // the same root as 2*f/(g + Sqrt(g^2 + 4*f)), which holds also for f = 0. It is the
            // fixed point of f/(g + x) with the smaller absolute value
            IExpr discriminant = engine.evaluate(F.Expand(F.Plus(F.Sqr(g), F.Times(F.C4, f))));
            return F.Simplify(
                F.Divide(F.Times(F.C2, f), F.Plus(g, g.isNegativeResult() ? F.Negate(F.Sqrt(discriminant))
                    : F.Sqrt(discriminant))));
          }
          if (f.isRealResult() && g.isRealResult()
              && engine.evalTrue(F.Less(F.Plus(F.Sqr(g), F.Times(F.C4, f)), F.C0))) {
            // the recurrence f/(g+x) has no real fixed point
            // The continued fraction `1` does not converge.
            return Errors.printMessage(S.ContinuedFractionK, "div", F.List(ast), engine);
          }
          return F.NIL;
        }
        return numerator.isFree(k) ? besselQuotient(numerator, denominator, k, kmin, engine)
            : hypergeometricQuotient(numerator, denominator, k, kmin, engine);
      }
      int from = kmin.toIntDefault();
      int to = kmax.toIntDefault();
      if (from == Integer.MIN_VALUE || to == Integer.MIN_VALUE || (long) to - from > MAX_TERMS) {
        return F.NIL;
      }
      IExpr result = F.C0;
      for (int i = to; i >= from; i--) {
        engine.checkTimeLimit();
        IExpr f = engine.evaluate(F.subst(numerator, k, F.ZZ(i)));
        IExpr g = engine.evaluate(F.subst(denominator, k, F.ZZ(i)));
        result = engine.evaluate(F.Divide(f, F.Plus(g, result)));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
      newSymbol.putMessage(IPatternMatcher.SET, "div",
          F.stringx("The continued fraction `1` does not converge."));
    }
  }

  /**
   * <code>MixedRadixQuantity({d1, d2, ...}, {u1, u2, ...})</code> - a quantity written with
   * digits in several units, like <code>5</code> feet <code>3</code> inches. It has no evaluation
   * of its own.
   */
  private static final class MixedRadixQuantity extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST2() && ast.arg1().isList() && ast.arg2().isList()
          && ast.arg1().argSize() == ast.arg2().argSize() && ast.arg1().argSize() > 0) {
        // the quantity with the mixed unit
        return F.binaryAST2(S.Quantity, F.unaryAST1(S.MixedMagnitude, ast.arg1()),
            F.unaryAST1(S.MixedUnit, ast.arg2()));
      }
      return F.NIL;
    }
  }

  /**
   * The numeric value of an unevaluated infinite <code>ContinuedFractionK</code> with real terms.
   *
   * @param digits the number of digits, at most {@link ParserConfig#MACHINE_PRECISION} for a machine
   *        number
   * @return {@link F#NIL} if there is none
   */
  public static @AllowNIL IExpr numericContinuedFraction(IAST ast, long digits,
      EvalEngine engine) {
    if (!isInfiniteContinuedFraction(ast)) {
      return F.NIL;
    }
    final IAST iterator = (IAST) ast.last();
    final IExpr from = iterator.isAST3() ? engine.evaluate(iterator.arg2()) : F.C1;
    return from.isInteger()
        ? ContinuedFractionK.numericValue(ast.isAST3() ? ast.arg1() : F.C1,
            ast.isAST3() ? ast.arg2() : ast.arg1(), (ISymbol) iterator.arg1(), (IInteger) from,
            digits, engine)
        : F.NIL;
  }

  /** Whether the expression is <code>ContinuedFractionK(..., {k, m, Infinity})</code>. */
  public static boolean isInfiniteContinuedFraction(IExpr expr) {
    return (expr.isAST(S.ContinuedFractionK, 3) || expr.isAST(S.ContinuedFractionK, 4))
        && ((IAST) expr).last().isList() && ((IAST) expr).last().argSize() >= 2
        && ((IAST) expr).last().argSize() <= 3 && ((IAST) expr).last().first().isSymbol()
        && ((IAST) ((IAST) expr).last()).last().isInfinity();
  }

  public static void initialize() {
    Initializer.init();
  }

  private NumberSequenceFunctions() {}
}
