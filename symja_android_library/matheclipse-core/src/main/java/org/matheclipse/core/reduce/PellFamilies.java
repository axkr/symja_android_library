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
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The integer solutions of a generalized Pell equation <code>x^2 - D*y^2 == N</code> with a
 * positive non square <code>D</code> and <code>N != 0</code>, as infinite families.
 *
 * <p>
 * With the fundamental solution <code>u+v*Sqrt(D)</code> of <code>x^2-D*y^2==1</code> every
 * solution is <code>x+y*Sqrt(D) == s*(x0+y0*Sqrt(D))*(u+v*Sqrt(D))^k</code> for a sign
 * <code>s</code>, an integer <code>k</code> and one of finitely many classes
 * <code>x0+y0*Sqrt(D)</code>, which are found below the bounds of Nagell. So
 * <code>x == s/2*(a*e^k+a'*e'^k)</code> and <code>y == s/(2*Sqrt(D))*(a*e^k-a'*e'^k)</code> with the
 * conjugates <code>a'</code> and <code>e'</code>.
 *
 * <p>
 * Conditions <code>x rel c</code> and <code>y rel c</code> with rational <code>c</code> are decided
 * by the exact values of the family: <code>x</code> and <code>y</code> change their sign at most
 * once in <code>k</code> and grow in absolute value beyond that, so the conditions hold for the
 * values of <code>k</code> of a scanned window and on the tails where their limit holds. Members in
 * the window are written as points, the tails as families with a bound on <code>C(1)</code>.
 * Without conditions a class gives the two families <code>k == C(1)</code> and
 * <code>k == -C(1)</code> with <code>C(1) &gt;= 0</code>.
 */
public final class PellFamilies {

  /** The number of steps of the continued fraction of <code>Sqrt(D)</code>. */
  private static final int MAX_PERIOD = 2000;

  /** The number of values of <code>y</code> tested for a class below the bound of Nagell. */
  private static final long MAX_CLASS_SEARCH = 200000L;

  /** The number of values of <code>k</code> tested for the conditions of a family. */
  private static final int MAX_SCAN = 200;

  private final EvalEngine engine;
  private final IExpr x;
  private final IExpr y;
  private final BigInteger d;
  private final BigInteger n;
  private final BigInteger u;
  private final BigInteger v;
  /** The conditions on the variables, which are all <code>variable rel rational</code>. */
  private final List<IAST> conditions;
  /** The variables in the order of the input. */
  private final IAST vars;

  private PellFamilies(IExpr x, IExpr y, BigInteger d, BigInteger n, BigInteger[] unit,
      List<IAST> conditions, IAST vars, EvalEngine engine) {
    this.engine = engine;
    this.vars = vars;
    this.x = x;
    this.y = y;
    this.d = d;
    this.n = n;
    this.u = unit[0];
    this.v = unit[1];
    this.conditions = conditions;
  }

