package org.matheclipse.core.integrate;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;

/**
 * Integrate an algebraic function of the real roots <code>Surd(u, n)</code> of radicands
 * <code>u</code> in <code>x</code>.
 *
 * <p>
 * <code>y = Surd(u, n)</code> and the principal radical <code>u^(1/n)</code> are the same element
 * of the function field: both satisfy <code>y^n == u</code> and <code>y' == u'*y/(n*u)</code>, and
 * the integration algorithms use nothing else about the root. The integrand is integrated with each
 * <code>Surd(u, n)</code> written as <code>u^(1/n)</code>, and every power <code>u^(m/n)</code> of
 * the antiderivative is written back as <code>Surd(u, n)^m</code>. The answer is returned only if
 * no radical of a radicand is left and its derivative is the integrand at sample points, where
 * <code>u</code> is negative too - there the real root and the principal radical differ.
 *
 * <p>
 * Example: <code>Integrate(1/Surd(1+x^3, 3), x)</code> is
 * <code>ArcTan((1+(2*x)/Surd(1+x^3,3))/Sqrt(3))/Sqrt(3)-Log(-x+Surd(1+x^3,3))/2</code>.
 */
public class SurdRadical {

  /** Sample points of the diff-back check, on both sides of the zeros of most radicands. */
  private static final double[] SAMPLE_POINTS = {-2.37, -1.61, -0.73, 0.29, 0.83, 1.47, 2.71};

  /** The fewest sample points with a numerical value which have to agree. */
  private static final int MIN_AGREEING_POINTS = 3;

  /** A radical <code>Surd(u, n)</code> of the integrand and its principal counterpart. */
  private static final class Root {
    final IExpr surd;
    final IExpr radicand;
    final int index;

    Root(IExpr surd, IExpr radicand, int index) {
      this.surd = surd;
      this.radicand = radicand;
      this.index = index;
    }
  }

  private SurdRadical() {}

