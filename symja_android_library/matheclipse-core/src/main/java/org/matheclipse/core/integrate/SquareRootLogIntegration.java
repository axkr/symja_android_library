package org.matheclipse.core.integrate;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.ISymbol;
import edu.jas.arith.BigRational;
import edu.jas.arith.ModLong;
import edu.jas.arith.ModLongRing;
import edu.jas.poly.AlgebraicNumber;
import edu.jas.poly.AlgebraicNumberRing;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.PolyUtil;
import edu.jas.structure.GcdRingElem;
import edu.jas.ufd.FactorAbstract;
import edu.jas.ufd.FactorAlgebraic;
import edu.jas.ufd.FactorFactory;
import edu.jas.ufd.GCDFactory;
import edu.jas.ufd.GreatestCommonDivisor;

/**
 * Integrals <code>Integrate(R(x)*Sqrt(f), x)</code> of a rational function <code>R</code> times the
 * square root of a squarefree polynomial <code>f</code> of degree 3 or more, whose antiderivative
 * is
 *
 * <pre>
 * A(x)/H(x)*y + c1*Log((u1 + v1*y)/(u1 - v1*y)) + ... ,   y = Sqrt(f)
 * </pre>
 *
 * with polynomials <code>A, u_j, v_j</code> and constants <code>c_j</code>.
 *
 * <p>
 * Write the integrand as <code>P/(D*y)</code>. A pole of the integrand at a root of an irreducible
 * factor <code>q</code> of <code>D</code> which doesn't divide <code>f</code> is a simple pole of
 * the logarithmic part with residues <code>c</code> and <code>-c</code> on the two branches. A
 * logarithm <code>Log(u + v*y)</code> with zeros only there has a norm
 * <code>u^2 - v^2*f = k*Q^m</code>, where <code>Q</code> is the product of the factors involved,
 * and <code>u = v*s</code> modulo <code>Q^m</code> for a square root <code>s</code> of <code>f</code>
 * modulo <code>Q^m</code>. So the stage
 * <ol>
 * <li>takes a square root of <code>f</code> modulo each factor <code>q</code>, in the number field
 * of <code>q</code>, combines them with both signs by the Chinese remainder theorem, and lifts the
 * root to <code>Q^m</code> by Newton's iteration, for <code>m = 1, 2, ...</code>;</li>
 * <li>finds <code>u, v</code> of small degree by the extended Euclidean algorithm on
 * <code>(Q^m, s)</code> and keeps the first pair whose norm is <code>k*Q^m</code> (the order
 * <code>m</code> of the divisor in the Jacobian of the curve);</li>
 * <li>solves the linear system for the constants <code>c_j</code> and the coefficients of the
 * algebraic part <code>A(x)*y/H(x)</code>, which takes the repeated factors of <code>D</code>.</li>
 * </ol>
 * The answer is exact by construction and checked by differentiation. Integrals with a logarithm
 * whose divisor also has points at infinity, or with residues outside the rationals, are left to
 * the other stages.
 */
public final class SquareRootLogIntegration {

  /** at most this many irreducible factors of the denominator take part in the logarithms */
  private static final int MAX_FACTORS = 4;

  /** the largest order <code>m</code> of a divisor which is tried */
  private static final int MAX_ORDER = 24;

  /** the largest degree of <code>Q^m</code> which is tried */
  private static final int MAX_NORM_DEGREE = 60;

  /** the largest degree of the algebraic part <code>A</code> */
  private static final int MAX_ALGEBRAIC_DEGREE = 60;

  /** primes for the order of a divisor, two of good reduction are used */
  private static final long[] PRIMES = {1000003L, 1000033L, 1000037L, 1000039L};

  private static final GreatestCommonDivisor<BigRational> GCD =
      GCDFactory.getImplementation(BigRational.ZERO);

  private SquareRootLogIntegration() {}

  /** A logarithm <code>Log((u + v*y)/(u - v*y))</code> and the norm of <code>u + v*y</code>. */
  private static final class Logarithm {
    final GenPolynomial<BigRational> u;
    final GenPolynomial<BigRational> v;
    final GenPolynomial<BigRational> norm;