  /**
   * Reduce a quadratic equation <code>a*x^2+c*y^2+f == 0</code> of the shape of a generalized Pell
   * equation, with conditions <code>variable rel rational</code>, over the integers.
   *
   * @param formula the equation, or a conjunction of the equation and the conditions
   * @param vars the two variables
   * @return the solutions, <code>False</code>, or {@link F#NIL} if the formula has another shape
   */
  @AllowNIL
  public static IExpr reduce(IExpr formula, IAST vars, EvalEngine engine) {
    if (!vars.isList2()) {
      return F.NIL;
    }
    IExpr x = vars.arg1();
    IExpr y = vars.arg2();
    IExpr equation = F.NIL;
    List<IAST> conditions = new ArrayList<IAST>();
    IAST parts = formula.isAnd() ? (IAST) formula : F.And(formula);
    for (IExpr part : parts) {
      if (part.isEqual()) {
        if (equation.isPresent()) {
          return F.NIL;
        }
        equation = part;
      } else if (!addConditions(part, x, y, conditions)) {
        return F.NIL;
      }
    }
    if (equation.isNIL()) {
      return F.NIL;
    }
    IExpr polynomial =
        engine.evaluate(F.Expand(F.Subtract(equation.first(), equation.second())));
    BigInteger[] c = QuadraticDiophantine.coefficients(polynomial, x, y, engine);
    if (c == null || c[3].signum() != 0 || c[4].signum() != 0 || c[5].signum() == 0) {
      return F.NIL;
    }
    if (c[1].signum() != 0) {
      // conditions on x would be conditions on a combination of the new variables
      return conditions.isEmpty() ? reduceWithCrossTerm(c, x, y, vars, engine) : F.NIL;
    }
    // a*x^2 + c*y^2 == -f
    BigInteger a = c[0];
    BigInteger b = c[2];
    BigInteger rhs = c[5].negate();
    boolean swapped = false;
    if (a.signum() < 0 && b.signum() > 0) {
      BigInteger t = a;
      a = b;
      b = t;
      swapped = true;
    }
    if (a.signum() <= 0 || b.signum() >= 0) {
      return F.NIL;
    }
    BigInteger[] dqr = b.negate().divideAndRemainder(a);
    if (dqr[1].signum() != 0) {
      return F.NIL;
    }
    BigInteger[] nqr = rhs.divideAndRemainder(a);
    if (nqr[1].signum() != 0) {
      // a divides the left hand side
      return S.False;
    }
    BigInteger dValue = dqr[0];
    BigInteger root = dValue.sqrt();
    if (root.multiply(root).equals(dValue)) {
      // a product of two linear forms: finitely many solutions
      return F.NIL;
    }
    BigInteger[] unit = fundamentalUnit(dValue);
    if (unit == null) {
      return F.NIL;
    }
    PellFamilies pell = new PellFamilies(swapped ? y : x, swapped ? x : y, dValue, nqr[0], unit,
        conditions, vars, engine);
    try {
      return pell.solve();
    } catch (ArithmeticException undecided) {
      return F.NIL;
    }
  }

  /** The number of powers of the unit which are tested for their period modulo <code>2*a</code>. */
  private static final int MAX_UNIT_PERIOD = 10000;

  /**
   * <code>a*x^2+b*x*y+c*y^2+f == 0</code> with <code>b != 0</code>: with <code>u == 2*a*x+b*y</code>
   * it is the Pell equation <code>u^2-D*y^2 == -4*a*f</code> with <code>D == b^2-4*a*c</code>, and
   * <code>x</code> is an integer if <code>u-b*y</code> is a multiple of <code>2*a</code>. That
   * congruence repeats with the period <code>P</code> of the powers of the unit modulo
   * <code>2*a</code>, so each family of <code>(u, y)</code> gives families with the powers
   * <code>P*C(1)+r</code>.
   */
  @AllowNIL
  private static IExpr reduceWithCrossTerm(BigInteger[] c, IExpr x, IExpr y, IAST vars,
      EvalEngine engine) {
    BigInteger a = c[0];
    BigInteger b = c[1];
    BigInteger cy = c[2];
    IExpr first = x;
    IExpr second = y;
    if (a.signum() == 0) {
      if (cy.signum() == 0) {
        // b*x*y == -f has finitely many solutions
        return F.NIL;
      }
      a = c[2];
      cy = c[0];
      first = y;
      second = x;
    }
    BigInteger dValue = b.multiply(b).subtract(BigInteger.valueOf(4).multiply(a).multiply(cy));
    if (dValue.signum() <= 0) {
      return F.NIL;
    }
    BigInteger root = dValue.sqrt();
    if (root.multiply(root).equals(dValue)) {
      return F.NIL;
    }
    BigInteger[] unit = fundamentalUnit(dValue);
    if (unit == null) {
      return F.NIL;
    }
    BigInteger m = BigInteger.valueOf(-4).multiply(a).multiply(c[5]);
    PellFamilies pell = new PellFamilies(F.Dummy("u"), second, dValue, m, unit,
        new ArrayList<IAST>(), vars, engine);
    try {
      return pell.solveWithCrossTerm(first, second, a, b);
    } catch (ArithmeticException undecided) {
      return F.NIL;
    }
  }

