package org.matheclipse.core.reduce;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The integer solutions of a Thue equation <code>F(x,y) == N</code> with an irreducible binary
 * cubic form <code>F</code> whose polynomial <code>F(t,1)</code> has one real root.
 *
 * <p>
 * With <code>F(x,y) == a0*x^3+a1*x^2*y+a2*x*y^2+a3*y^3</code> and a root <code>theta</code> of
 * <code>F(t,1)</code>, <code>phi == a0*theta</code> is an algebraic integer, and
 * <code>beta == a0*x-phi*y</code> is an element of <code>Z[phi]</code> of norm
 * <code>a0^2*N</code>. The units of <code>Z[phi]</code> are <code>+-eta^n</code> for a unit
 * <code>eta</code> of infinite order and a finite index, so <code>beta == mu*eta^n</code> with
 * <code>mu</code> from the finitely many elements of that norm in a fundamental domain of the units,
 * which are enumerated in a bounded box. A solution is an exponent <code>n</code> for which the
 * <code>phi^2</code> coordinate of <code>mu*eta^n</code> vanishes.
 *
 * <p>
 * These exponents are found by Skolem's method: for a prime <code>p</code> with
 * <code>eta^m == 1+p*gamma</code> the coordinate of <code>mu*eta^(r+m*t)</code> is a power series
 * in the p-adic integer <code>t</code>, whose number of zeros is bounded by Strassmann's theorem. The
 * equation is solved if, for every residue <code>r</code>, the zeros found among small exponents
 * reach that bound. Otherwise another prime is tried, and finally the equation is declined.
 */
public final class ThueEquation {

  /** The bound of the coordinates in the search for a unit. */
  private static final int MAX_UNIT_COORDINATE = 18;

  /** The number of points of the box which contains the elements of the given norm. */
  private static final long MAX_BOX_POINTS = 2000000L;

  /** The primes of Skolem's method. */
  private static final int[] PRIMES = {5, 7, 11, 13, 17, 19, 23, 29, 31, 37, 41, 43};

  /** The largest order of the unit modulo the prime. */
  private static final int MAX_ORDER = 600;

  /** The p-adic precision of the coefficients. */
  private static final int PRECISION = 30;

  /** The number of terms of the binomial series. */
  private static final int TERMS = 40;

  /** The exponents <code>|n| &lt;= WINDOW</code> which are tested for zeros. */
  private static final int WINDOW = 60;

  private final EvalEngine engine;
  /** <code>phi^3 == -(g2*phi^2+g1*phi+g0)</code>. */
  private final BigInteger g0;
  private final BigInteger g1;
  private final BigInteger g2;
  private final double[] realRoot = new double[1];
  /** The complex root <code>re + I*im</code> of the minimal polynomial of phi. */
  private double complexRe;
  private double complexIm;

  private ThueEquation(BigInteger g0, BigInteger g1, BigInteger g2, EvalEngine engine) {
    this.g0 = g0;
    this.g1 = g1;
    this.g2 = g2;
    this.engine = engine;
  }

