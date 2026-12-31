package org.matheclipse.core.integrate;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Improper integrals of a function of <code>Log(x)</code> times powers of <code>x</code>, such as
 * <code>Integrate(Log(x)^k/x^2, {x,1,Infinity})</code>, by a substitution which removes the
 * logarithm:
 *
 * <pre>
 * x == a*E^t    over {x, a, Infinity} with a &gt; 0, t from 0 to Infinity
 * x == b*E^(-t) over {x, 0, b} with b &gt; 0,        t from 0 to Infinity
 * x == E^t      over {x, 0, Infinity},            t from -Infinity to Infinity
 * </pre>
 *
 * The integrand becomes <code>E^(-s*t)</code> times a function of <code>t</code>. On these ranges
 * <code>x</code> is positive, so that <code>Log(c*x^q) == Log(c)+q*Log(x)</code> for a positive
 * <code>c</code> and a real <code>q</code>, and <code>x^p == E^(p*Log(x))</code> for every complex
 * <code>p</code>.
 */
public final class LogarithmicSubstitution {

  /** The time for the integral of the function of <code>t</code>. */
  private static final long INTEGRAL_MILLIS = 6000L;

  private final IExpr x;
  /** <code>1</code> or <code>-1</code>, the sign of <code>t</code> in the exponent. */
  private final IExpr sign;
  /** The number <code>x0</code> of <code>x == x0*E^(sign*t)</code>. */
  private final IExpr anchor;
  /** <code>false</code> if <code>t</code> runs over the whole line */
  private final boolean halfLine;
  private final EvalEngine engine;

  private LogarithmicSubstitution(IExpr x, IExpr anchor, IExpr sign, boolean halfLine,
      EvalEngine engine) {
    this.x = x;
    this.anchor = anchor;
    this.sign = sign;
    this.halfLine = halfLine;
    this.engine = engine;
  }

  /**
   * Whether a logarithm of a function of <code>x</code> has a symbolic exponent, as in
   * <code>x^a*Log(x)^k</code>. The search for an antiderivative takes long then.
   */
  public static boolean hasSymbolicPower(IExpr f, IExpr x) {
    return f.has(e -> e.isPower() && !e.exponent().isNumber() && e.exponent().isFree(x)
        && !e.base().isFree(t -> t.isLog() && !t.isFree(x), true), true);
  }

