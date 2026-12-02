package org.matheclipse.core.builtin;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;

/**
 * Gamma product formulas of <code>Hypergeometric2F1(a, b, c, z)</code> for
 * <code>FunctionExpand</code>, where the parameters depend linearly on one free parameter.
 *
 * <p>
 * Besides Bailey's theorem <code>Hypergeometric2F1(a, 1-a, c, 1/2)</code> these are the
 * non-terminating families <code>Hypergeometric2F1(p*w+a0, q*w+b0, r*w, x)</code> collected in
 * K. Iwasaki, <i>On Some Hypergeometric Summations</i>, arXiv:1408.5658 (Table 1, section 2.2
 * and section 12). The free parameter is <code>w == c/r</code>; <code>a</code> and
 * <code>b</code> are matched in both orders.
 */
final class Hypergeometric2F1GammaProducts {

  /**
   * The formula <code>Hypergeometric2F1(p*w+a0, q*w+b0, r*w, x) == rhs(w)</code>.
   */
  private static final class Identity {
    final Supplier<IExpr> x;
    final IRational r;
    final IRational p;
    final IRational a0;
    final IRational q;
    final IRational b0;
    final Function<IExpr, IExpr> rhs;

    Identity(Supplier<IExpr> x, IRational r, IRational p, IRational a0, IRational q,
        IRational b0, Function<IExpr, IExpr> rhs) {
      this.x = x;
      this.r = r;
      this.p = p;
      this.a0 = a0;
      this.q = q;
      this.b0 = b0;
      this.rhs = rhs;
    }
  }

  /** The table of identities, created on first use. */
  private static final class Holder {
    static final List<Identity> IDENTITIES = createIdentities();
  }

  private Hypergeometric2F1GammaProducts() {}

  /**
   * A Gamma product formula of <code>Hypergeometric2F1(a, b, c, z)</code>.
   *
   * @return the formula or {@link F#NIL} if none of the known families matches
   */
  static @AllowNIL IExpr functionExpand(IExpr a, IExpr b, IExpr c, IExpr z, EvalEngine engine) {
    if (!z.isNumericFunction(true) || z.isInexactNumber()) {
      return F.NIL;
    }
    if (z.equals(F.C1D2) && isZero(F.Plus(a, b, F.CN1), engine)) {
      // Bailey: Hypergeometric2F1(a, 1-a, c, 1/2) ==
      // Sqrt(Pi)*2^(1-c)*Gamma(c)/(Gamma((c+a)/2)*Gamma((c-a+1)/2))
      return F.Times(F.CSqrtPi, F.Power(F.C2, F.Subtract(F.C1, c)), F.Gamma(c),
          F.Power(F.Gamma(F.Times(F.C1D2, F.Plus(c, a))), F.CN1),
          F.Power(F.Gamma(F.Times(F.C1D2, F.Plus(F.Subtract(c, a), F.C1))), F.CN1));
    }
    for (Identity identity : Holder.IDENTITIES) {
      if (!isPoint(z, identity.x.get(), engine)) {
        continue;
      }
      engine.checkTimeLimit();
      IExpr w = engine.evaluate(F.Divide(c, identity.r));
      IExpr aw = F.Plus(F.Times(identity.p, w), identity.a0);
      IExpr bw = F.Plus(F.Times(identity.q, w), identity.b0);
      if ((isZero(F.Subtract(a, aw), engine) && isZero(F.Subtract(b, bw), engine))
          || (isZero(F.Subtract(b, aw), engine) && isZero(F.Subtract(a, bw), engine))) {
        return identity.rhs.apply(w);
      }
    }
    return F.NIL;
  }

  /** <code>true</code> if the exact numeric <code>z</code> equals the point <code>x</code>. */
  private static boolean isPoint(IExpr z, IExpr x, EvalEngine engine) {
    if (z.equals(x)) {
      return true;
    }
    if (z.isRational() && x.isRational()) {
      return false;
    }
    return engine.evaluate(F.PossibleZeroQ(F.Subtract(z, x))).isTrue();
  }

  /** <code>true</code> if <code>expr</code> expands to the exact zero. */
  private static boolean isZero(IExpr expr, EvalEngine engine) {
    return engine.evaluate(F.Expand(expr)).isZero();
  }

  /** <code>Gamma(w+u_1)*...*Gamma(w+u_m)/(Gamma(w+v_1)*...*Gamma(w+v_n))</code>. */
  private static IExpr gammaRatio(IExpr w, IRational[] u, IRational[] v) {
    IExpr[] factors = new IExpr[u.length + v.length];
    for (int i = 0; i < u.length; i++) {
      factors[i] = F.Gamma(F.Plus(w, u[i]));
    }
    for (int i = 0; i < v.length; i++) {
      factors[u.length + i] = F.Power(F.Gamma(F.Plus(w, v[i])), F.CN1);
    }
    return F.Times(factors);
  }

  private static IRational[] qq(long... numeratorDenominator) {
    IRational[] result = new IRational[numeratorDenominator.length / 2];
    for (int i = 0; i < result.length; i++) {
      result[i] = F.QQ(numeratorDenominator[2 * i], numeratorDenominator[2 * i + 1]);
    }
    return result;
  }