  /**
   * Reduce <code>F(x,y) == N</code>, possibly with conditions on <code>x</code> and
   * <code>y</code>, over the integers.
   *
   * @param formula the equation, or a conjunction of the equation and relations of the variables
   * @param vars the two variables
   * @return the solutions, <code>False</code>, or {@link F#NIL} if the equation isn't of that kind
   *         or isn't decided
   */
  @AllowNIL
  public static IExpr reduce(IExpr formula, IAST vars, EvalEngine engine) {
    if (!vars.isList2()) {
      return F.NIL;
    }
    IExpr x = vars.arg1();
    IExpr y = vars.arg2();
    IExpr[] split = IntegerEquation.equationAndConditions(formula, vars);
    if (split == null) {
      return F.NIL;
    }
    IExpr equation = split[0];
    IAST conditions = (IAST) split[1];
    IExpr polynomial = IntegerEquation.integerPolynomial(equation, vars, engine);
    if (polynomial.isNIL()) {
      return F.NIL;
    }
    BigInteger[] a = new BigInteger[4];
    for (int i = 0; i <= 3; i++) {
      IExpr coefficient = engine.evaluate(
          F.Coefficient(F.Coefficient(polynomial, x, F.ZZ(3 - i)), y, F.ZZ(i)));
      if (!coefficient.isInteger()) {
        return F.NIL;
      }
      a[i] = ((org.matheclipse.core.interfaces.IInteger) coefficient).toBigNumerator();
    }
    IExpr constant =
        engine.evaluate(F.subst(polynomial, F.List(F.Rule(x, F.C0), F.Rule(y, F.C0))));
    if (!constant.isInteger() || constant.isZero()) {
      return F.NIL;
    }
    // F(x,y) == n with the form F alone
    IExpr form = F.Plus(F.Times(F.ZZ(a[0]), F.Power(x, F.C3)),
        F.Times(F.ZZ(a[1]), F.Sqr(x), y), F.Times(F.ZZ(a[2]), x, F.Sqr(y)),
        F.Times(F.ZZ(a[3]), F.Power(y, F.C3)));
    if (!engine.evaluate(F.Expand(F.Subtract(polynomial, F.Plus(form, constant)))).isZero()) {
      return F.NIL;
    }
    BigInteger n = ((org.matheclipse.core.interfaces.IInteger) constant).toBigNumerator().negate();
    if (a[0].signum() == 0 || a[3].signum() == 0) {
      // a linear factor x or y
      return F.NIL;
    }
    // F(t,1) irreducible: no factor of degree 1 or 2 over the rationals
    IExpr t = F.Dummy("t");
    IExpr factors = engine.evaluate(F.FactorList(engine.evaluate(F.subst(form,
        F.List(F.Rule(x, t), F.Rule(y, F.C1))))));
    if (!factors.isList()) {
      return F.NIL;
    }
    for (IExpr pair : (IAST) factors) {
      int degree = engine.evaluate(F.Exponent(pair.first(), t)).toIntDefault();
      if (degree == 1 || degree == 2) {
        return F.NIL;
      }
    }
    // an equivalent form G(u,v) == F(p*u+q*v, r*u+s*v) with p*s-q*r == 1 and the smallest
    // leading coefficient G(1,0) == F(p,r)
    BigInteger[] substitution = smallestLeadingCoefficient(a);
    BigInteger[] b = substitute(a, substitution);
    // phi == b0*theta is a root of t^3+b1*t^2+b0*b2*t+b0^2*b3
    ThueEquation thue = new ThueEquation(b[0].multiply(b[0]).multiply(b[3]),
        b[0].multiply(b[2]), b[1], engine);
    if (!thue.realAndComplexRoots()) {
      // three real roots: the unit group has rank 2
      return F.NIL;
    }
    List<BigInteger[]> uv = thue.solve(b[0], n.multiply(b[0]).multiply(b[0]));
    if (uv == null) {
      return F.NIL;
    }
    List<BigInteger[]> solutions = new ArrayList<BigInteger[]>();
    for (BigInteger[] point : uv) {
      solutions.add(new BigInteger[] {
          substitution[0].multiply(point[0]).add(substitution[1].multiply(point[1])),
          substitution[2].multiply(point[0]).add(substitution[3].multiply(point[1]))});
    }
    Set<IExpr> points = new LinkedHashSet<IExpr>();
    for (BigInteger[] solution : solutions) {
      IExpr xValue = F.ZZ(solution[0]);
      IExpr yValue = F.ZZ(solution[1]);
      IAST rules = F.List(F.Rule(x, xValue), F.Rule(y, yValue));
      if (!engine.evaluate(F.subst(equation, rules)).isTrue()) {
        // the exact test of the computed point
        return F.NIL;
      }
      IExpr holds =
          conditions.argSize() == 0 ? S.True : engine.evaluate(F.subst(conditions, rules));
      if (!holds.isTrue() && !holds.isFalse()) {
        return F.NIL;
      }
      if (holds.isTrue()) {
        points.add(F.And(F.Equal(x, xValue), F.Equal(y, yValue)));
      }
    }
    return IntegerEquation.orderedPoints(points);
  }

  /** The range of the first column <code>(p, r)</code> of the substitution. */
  private static final int MAX_SUBSTITUTION = 20;

  /**
   * The substitution <code>{p, q, r, s}</code> with <code>p*s-q*r == 1</code> whose first column
   * <code>(p, r)</code> gives the smallest absolute value of the form, which is the leading
   * coefficient of the substituted form: a value 1 makes <code>Z[theta]</code> the order.
   */
  private static BigInteger[] smallestLeadingCoefficient(BigInteger[] a) {
    BigInteger best = a[0].abs();
    long bestP = 1;
    long bestR = 0;
    for (long r = 1; r <= MAX_SUBSTITUTION; r++) {
      for (long p = -MAX_SUBSTITUTION; p <= MAX_SUBSTITUTION; p++) {
        if (BigInteger.valueOf(p).gcd(BigInteger.valueOf(r)).equals(BigInteger.ONE)) {
          BigInteger value = value(a, BigInteger.valueOf(p), BigInteger.valueOf(r)).abs();
          if (value.compareTo(best) < 0) {
            best = value;
            bestP = p;
            bestR = r;
          }
        }
      }
    }
    BigInteger p = BigInteger.valueOf(bestP);
    BigInteger r = BigInteger.valueOf(bestR);
    // p*s - q*r == 1 by the extended Euclidean algorithm
    BigInteger[] st = extendedGcd(p, r);
    return new BigInteger[] {p, st[1].negate(), r, st[0]};
  }

