package org.matheclipse.core.integrate;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Integrate a function of <code>x</code> and of one <code>r = Root(p(#, x)&amp;, k)</code> whose
 * polynomial <code>p</code> is linear in <code>x</code>.
 *
 * <p>
 * Then <code>x = q(r)</code> with a rational function <code>q</code>, and
 *
 * <pre>
 * Integrate(f(x, r), x) == Integrate(f(q(t), t)*q'(t), t) /. t->r
 * </pre>
 *
 * Example: <code>Integrate(Root(#^3+2*#-x&amp;, 1), x)</code> is the integral
 * <code>t^2+3/4*t^4</code> of <code>t*(2+3*t^2)</code> at the root.
 */
public class RootParametrization {

  private RootParametrization() {}

  /** The first <code>Root(p, k)</code> in <code>expr</code> which depends on <code>x</code>. */
  private static @AllowNIL IAST findRoot(IExpr expr, IExpr x) {
    final IAST[] root = {F.NIL};
    expr.isFree(e -> {
      if (e.isAST(S.Root) && e.argSize() >= 2 && e.first().isFunction() && !e.isFree(x, true)) {
        root[0] = (IAST) e;
        return true;
      }
      return false;
    }, true);
    return root[0];
  }

  /**
   * The antiderivative of <code>integrand</code>.
   *
   * @return {@link F#NIL} if the integrand has no such root or the integral in the root isn't found
   */
  public static @AllowNIL IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_ROOT_PARAMETRIZATION) {
      return F.NIL;
    }
    final IAST root = findRoot(integrand, x);
    if (root.isNIL()) {
      return F.NIL;
    }
    try {
      final ISymbol t = F.Dummy("t");
      final IExpr p = engine.evaluate(F.Expand(F.unaryAST1(root.arg1(), t)));
      final IExpr inT = substitute(integrand, root, p, x, t, engine);
      if (inT.isNIL()) {
        return F.NIL;
      }
      IExpr integral = engine.evaluate(F.Integrate(inT, t));
      if (!integral.isFree(S.Integrate, true)) {
        return F.NIL;
      }
      if (integral.isPolynomial(t)) {
        // of a lower degree than the root
        final IExpr reduced = engine.evaluate(F.PolynomialRemainder(integral, p, t));
        if (reduced.isPolynomial(t)) {
          integral = reduced;
        }
      }
      final IExpr result = engine.evaluate(F.subst(integral, t, root));
      if (result.isPlus()) {
        // a constant of the integration
        return ((IAST) result).removeIf(term -> term.isFree(x, true)).oneIdentity0();
      }
      return result;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * The function <code>f(q(t), t)*q'(t)</code> whose integral in <code>t</code> is the one of
   * <code>integrand</code> in <code>x</code>.
   *
   * @param p the polynomial <code>p(t, x)</code> of the <code>root</code>
   * @return {@link F#NIL} if <code>p</code> isn't linear in <code>x</code>, if it has a factor free
   *         of <code>x</code>, whose roots <code>q</code> doesn't describe, or if there is another
   *         root in the integrand
   */
  private static @AllowNIL IExpr substitute(IExpr integrand, IAST root, IExpr p, IExpr x,
      ISymbol t, EvalEngine engine) {
    final IExpr inRoot = F.subst(integrand, root, t);
    final IExpr px = engine.evaluate(F.D(p, x));
    if (!findRoot(inRoot, x).isNIL() || px.isZero() || !px.isFree(x) || !p.isPolynomial(t)
        || !engine.evaluate(F.PolynomialGCD(p, px)).isFree(t)) {
      return F.NIL;
    }
    final IExpr q = engine.evaluate(F.Together(F.Subtract(x, F.Divide(p, px))));
    if (!q.isFree(x)) {
      return F.NIL;
    }
    return engine.evaluate(F.Together(F.Times(F.subst(inRoot, x, q), F.D(q, t))));
  }

  /** Whether <code>expr</code> has a <code>Root</code> object which depends on <code>x</code>. */
  public static boolean hasRoot(IExpr expr, IExpr x) {
    return findRoot(expr, x).isPresent();
  }

  /**
   * The integral of <code>integrand</code> from <code>lower</code> to <code>upper</code>, as the
   * integral in <code>t</code> between the values of the root at these bounds. The root is a
   * continuous and, because of <code>x = q(r)</code>, a monotonic function between them, so
   * <code>t</code> runs through this interval once, and a pole of the integrand is a pole in it.
   *
   * @return {@link F#NIL} if the root may jump between the bounds or the integral in <code>t</code>
   *         isn't found or diverges
   */
  public static @AllowNIL IExpr definite(IExpr integrand, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_ROOT_PARAMETRIZATION) {
      return F.NIL;
    }
    final IAST root = findRoot(integrand, x);
    if (root.isNIL()) {
      return F.NIL;
    }
    try {
      if (!findRoot(F.subst(integrand, root, F.C0), x).isNIL()) {
        return integrand.isPlus() ? definiteOfTerms((IAST) integrand, x, lower, upper, engine)
            : F.NIL;
      }
      if (!isContinuous(root, x, lower, upper, engine)) {
        return F.NIL;
      }
      final ISymbol t = F.Dummy("t");
      final IExpr p = engine.evaluate(F.Expand(F.unaryAST1(root.arg1(), t)));
      final IExpr inT = substitute(integrand, root, p, x, t, engine);
      if (inT.isNIL()) {
        return F.NIL;
      }
      final IExpr from = engine.evaluate(F.subst(root, x, lower));
      final IExpr to = engine.evaluate(F.subst(root, x, upper));
      final boolean descending = from.evalfNaN() > to.evalfNaN();
      final IExpr integral = engine.evalQuiet(
          F.Integrate(inT, descending ? F.list(t, to, from) : F.list(t, from, to)));
      if (!integral.isFree(S.Integrate, true) || !integral.isFree(t)) {
        return F.NIL;
      }
      return descending ? engine.evaluate(F.Negate(integral)) : integral;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /** The sum of the integrals of the terms, which have different roots. */
  private static @AllowNIL IExpr definiteOfTerms(IAST sum, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    final IASTAppendable result = F.PlusAlloc(sum.argSize());
    for (IExpr term : sum) {
      final IExpr integral = engine.evalQuiet(F.Integrate(term, F.list(x, lower, upper)));
      if (!integral.isFree(S.Integrate, true)) {
        return F.NIL;
      }
      result.append(integral);
    }
    return engine.evaluate(result);
  }

  /**
   * Whether the <code>root</code>, a <code>Root(p(#, x)&amp;, k)</code>, is continuous between the
   * bounds of <code>x</code>. The <code>k</code>-th root is continuous if it is real and the discriminant and
   * the leading coefficient of <code>p</code> have no zero between them: the number of the real
   * roots, which come first, is constant.
   */
  private static boolean isContinuous(IAST root, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (root.argSize() < 2 || !root.arg1().isFunction()) {
      return false;
    }
    final int k = root.arg2().toIntDefault();
    final IExpr from = engine.evalQuiet(F.Min(lower, upper));
    final IExpr to = engine.evalQuiet(F.Max(lower, upper));
    if (k <= 0 || !from.isRealResult() || !to.isRealResult()) {
      return false;
    }
    final ISymbol t = F.Dummy("t");
    final IExpr p = engine.evaluate(F.Expand(F.unaryAST1(root.arg1(), t)));
    if (!p.isPolynomial(F.list(t, x))) {
      return false;
    }
    final IExpr degree = engine.evaluate(F.Exponent(p, t));
    final IExpr critical = engine.evalQuiet(F.Expand(
        F.Times(F.Coefficient(p, t, degree), degree.isOne() ? F.C1 : F.Discriminant(p, t))));
    final IExpr zeros = critical.isFree(x) ? (critical.isZero() ? F.C1 : F.C0)
        : engine.evalQuiet(F.binaryAST2(S.CountRoots, critical, F.list(x, from, to)));
    if (!zeros.isZero()) {
      return false;
    }
    final IExpr middle = engine.evalQuiet(F.Rationalize(F.N(F.Times(F.C1D2, F.Plus(from, to))), F.C0));
    final IExpr real = engine.evalQuiet(F.binaryAST2(S.CountRoots, F.subst(p, x, middle), t));
    return real.isInteger() && ((IReal) real).isGE(F.ZZ(k));
  }
}