  @AllowNIL
  private IExpr solveWithCrossTerm(IExpr first, IExpr second, BigInteger a, BigInteger b) {
    List<BigInteger[]> classes = classes();
    if (classes == null) {
      return F.NIL;
    }
    BigInteger modulus = a.abs().shiftLeft(1);
    int period = unitPeriod(modulus);
    if (period <= 0) {
      return F.NIL;
    }
    BigInteger[] power = member(new BigInteger[] {BigInteger.ONE, BigInteger.ZERO}, period);
    IASTAppendable or = F.OrAlloc(4 * classes.size());
    for (BigInteger[] alpha : classes) {
      for (int s = 1; s >= -1; s -= 2) {
        BigInteger[] signed = new BigInteger[] {alpha[0].multiply(BigInteger.valueOf(s)),
            alpha[1].multiply(BigInteger.valueOf(s))};
        for (int r = 0; r < period; r++) {
          engine.checkTimeLimit();
          BigInteger[] start = member(signed, r);
          if (start[0].subtract(b.multiply(start[1])).mod(modulus).signum() != 0) {
            continue;
          }
          // the powers P*C(1)+r for C(1) >= 0 and for C(1) <= 0
          for (BigInteger unitPart : new BigInteger[] {power[1], power[1].negate()}) {
            IExpr[] values = closedForm(start, power[0], unitPart);
            IExpr firstValue = engine.evaluate(F.Times(F.Power(F.ZZ(a.shiftLeft(1)), F.CN1),
                F.Subtract(values[0], F.Times(F.ZZ(b), values[1]))));
            IExpr secondValue = values[1];
            IASTAppendable and = F.AndAlloc(4);
            and.append(F.Element(F.C(1), S.Integers));
            and.append(F.GreaterEqual(F.C(1), F.C0));
            if (vars.arg1().equals(first)) {
              and.append(F.Equal(first, firstValue));
              and.append(F.Equal(second, secondValue));
            } else {
              and.append(F.Equal(second, secondValue));
              and.append(F.Equal(first, firstValue));
            }
            or.append(and);
          }
        }
      }
    }
    if (or.argSize() == 0) {
      return S.False;
    }
    return engine.evaluate(or.oneIdentity1());
  }

  /**
   * The least <code>P&gt;0</code> with <code>e^P == 1</code> modulo <code>m</code> for the unit
   * <code>e</code>, or <code>-1</code> if it is too large.
   */
  private int unitPeriod(BigInteger m) {
    BigInteger p = BigInteger.ONE.mod(m);
    BigInteger q = BigInteger.ZERO;
    for (int k = 1; k <= MAX_UNIT_PERIOD; k++) {
      engine.checkTimeLimit();
      BigInteger next = u.multiply(p).add(d.multiply(v).multiply(q)).mod(m);
      q = v.multiply(p).add(u.multiply(q)).mod(m);
      p = next;
      if (p.equals(BigInteger.ONE.mod(m)) && q.signum() == 0) {
        return k;
      }
    }
    return -1;
  }

  /**
   * <code>{x, y}</code> of <code>x+y*Sqrt(D) == alpha*e^C(1)</code> for the unit
   * <code>e == eu+ev*Sqrt(D)</code>.
   */
  private IExpr[] closedForm(BigInteger[] alpha, BigInteger eu, BigInteger ev) {
    IExpr sqrtD = F.Sqrt(F.ZZ(d));
    IExpr a = F.Plus(F.ZZ(alpha[0]), F.Times(F.ZZ(alpha[1]), sqrtD));
    IExpr aConjugate = F.Subtract(F.ZZ(alpha[0]), F.Times(F.ZZ(alpha[1]), sqrtD));
    IExpr e = F.Plus(F.ZZ(eu), F.Times(F.ZZ(ev), sqrtD));
    IExpr eConjugate = F.Subtract(F.ZZ(eu), F.Times(F.ZZ(ev), sqrtD));
    IExpr k = F.C(1);
    IExpr firstTerm = F.Times(a, F.Power(e, k));
    IExpr secondTerm = F.Times(aConjugate, F.Power(eConjugate, k));
    return new IExpr[] {engine.evaluate(F.Times(F.C1D2, F.Plus(firstTerm, secondTerm))),
        engine.evaluate(F.Times(F.Power(F.Times(F.C2, sqrtD), F.CN1),
            F.Subtract(firstTerm, secondTerm)))};
  }