  /** <code>{s, t}</code> with <code>p*s + r*t == 1</code> for coprime <code>p, r</code>. */
  private static BigInteger[] extendedGcd(BigInteger p, BigInteger r) {
    BigInteger oldR = p;
    BigInteger newR = r;
    BigInteger oldS = BigInteger.ONE;
    BigInteger newS = BigInteger.ZERO;
    BigInteger oldT = BigInteger.ZERO;
    BigInteger newT = BigInteger.ONE;
    while (newR.signum() != 0) {
      BigInteger quotient = oldR.divide(newR);
      BigInteger t = newR;
      newR = oldR.subtract(quotient.multiply(newR));
      oldR = t;
      t = newS;
      newS = oldS.subtract(quotient.multiply(newS));
      oldS = t;
      t = newT;
      newT = oldT.subtract(quotient.multiply(newT));
      oldT = t;
    }
    if (oldR.signum() < 0) {
      oldS = oldS.negate();
      oldT = oldT.negate();
    }
    return new BigInteger[] {oldS, oldT};
  }

  /** <code>F(x,y)</code> for the coefficients <code>a</code> of the form. */
  private static BigInteger value(BigInteger[] a, BigInteger x, BigInteger y) {
    return a[0].multiply(x.pow(3)).add(a[1].multiply(x.pow(2)).multiply(y))
        .add(a[2].multiply(x).multiply(y.pow(2))).add(a[3].multiply(y.pow(3)));
  }

  /**
   * The coefficients of <code>F(p*u+q*v, r*u+s*v)</code> in <code>u^3, u^2*v, u*v^2, v^3</code>.
   */
  private static BigInteger[] substitute(BigInteger[] a, BigInteger[] substitution) {
    // the linear forms as coefficients of u and v
    BigInteger[] x = {substitution[0], substitution[1]};
    BigInteger[] y = {substitution[2], substitution[3]};
    BigInteger[] result = new BigInteger[4];
    java.util.Arrays.fill(result, BigInteger.ZERO);
    for (int i = 0; i <= 3; i++) {
      // a_i * x^(3-i) * y^i
      BigInteger[] product = {a[i]};
      for (int k = 0; k < 3 - i; k++) {
        product = multiplyLinear(product, x);
      }
      for (int k = 0; k < i; k++) {
        product = multiplyLinear(product, y);
      }
      for (int j = 0; j <= 3; j++) {
        result[j] = result[j].add(product[j]);
      }
    }
    return result;
  }

  /** The product of a binary form, by the powers of v, with a linear form. */
  private static BigInteger[] multiplyLinear(BigInteger[] form, BigInteger[] linear) {
    BigInteger[] result = new BigInteger[form.length + 1];
    java.util.Arrays.fill(result, BigInteger.ZERO);
    for (int j = 0; j < form.length; j++) {
      result[j] = result[j].add(form[j].multiply(linear[0]));
      result[j + 1] = result[j + 1].add(form[j].multiply(linear[1]));
    }
    return result;
  }

  /**
   * The real root and a complex root of <code>t^3+g2*t^2+g1*t+g0</code>.
   *
   * @return <code>false</code> if all roots are real
   */
  private boolean realAndComplexRoots() {
    double b = g2.doubleValue();
    double c = g1.doubleValue();
    double d = g0.doubleValue();
    // the discriminant is negative for one real root
    BigInteger discriminant = BigInteger.valueOf(18).multiply(g2).multiply(g1).multiply(g0)
        .subtract(BigInteger.valueOf(4).multiply(g2.pow(3)).multiply(g0))
        .add(g2.pow(2).multiply(g1.pow(2))).subtract(BigInteger.valueOf(4).multiply(g1.pow(3)))
        .subtract(BigInteger.valueOf(27).multiply(g0.pow(2)));
    if (discriminant.signum() >= 0) {
      return false;
    }
    double bound = 1.0 + Math.max(Math.abs(b), Math.max(Math.abs(c), Math.abs(d)));
    double low = -bound;
    double high = bound;
    for (int i = 0; i < 200; i++) {
      double middle = (low + high) / 2.0;
      double value = ((middle + b) * middle + c) * middle + d;
      if (value < 0.0) {
        low = middle;
      } else {
        high = middle;
      }
    }
    double r = (low + high) / 2.0;
    realRoot[0] = r;
    // the other roots: s == their sum, q == their product
    double s = -b - r;
    double q = -d / r;
    complexRe = s / 2.0;
    double imSquare = q - s * s / 4.0;
    if (!(imSquare > 0.0) || r == 0.0) {
      return false;
    }
    complexIm = Math.sqrt(imSquare);
    return true;
  }