  /**
   * The antiderivative of <code>integrand</code>, which has a <code>Surd(u, n)</code> with a
   * radicand <code>u</code> in <code>x</code>.
   *
   * @return {@link F#NIL} if the integrand has no such root, if the integral of its radical form
   *         isn't found, or if the answer can't be written in the real roots again
   */
  public static @AllowNIL IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_SURD_RADICAL) {
      return F.NIL;
    }
    final List<Root> roots = new ArrayList<Root>();
    // a walk which collects the roots: the predicate is never true
    integrand.isFree(e -> {
      if (e.isAST(S.Surd, 3) && !e.first().isFree(x) && e.second().isInteger()) {
        int n = e.second().toIntDefault();
        if (n >= 2 && roots.stream().noneMatch(r -> r.surd.equals(e))) {
          roots.add(new Root(e, e.first(), n));
        }
      }
      return false;
    }, true);
    if (roots.isEmpty()) {
      return F.NIL;
    }
    try {
      IExpr radicalForm = integrand.replaceAll(e -> {
        for (Root root : roots) {
          if (e.equals(root.surd)) {
            return F.Power(root.radicand, F.QQ(1, root.index));
          }
        }
        return F.NIL;
      }).orElse(integrand);
      IExpr antiderivative = engine.evaluate(F.Integrate(engine.evaluate(radicalForm), x));
      if (!antiderivative.isFree(S.Integrate, true)) {
        return F.NIL;
      }
      IExpr inRealRoots = antiderivative.replaceAll(e -> realRootPower(e, roots, engine))
          .orElse(antiderivative);
      if (hasRadicalOfRadicand(inRealRoots, roots, engine)) {
        inRealRoots = timesRootRatio(integrand, antiderivative, roots, engine);
        if (inRealRoots.isNIL()) {
          return F.NIL;
        }
      }
      inRealRoots = engine.evaluate(inRealRoots);
      return isAntiderivative(inRealRoots, integrand, x, engine) ? inRealRoots : F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * For an integrand <code>g*Surd(u,n)^m</code> with <code>g</code> free of the root: the
   * antiderivative <code>G</code> of <code>g*u^(m/n)</code> times
   * <code>(Surd(u,n)/u^(1/n))^m</code>, which is constant where <code>u</code> doesn't change its
   * sign. <code>Integrate(Sin(x)*Surd(x,3), x)</code> has no form in the real root alone.
   *
   * @return {@link F#NIL} if the integrand is no such product
   */
  private static @AllowNIL IExpr timesRootRatio(IExpr integrand, IExpr antiderivative,
      List<Root> roots, EvalEngine engine) {
    if (roots.size() != 1) {
      return F.NIL;
    }
    final Root root = roots.get(0);
    int m = 0;
    for (IExpr factor : integrand.isTimes() ? (IAST) integrand
        : F.List(integrand)) {
      if (factor.equals(root.surd)) {
        m += 1;
      } else if (factor.isPower() && factor.base().equals(root.surd)
          && factor.exponent().isInteger()) {
        m += factor.exponent().toIntDefault();
      } else if (!factor.isFree(S.Surd, true)) {
        return F.NIL;
      }
    }
    if (m == 0) {
      return F.NIL;
    }
    IExpr ratio = F.Times(root.surd, F.Power(root.radicand, F.QQ(-1, root.index)));
    return F.Times(antiderivative, F.Power(ratio, F.ZZ(m)));
  }

  /**
   * <code>Surd(u, n)^m</code> for the power <code>u^(m/n)</code> of a radicand <code>u</code>.
   */
  private static @AllowNIL IExpr realRootPower(IExpr e, List<Root> roots, EvalEngine engine) {
    if (!e.isPower() || !e.exponent().isRational() || e.exponent().isInteger()) {
      return F.NIL;
    }
    final IRational exponent = (IRational) e.exponent();
    for (Root root : roots) {
      IExpr times = exponent.multiply(F.ZZ(root.index));
      if (times.isInteger() && isSameRadicand(e.base(), root.radicand, engine)) {
        return times.isOne() ? root.surd : F.Power(root.surd, times);
      }
    }
    return F.NIL;
  }

  private static boolean isSameRadicand(IExpr base, IExpr radicand, EvalEngine engine) {
    if (base.equals(radicand)) {
      return true;
    }
    return engine.evalQuiet(F.Expand(F.Subtract(base, radicand))).isZero();
  }

  /** Whether a radical of a radicand is left, which isn't a real root. */
  private static boolean hasRadicalOfRadicand(IExpr expr, List<Root> roots, EvalEngine engine) {
    return !expr.isFree(e -> {
      if (!e.isPower() || !e.exponent().isRational() || e.exponent().isInteger()) {
        return false;
      }
      for (Root root : roots) {
        if (!e.base().isFree(v -> v.isSymbol(), true)
            && !engine.evalQuiet(F.PolynomialGCD(e.base(), root.radicand)).isNumber()) {
          return true;
        }
      }
      return false;
    }, true);
  }

  /**
   * Whether the derivative of <code>antiderivative</code> is <code>integrand</code> at every sample
   * point where both have a numerical value, and there are enough of those.
   */
  private static boolean isAntiderivative(IExpr antiderivative, IExpr integrand, IExpr x,
      EvalEngine engine) {
    IExpr derivative = engine.evalQuiet(F.D(antiderivative, x));
    int agreeing = 0;
    for (double point : SAMPLE_POINTS) {
      IExpr expected = engine.evalQuiet(F.N(F.subst(integrand, x, F.num(point))));
      IExpr actual = engine.evalQuiet(F.N(F.subst(derivative, x, F.num(point))));
      if (!expected.isNumber() || !actual.isNumber()) {
        continue;
      }
      double size = ((INumber) expected).complexNumValue().dabs();
      double difference =
          ((INumber) actual).subtract((INumber) expected).complexNumValue().dabs();
      if (!Double.isFinite(size) || !Double.isFinite(difference)) {
        continue;
      }
      if (difference > 1.0e-8 * Math.max(1.0, size)) {
        return false;
      }
      agreeing++;
    }
    return agreeing >= MIN_AGREEING_POINTS;
  }
}