  /** Collect <code>variable rel rational</code>; <code>false</code> for another condition. */
  private static boolean addConditions(IExpr part, IExpr x, IExpr y, List<IAST> conditions) {
    if (!part.isFunctionID(org.matheclipse.core.expression.ID.Less,
        org.matheclipse.core.expression.ID.LessEqual, org.matheclipse.core.expression.ID.Greater,
        org.matheclipse.core.expression.ID.GreaterEqual)) {
      return false;
    }
    IAST chain = (IAST) part;
    for (int i = 1; i < chain.argSize(); i++) {
      IAST link = F.binaryAST2(chain.head(), chain.get(i), chain.get(i + 1));
      boolean variableFirst = link.arg1().equals(x) || link.arg1().equals(y);
      boolean variableSecond = link.arg2().equals(x) || link.arg2().equals(y);
      if (variableFirst == variableSecond
          || !(variableFirst ? link.arg2() : link.arg1()).isRational()) {
        return false;
      }
      conditions.add(link);
    }
    return true;
  }

  /** The smallest positive solution of <code>u^2-D*v^2==1</code>, by the continued fraction. */
  private static BigInteger[] fundamentalUnit(BigInteger dValue) {
    BigInteger a0 = dValue.sqrt();
    BigInteger m = BigInteger.ZERO;
    BigInteger q = BigInteger.ONE;
    BigInteger a = a0;
    BigInteger p1 = BigInteger.ONE;
    BigInteger p = a0;
    BigInteger r1 = BigInteger.ZERO;
    BigInteger r = BigInteger.ONE;
    for (int i = 0; i < MAX_PERIOD; i++) {
      if (p.multiply(p).subtract(dValue.multiply(r).multiply(r)).equals(BigInteger.ONE)) {
        return new BigInteger[] {p, r};
      }
      m = q.multiply(a).subtract(m);
      q = dValue.subtract(m.multiply(m)).divide(q);
      a = a0.add(m).divide(q);
      BigInteger pNext = a.multiply(p).add(p1);
      BigInteger rNext = a.multiply(r).add(r1);
      p1 = p;
      p = pNext;
      r1 = r;
      r = rNext;
    }
    return null;
  }

  @AllowNIL
  private IExpr solve() {
    List<BigInteger[]> classes = classes();
    if (classes == null) {
      return F.NIL;
    }
    if (classes.isEmpty()) {
      return S.False;
    }
    Set<IExpr> points = new LinkedHashSet<IExpr>();
    List<IExpr> families = new ArrayList<IExpr>();
    for (BigInteger[] alpha : classes) {
      for (int s = 1; s >= -1; s -= 2) {
        BigInteger[] signed = new BigInteger[] {alpha[0].multiply(BigInteger.valueOf(s)),
            alpha[1].multiply(BigInteger.valueOf(s))};
        if (!addFamily(signed, points, families)) {
          return F.NIL;
        }
      }
    }
    IASTAppendable or = F.OrAlloc(points.size() + families.size());
    List<IExpr> sorted = new ArrayList<IExpr>(points);
    sorted.sort((left, right) -> {
      int first = numericOrder(left.first().second(), right.first().second());
      return first != 0 ? first : numericOrder(left.second().second(), right.second().second());
    });
    or.appendAll(sorted);
    or.appendAll(families);
    if (or.argSize() == 0) {
      return S.False;
    }
    return engine.evaluate(or.oneIdentity1());
  }