  /**
   * The solutions <code>{x, y}</code> of <code>a0*x-phi*y == mu*eta^n</code> with the norm
   * <code>norm</code>, or <code>null</code> if they aren't decided.
   */
  private List<BigInteger[]> solve(BigInteger a0, BigInteger norm) {
    BigInteger[] eta = unit();
    if (eta == null) {
      return null;
    }
    if (norm(eta).signum() < 0) {
      // a unit of norm 1, so that mu*eta^n has the norm of mu
      eta = new BigInteger[] {eta[0].negate(), eta[1].negate(), eta[2].negate()};
    }
    double etaReal = Math.abs(real(eta));
    if (etaReal < 1.0) {
      eta = inverseUnit(eta);
      etaReal = 1.0 / etaReal;
    }
    BigInteger[] etaInverse = inverseUnit(eta);
    List<BigInteger[]> representatives = representatives(norm, etaReal);
    if (representatives == null) {
      return null;
    }
    List<BigInteger[]> result = new ArrayList<BigInteger[]>();
    for (BigInteger[] mu : representatives) {
      engine.checkTimeLimit();
      List<Integer> zeros = zerosInWindow(mu, eta, etaInverse);
      if (!isComplete(mu, eta, zeros)) {
        return null;
      }
      for (int exponent : zeros) {
        BigInteger[] beta = mul(mu, power(exponent >= 0 ? eta : etaInverse, Math.abs(exponent)));
        // beta == a0*x - phi*y
        BigInteger[] qr = beta[0].divideAndRemainder(a0);
        if (qr[1].signum() == 0) {
          result.add(new BigInteger[] {qr[0], beta[1].negate()});
        }
      }
    }
    return result;
  }

  /**
   * A unit of infinite order, or <code>null</code> if none is found: the quotient of two elements
   * of small coordinates with the same absolute norm, if it lies in <code>Z[phi]</code>. The unit
   * with the smallest logarithm is taken.
   */
  private BigInteger[] unit() {
    java.util.Map<BigInteger, List<BigInteger[]>> byNorm =
        new java.util.HashMap<BigInteger, List<BigInteger[]>>();
    for (int c = -MAX_UNIT_COORDINATE; c <= MAX_UNIT_COORDINATE; c++) {
      engine.checkTimeLimit();
      for (int b = -MAX_UNIT_COORDINATE; b <= MAX_UNIT_COORDINATE; b++) {
        for (int a = 0; a <= MAX_UNIT_COORDINATE; a++) {
          if (a == 0 && (b < 0 || (b == 0 && c <= 0))) {
            // one of +-alpha
            continue;
          }
          BigInteger[] alpha = {BigInteger.valueOf(a), BigInteger.valueOf(b),
              BigInteger.valueOf(c)};
          BigInteger n = norm(alpha).abs();
          if (n.signum() == 0) {
            continue;
          }
          List<BigInteger[]> group = byNorm.get(n);
          if (group == null) {
            group = new ArrayList<BigInteger[]>();
            byNorm.put(n, group);
          }
          if (group.size() < MAX_GROUP) {
            group.add(alpha);
          }
        }
      }
    }
    BigInteger[] best = null;
    double bestLog = Double.POSITIVE_INFINITY;
    for (java.util.Map.Entry<BigInteger, List<BigInteger[]>> entry : byNorm.entrySet()) {
      engine.checkTimeLimit();
      BigInteger n = entry.getKey();
      List<BigInteger[]> group = entry.getValue();
      if (n.equals(BigInteger.ONE)) {
        for (BigInteger[] alpha : group) {
          double log = Math.abs(Math.log(Math.abs(real(alpha))));
          if (log > 1.0e-9 && log < bestLog) {
            bestLog = log;
            best = alpha;
          }
        }
        continue;
      }
      for (int j = 0; j < group.size(); j++) {
        BigInteger[] conjugates = adjoint(group.get(j));
        for (int i = 0; i < group.size(); i++) {
          if (i == j) {
            continue;
          }
          // alpha_i/alpha_j == alpha_i*adjoint(alpha_j)/N(alpha_j)
          BigInteger[] product = mul(group.get(i), conjugates);
          BigInteger divisor = norm(group.get(j));
          if (product[0].mod(n).signum() != 0 || product[1].mod(n).signum() != 0
              || product[2].mod(n).signum() != 0) {
            continue;
          }
          BigInteger[] quotient = {product[0].divide(divisor), product[1].divide(divisor),
              product[2].divide(divisor)};
          double log = Math.abs(Math.log(Math.abs(real(quotient))));
          if (log > 1.0e-9 && log < bestLog && norm(quotient).abs().equals(BigInteger.ONE)) {
            bestLog = log;
            best = quotient;
          }
        }
      }
    }
    return best;
  }

  /** The number of elements of one norm which are compared. */
  private static final int MAX_GROUP = 64;

  /** <code>N(u)/u</code>: the product of the conjugates of <code>u</code>. */
  private BigInteger[] adjoint(BigInteger[] u) {
    BigInteger[][] m = multiplicationMatrix(u);
    // the first column of the adjugate of the multiplication matrix
    return new BigInteger[] {m[1][1].multiply(m[2][2]).subtract(m[2][1].multiply(m[1][2])),
        m[2][1].multiply(m[0][2]).subtract(m[0][1].multiply(m[2][2])),
        m[0][1].multiply(m[1][2]).subtract(m[1][1].multiply(m[0][2]))};
  }