  /**
   * The integral of <code>f</code> over <code>{x, lower, upper}</code>.
   *
   * @return {@link F#NIL} if the integral has another form or the new integral isn't found
   */
  public static @AllowNIL IExpr integrate(IExpr f, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!x.isSymbol() || !lower.isFree(x) || !upper.isFree(x)
        || f.isFree(e -> e.isLog() && !e.isFree(x), true)) {
      return F.NIL;
    }
    final LogarithmicSubstitution substitution;
    if (upper.isInfinity()) {
      if (lower.isZero()) {
        substitution = new LogarithmicSubstitution(x, F.C1, F.C1, false, engine);
      } else if (isPositive(lower, engine)) {
        substitution = new LogarithmicSubstitution(x, lower, F.C1, true, engine);
      } else {
        return F.NIL;
      }
    } else if (lower.isZero() && isPositive(upper, engine)) {
      substitution = new LogarithmicSubstitution(x, upper, F.CN1, true, engine);
    } else {
      return F.NIL;
    }
    return substitution.integrate(f);
  }

  /**
   * The condition under which an oscillating or hyperbolic factor with a symbolic frequency grows
   * slower at <code>Infinity</code> than the rest of the integrand decays:
   * <code>Abs(Im(b)) &lt; 2</code> for <code>Cos(b*x)*E^(-2*x)</code> and for
   * <code>Cos(b*Log(x))/x^3</code>, and <code>Abs(Re(b)) &lt; 2</code> for <code>Cosh</code>.
   *
   * @return <code>True</code> if the integrand has another form
   */
  public static IExpr growthCondition(IExpr f, IExpr x, EvalEngine engine) {
    final boolean logarithmic = !f.isFree(e -> e.isLog() && e.first().equals(x), true);
    final IExpr scale = logarithmic ? F.Log(x) : x;
    final IExpr t = F.Dummy("t$");
    // dx is E^t*dt
    IExpr rate = logarithmic ? F.C1 : F.C0;
    final IASTAppendable width = F.PlusAlloc(2);
    boolean isSymbolic = false;
    for (IExpr factor : f.isTimes() ? (IAST) f : F.Times(f)) {
      if (factor.isFree(x) || factor.equals(scale)
          || factor.isPower() && factor.base().equals(scale) && factor.exponent().isReal()) {
        continue;
      }
      if (logarithmic && (factor.equals(x)
          || factor.isPower() && factor.base().equals(x) && factor.exponent().isReal())) {
        rate = rate.plus(factor.equals(x) ? F.C1 : factor.exponent());
        continue;
      }
      final IExpr n = factor.isPower() && factor.exponent().isInteger() ? factor.exponent() : F.C1;
      final IExpr g = n.isOne() ? factor : factor.base();
      final boolean isExponential = g.isExp();
      final boolean isCircular = g.isSin() || g.isCos();
      if (!n.isPositive()
          || !(isExponential || isCircular || g.isAST(S.Sinh, 2) || g.isAST(S.Cosh, 2))) {
        return S.True;
      }
      final IExpr argument = F.subst(isExponential ? g.exponent() : g.first(), scale, t);
      final IExpr[] linear = argument.isFree(x) ? argument.linear(t) : null;
      if (linear == null) {
        return S.True;
      }
      if (isExponential) {
        if (!linear[1].isReal()) {
          return S.True;
        }
        rate = rate.plus(linear[1].times(n));
      } else {
        isSymbolic |= !linear[1].isNumericFunction(true);
        width.append(
            F.Times(n, F.Abs(isCircular ? F.Im(linear[1]) : F.Re(linear[1]))));
      }
    }
    if (!isSymbolic || !rate.isNegative()) {
      return S.True;
    }
    IExpr growth = engine.evaluate(width);
    IExpr bound = rate.negate();
    if (growth.isTimes() && growth.first().isReal() && growth.first().isPositive()) {
      bound = bound.divide(growth.first());
      growth = engine.evaluate(((IAST) growth).rest());
    }
    return engine.evaluate(F.Refine(F.Less(growth, bound)));
  }

  private static boolean isPositive(IExpr e, EvalEngine engine) {
    return e.isPositiveResult()
        || !e.isNumber() && !e.isNegativeResult() && engine.evalTrue(F.Greater(e, F.C0));
  }

  private @AllowNIL IExpr integrate(IExpr f) {
    // the exponential of a term is collected in one factor, so a sum is transformed term by term
    final IAST terms = f.isPlus() ? (IAST) f : F.Plus(f);
    final IASTAppendable sum = F.PlusAlloc(terms.argSize());
    for (IExpr term : terms) {
      final IExpr transformed = transformTerm(term);
      if (transformed.isNIL()) {
        return F.NIL;
      }
      sum.append(transformed);
    }
    final IExpr integrand = engine.evalQuiet(sum.oneIdentity0());
    if (!integrand.isSpecialsFree()) {
      return F.NIL;
    }
    final IExpr value = IntegrateTimeBudget.runWithin(
        () -> engine.evalQuiet(
            F.Integrate(integrand, F.List(x, halfLine ? F.C0 : F.CNInfinity, F.CInfinity))),
        MachineProfile.millis(INTEGRAL_MILLIS));
    return value.isPresent() && value.isFree(S.Integrate, true) && value.isFree(x)
        && value.isSpecialsFree() ? value : F.NIL;
  }

  /**
   * <code>term*dx/dt</code> as a function of <code>t</code>, which is written with the symbol
   * <code>x</code>: <code>c*x0^(p+1)*E^(sign*(p+1)*t)*g(t)</code> for <code>c*x^p*g(Log(x))</code>.
   */
  private @AllowNIL IExpr transformTerm(IExpr term) {
    final IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
    final IASTAppendable product = F.TimesAlloc(factors.argSize() + 2);
    final IASTAppendable exponent = F.PlusAlloc(factors.argSize() + 1);
    exponent.append(F.C1);
    for (IExpr factor : factors) {
      if (factor.isFree(x)) {
        product.append(factor);
      } else if (factor.equals(x)) {
        exponent.append(F.C1);
      } else if (factor.isPower() && factor.base().equals(x) && factor.exponent().isFree(x)) {
        exponent.append(factor.exponent());
      } else {
        final IExpr g = transformFunction(factor);
        if (g.isNIL()) {
          return F.NIL;
        }
        product.append(g);
      }
    }
    final IExpr p = engine.evaluate(F.Expand(exponent));
    product.append(F.Power(anchor, p));
    product.append(F.Exp(F.Times(engine.evaluate(F.Times(sign, p)), x)));
    return product;
  }

  /** A function in which <code>x</code> occurs in logarithms only, as a function of <code>t</code>. */
  private @AllowNIL IExpr transformFunction(IExpr g) {
    if (g.isFree(x)) {
      return g;
    }
    if (g.isLog()) {
      final IExpr logarithm = logarithm(g.first());
      if (logarithm.isPresent()) {
        return logarithm;
      }
    }
    if (!g.isAST() || g.isAST(S.Integrate) || !g.head().isFree(x)) {
      return F.NIL;
    }
    final IAST ast = (IAST) g;
    final IASTAppendable result = ast.copyAppendable();
    for (int i = 1; i < ast.size(); i++) {
      final IExpr arg = transformFunction(ast.get(i));
      if (arg.isNIL()) {
        return F.NIL;
      }
      result.set(i, arg);
    }
    if (halfLine) {
      // on t > 0 the negative factor of (-c*t)^r and Log(-c*t) is taken out
      if (result.isPower()) {
        final IExpr base = engine.evaluate(result.base());
        final IExpr c = negativeSlope(base);
        if (c.isPresent()) {
          return F.Times(F.Power(F.CN1, result.exponent()), F.Power(c, result.exponent()),
              F.Power(x, result.exponent()));
        }
      } else if (result.isLog()) {
        final IExpr argument = engine.evaluate(result.first());
        final IExpr c = negativeSlope(argument);
        if (c.isPresent()) {
          return F.Plus(F.Log(c), F.Times(F.CI, S.Pi), F.Log(x));
        }
        final IExpr positive = engine.evaluate(F.Divide(argument, x));
        if (positive.isFree(x) && isPositive(positive, engine)) {
          return F.Plus(F.Log(positive), F.Log(x));
        }
      }
    }
    return result;
  }

  /** <code>c</code> for <code>-c*t</code> with <code>c &gt; 0</code>. */
  private @AllowNIL IExpr negativeSlope(IExpr e) {
    final IExpr c = engine.evaluate(F.Divide(F.Negate(e), x));
    return c.isFree(x) && isPositive(c, engine) ? c : F.NIL;
  }

  /** <code>Log(c*x^q)</code> as <code>Log(c*x0^q)+q*sign*t</code>. */
  private @AllowNIL IExpr logarithm(IExpr argument) {
    IExpr q = F.C0;
    final IASTAppendable c = F.TimesAlloc(3);
    for (IExpr factor : argument.isTimes() ? (IAST) argument : F.Times(argument)) {
      if (factor.isFree(x)) {
        if (!isPositive(factor, engine)) {
          return F.NIL;
        }
        c.append(factor);
      } else if (factor.equals(x)) {
        q = q.plus(F.C1);
      } else if (factor.isPower() && factor.base().equals(x) && factor.exponent().isReal()) {
        q = q.plus(factor.exponent());
      } else {
        return F.NIL;
      }
    }
    c.append(F.Power(anchor, q));
    return F.Plus(F.Log(c), F.Times(q, sign, x));
  }
}