  /**
   * The classes of the solutions: one fundamental solution <code>(x0, y0)</code> of each, below
   * the bounds of Nagell; <code>null</code> if the search is too large.
   */
  private List<BigInteger[]> classes() {
    BigInteger lower;
    BigInteger upper;
    double uValue = u.doubleValue();
    double vValue = v.doubleValue();
    double nAbs = Math.abs(n.doubleValue());
    if (n.signum() > 0) {
      lower = BigInteger.ZERO;
      upper = BigInteger.valueOf((long) Math.floor(vValue * Math.sqrt(nAbs / (2.0 * (uValue + 1.0)))) + 1);
    } else {
      lower = BigInteger.valueOf((long) Math.floor(Math.sqrt(nAbs / d.doubleValue())));
      upper = BigInteger.valueOf((long) Math.floor(vValue * Math.sqrt(nAbs / (2.0 * (uValue - 1.0)))) + 1);
    }
    if (Double.isInfinite(uValue)
        || upper.subtract(lower).compareTo(BigInteger.valueOf(MAX_CLASS_SEARCH)) > 0) {
      return classesByContinuedFractions();
    }
    List<BigInteger[]> result = new ArrayList<BigInteger[]>();
    for (BigInteger y0 = lower; y0.compareTo(upper) <= 0; y0 = y0.add(BigInteger.ONE)) {
      engine.checkTimeLimit();
      BigInteger square = n.add(d.multiply(y0).multiply(y0));
      if (square.signum() < 0) {
        continue;
      }
      BigInteger x0 = square.sqrt();
      if (!x0.multiply(x0).equals(square)) {
        continue;
      }
      addClass(result, new BigInteger[] {x0, y0});
      if (x0.signum() != 0) {
        addClass(result, new BigInteger[] {x0.negate(), y0});
      }
    }
    return result;
  }

  /**
   * The classes of the solutions by the continued fractions of <code>(z+Sqrt(D))/Abs(m)</code>
   * (the algorithm of Lagrange, Matthews and Mollin): a solution with the common divisor
   * <code>f</code> of <code>x</code> and <code>y</code> is <code>f</code> times a solution for
   * <code>m == N/f^2</code>, which belongs to a <code>z</code> with <code>z^2 == D</code> modulo
   * <code>Abs(m)</code>. The search depends on <code>N</code> and the length of the periods, and not
   * on the size of the solutions.
   *
   * @return <code>null</code> if <code>N</code> is too large or a period is too long
   */
  private List<BigInteger[]> classesByContinuedFractions() {
    if (n.abs().compareTo(BigInteger.valueOf(MAX_CLASS_SEARCH)) > 0) {
      return null;
    }
    final BigInteger[] negativeUnit = negativeUnit();
    List<BigInteger[]> result = new ArrayList<BigInteger[]>();
    final long size = n.abs().longValue();
    for (long f = 1; f * f <= size; f++) {
      if (size % (f * f) != 0) {
        continue;
      }
      final long modulus = size / (f * f);
      final long dModulus = d.mod(BigInteger.valueOf(modulus)).longValue();
      for (long z = -((modulus - 1) / 2); z <= modulus / 2; z++) {
        engine.checkTimeLimit();
        if (Math.floorMod(z * z - dModulus, modulus) != 0) {
          continue;
        }
        BigInteger[] found = smallestRepresentation(z, modulus, negativeUnit);
        if (found == null) {
          return null;
        }
        if (found.length == 2) {
          final BigInteger factor = BigInteger.valueOf(f);
          addClass(result,
              reduced(new BigInteger[] {found[0].multiply(factor), found[1].multiply(factor)}));
        }
      }
    }
    return result;
  }

