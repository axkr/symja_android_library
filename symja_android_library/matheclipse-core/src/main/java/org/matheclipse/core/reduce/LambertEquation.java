package org.matheclipse.core.reduce;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The real roots of a sum of a power of the variable and an exponential or a logarithm of it,
 * which the real branches <code>W0</code> and <code>W-1</code> of {@link S#ProductLog} give:
 *
 * <ul>
 * <li><code>a*b^(p*x+q)+c*x+d == 0</code>, like <code>2^x+x == 5</code>
 * <li><code>a*b^(p*x+q)+c*x^n == 0</code>, like <code>2^x == x^2</code>
 * <li><code>a*Log(r*x)+c*x^n+d == 0</code> with <code>r&gt;0</code>, like
 * <code>x^2+Log(x) == 3</code>
 * <li><code>a*x^k*b^(p*x+q)+c*x^m == 0</code>, like <code>x^2*E^x == 2</code>
 * <li><code>a*x^k*Log(r*x)+c*x^m+d*x^k == 0</code> with <code>r&gt;0</code>, like
 * <code>Log(x)/x == 1/5</code>
 * </ul>
 *
 * The parameters are real numbers.
 */
public final class LambertEquation {

  private final EvalEngine engine;
  private final IExpr x;

  /** <code>a*exponential+c*x^n+d</code> or <code>a*Log(r*x)+c*x^n+d</code> */
  private IExpr a = F.C0;
  private IExpr c = F.C0;
  private IExpr d = F.C0;
  private IExpr n = F.NIL;
  /** <code>exponential</code> is <code>E^(slope*x+offset)</code> */
  private IExpr slope = F.NIL;
  private IExpr offset = F.NIL;
  private IExpr r = F.NIL;

  private LambertEquation(IExpr x, EvalEngine engine) {
    this.x = x;
    this.engine = engine;
  }

  /**
   * All real roots of <code>f</code>, in ascending order.
   *
   * @return {@link F#NIL} if <code>f</code> isn't of one of these forms or the sign of a value
   *         isn't decided
   */
  public static @AllowNIL IAST realRoots(IExpr f, IExpr x, EvalEngine engine) {
    final IExpr logarithm = F.Log(x);
    if (!f.isFree(logarithm, true)) {
      final ISymbol u = F.Dummy("u");
      final IExpr g = F.subst(f, logarithm, u);
      if (g.isFree(x, true) && !g.isFree(t -> t.isLog() && !t.isFree(u, true), true)) {
        // an equation in Log(x): Log(3/Log(x)) == 2*Log(x)
        final IAST logarithms = realRoots(g, u, engine);
        return logarithms.isPresent() ? logarithms.map(t -> engine.evaluate(F.Exp(t)), 1) : F.NIL;
      }
    }
    final LambertEquation equation = new LambertEquation(x, engine);
    final IExpr expanded = engine.evaluate(F.Expand(f));
    if (!expanded.isPlus()) {
      return F.NIL;
    }
    final IExpr power = powerFactor((IAST) expanded, x);
    if (power.isNIL()) {
      return F.NIL;
    }
    final IExpr sum = power.isZero() ? expanded
        : engine.evaluate(F.Expand(F.Times(F.Power(x, F.Negate(power)), expanded)));
    if (!sum.isPlus() || !((IAST) sum).forAll(equation::addTerm) || equation.a.isZero()
        || equation.c.isZero()) {
      return F.NIL;
    }
    if (equation.r.isNIL() && !power.isZero() && !equation.d.isZero()) {
      return F.NIL;
    }
    final List<IExpr> roots = equation.roots();
    if (roots == null) {
      return F.NIL;
    }
    if (equation.r.isNIL() && power.isPositiveResult()
        && F.Plus(equation.n, power).eval(engine).isPositiveResult()) {
      // both terms have a power of x as factor
      roots.add(F.C0);
    }
    final List<IExpr> sorted = new ArrayList<IExpr>();
    for (IExpr root : roots) {
      final double value = engine.evalQuiet(F.N(root)).evalfNaN();
      if (Double.isNaN(value)) {
        return F.NIL;
      }
      if (value < 0.0 && !power.isInteger()) {
        // the factor x^(1/2) isn't real
        continue;
      }
      if (Math.abs(value) < 1.0e6 && Math.abs(value - Math.rint(value)) < 1.0e-9) {
        // ProductLog(-1, -Log(2)/2) is -2*Log(2)
        final IExpr integer = F.ZZ((long) Math.rint(value));
        if (engine.evalQuiet(F.subst(expanded, x, integer)).isZero()) {
          root = integer;
        }
      }
      int i = 0;
      while (i < sorted.size() && engine.evalQuiet(F.N(sorted.get(i))).evalfNaN() < value) {
        i++;
      }
      sorted.add(i, root);
    }
    return F.ListAlloc(sorted);
  }

  /**
   * The exponent <code>k</code> of the factor <code>x^k</code> of the term with the exponential or
   * the logarithm.
   *
   * @return {@link F#NIL} if there isn't exactly one such term or <code>k</code> is no rational
   *         number
   */
  private static @AllowNIL IExpr powerFactor(IAST sum, IExpr x) {
    IExpr power = F.NIL;
    for (IExpr term : sum) {
      IExpr exponent = F.C0;
      boolean transcendental = false;
      for (IExpr factor : term.isTimes() ? (IAST) term : F.List(term)) {
        if (factor.equals(x)) {
          exponent = F.C1;
        } else if (factor.isPower() && factor.base().equals(x)) {
          exponent = factor.exponent();
        } else if (!factor.isFree(x, true)) {
          transcendental = true;
        }
      }
      if (transcendental) {
        if (power.isPresent() || !exponent.isRational()) {
          return F.NIL;
        }
        power = exponent;
      }
    }
    return power;
  }

  /** Sort a term into the parameters, <code>false</code> if it doesn't fit. */
  private boolean addTerm(IExpr term) {
    if (term.isFree(x, true)) {
      d = engine.evaluate(F.Plus(d, term));
      return isRealNumber(d);
    }
    IExpr factor = F.C1;
    IExpr rest = term;
    if (term.isTimes()) {
      final IASTAppendable numbers = F.TimesAlloc(term.argSize());
      final IASTAppendable others = F.TimesAlloc(term.argSize());
      ((IAST) term).forEach(t -> (t.isFree(x, true) ? numbers : others).append(t));
      factor = engine.evaluate(numbers.oneIdentity1());
      rest = others.oneIdentity1();
    }
    if (!isRealNumber(factor)) {
      return false;
    }
    if (rest.equals(x) || (rest.isPower() && rest.base().equals(x))) {
      final IExpr exponent = rest.equals(x) ? F.C1 : rest.exponent();
      if (n.isPresent() || !exponent.isRational()) {
        return false;
      }
      n = exponent;
      c = factor;
      return true;
    }
    if (!a.isZero()) {
      return false;
    }
    if (rest.isPower() && rest.base().isFree(x, true) && isRealNumber(rest.base())
        && rest.base().isPositiveResult()) {
      final IExpr logarithm = engine.evaluate(F.Log(rest.base()));
      final IExpr p = engine.evaluate(F.D(rest.exponent(), x));
      if (!isRealNumber(p) || p.isZero()) {
        return false;
      }
      slope = engine.evaluate(F.Times(p, logarithm));
      offset = engine.evaluate(F.Times(F.subst(rest.exponent(), x, F.C0), logarithm));
      a = factor;
      return isRealNumber(offset);
    }
    if (rest.isLog()) {
      r = engine.evaluate(F.Divide(rest.first(), x));
      a = factor;
      if (!r.isFree(x, true)) {
        // Log(r/x) == -Log(x/r), which is real for x>0 as r>0
        r = engine.evaluate(F.Power(F.Times(rest.first(), x), F.CN1));
        a = engine.evaluate(F.Negate(factor));
      }
      return isRealNumber(r) && r.isPositiveResult();
    }
    return false;
  }

  private static boolean isRealNumber(IExpr value) {
    return value.isNumericFunction(true) && value.isRealResult()
        && value.isFree(t -> t.isInexactNumber(), false);
  }

  private List<IExpr> roots() {
    if (n.isNIL()) {
      return null;
    }
    if (r.isPresent()) {
      // r*x == E^u: c*r^(-n)*E^(n*u)+a*u+d == 0
      final List<IExpr> values =
          linear(engine.evaluate(F.Times(c, F.Power(r, F.Negate(n)))), n, a, d);
      if (values == null) {
        return null;
      }
      final List<IExpr> result = new ArrayList<IExpr>();
      for (IExpr u : values) {
        result.add(engine.evaluate(F.Divide(F.Exp(u), r)));
      }
      return result;
    }
    final IExpr amplitude = engine.evaluate(F.Times(a, F.Exp(offset)));
    if (n.isOne()) {
      return linear(amplitude, slope, c, d);
    }
    if (!d.isZero()) {
      return null;
    }
    // x^n == s*E^(slope*x) with s == -amplitude/c
    final IExpr s = engine.evaluate(F.Divide(F.Negate(amplitude), c));
    // a root of a negative x isn't real: x^(1/2) has a value for x>0 only
    final boolean integer = n.isInteger();
    final boolean even = integer && ((IInteger) n).isEven();
    if (!s.isPositiveResult() && !s.isNegativeResult()) {
      return null;
    }
    final List<IExpr> result = new ArrayList<IExpr>();
    if ((even || !integer) && s.isNegativeResult()) {
      return result;
    }
    final boolean positive = s.isPositiveResult();
    final IExpr root =
        F.Power(positive ? s : F.Negate(s), F.Power(n, F.CN1));
    for (int sign = -1; sign <= 1; sign += 2) {
      if (integer ? !even && positive != (sign > 0) : sign < 0) {
        continue;
      }
      // x*E^(-slope*x/n) == sign*root
      final IExpr k = engine.evaluate(F.Divide(F.Negate(slope), n));
      final List<IExpr> values = productLogs(engine.evaluate(F.Times(k, F.ZZ(sign), root)));
      if (values == null) {
        return null;
      }
      for (IExpr t : values) {
        result.add(engine.evaluate(F.Expand(F.Divide(t, k))));
      }
    }
    return result;
  }

  /** The real roots <code>u</code> of <code>A*E^(L*u)+C*u+D</code>. */
  private List<IExpr> linear(IExpr A, IExpr L, IExpr C, IExpr D) {
    // t == -L*(u+D/C) solves t*E^t == A*L/C*E^(-L*D/C)
    final IExpr shift = engine.evaluate(F.Divide(D, C));
    final IExpr z = engine.evaluate(
        F.Times(A, L, F.Power(C, F.CN1), F.Exp(F.Expand(F.Times(F.CN1, L, shift)))));
    final List<IExpr> values = productLogs(z);
    if (values == null) {
      return null;
    }
    final List<IExpr> result = new ArrayList<IExpr>();
    for (IExpr t : values) {
      result.add(engine.evaluate(F.Expand(F.Subtract(F.Divide(F.Negate(t), L), shift))));
    }
    return result;
  }

  /** The real solutions <code>t</code> of <code>t*E^t == z</code>. */
  private List<IExpr> productLogs(IExpr z) {
    final List<IExpr> result = new ArrayList<IExpr>();
    if (z.isNonNegativeResult()) {
      result.add(engine.evaluate(F.ProductLog(z)));
      return result;
    }
    if (!z.isNegativeResult()) {
      return null;
    }
    final IExpr minimum = F.Negate(F.Exp(F.CN1));
    if (engine.evaluate(F.Subtract(z, minimum)).isZero()) {
      result.add(F.CN1);
      return result;
    }
    if (engine.evalTrue(F.Less(z, minimum))) {
      return result;
    }
    if (!engine.evalTrue(F.Greater(z, minimum))) {
      return null;
    }
    result.add(engine.evaluate(F.ProductLog(z)));
    result.add(engine.evaluate(F.binaryAST2(S.ProductLog, F.CN1, z)));
    return result;
  }
}