  /**
   * The elements of the norm in a fundamental domain of the units: <code>|sigma1| in
   * [R/Sqrt(L), R*Sqrt(L))</code> with <code>R == |norm|^(1/3)</code> and <code>L == |eta|</code>,
   * which bounds the complex embedding by <code>R*L^(1/4)</code>. A few more elements near the
   * edges are harmless.
   */
  private List<BigInteger[]> representatives(BigInteger norm, double etaReal) {
    double r0 = Math.cbrt(Math.abs(norm.doubleValue()));
    double[] bounds = new double[3];
    // the inverse of the Vandermonde matrix of 1, phi, phi^2 at the real and the complex root
    double[][] inverse = vandermondeInverseNorms();
    if (inverse == null) {
      return null;
    }
    long points = 1L;
    for (int j = 0; j < 3; j++) {
      bounds[j] = (inverse[j][0] * r0 * Math.sqrt(etaReal)
          + 2.0 * inverse[j][1] * r0 * Math.sqrt(Math.sqrt(etaReal))) * 1.02 + 1.0;
      if (j == 0) {
        // the first coordinate is solved from the norm
        continue;
      }
      long side = 2L * (long) Math.ceil(bounds[j]) + 1L;
      if (side <= 0 || points > MAX_BOX_POINTS / side) {
        return null;
      }
      points *= side;
    }
    // the power sums s_k of the conjugates of phi
    BigInteger[] s = new BigInteger[5];
    s[0] = BigInteger.valueOf(3);
    s[1] = g2.negate();
    s[2] = g2.multiply(g2).subtract(g1.shiftLeft(1));
    s[3] = g2.multiply(s[2]).add(g1.multiply(s[1])).add(g0.multiply(BigInteger.valueOf(3)))
        .negate();
    s[4] = g2.multiply(s[3]).add(g1.multiply(s[2])).add(g0.multiply(s[1])).negate();
    List<BigInteger[]> result = new ArrayList<BigInteger[]>();
    double aBound = bounds[0];
    long cb = (long) Math.ceil(bounds[1]);
    long cc = (long) Math.ceil(bounds[2]);
    for (long c = -cc; c <= cc; c++) {
      engine.checkTimeLimit();
      for (long b = -cb; b <= cb; b++) {
        BigInteger bb = BigInteger.valueOf(b);
        BigInteger cv = BigInteger.valueOf(c);
        // N(a + w) == a^3 + e1*a^2 + e2*a + e3 with w == b*phi + c*phi^2
        BigInteger trace = bb.multiply(s[1]).add(cv.multiply(s[2]));
        BigInteger traceSquare = bb.multiply(bb).multiply(s[2])
            .add(bb.multiply(cv).multiply(s[3]).shiftLeft(1)).add(cv.multiply(cv).multiply(s[4]));
        BigInteger e2 = trace.multiply(trace).subtract(traceSquare).shiftRight(1);
        BigInteger e3 = norm(new BigInteger[] {BigInteger.ZERO, bb, cv}).subtract(norm);
        for (BigInteger a : integerRoots(trace, e2, e3, aBound)) {
          BigInteger[] beta = {a, bb, cv};
          double real = Math.abs(real(beta));
          if (real < r0 / Math.sqrt(etaReal) / 1.02 || real > r0 * Math.sqrt(etaReal) * 1.02) {
            continue;
          }
          if (norm(beta).equals(norm)) {
            result.add(beta);
          }
        }
      }
    }
    return result;
  }

  /**
   * The integer roots <code>|a| &lt;= bound+1</code> of <code>a^3+e1*a^2+e2*a+e3</code>: near the
   * real roots, which are located by bisection between the critical points.
   */
  private static List<BigInteger> integerRoots(BigInteger e1, BigInteger e2, BigInteger e3,
      double bound) {
    List<BigInteger> result = new ArrayList<BigInteger>();
    double c1 = e1.doubleValue();
    double c2 = e2.doubleValue();
    double c3 = e3.doubleValue();
    double low = -bound - 2.0;
    double high = bound + 2.0;
    // critical points of the cubic: 3a^2 + 2*c1*a + c2 == 0
    List<Double> cuts = new ArrayList<Double>();
    cuts.add(low);
    double discriminant = c1 * c1 - 3.0 * c2;
    if (discriminant > 0.0) {
      double root = Math.sqrt(discriminant);
      for (double critical : new double[] {(-c1 - root) / 3.0, (-c1 + root) / 3.0}) {
        if (critical > low && critical < high) {
          cuts.add(critical);
        }
      }
    }
    cuts.add(high);
    Set<BigInteger> candidates = new LinkedHashSet<BigInteger>();
    for (int i = 0; i + 1 < cuts.size(); i++) {
      double left = cuts.get(i);
      double right = cuts.get(i + 1);
      double fl = ((left + c1) * left + c2) * left + c3;
      double fr = ((right + c1) * right + c2) * right + c3;
      if (Math.signum(fl) == Math.signum(fr) && fl != 0.0) {
        // a root near a critical point is tested too
        candidates.add(BigInteger.valueOf(Math.round(left)));
        candidates.add(BigInteger.valueOf(Math.round(right)));
        continue;
      }
      for (int k = 0; k < 200; k++) {
        double middle = (left + right) / 2.0;
        double fm = ((middle + c1) * middle + c2) * middle + c3;
        if (Math.signum(fm) == Math.signum(fl)) {
          left = middle;
          fl = fm;
        } else {
          right = middle;
        }
      }
      candidates.add(BigInteger.valueOf(Math.round(left)));
    }
    for (BigInteger candidate : candidates) {
      for (int delta = -2; delta <= 2; delta++) {
        BigInteger a = candidate.add(BigInteger.valueOf(delta));
        if (a.multiply(a).multiply(a).add(e1.multiply(a).multiply(a)).add(e2.multiply(a)).add(e3)
            .signum() == 0 && !result.contains(a)) {
          result.add(a);
        }
      }
    }
    return result;
  }