  /**
   * A solution of <code>x^2-D*y^2 == m</code> with <code>Abs(m) == modulus</code> and the sign of
   * <code>N</code> from the first convergent of <code>(z+Sqrt(D))/modulus</code> whose norm is
   * <code>m</code> or <code>-m</code>.
   *
   * @return an empty array if there is none, <code>null</code> if the period is too long
   */
  private BigInteger[] smallestRepresentation(long z, long modulus, BigInteger[] negativeUnit) {
    final BigInteger m = BigInteger.valueOf(n.signum() * modulus);
    final BigInteger root = d.sqrt();
    BigInteger p = BigInteger.valueOf(z);
    BigInteger q = BigInteger.valueOf(modulus);
    // the numbers G and B with G^2-D*B^2 == (-1)^i*Q(i)*Q(0)
    BigInteger g1 = p.negate();
    BigInteger g = q;
    BigInteger b1 = BigInteger.ONE;
    BigInteger b = BigInteger.ZERO;
    final Set<List<BigInteger>> seen = new java.util.HashSet<List<BigInteger>>();
    for (int i = 0; i < 2 * MAX_PERIOD; i++) {
      if (!seen.add(List.of(p, q))) {
        return new BigInteger[0];
      }
      // the integer part of (p+Sqrt(D))/q
      final BigInteger a =
          floorDivide(q.signum() > 0 ? p.add(root) : p.add(root).add(BigInteger.ONE), q);
      final BigInteger gNext = a.multiply(g).add(g1);
      final BigInteger bNext = a.multiply(b).add(b1);
      g1 = g;
      g = gNext;
      b1 = b;
      b = bNext;
      p = a.multiply(q).subtract(p);
      q = d.subtract(p.multiply(p)).divide(q);
      if (q.abs().equals(BigInteger.ONE)) {
        final BigInteger norm = g.multiply(g).subtract(d.multiply(b).multiply(b));
        if (norm.equals(m)) {
          return new BigInteger[] {g, b};
        }
        if (norm.equals(m.negate()) && negativeUnit != null) {
          return new BigInteger[] {
              g.multiply(negativeUnit[0]).add(d.multiply(b).multiply(negativeUnit[1])),
              g.multiply(negativeUnit[1]).add(b.multiply(negativeUnit[0]))};
        }
      }
    }
    return null;
  }

  private static BigInteger floorDivide(BigInteger a, BigInteger b) {
    final BigInteger[] qr = a.divideAndRemainder(b);
    return qr[1].signum() != 0 && qr[1].signum() != b.signum() ? qr[0].subtract(BigInteger.ONE)
        : qr[0];
  }

  /**
   * The smallest positive solution of <code>u^2-D*v^2 == -1</code>, whose square is the fundamental
   * unit <code>u+v*Sqrt(D)</code>, or <code>null</code> if there is none.
   */
  private BigInteger[] negativeUnit() {
    // u == 2*s^2+1 and v == 2*s*t for s^2-D*t^2 == -1
    final BigInteger[] square = u.subtract(BigInteger.ONE).divideAndRemainder(BigInteger.TWO);
    if (square[1].signum() != 0) {
      return null;
    }
    final BigInteger s = square[0].sqrt();
    if (s.signum() == 0 || !s.multiply(s).equals(square[0])) {
      return null;
    }
    final BigInteger t = v.divide(s.shiftLeft(1));
    return s.multiply(s).subtract(d.multiply(t).multiply(t)).equals(BigInteger.ONE.negate())
        ? new BigInteger[] {s, t}
        : null;
  }

  /** The member of a class with the smallest <code>Abs(y)</code>. */
  private BigInteger[] reduced(BigInteger[] alpha) {
    for (int step : new int[] {1, -1}) {
      BigInteger[] next = member(alpha, step);
      while (next[1].abs().compareTo(alpha[1].abs()) < 0) {
        alpha = next;
        next = member(alpha, step);
      }
    }
    return alpha;
  }

  /** Add a fundamental solution unless one of the same class is there already. */
  private void addClass(List<BigInteger[]> classes, BigInteger[] alpha) {
    for (BigInteger[] other : classes) {
      // equivalent if alpha * conjugate(other) / N is an integer of Z[Sqrt(D)], up to the sign
      BigInteger re = alpha[0].multiply(other[0]).subtract(d.multiply(alpha[1]).multiply(other[1]));
      BigInteger im = alpha[1].multiply(other[0]).subtract(alpha[0].multiply(other[1]));
      if (re.mod(n.abs()).signum() == 0 && im.mod(n.abs()).signum() == 0) {
        return;
      }
    }
    classes.add(alpha);
  }

  /** <code>(x, y)</code> times the unit to the power <code>k</code>. */
  private BigInteger[] member(BigInteger[] alpha, int k) {
    BigInteger xk = alpha[0];
    BigInteger yk = alpha[1];
    if (k >= 0) {
      for (int i = 0; i < k; i++) {
        BigInteger next = u.multiply(xk).add(d.multiply(v).multiply(yk));
        yk = v.multiply(xk).add(u.multiply(yk));
        xk = next;
      }
    } else {
      for (int i = 0; i < -k; i++) {
        BigInteger next = u.multiply(xk).subtract(d.multiply(v).multiply(yk));
        yk = u.multiply(yk).subtract(v.multiply(xk));
        xk = next;
      }
    }
    return new BigInteger[] {xk, yk};
  }