  /**
   * <code>2F1(w, 3w-1; 2w; E^(i*Pi/3)) ==
   * E^(-i*Pi/6)*(4*3^(-3/2)*i)^w*Gamma(1/2)*Gamma(w+1/2)/(Gamma(2/3)*Gamma(w+1/3))</code> for
   * <code>i == I</code> and its complex conjugate for <code>i == -I</code>.
   */
  private static Identity unitSixthRootIdentity(IExpr i, IExpr minusI, IExpr sqrt3) {
    return new Identity(() -> F.Exp(F.Times(i, S.Pi, F.C1D3)), F.C2, F.C1, F.C0, F.C3, F.CN1,
        w -> F.Times(F.Exp(F.Times(minusI, S.Pi, F.QQ(1, 6))),
            F.Power(F.Times(F.C4, i, F.Power(sqrt3, F.CN3)), w), F.CSqrtPi,
            F.Power(F.Gamma(F.C2D3), F.CN1), gammaRatio(w, qq(1, 2), qq(1, 3))));
  }

  private static List<Identity> createIdentities() {
    IExpr sqrt3 = F.Sqrt(F.C3);
    return List.of(
        // Table 1: 2F1(-w/2+3/4, -w/2+5/4; w; -1/3) ==
        // (8/9)^(w-3/2)*Gamma(4/3)*Gamma(w)/(Gamma(3/2)*Gamma(w-1/6))
        new Identity(() -> F.CN1D3, F.C1, F.CN1D2, F.QQ(3, 4), F.CN1D2, F.QQ(5, 4),
            w -> F.Times(F.Power(F.QQ(8, 9), F.Subtract(w, F.QQ(3, 2))),
                F.Gamma(F.QQ(4, 3)), F.Power(F.Gamma(F.QQ(3, 2)), F.CN1),
                gammaRatio(w, qq(0, 1), qq(-1, 6)))),
        // Table 1 also lists 2F1(3w-5/6, 3w-1/3; 3w; 1/9) as a Gamma product; it is left out
        // because it is false as printed: the contiguous shift w -> w+1 of this function keeps a
        // nonzero coefficient Q(w), and f(w+1)/f(w) tends to 3^6/2^9, not to the printed 3^3/2^4.
        // Table 1: 2F1(w, 3w-1; 2w; E^(I*Pi/3)) ==
        // E^(-I*Pi/6)*(4*3^(-3/2)*I)^w*Gamma(1/2)*Gamma(w+1/2)/(Gamma(2/3)*Gamma(w+1/3))
        unitSixthRootIdentity(F.CI, F.CNI, sqrt3),
        // the complex conjugate at E^(-I*Pi/3)
        unitSixthRootIdentity(F.CNI, F.CI, sqrt3),
        // section 2.2: 2F1(w, -w+1/2; 3w; 1/2) ==
        // Csc(Pi/8)/Sqrt(6)*(27/32)^w*Gamma(w+1/3)*Gamma(w+2/3)/(Gamma(w+3/8)*Gamma(w+5/8))
        new Identity(() -> F.C1D2, F.C3, F.C1, F.C0, F.CN1, F.C1D2,
            w -> F.Times(F.Csc(F.Times(F.QQ(1, 8), S.Pi)), F.Power(F.C6, F.CN1D2),
                F.Power(F.QQ(27, 32), w), gammaRatio(w, qq(1, 3, 2, 3), qq(3, 8, 5, 8)))),
        // section 2.2: 2F1(w+1/3, -w+7/6; 3w; 1/2) ==
        // 2^(5/6)*Csc(3*Pi/8)/Sqrt(3)*(27/32)^w*Gamma(w)*Gamma(w+2/3)/(Gamma(w+5/24)*Gamma(w+11/24))
        new Identity(() -> F.C1D2, F.C3, F.C1, F.C1D3, F.CN1, F.QQ(7, 6),
            w -> F.Times(F.Power(F.C2, F.QQ(5, 6)), F.Csc(F.Times(F.QQ(3, 8), S.Pi)),
                F.Power(F.C3, F.CN1D2), F.Power(F.QQ(27, 32), w),
                gammaRatio(w, qq(0, 1, 2, 3), qq(5, 24, 11, 24)))),
        // section 12: 2F1(4w-3, -4w+7; 2w; 1/2) ==
        // 2*3^(7/2-3w)*Cos(Pi*w)*Gamma(w-3/2)*Gamma(w+1/2)/(Gamma(w-2/3)*Gamma(w-1/3))
        new Identity(() -> F.C1D2, F.C2, F.C4, F.CN3, F.CN4, F.C7,
            w -> F.Times(F.C2, F.Power(F.C3, F.Subtract(F.QQ(7, 2), F.Times(F.C3, w))),
                F.Cos(F.Times(S.Pi, w)), gammaRatio(w, qq(-3, 2, 1, 2), qq(-2, 3, -1, 3)))),
        // section 12: 2F1(6w+2, -2w; 2w; 1/2) ==
        // -8/3*w*(w+1/4)/(w+1/6)*(4/27)^w*Sin(Pi*w)*Gamma(w)^2/(Gamma(w+1/6)*Gamma(w+5/6))
        new Identity(() -> F.C1D2, F.C2, F.C6, F.C2, F.CN2, F.C0,
            w -> F.Times(F.QQ(-8, 3), w, F.Plus(w, F.QQ(1, 4)),
                F.Power(F.Plus(w, F.QQ(1, 6)), F.CN1), F.Power(F.QQ(4, 27), w),
                F.Sin(F.Times(S.Pi, w)), gammaRatio(w, qq(0, 1, 0, 1), qq(1, 6, 5, 6)))));
  }
}