  /**
   * For each coordinate <code>j</code> the absolute values of the inverse Vandermonde matrix at the
   * real root (index 0) and at one complex root (index 1).
   */
  private double[][] vandermondeInverseNorms() {
    // coordinates (a,b,c) from the embeddings: solve a + b*z + c*z^2 == s for the three roots
    double r = realRoot[0];
    double[] re = {r, complexRe, complexRe};
    double[] im = {0.0, complexIm, -complexIm};
    // Lagrange: the coordinate j of the interpolating polynomial is sum_i s_i * l_ij
    double[][] result = new double[3][2];
    for (int i = 0; i < 2; i++) {
      // l_i(t) = prod_{k != i} (t - z_k) / (z_i - z_k)
      int k1 = (i + 1) % 3;
      int k2 = (i + 2) % 3;
      // numerator t^2 - (z_k1+z_k2) t + z_k1*z_k2
      double sumRe = re[k1] + re[k2];
      double sumIm = im[k1] + im[k2];
      double prodRe = re[k1] * re[k2] - im[k1] * im[k2];
      double prodIm = re[k1] * im[k2] + im[k1] * re[k2];
      // denominator (z_i - z_k1)(z_i - z_k2)
      double d1Re = re[i] - re[k1];
      double d1Im = im[i] - im[k1];
      double d2Re = re[i] - re[k2];
      double d2Im = im[i] - im[k2];
      double denRe = d1Re * d2Re - d1Im * d2Im;
      double denIm = d1Re * d2Im + d1Im * d2Re;
      double denAbs = Math.hypot(denRe, denIm);
      if (denAbs == 0.0) {
        return null;
      }
      // coefficients of 1, t, t^2: prod, -sum, 1
      result[0][i] = Math.hypot(prodRe, prodIm) / denAbs;
      result[1][i] = Math.hypot(sumRe, sumIm) / denAbs;
      result[2][i] = 1.0 / denAbs;
    }
    return result;
  }

  /** The exponents <code>|n| &lt;= WINDOW</code> whose <code>phi^2</code> coordinate vanishes. */
  private List<Integer> zerosInWindow(BigInteger[] mu, BigInteger[] eta, BigInteger[] etaInverse) {
    List<Integer> zeros = new ArrayList<Integer>();
    BigInteger[] up = mu;
    BigInteger[] down = mu;
    if (mu[2].signum() == 0) {
      zeros.add(0);
    }
    for (int k = 1; k <= WINDOW; k++) {
      up = mul(up, eta);
      down = mul(down, etaInverse);
      if (up[2].signum() == 0) {
        zeros.add(k);
      }
      if (down[2].signum() == 0) {
        zeros.add(-k);
      }
    }
    return zeros;
  }

  /** The number of residue classes which may still hold a zero which isn't found. */
  private static final int MAX_OPEN_CLASSES = 10000;

  /**
   * Whether the zeros in the window are all exponents whose <code>phi^2</code> coordinate vanishes.
   * For each prime, Strassmann's bound tells the residue classes modulo the order of the unit in
   * which all zeros are found; a zero which isn't found lies in an open class of every prime. The
   * zeros are complete if no exponent is in an open class of every prime, by the Chinese remainder
   * theorem.
   */
  private boolean isComplete(BigInteger[] mu, BigInteger[] eta, List<Integer> zeros) {
    // the exponents n == residue (mod modulus) which may hold a zero which isn't found
    List<long[]> open = null;
    for (int p : PRIMES) {
      engine.checkTimeLimit();
      BigInteger prime = BigInteger.valueOf(p);
      int order = order(eta, prime);
      if (order <= 0) {
        continue;
      }
      BigInteger modulus = prime.pow(PRECISION);
      BigInteger lower = prime.pow(PRECISION - 1);
      BigInteger[] etaOrder = powerMod(eta, order, modulus);
      // eta^m == 1 + p*gamma
      BigInteger[] gamma = {etaOrder[0].subtract(BigInteger.ONE).divide(prime).mod(lower),
          etaOrder[1].divide(prime).mod(lower), etaOrder[2].divide(prime).mod(lower)};
      int precision = Math.min(PRECISION - 1, (TERMS + 1) * (p - 2) / (p - 1));
      int maxJ = Math.min(TERMS, (precision * (p - 1) + p - 3) / (p - 2));
      // the weights p^k*TERMS!/k! of the common denominator TERMS!
      BigInteger factorialTerms = factorial(TERMS);
      BigInteger[] weights = new BigInteger[TERMS + 1];
      for (int k = 0; k <= TERMS; k++) {
        weights[k] = prime.pow(k).multiply(factorialTerms.divide(factorial(k)));
      }
      int denominatorValuation = valuation(factorialTerms, prime);
      List<long[]> classes = new ArrayList<long[]>();
      BigInteger[] base = mod(mu, lower);
      BigInteger[] etaModulo = mod(eta, lower);
      for (int r = 0; r < order; r++) {
        int bound = strassmannBound(base, gamma, prime, precision, maxJ, lower, weights,
            denominatorValuation);
        int found = 0;
        for (int zero : zeros) {
          if (Math.floorMod(zero, order) == r) {
            found++;
          }
        }
        if (bound < 0 || bound != found) {
          classes.add(new long[] {r, order});
        }
        base = mulMod(base, etaModulo, lower);
      }
      open = open == null ? classes : intersect(open, classes);
      if (open == null) {
        return false;
      }
      if (open.isEmpty()) {
        return true;
      }
    }
    return false;
  }