  private static int numericOrder(IExpr left, IExpr right) {
    return ((org.matheclipse.core.interfaces.IInteger) left)
        .compareTo((org.matheclipse.core.interfaces.IInteger) right);
  }

  /** The two equations in the variable order of the input. */
  private IAST inOrder(IExpr xValue, IExpr yValue) {
    IExpr xEquation = F.Equal(x, xValue);
    IExpr yEquation = F.Equal(y, yValue);
    return vars.arg1().equals(x) ? F.And(xEquation, yEquation) : F.And(yEquation, xEquation);
  }

  /** The point of the member in the original variables. */
  private IExpr point(BigInteger[] member) {
    return inOrder(F.ZZ(member[0]), F.ZZ(member[1]));
  }

  private boolean holds(BigInteger[] member) {
    for (IAST condition : conditions) {
      if (!holds(condition, member)) {
        return false;
      }
    }
    return true;
  }

  private boolean holds(IAST condition, BigInteger[] member) {
    IExpr value = engine.evaluate(
        F.subst(condition, F.List(F.Rule(x, F.ZZ(member[0])), F.Rule(y, F.ZZ(member[1])))));
    if (!value.isTrue() && !value.isFalse()) {
      throw new ArithmeticException();
    }
    return value.isTrue();
  }

  /** Whether every condition at the member has the value of its own limit. */
  private boolean atLimit(BigInteger[] member, boolean[] limits) {
    for (int i = 0; i < conditions.size(); i++) {
      if (holds(conditions.get(i), member) != limits[i]) {
        return false;
      }
    }
    return true;
  }

  /** The limits of the single conditions in the direction. */
  private boolean[] limits(BigInteger[] alpha, int direction) {
    boolean[] result = new boolean[conditions.size()];
    for (int i = 0; i < conditions.size(); i++) {
      result[i] = holdsInLimit(alpha, direction, conditions.get(i));
    }
    return result;
  }

  /**
   * The limit of the conditions for <code>k</code> to infinity (direction 1) or minus infinity
   * (direction -1): the members grow beyond every bound with the signs of the limit.
   */
  private boolean holdsInLimit(BigInteger[] alpha, int direction, IAST only) {
    // the sign of x and y in the limit: x+y*Sqrt(D) dominates for k -> Infinity, its conjugate
    // for k -> -Infinity. For x^2 > D*y^2 both have the sign of x, else those of y and -y
    final int main = n.signum() > 0 ? alpha[0].signum() : alpha[1].signum();
    final int conjugate = n.signum() > 0 ? main : -main;
    int xSign = direction > 0 ? main : conjugate;
    int ySign = direction > 0 ? main : -conjugate;
    for (IAST condition : new IAST[] {only}) {
      boolean variableFirst = condition.arg1().equals(x) || condition.arg1().equals(y);
      IExpr variable = variableFirst ? condition.arg1() : condition.arg2();
      int sign = variable.equals(x) ? xSign : ySign;
      // variable -> sign*Infinity
      boolean greater = condition.isAST(S.Greater) || condition.isAST(S.GreaterEqual);
      if (!variableFirst) {
        greater = !greater;
      }
      if ((sign > 0) != greater) {
        return false;
      }
    }
    return true;
  }