    Logarithm(GenPolynomial<BigRational> u, GenPolynomial<BigRational> v,
        GenPolynomial<BigRational> norm) {
      this.u = u;
      this.v = v;
      this.norm = norm;
    }
  }

  /**
   * The antiderivative of <code>integrand</code>, or {@link F#NIL} if it isn't of the form of this
   * stage.
   */
  @AllowNIL
  public static IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_SQUARE_ROOT_LOG || !x.isVariable()) {
      return F.NIL;
    }
    IExpr radicand = singleRadicand(integrand, x);
    if (radicand.isNIL()) {
      return F.NIL;
    }
    try {
      return integrate(integrand, radicand, x, engine);
    } catch (JASConversionException | ArithmeticException e) {
      return F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * The polynomial <code>f</code> of degree 3 or more if every power of a radical in the integrand
   * is a half-integer power of it, {@link F#NIL} otherwise.
   */
  @AllowNIL
  private static IExpr singleRadicand(IExpr integrand, IExpr x) {
    IExpr[] radicand = {F.NIL};
    if (!collectRadicand(integrand, x, radicand) || radicand[0].isNIL()) {
      return F.NIL;
    }
    // a radicand with a radical in it is no polynomial
    IExpr f = radicand[0];
    if (!f.isPolynomial(F.list(x)) || !f.isFree(t -> t.isPower() && !t.exponent().isInteger(),
        true)) {
      return F.NIL;
    }
    return f;
  }

  /**
   * Store the base of the half-integer powers in <code>radicand[0]</code>; <code>false</code> if
   * there are two different bases or another fractional power of an expression in <code>x</code>.
   */
  private static boolean collectRadicand(IExpr expr, IExpr x, IExpr[] radicand) {
    if (!expr.isAST()) {
      return true;
    }
    if (expr.isPower() && !expr.base().isFree(x, true)) {
      IExpr exponent = expr.exponent();
      if (exponent.isFraction() && ((IFraction) exponent).denominator().equals(F.C2)) {
        if (radicand[0].isNIL()) {
          radicand[0] = expr.base();
        } else if (!radicand[0].equals(expr.base())) {
          return false;
        }
      } else if (!exponent.isInteger()) {
        return false;
      }
    }
    IAST ast = (IAST) expr;
    for (int i = 1; i < ast.size(); i++) {
      if (!collectRadicand(ast.get(i), x, radicand)) {
        return false;
      }
    }
    return true;
  }

  @AllowNIL
  private static IExpr integrate(IExpr integrand, IExpr radicand, IExpr x, EvalEngine engine) {
    JASConvert<BigRational> jas = new JASConvert<BigRational>(F.list(x), BigRational.ZERO);
    GenPolynomial<BigRational> f = jas.expr2JAS(engine.evaluate(F.ExpandAll(radicand)), false);
    int n = (int) f.degree();
    if (n < 3 || !GCD.gcd(f, PolyUtil.baseDerivative(f)).isConstant()) {
      return F.NIL;
    }

    // the integrand as a rational function of x and y = Sqrt(f)
    ISymbol y = F.Dummy("sqrt$y");
    IExpr inY = F.subst(integrand, part -> {
      if (part.isPower() && part.base().equals(radicand) && part.exponent().isFraction()) {
        return F.Power(y, F.Times(F.C2, part.exponent()));
      }
      return F.NIL;
    });
    IExpr together = engine.evaluate(F.Together(inY));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    IAST xy = F.list(x, y);
    if (!numerator.isPolynomial(xy) || !denominator.isPolynomial(xy)) {
      return F.NIL;
    }
    GenPolynomial<BigRational>[] num = reduce(numerator, y, f, jas, engine);
    GenPolynomial<BigRational>[] den = reduce(denominator, y, f, jas, engine);
    if (num == null || den == null) {
      return F.NIL;
    }
    // (n0 + n1*y)/(d0 + d1*y) = ((n0*d0 - n1*d1*f) + (n1*d0 - n0*d1)*y)/(d0^2 - d1^2*f)
    GenPolynomial<BigRational> rationalPart =
        num[0].multiply(den[0]).subtract(num[1].multiply(den[1]).multiply(f));
    if (!rationalPart.isZERO()) {
      return F.NIL;
    }
    // the integrand is P/(D*y)
    GenPolynomial<BigRational> p =
        num[1].multiply(den[0]).subtract(num[0].multiply(den[1])).multiply(f);
    GenPolynomial<BigRational> d =
        den[0].multiply(den[0]).subtract(den[1].multiply(den[1]).multiply(f));
    if (p.isZERO() || d.isZERO() || d.isConstant()) {
      return F.NIL;
    }
    GenPolynomial<BigRational> g = GCD.gcd(p, d);
    if (!g.isConstant()) {
      p = PolyUtil.basePseudoDivide(p, g);
      d = PolyUtil.basePseudoDivide(d, g);
    }
    BigRational lc = d.leadingBaseCoefficient();
    p = p.divide(lc);
    d = d.divide(lc);
    if (d.isConstant()) {
      return F.NIL;
    }

    // D = Q*H: Q the product of the factors not dividing f, which carry the logarithms
    FactorAbstract<BigRational> factorizer = FactorFactory.getImplementation(BigRational.ZERO);
    SortedMap<GenPolynomial<BigRational>, Long> factors = factorizer.baseFactors(d);
    GenPolynomialRing<BigRational> ring = f.ring;
    GenPolynomial<BigRational> q = ring.getONE();
    GenPolynomial<BigRational> h = ring.getONE();
    List<GenPolynomial<BigRational>> logFactors = new ArrayList<>();
    for (Map.Entry<GenPolynomial<BigRational>, Long> entry : factors.entrySet()) {
      GenPolynomial<BigRational> factor = entry.getKey();
      if (factor.isConstant()) {
        continue;
      }
      factor = factor.monic();
      long e = entry.getValue();
      if (f.remainder(factor).isZERO()) {
        h = h.multiply(factor.power(e));
      } else {
        q = q.multiply(factor);
        logFactors.add(factor);
        if (e > 1) {
          h = h.multiply(factor.power(e - 1));
        }
      }
    }
    if (logFactors.isEmpty() || logFactors.size() > MAX_FACTORS) {
      return F.NIL;
    }

    List<GenPolynomial<BigRational>> roots = new ArrayList<>();
    for (GenPolynomial<BigRational> factor : logFactors) {
      roots.add(squareRootModulo(f, factor));
    }
    List<Logarithm> logarithms = logarithms(f, logFactors, roots, engine);
    if (logarithms.isEmpty()) {
      return F.NIL;
    }

    List<GenPolynomial<BigRational>> columns = new ArrayList<>();
    // the logarithms: 2*D*D(Log(...))*y = 2*D*W/N with W = 2*f*(u*v' - u'*v) + u*v*f'
    GenPolynomial<BigRational> df = PolyUtil.baseDerivative(f);
    List<Logarithm> used = new ArrayList<>();
    int maxDegree = (int) p.degree();
    for (Logarithm log : logarithms) {
      GenPolynomial<BigRational> u = log.u;
      GenPolynomial<BigRational> v = log.v;
      GenPolynomial<BigRational> w = f.multiply(u.multiply(PolyUtil.baseDerivative(v))
          .subtract(PolyUtil.baseDerivative(u).multiply(v))).multiply(new BigRational(2))
          .sum(u.multiply(v).multiply(df));
      GenPolynomial<BigRational> dw = d.multiply(w).multiply(new BigRational(2));
      GenPolynomial<BigRational>[] qr = dw.quotientRemainder(log.norm);
      if (!qr[1].isZERO()) {
        continue;
      }
      columns.add(qr[0]);
      used.add(log);
      maxDegree = Math.max(maxDegree, (int) qr[0].degree());
    }
    if (used.isEmpty()) {
      return F.NIL;
    }

    // the algebraic part A*y/H: 2*D*D(A*y/H)*y = Q*(2*A'*f + A*f') - 2*A*G with G = f*Q*H'/H
    GenPolynomial<BigRational>[] gr =
        f.multiply(q).multiply(PolyUtil.baseDerivative(h)).quotientRemainder(h);
    if (!gr[1].isZERO()) {
      return F.NIL;
    }
    GenPolynomial<BigRational> gPart = gr[0];
    int degreeQ = (int) q.degree();
    int bound = Math.max(0, maxDegree - (degreeQ + n - 1));
    int degreeH = (int) h.degree();
    if ((2 * degreeH - n) % 2 == 0 && 2 * degreeH >= n) {
      // the leading coefficient of the column vanishes for this degree
      bound = Math.max(bound, degreeH - n / 2);
    }
    if (bound > MAX_ALGEBRAIC_DEGREE) {
      return F.NIL;
    }
    List<GenPolynomial<BigRational>> algebraicColumns = new ArrayList<>();
    for (int k = 0; k <= bound; k++) {
      GenPolynomial<BigRational> xk =
          new GenPolynomial<BigRational>(ring, BigRational.ONE, ExpVector.create(1, 0, k));
      GenPolynomial<BigRational> column = f.multiply(PolyUtil.baseDerivative(xk))
          .multiply(new BigRational(2)).sum(xk.multiply(df)).multiply(q)
          .subtract(xk.multiply(gPart).multiply(new BigRational(2)));
      algebraicColumns.add(column);
    }
    List<GenPolynomial<BigRational>> allColumns = new ArrayList<>(algebraicColumns);
    allColumns.addAll(columns);
    BigRational[] solution = solve(allColumns, p.multiply(new BigRational(2)), engine);
    if (solution == null) {
      return F.NIL;
    }

    GenPolynomial<BigRational> a = ring.getZERO();
    for (int k = 0; k <= bound; k++) {
      if (!solution[k].isZERO()) {
        a = a.sum(solution[k], ExpVector.create(1, 0, k));
      }
    }
    IExpr sqrt = F.Sqrt(radicand);
    IASTAppendable sum = F.PlusAlloc(used.size() + 1);
    if (!a.isZERO()) {
      sum.append(F.Times(engine.evaluate(F.Together(
          F.Divide(jas.rationalPoly2Expr(a, false), jas.rationalPoly2Expr(h, false)))), sqrt));
    }
    for (int j = 0; j < used.size(); j++) {
      BigRational c = solution[bound + 1 + j];
      if (c.isZERO()) {
        continue;
      }
      Logarithm log = used.get(j);
      GenPolynomial<BigRational>[] uv = integerPair(log.u, log.v);
      IExpr u = jas.rationalPoly2Expr(uv[0], false);
      IExpr vy = F.Times(jas.rationalPoly2Expr(uv[1], false), sqrt);
      // c*Log((u+v*y)/(u-v*y)) is 2*c*ArcTanh(v*y/u), and up to a constant 2*c*ArcTanh(u/(v*y)):
      // the quotient of smaller degree on top keeps the value real for large real x
      boolean rootOnTop = 2 * log.v.degree() + n < 2 * log.u.degree();
      IExpr argument = rootOnTop ? F.Divide(vy, u) : F.Divide(u, vy);
      sum.append(F.Times(F.QQ(c.numerator(), c.denominator()), F.C2, F.ArcTanh(argument)));
    }
    if (sum.argSize() == 0) {
      return F.NIL;
    }
    IExpr result = engine.evaluate(sum.oneIdentity0());
    if (!AntiderivativeCheck.agreesOffTheRealLine(result, integrand, x, 3, engine)) {
      return F.NIL;
    }
    return result;
  }

  /**
   * The polynomial in <code>x</code> and <code>y</code> as <code>{p0, p1}</code> with
   * <code>p0 + p1*y</code> modulo <code>y^2 - f</code>.
   */
  private static GenPolynomial<BigRational>[] reduce(IExpr poly, ISymbol y,
      GenPolynomial<BigRational> f, JASConvert<BigRational> jas, EvalEngine engine) {
    IExpr coefficients = engine.evaluate(F.CoefficientList(poly, y));
    if (!coefficients.isList()) {
      return null;
    }
    IAST list = (IAST) coefficients;
    GenPolynomialRing<BigRational> ring = f.ring;
    GenPolynomial<BigRational> even = ring.getZERO();
    GenPolynomial<BigRational> odd = ring.getZERO();
    GenPolynomial<BigRational> power = ring.getONE();
    for (int i = 1; i < list.size(); i++) {
      GenPolynomial<BigRational> coefficient = jas.expr2JAS(list.get(i), false);
      int k = i - 1;
      if (k % 2 == 0) {
        if (k > 0) {
          power = power.multiply(f);
        }
        even = even.sum(coefficient.multiply(power));
      } else {
        odd = odd.sum(coefficient.multiply(power));
      }
    }
    @SuppressWarnings("unchecked")
    GenPolynomial<BigRational>[] result = new GenPolynomial[] {even, odd};
    return result;
  }

  /**
   * A polynomial <code>s</code> of degree less than <code>q</code> with <code>s^2 = f</code> modulo
   * the irreducible <code>q</code>, or <code>null</code> if <code>f</code> isn't a square in the
   * number field of <code>q</code>.
   */
  private static GenPolynomial<BigRational> squareRootModulo(GenPolynomial<BigRational> f,
      GenPolynomial<BigRational> q) {
    GenPolynomialRing<BigRational> ring = f.ring;
    GenPolynomial<BigRational> fq = f.remainder(q);
    if (q.degree() == 1) {
      BigRational value = fq.leadingBaseCoefficient();
      if (fq.isZERO() || value.signum() < 0) {
        return null;
      }
      BigInteger numerator = value.numerator();
      BigInteger denominator = value.denominator();
      BigInteger rootNumerator = numerator.sqrt();
      BigInteger rootDenominator = denominator.sqrt();
      if (!rootNumerator.multiply(rootNumerator).equals(numerator)
          || !rootDenominator.multiply(rootDenominator).equals(denominator)) {
        return null;
      }
      return ring.getONE().multiply(rational(rootNumerator, rootDenominator));
    }
    AlgebraicNumberRing<BigRational> field = new AlgebraicNumberRing<BigRational>(q, true);
    GenPolynomialRing<AlgebraicNumber<BigRational>> zRing =
        new GenPolynomialRing<AlgebraicNumber<BigRational>>(field, 1, new String[] {"z"});
    GenPolynomial<AlgebraicNumber<BigRational>> poly =
        new GenPolynomial<AlgebraicNumber<BigRational>>(zRing, field.getONE(),
            ExpVector.create(1, 0, 2))
            .subtract(zRing.getONE().multiply(new AlgebraicNumber<BigRational>(field, fq)));
    FactorAlgebraic<BigRational> factorizer = new FactorAlgebraic<BigRational>(field);
    for (GenPolynomial<AlgebraicNumber<BigRational>> factor : factorizer
        .baseFactorsSquarefree(poly)) {
      if (factor.degree() != 1) {
        continue;
      }
      AlgebraicNumber<BigRational> c0 = factor.coefficient(ExpVector.create(1, 0, 0));
      AlgebraicNumber<BigRational> root =
          c0.negate().multiply(factor.leadingBaseCoefficient().inverse());
      GenPolynomial<BigRational> s = root.getVal().remainder(q);
      if (s.multiply(s).subtract(fq).remainder(q).isZERO()) {
        return s;
      }
    }
    return null;
  }

  /**
   * The logarithms <code>Log(u + v*y)</code> whose zeros lie above a subset of the factors, one of
   * smallest order for each subset and choice of branches.
   */
  private static List<Logarithm> logarithms(GenPolynomial<BigRational> f,
      List<GenPolynomial<BigRational>> factors, List<GenPolynomial<BigRational>> roots,
      EvalEngine engine) {
    List<Logarithm> result = new ArrayList<>();
    int r = factors.size();
    for (int subset = 1; subset < (1 << r); subset++) {
      List<Integer> members = new ArrayList<>();
      boolean square = true;
      for (int i = 0; i < r; i++) {
        if ((subset & (1 << i)) != 0) {
          members.add(i);
          square &= roots.get(i) != null;
        }
      }
      if (!square) {
        continue;
      }
      // the branch of the first member is fixed, the logarithm of the other is its negative
      for (int signs = 0; signs < (1 << (members.size() - 1)); signs++) {
        engine.checkTimeLimit();
        GenPolynomial<BigRational> modulus = factors.get(members.get(0));
        GenPolynomial<BigRational> s = roots.get(members.get(0));
        for (int k = 1; k < members.size(); k++) {
          GenPolynomial<BigRational> other = factors.get(members.get(k));
          GenPolynomial<BigRational> root = roots.get(members.get(k));
          if ((signs & (1 << (k - 1))) != 0) {
            root = root.negate();
          }
          s = chineseRemainder(s, modulus, root, other);
          if (s == null) {
            break;
          }
          modulus = modulus.multiply(other);
        }
        if (s == null) {
          continue;
        }
        Logarithm log = smallestOrder(f, modulus, s, engine);
        if (log != null) {
          result.add(log);
        }
      }
    }
    return result;
  }

  /**
   * <code>Log(u + v*y)</code> with norm <code>k*Q^m</code> and <code>u = v*s</code> modulo
   * <code>Q^m</code> for the smallest order <code>m</code>, or <code>null</code>.
   *
   * <p>
   * The order modulo a prime of good reduction divides the order over the rationals, so it is
   * found modulo two primes first, where the coefficients don't grow; over the rationals only its
   * multiples are tried. Without the primes a divisor which isn't torsion would run the extended
   * Euclidean algorithm for every order up to the bound, on coefficients of thousands of digits.
   */
  private static Logarithm smallestOrder(GenPolynomial<BigRational> f,
      GenPolynomial<BigRational> q, GenPolynomial<BigRational> s, EvalEngine engine) {
    int degreeQ = (int) q.degree();
    int maxOrder = Math.min(MAX_ORDER, MAX_NORM_DEGREE / degreeQ);
    int order = 0;
    int primes = 0;
    for (long prime : PRIMES) {
      if (primes == 2) {
        break;
      }
      GenPolynomialRing<ModLong> ring =
          new GenPolynomialRing<ModLong>(new ModLongRing(prime, true), f.ring);
      GenPolynomial<ModLong> fp = modular(f, ring);
      GenPolynomial<ModLong> qp = modular(q, ring);
      GenPolynomial<ModLong> sp = modular(s, ring);
      if (fp == null || qp == null || sp == null || fp.degree() != f.degree()
          || qp.degree() != q.degree() || !fp.gcd(PolyUtil.baseDerivative(fp)).isConstant()
          || !qp.gcd(PolyUtil.baseDerivative(qp)).isConstant() || !fp.gcd(qp).isConstant()) {
        // bad reduction
        continue;
      }
      int m = modularOrder(fp, qp, sp, maxOrder, engine);
      if (m < 0) {
        return null;
      }
      order = order == 0 ? m : lcm(order, m);
      primes++;
    }
    if (order == 0) {
      return null;
    }
    for (int m = order; m <= maxOrder; m += order) {
      GenPolynomial<BigRational>[] log = logarithmOfOrder(f, q, s, m, engine);
      if (log != null) {
        return new Logarithm(log[0], log[1], log[2]);
      }
    }
    return null;
  }

  private static int lcm(int a, int b) {
    int x = a;
    int y = b;
    while (y != 0) {
      int r = x % y;
      x = y;
      y = r;
    }
    return a / x * b;
  }

  /**
   * The polynomial with coefficients modulo the prime of <code>ring</code>, or <code>null</code> if
   * a denominator is divisible by the prime.
   */
  private static GenPolynomial<ModLong> modular(GenPolynomial<BigRational> p,
      GenPolynomialRing<ModLong> ring) {
    ModLongRing field = (ModLongRing) ring.coFac;
    GenPolynomial<ModLong> result = ring.getZERO();
    for (Map.Entry<ExpVector, BigRational> entry : p.getMap().entrySet()) {
      ModLong denominator = field.fromInteger(entry.getValue().denominator());
      if (denominator.isZERO()) {
        return null;
      }
      result = result.sum(field.fromInteger(entry.getValue().numerator()).divide(denominator),
          entry.getKey());
    }
    return result;
  }

  /**
   * The smallest order <code>m</code> at most <code>maxOrder</code> with a logarithm over the
   * finite field, or <code>-1</code>.
   */
  private static <C extends GcdRingElem<C>> int modularOrder(GenPolynomial<C> f,
      GenPolynomial<C> q, GenPolynomial<C> s, int maxOrder, EvalEngine engine) {
    GenPolynomial<C> modulus = q;
    int degreeQ = (int) q.degree();
    C two = f.ring.coFac.fromInteger(2);
    for (int m = 1; m <= maxOrder; m++) {
      engine.checkTimeLimit();
      if (m > 1) {
        modulus = modulus.multiply(q);
        // one Newton step doubles the precision of the root from Q^(m-1)
        GenPolynomial<C> inverse = inverseModulo(s.multiply(two), modulus);
        if (inverse == null) {
          return -1;
        }
        s = s.subtract(s.multiply(s).subtract(f).multiply(inverse)).remainder(modulus);
      }
      if (euclid(f, modulus, s, m * degreeQ, engine) != null) {
        return m;
      }
    }
    return -1;
  }

  /**
   * <code>{u, v, u^2 - v^2*f}</code> for a logarithm of order <code>m</code>, or <code>null</code>.
   */
  private static GenPolynomial<BigRational>[] logarithmOfOrder(GenPolynomial<BigRational> f,
      GenPolynomial<BigRational> q, GenPolynomial<BigRational> s, int m, EvalEngine engine) {
    BigRational two = new BigRational(2);
    int precision = 1;
    while (precision < m) {
      engine.checkTimeLimit();
      precision = Math.min(2 * precision, m);
      GenPolynomial<BigRational> modulus = q.power(precision);
      GenPolynomial<BigRational> inverse = inverseModulo(s.multiply(two), modulus);
      if (inverse == null) {
        return null;
      }
      s = s.subtract(s.multiply(s).subtract(f).multiply(inverse)).remainder(modulus);
    }
    return euclid(f, q.power(m), s, m * (int) q.degree(), engine);
  }

  /**
   * <code>{u, v, u^2 - v^2*f}</code> for the first pair <code>u = r_j, v = t_j</code> of the
   * extended Euclidean algorithm on <code>(modulus, s)</code> with
   * <code>u^2 - v^2*f = k*modulus</code>, or <code>null</code>.
   */
  private static <C extends GcdRingElem<C>> GenPolynomial<C>[] euclid(GenPolynomial<C> f,
      GenPolynomial<C> modulus, GenPolynomial<C> s, int normDegree, EvalEngine engine) {
    GenPolynomial<C> rPrevious = modulus;
    GenPolynomial<C> r = s;
    GenPolynomial<C> tPrevious = modulus.ring.getZERO();
    GenPolynomial<C> t = modulus.ring.getONE();
    while (!r.isZERO()) {
      engine.checkTimeLimit();
      GenPolynomial<C> norm = r.multiply(r).subtract(t.multiply(t).multiply(f));
      if (!norm.isZERO() && norm.degree() == normDegree && norm.remainder(modulus).isZERO()) {
        @SuppressWarnings("unchecked")
        GenPolynomial<C>[] result = new GenPolynomial[] {r, t, norm};
        return result;
      }
      GenPolynomial<C>[] qr = rPrevious.quotientRemainder(r);
      rPrevious = r;
      r = qr[1];
      GenPolynomial<C> tNext = tPrevious.subtract(qr[0].multiply(t));
      tPrevious = t;
      t = tNext;
    }
    return null;
  }

  /** The inverse of <code>a</code> modulo <code>m</code>, or <code>null</code>. */
  private static <C extends GcdRingElem<C>> GenPolynomial<C> inverseModulo(GenPolynomial<C> a,
      GenPolynomial<C> m) {
    GenPolynomial<C>[] egcd = a.egcd(m);
    if (!egcd[0].isConstant() || egcd[0].isZERO()) {
      return null;
    }
    return egcd[1].divide(egcd[0].leadingBaseCoefficient()).remainder(m);
  }

  /**
   * The polynomial which is <code>a</code> modulo <code>m</code> and <code>b</code> modulo
   * <code>n</code>, of degree less than <code>m*n</code>.
   */
  private static GenPolynomial<BigRational> chineseRemainder(GenPolynomial<BigRational> a,
      GenPolynomial<BigRational> m, GenPolynomial<BigRational> b, GenPolynomial<BigRational> n) {
    GenPolynomial<BigRational> inverse = inverseModulo(m.remainder(n), n);
    if (inverse == null) {
      return null;
    }
    GenPolynomial<BigRational> k = b.subtract(a).multiply(inverse).remainder(n);
    return a.sum(m.multiply(k)).remainder(m.multiply(n));
  }

  private static BigRational rational(BigInteger numerator, BigInteger denominator) {
    return new BigRational(new edu.jas.arith.BigInteger(numerator),
        new edu.jas.arith.BigInteger(denominator));
  }

  /** <code>u</code> and <code>v</code> scaled by one rational number to coprime integers. */
  private static GenPolynomial<BigRational>[] integerPair(GenPolynomial<BigRational> u,
      GenPolynomial<BigRational> v) {
    BigInteger lcm = BigInteger.ONE;
    BigInteger gcd = BigInteger.ZERO;
    for (GenPolynomial<BigRational> poly : List.of(u, v)) {
      for (BigRational c : poly.getMap().values()) {
        BigInteger den = c.denominator();
        lcm = lcm.divide(lcm.gcd(den)).multiply(den);
        gcd = gcd.gcd(c.numerator());
      }
    }
    BigRational scale = rational(lcm, gcd.signum() == 0 ? BigInteger.ONE : gcd);
    if (u.leadingBaseCoefficient().signum() < 0) {
      scale = scale.negate();
    }
    @SuppressWarnings("unchecked")
    GenPolynomial<BigRational>[] result =
        new GenPolynomial[] {u.multiply(scale), v.multiply(scale)};
    return result;
  }

  /**
   * Exact solution of <code>sum(z_j*columns_j) == rhs</code>, compared coefficient by coefficient,
   * with free unknowns set to zero, or <code>null</code> if there is none.
   */
  private static BigRational[] solve(List<GenPolynomial<BigRational>> columns,
      GenPolynomial<BigRational> rhs, EvalEngine engine) {
    int unknowns = columns.size();
    int degree = (int) rhs.degree();
    for (GenPolynomial<BigRational> column : columns) {
      degree = Math.max(degree, (int) column.degree());
    }
    int rows = degree + 1;
    BigRational[][] matrix = new BigRational[rows][unknowns + 1];
    for (int i = 0; i < rows; i++) {
      ExpVector e = ExpVector.create(1, 0, i);
      for (int j = 0; j < unknowns; j++) {
        matrix[i][j] = columns.get(j).coefficient(e);
      }
      matrix[i][unknowns] = rhs.coefficient(e);
    }
    int[] pivotColumn = new int[rows];
    int rank = 0;
    for (int j = 0; j < unknowns && rank < rows; j++) {
      engine.checkTimeLimit();
      int pivot = -1;
      for (int i = rank; i < rows; i++) {
        if (!matrix[i][j].isZERO()) {
          pivot = i;
          break;
        }
      }
      if (pivot < 0) {
        continue;
      }
      BigRational[] swap = matrix[pivot];
      matrix[pivot] = matrix[rank];
      matrix[rank] = swap;
      BigRational inverse = matrix[rank][j].inverse();
      for (int k = j; k <= unknowns; k++) {
        matrix[rank][k] = matrix[rank][k].multiply(inverse);
      }
      for (int i = 0; i < rows; i++) {
        if (i != rank && !matrix[i][j].isZERO()) {
          BigRational factor = matrix[i][j];
          for (int k = j; k <= unknowns; k++) {
            matrix[i][k] = matrix[i][k].subtract(factor.multiply(matrix[rank][k]));
          }
        }
      }
      pivotColumn[rank++] = j;
    }
    for (int i = rank; i < rows; i++) {
      if (!matrix[i][unknowns].isZERO()) {
        return null;
      }
    }
    BigRational[] solution = new BigRational[unknowns];
    for (int j = 0; j < unknowns; j++) {
      solution[j] = BigRational.ZERO;
    }
    for (int i = 0; i < rank; i++) {
      solution[pivotColumn[i]] = matrix[i][unknowns];
    }
    return solution;
  }
}