  /**
   * The exponents which are in a class of both lists, as classes modulo the least common
   * multiples; <code>null</code> if there are too many of them.
   */
  private static List<long[]> intersect(List<long[]> first, List<long[]> second) {
    List<long[]> result = new ArrayList<long[]>();
    for (long[] a : first) {
      for (long[] b : second) {
        BigInteger m1 = BigInteger.valueOf(a[1]);
        BigInteger m2 = BigInteger.valueOf(b[1]);
        BigInteger g = m1.gcd(m2);
        BigInteger difference = BigInteger.valueOf(b[0] - a[0]);
        if (difference.mod(g).signum() != 0) {
          continue;
        }
        BigInteger lcm = m1.divide(g).multiply(m2);
        if (lcm.bitLength() > 62) {
          return null;
        }
        // a0 + m1*k == b0 (mod m2): k == (difference/g) * (m1/g)^-1 (mod m2/g)
        BigInteger m2g = m2.divide(g);
        BigInteger k = m2g.equals(BigInteger.ONE) ? BigInteger.ZERO
            : difference.divide(g).multiply(m1.divide(g).modInverse(m2g)).mod(m2g);
        BigInteger residue = BigInteger.valueOf(a[0]).add(m1.multiply(k)).mod(lcm);
        result.add(new long[] {residue.longValue(), lcm.longValue()});
        if (result.size() > MAX_OPEN_CLASSES) {
          return null;
        }
      }
    }
    return result;
  }

  /**
   * The number of zeros in the p-adic integers <code>t</code> of the <code>phi^2</code> coordinate
   * of <code>base*(1+p*gamma)^t</code>, by Strassmann's theorem; <code>-1</code> if no coefficient
   * is known with its valuation.
   */
  private int strassmannBound(BigInteger[] base, BigInteger[] gamma, BigInteger prime,
      int precision, int maxJ, BigInteger modulus, BigInteger[] weights,
      int denominatorValuation) {
    // d_k == coordinate of base*gamma^k
    BigInteger[] d = new BigInteger[TERMS + 1];
    BigInteger[] term = base;
    for (int k = 0; k <= TERMS; k++) {
      d[k] = term[2];
      term = mulMod(term, gamma, modulus);
    }
    // b_j == sum_k p^k*s(k,j)*d_k/k!, with the common denominator TERMS!
    BigInteger[][] stirling = STIRLING;
    BigInteger[] weighted = new BigInteger[TERMS + 1];
    for (int k = 0; k <= TERMS; k++) {
      weighted[k] = weights[k].multiply(d[k]);
    }
    int minimum = Integer.MAX_VALUE;
    int index = -1;
    for (int j = 0; j <= maxJ; j++) {
      BigInteger numerator = BigInteger.ZERO;
      for (int k = j; k <= TERMS; k++) {
        if (stirling[k][j].signum() != 0) {
          numerator = numerator.add(stirling[k][j].multiply(weighted[k]));
        }
      }
      if (numerator.signum() == 0) {
        continue;
      }
      int v = valuation(numerator, prime) - denominatorValuation;
      if (v >= precision) {
        // not known exactly
        continue;
      }
      if (v <= minimum) {
        if (v < minimum) {
          minimum = v;
        }
        index = j;
      }
    }
    return index;
  }

  private static final BigInteger[][] STIRLING = stirlingNumbers(TERMS);

  /** The signed Stirling numbers of the first kind <code>s(k,j)</code>. */
  private static BigInteger[][] stirlingNumbers(int max) {
    BigInteger[][] s = new BigInteger[max + 1][max + 1];
    for (BigInteger[] row : s) {
      java.util.Arrays.fill(row, BigInteger.ZERO);
    }
    s[0][0] = BigInteger.ONE;
    for (int k = 0; k < max; k++) {
      for (int j = 0; j <= k + 1; j++) {
        BigInteger value = j > 0 ? s[k][j - 1] : BigInteger.ZERO;
        if (j <= k) {
          value = value.subtract(BigInteger.valueOf(k).multiply(s[k][j]));
        }
        s[k + 1][j] = value;
      }
    }
    return s;
  }