  /**
   * Add the members of one family which satisfy the conditions: points in the scanned window, and
   * the tails as families.
   */
  private boolean addFamily(BigInteger[] alpha, Set<IExpr> points, List<IExpr> families) {
    double logUnit = Math.log(u.doubleValue() + v.doubleValue() * Math.sqrt(d.doubleValue()));
    // x+y*Sqrt(D) and x-y*Sqrt(D): the smaller one, whose terms cancel, is N divided by the other
    final double larger = Math.abs(alpha[0].doubleValue())
        + Math.abs(alpha[1].doubleValue()) * Math.sqrt(d.doubleValue());
    final double smaller = Math.abs(n.doubleValue()) / larger;
    final boolean sameSign = alpha[0].signum() * alpha[1].signum() >= 0;
    final double main = sameSign ? larger : smaller;
    final double conjugate = sameSign ? smaller : larger;
    // where the two terms are equal, x or y may change its sign
    double crossing = Math.log(conjugate / main) / (2.0 * logUnit);
    if (Double.isNaN(crossing) || Double.isInfinite(crossing)) {
      crossing = 0.0;
    }
    int window = (int) Math.ceil(Math.abs(crossing)) + 2;
    if (window > MAX_SCAN) {
      return false;
    }
    if (conditions.isEmpty()) {
      addBothDirections(alpha, families);
      return true;
    }
    boolean[] upperLimits = limits(alpha, 1);
    boolean[] lowerLimits = limits(alpha, -1);
    boolean upperTail = allTrue(upperLimits);
    boolean lowerTail = allTrue(lowerLimits);
    // the window, extended until every condition has its limit: beyond the crossing each of x
    // and y is monotone, so a condition changes its value at most once there
    int high = window;
    while (high < MAX_SCAN && !atLimit(member(alpha, high + 1), upperLimits)) {
      engine.checkTimeLimit();
      high++;
    }
    int low = -window;
    while (low > -MAX_SCAN && !atLimit(member(alpha, low - 1), lowerLimits)) {
      engine.checkTimeLimit();
      low--;
    }
    if (high >= MAX_SCAN || low <= -MAX_SCAN) {
      return false;
    }
    // a tail reaches down to the first member of its run of solutions
    int upperStart = high + 1;
    if (upperTail) {
      while (upperStart - 1 >= low && holds(member(alpha, upperStart - 1))) {
        upperStart--;
      }
    }
    int lowerStart = low - 1;
    if (lowerTail) {
      while (lowerStart + 1 <= high && lowerStart + 1 < upperStart
          && holds(member(alpha, lowerStart + 1))) {
        lowerStart++;
      }
    }
    if (upperTail && lowerTail && lowerStart + 1 >= upperStart) {
      // every member
      addBothDirections(alpha, families);
      return true;
    }
    for (int k = lowerTail ? lowerStart + 1 : low; k < (upperTail ? upperStart : high + 1); k++) {
      engine.checkTimeLimit();
      BigInteger[] member = member(alpha, k);
      if (holds(member)) {
        points.add(point(member));
      }
    }
    if (upperTail) {
      families.add(family(alpha, upperStart, 1));
    }
    if (lowerTail) {
      families.add(family(alpha, lowerStart, -1));
    }
    return true;
  }

  /**
   * Every member <code>alpha*e^k</code>: the powers <code>k &gt;= 0</code> and <code>k &lt;= 0</code>
   * as two families with <code>C(1) &gt;= 0</code>, which share the member <code>alpha</code>.
   */
  private void addBothDirections(BigInteger[] alpha, List<IExpr> families) {
    families.add(family(alpha, 0, 1));
    families.add(family(alpha, 0, -1));
  }

  private static boolean allTrue(boolean[] values) {
    for (boolean value : values) {
      if (!value) {
        return false;
      }
    }
    return true;
  }

  /**
   * The family <code>x+y*Sqrt(D) == alpha*e^k</code> for <code>k == C(1)</code>, or for
   * <code>k == -C(1)</code> in the direction -1; bounded by <code>k &gt;= from</code> in the
   * direction of the tail.
   */
  private IExpr family(BigInteger[] alpha, int from, int direction) {
    // e^(-C(1)) == e'^C(1)
    IExpr[] values = closedForm(alpha, u, direction < 0 ? v.negate() : v);
    IExpr xValue = values[0];
    IExpr yValue = values[1];
    IExpr k = F.C(1);
    IASTAppendable and = F.AndAlloc(4);
    and.append(F.Element(k, S.Integers));
    and.append(F.GreaterEqual(k, F.ZZ(direction > 0 ? from : -from)));
    and.appendArgs(inOrder(xValue, yValue));
    return and;
  }
}