  private static BigInteger factorial(int k) {
    BigInteger result = BigInteger.ONE;
    for (int i = 2; i <= k; i++) {
      result = result.multiply(BigInteger.valueOf(i));
    }
    return result;
  }

  private static int valuation(BigInteger value, BigInteger prime) {
    int v = 0;
    BigInteger[] qr = value.divideAndRemainder(prime);
    while (qr[1].signum() == 0) {
      v++;
      value = qr[0];
      qr = value.divideAndRemainder(prime);
    }
    return v;
  }

  /** The order of the unit modulo the prime, or <code>-1</code> if it is too large. */
  private int order(BigInteger[] eta, BigInteger prime) {
    BigInteger[] power = mod(eta, prime);
    for (int k = 1; k <= MAX_ORDER; k++) {
      if (power[0].equals(BigInteger.ONE.mod(prime)) && power[1].signum() == 0
          && power[2].signum() == 0) {
        return k;
      }
      power = mulMod(power, eta, prime);
    }
    return -1;
  }

  private BigInteger[] mul(BigInteger[] u, BigInteger[] v) {
    return multiply(u, v, null, g0, g1, g2);
  }

  private BigInteger[] mulMod(BigInteger[] u, BigInteger[] v, BigInteger modulus) {
    return multiply(u, v, modulus, g0, g1, g2);
  }

  private static BigInteger[] multiply(BigInteger[] u, BigInteger[] v, BigInteger modulus,
      BigInteger g0, BigInteger g1, BigInteger g2) {
    BigInteger[] c = new BigInteger[5];
    java.util.Arrays.fill(c, BigInteger.ZERO);
    for (int i = 0; i < 3; i++) {
      for (int j = 0; j < 3; j++) {
        c[i + j] = c[i + j].add(u[i].multiply(v[j]));
      }
    }
    // phi^4 == phi*phi^3 and phi^3 == -(g2*phi^2+g1*phi+g0)
    for (int k = 4; k >= 3; k--) {
      BigInteger top = c[k];
      c[k] = BigInteger.ZERO;
      c[k - 3] = c[k - 3].subtract(top.multiply(g0));
      c[k - 2] = c[k - 2].subtract(top.multiply(g1));
      c[k - 1] = c[k - 1].subtract(top.multiply(g2));
    }
    BigInteger[] result = {c[0], c[1], c[2]};
    return modulus == null ? result : mod(result, modulus);
  }

  private static BigInteger[] mod(BigInteger[] u, BigInteger modulus) {
    return new BigInteger[] {u[0].mod(modulus), u[1].mod(modulus), u[2].mod(modulus)};
  }

  private BigInteger[] power(BigInteger[] u, int exponent) {
    BigInteger[] result = {BigInteger.ONE, BigInteger.ZERO, BigInteger.ZERO};
    for (int i = 0; i < exponent; i++) {
      result = mul(result, u);
    }
    return result;
  }

  private BigInteger[] powerMod(BigInteger[] u, int exponent, BigInteger modulus) {
    BigInteger[] result = {BigInteger.ONE, BigInteger.ZERO, BigInteger.ZERO};
    BigInteger[] base = mod(u, modulus);
    int e = exponent;
    while (e > 0) {
      if ((e & 1) == 1) {
        result = mulMod(result, base, modulus);
      }
      base = mulMod(base, base, modulus);
      e >>= 1;
    }
    return result;
  }

  /** The columns <code>u, u*phi, u*phi^2</code> of the multiplication by <code>u</code>. */
  private BigInteger[][] multiplicationMatrix(BigInteger[] u) {
    BigInteger[] phi = {BigInteger.ZERO, BigInteger.ONE, BigInteger.ZERO};
    BigInteger[] column1 = mul(u, phi);
    BigInteger[] column2 = mul(column1, phi);
    return new BigInteger[][] {u, column1, column2};
  }

  private BigInteger norm(BigInteger[] u) {
    BigInteger[][] m = multiplicationMatrix(u);
    // m[col][row]
    return m[0][0].multiply(m[1][1].multiply(m[2][2]).subtract(m[2][1].multiply(m[1][2])))
        .subtract(m[1][0].multiply(m[0][1].multiply(m[2][2]).subtract(m[2][1].multiply(m[0][2]))))
        .add(m[2][0].multiply(m[0][1].multiply(m[1][2]).subtract(m[1][1].multiply(m[0][2]))));
  }

  /** The inverse of a unit of norm +-1. */
  private BigInteger[] inverseUnit(BigInteger[] u) {
    BigInteger det = norm(u);
    BigInteger[] adjoint = adjoint(u);
    return new BigInteger[] {adjoint[0].multiply(det), adjoint[1].multiply(det),
        adjoint[2].multiply(det)};
  }

  /** The real embedding. */
  private double real(BigInteger[] u) {
    double r = realRoot[0];
    return u[0].doubleValue() + u[1].doubleValue() * r + u[2].doubleValue() * r * r;
  }
}
