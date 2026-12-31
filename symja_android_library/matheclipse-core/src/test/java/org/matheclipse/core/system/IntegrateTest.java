package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.BuiltinFunctionCalls;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;

public class IntegrateTest extends ExprEvaluatorTestCase {
  /** The JUnit setup method */
  @Override
  @BeforeEach
  public void setUp() {
    super.setUp();
    try {
      S.Integrate.getEvaluator().await();
    } catch (InterruptedException e) {
      // TODO Auto-generated catch block
      e.printStackTrace();
    }
  }

  /**
   * A non-finite machine number as the integrand used to reach
   * {@code AbstractFractionSym.rationalize} and fail there with a Hipparchus "cannot convert
   * infinite value", before Integrate ever looked at what it was being asked to integrate over.
   * Nothing about such an argument is rationalizable, so it is left alone and the second argument
   * is judged on its own merits:
   * {@code Integrate::ilim Invalid integration variable or limit(s) in 2.}
   *
   * <p>
   * The expressions are built rather than parsed. Integrate holds its arguments, so the integrand
   * has to be a machine number by the time it arrives, and a parsed <code>Infinity`</code> is not
   * one: it reads back as a symbol, which takes an entirely different route through the evaluator.
   */
  /** The square of a Bessel function J or I of a linear argument integrates to a 2F3. */
  @Test
  public void testBesselSquare() {
    check("Integrate(BesselJ(2, 5*x)^2, x)", //
        "125/64*x^5*HypergeometricPFQ({5/2,5/2},{3,7/2,5},-25*x^2)");
    check("Integrate(7*BesselI(1/3, x + 2)^2, x)", //
        "21/5*((2+x)^(5/3)*HypergeometricPFQ({5/6,5/6},{4/3,5/3,11/6},(2+x)^2))/(2^(2/3)*Gamma(\n"
            + "4/3)^2)");
    check("Integrate(BesselJ(k, x)^2, x)", //
        "(x^(1+2*k)*HypergeometricPFQ({1/2+k,1/2+k},{1+k,3/2+k,1+2*k},-x^2))/(2^(1+2*k)*(\n"
            + "1/2+k)*Gamma(1+k)^2)");
  }

  @Test
  public void testIntegrateFermiDirac() {
    // Integrate(x^(s-1)/(E^(c*x)+z), {x,0,Infinity}) == -Gamma(s)*PolyLog(s,-z)/(z*c^s), for z >=
    // -1.
    // The general route cannot answer these: the antiderivative of x/(E^x+1) is three terms which
    // each diverge at infinity while their sum does not.
    check("Integrate(x/(E^x + 1), {x, 0, Infinity})", //
        "Pi^2/12");
    check("Integrate(x^3/(E^x - 1), {x, 0, Infinity})", //
        "Pi^4/15");
    check("Integrate(x/(E^(2*x) + 1), {x, 0, Infinity})", //
        "Pi^2/48");
    check("Integrate(Sqrt(x)/(E^x + 1), {x, 0, Infinity})", //
        "1/2*(1-1/Sqrt(2))*Sqrt(Pi)*Zeta(3/2)");
    // the degenerate Fermi gas, z > 1, where the geometric series behind the formula diverges and
    // the integral does not
    check("Integrate(1/(E^x + 2), {x, 0, Infinity})", //
        "Log(3)/2");
    check("Integrate(x/(E^x + 2), {x, 0, Infinity})", //
        "-PolyLog(2,-2)/2");
    check("Integrate(x^2/(E^x + 3), {x, 0, Infinity})", //
        "-2/3*PolyLog(3,-3)");
    check("Integrate(x/(E^x + z), {x, 0, Infinity}, Assumptions -> z > 0)", //
        "-PolyLog(2,-z)/z");
    // Below z == -1 the denominator vanishes at x == Log(-z), and the Bose case with s == 1
    // diverges at the origin: both are left unevaluated rather than given the formula's value.
    check("Integrate(x/(E^x - 2), {x, 0, Infinity})", //
        "Integrate(x/(-2+E^x),{x,0,Infinity})");
    check("Integrate(1/(E^x - 1), {x, 0, Infinity})", //
        "Integrate(1/(-1+E^x),{x,0,Infinity})");
  }

  @Test
  public void testIntegrateNonFiniteIntegrand() {
    // Invalid integration variable or limit(s) in 2.
    assertEquals(
        EvalEngine.get().evaluate(F.Integrate(F.num(Double.NEGATIVE_INFINITY), F.C2)).toString(),
        "Integrate(-Infinity,2)");
    assertEquals(
        EvalEngine.get().evaluate(F.Integrate(F.num(Double.POSITIVE_INFINITY), F.C2)).toString(),
        "Integrate(Infinity,2)");
    // an indeterminate integrand is answered by Integrate's own rule for it, before the second
    // argument matters at all
    assertEquals(EvalEngine.get().evaluate(F.Integrate(F.num(Double.NaN), F.C2)).toString(),
        "Indeterminate");
    // with a genuine variable the non-finite constant integrates the way any constant does
    assertEquals(
        EvalEngine.get().evaluate(F.Integrate(F.num(Double.POSITIVE_INFINITY), F.x)).toString(),
        "Infinity*x");
    // a finite inexact integrand has an inexact integral
    check("Integrate(1.5, x)", //
        "1.5*x");
  }

  @Test
  public void testIntegrateDefinite() {
    check("Integrate(1/(x^3+1), {x,0,1})", //
        "Pi/(3*Sqrt(3))+Log(2)/3");
    check("Integrate(1/(x^3+1), x)", //
        "ArcTan((-1+2*x)/Sqrt(3))/Sqrt(3)+Log(1+x)/3-Log(1-x+x^2)/6");
    check("Integrate(x^4+x^2+1, {x,1,3})", //
        "886/15");
    check("Integrate(a*x^2 + b*x + c, {x,-2,2})", //
        "16/3*a+4*c");
    check("Integrate((4*x^2-7*x- 12)/((x+2)*(x-3)), x)", //
        "4*x+3/5*Log(3-x)-18/5*Log(2+x)");
    check("Integrate((4*x^2-7*x- 12)/((x+2)*(x-3)), {x, -1, 2})", //
        "12-21/5*Log(4)");
    check("Integrate(1/((2 + x^2)*Sqrt(4 + 3*x^2)),x)", //
        "Log(1+x/Sqrt(4+3*x^2))/4-Log(1-x/Sqrt(4+3*x^2))/4");
    // same as ArcCosh(Sqrt(3/2)) = 0.658478...; the logarithm arguments are the reciprocal-free
    // form of 1-1/Sqrt(3) and 1+1/Sqrt(3), and the coefficients arrive already reduced to 1/2
    // rather than as 1/4*2
    check("Integrate(1/((2 + x^2)*Sqrt(4 + 3*x^2)), {x, -Infinity, Infinity})", //
        "-Log((-1+Sqrt(3))/Sqrt(3))/2+Log((1+Sqrt(3))/Sqrt(3))/2");
    check("Integrate((1 + x^3)*x^(1/3), {x, -1, 1})", //
        "51/52+27/52*(-1)^(1/3)");

    // An infinite constant integrand gives c*(b-a): determinate only for a finite width. An
    // unbounded range stays unevaluated, a degenerate one is Infinity*0 == Indeterminate.
    check("Integrate(-Infinity, {x, 0, Infinity})", //
        "Integrate(-Infinity,{x,0,Infinity})");
    check("Integrate(Infinity, {x, 0, 1})", //
        "Infinity");
    check("Integrate(-Infinity, {x, 0, 1})", //
        "-Infinity");
    check("Integrate(-Infinity, {x, 0, 0})", //
        "Indeterminate");
    if (Config.PROFILE_MODE) {
      BuiltinFunctionCalls.printStatistics();
    }
  }

  @Test
  public void testIntegrateSurd() {
    check("Integrate(Surd(x,-5), x)", //
        "5/4*x/Surd(x,5)");

    check("Integrate(Surd(x,-1), x)", //
        "Log(x)");
    check("Integrate(CubeRoot(x), x)", //
        "3/4*x*Surd(x,3)");
    check("Integrate(Surd(x,3), x)", //
        "3/4*x*Surd(x,3)");
    check("Integrate(Surd(x,6), x)", //
        "6/7*x*Surd(x,6)");
    check("Integrate(Surd(x,-5), x)", //
        "5/4*x/Surd(x,5)");
    check("Integrate(Surd(x,-3), x)", //
        "3/2*x/Surd(x,3)");
    check("Integrate(x^3*CubeRoot(x), x)", //
        "3/13*x^4*Surd(x,3)");
    check("Integrate((1 + x^3)*CubeRoot(x), {x, -1, 1})", //
        "6/13");
    check("Integrate(x^a*CubeRoot(x)^p, x)", //
        "(x^(1+a)*Surd(x,3)^p)/(1+a+p/3)");
  }

  /**
   * A denominator of the form <code>A(x) + B(x)*Sqrt(R(x))</code> is rationalized with its
   * conjugate; the rules leave these unevaluated.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateRationalizeSurdDenominator() {
    check("Integrate(x^2/(x^2+Sqrt(1-x^2)), x)", //
        "x+ArcSin(x)-Sqrt(1/5*(2+Sqrt(5)))*ArcTan(Sqrt(2/(1+Sqrt(5)))*x)-Sqrt(1/5*(2+Sqrt(\n"
            + "5)))*ArcTan((Sqrt(1/2*(1+Sqrt(5)))*x)/Sqrt(1-x^2))-Sqrt(1/5*(-2+Sqrt(5)))*ArcTanh(Sqrt(\n"
            + "1/2*(1+Sqrt(5)))*x)+Sqrt(1/5*(-2+Sqrt(5)))*ArcTanh((Sqrt(1/2*(-1+Sqrt(5)))*x)/Sqrt(\n"
            + "1-x^2))");
    check("Integrate(x^2/(1-x^2+x^2*Sqrt(1-x^2)), x)", //
        "ArcSin(x)-Sqrt(1/10*(1+Sqrt(5)))*ArcTan(Sqrt(2/(1+Sqrt(5)))*x)-Sqrt(1/10*(1+Sqrt(\n"
            + "5)))*ArcTan((Sqrt(1/2*(1+Sqrt(5)))*x)/Sqrt(1-x^2))+Sqrt(1/10*(-1+Sqrt(5)))*ArcTanh(Sqrt(\n"
            + "1/2*(1+Sqrt(5)))*x)-Sqrt(1/10*(-1+Sqrt(5)))*ArcTanh((Sqrt(1/2*(-1+Sqrt(5)))*x)/Sqrt(\n"
            + "1-x^2))");
    if (Config.EXPENSIVE_JUNIT_TESTS) {
      check("Integrate(Log(x^2+Sqrt(1-x^2)), x)", //
          "-2*x-ArcSin(x)+Sqrt(1/2*(1+Sqrt(5)))*ArcTan((Sqrt(2)*x)/Sqrt(1+Sqrt(5)))+Sqrt(1/\n"
              + "2*(1+Sqrt(5)))*ArcTan((Sqrt(1/2*(1+Sqrt(5)))*x)/Sqrt(1-x^2))+Sqrt(1/2*(-1+Sqrt(5)))*ArcTanh((Sqrt(\n"
              + "2)*x)/Sqrt(-1+Sqrt(5)))-Sqrt(1/2*(-1+Sqrt(5)))*ArcTanh((Sqrt(1/2*(-1+Sqrt(5)))*x)/Sqrt(\n"
              + "1-x^2))+x*Log(x^2+Sqrt(1-x^2))");
    }
  }

  /**
   * Needs Rubi's {@code MonomialExponent[a_.*x_^n_., x_Symbol]} to match a bare {@code x}; while
   * that pattern failed, the utility call leaked unevaluated into the antiderivative.
   */
  @Test
  public void testIntegrateArcTanOverSqrt() {
    check("Integrate(ArcTan(x)/(x^2*Sqrt(1-x^2)), x)", //
        "(-Sqrt(1-x^2)*ArcTan(x))/x+Sqrt(2)*ArcTanh(Sqrt(1-x^2)/Sqrt(2))+Log(1-Sqrt(1-x^2))/\n"
            + "2-Log(1+Sqrt(1-x^2))/2");
  }

  /**
   * Derivative-divides with the inner function {@code u = x*E^(x^2)}: it is a sub-product of a flat
   * {@code Times}, and its {@code E^(x^2)} sits merged inside {@code E^(1-x*E^(x^2)+2*x^2)}, so
   * only the frozen-power rewrite finds it. An exponential tower also has no Rubi rule, so the
   * stage runs before the rules here.
   */
  @Test
  public void testIntegrateExponentialTower() {
    check("Integrate((2*x^3+x)*(E^x^2)^2*E^(1-x*E^x^2)/(1-x*E^x^2)^2, x)", //
        "E^(1-E^x^2*x)/(1-E^x^2*x)");
    check("Integrate(E^(x+E^x), x)", //
        "E^E^x");
    check("Integrate(2*x*E^(x^2)*E^(E^(x^2)), x)", //
        "E^E^x^2");
    check("Integrate(E^(E^x), x)", //
        "ExpIntegralEi(E^x)");
  }

  /**
   * Primitive (Log) monomial: partial fractions in {@code t = Log(x)} plus the
   * logarithmic-derivative test {@code c/(t-a) -> lambda*Log(t-a)}, which produces logarithms of
   * tower elements like {@code Log(x+Log(x))} that no rewriting rule reaches.
   */
  @Test
  public void testIntegratePrimitiveTower() {
    check("Integrate((2*Log(x)^2-Log(x)-x^2)/(Log(x)^3-x^2*Log(x)), x)", //
        "-Log(-x+Log(x))/2+Log(x+Log(x))/2+LogIntegral(x)");
    check(
        "Integrate((Log(x)^2+2*x*Log(x)+x^2+(x+1)*Sqrt(x+Log(x)))/(x*Log(x)^2+2*x^2*Log(x)+x^3), x)", //
        "Log(x)-2/Sqrt(x+Log(x))");
    // flatter Log integrands stay with the rules
    check("Integrate(1/(x*Log(x)^2), x)", //
        "-1/Log(x)");
    check("Integrate((1+Log(x))/(x*Log(x)), x)", //
        "Log(x)+Log(Log(x))");
  }

  /**
   * Hermite reduction in the primitive monomial: a repeated pole {@code (x-Log(x))^k} in the tower
   * variable {@code t=Log(x)} is not a simple pole and was ground on by the rules; the reduction
   * peels off its rational part. {@code (1-Log(x))/(x-Log(x))^2} is elementary
   * ({@code x/(x-Log(x))} up to a constant), and {@code Log(x)/(1+Log(x))^3} reduces to a rational
   * part plus an {@code ExpIntegralEi} tail. The forms are written over the roots, so they are
   * verified by differentiating back rather than by pinning them.
   */
  /**
   * Dependent logarithms: {@code Log(x^2) = 2*Log(x)+k} with a {@code k} which is constant between
   * the branch cuts, 0 for positive and {@code -2*I*Pi} for negative {@code x}. The integral
   * {@code LogIntegral(x)/3} holds for positive {@code x} only.
   */
  @Test
  public void testIntegrateDependentLogs() {
    check("Integrate(1/(Log(x)+Log(x^2)), x)", //
        "(x^(2/3)*ExpIntegralEi(1/3*(Log(x)+Log(x^2))))/(3*(x^2)^(1/3))");
    check("Integrate(1/(Log(x)+Log(x^2)), x, Assumptions->x>0)", //
        "LogIntegral(x)/3");
    check("Integrate(1/(Log(x)+2*Log(x^3)), x, Assumptions->x>0)", //
        "LogIntegral(x)/7");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegratePrimitiveTowerHermite() {
    check("FreeQ(Integrate((1-Log(x))/(x-Log(x))^2, x), Integrate)", //
        "True");
    check(
        "Abs(N((D(Integrate((1-Log(x))/(x-Log(x))^2, x), x) - (1-Log(x))/(x-Log(x))^2) /. x->1.7)) < 10^(-10)", //
        "True");
    check("FreeQ(Integrate(Log(x)/(1+Log(x))^3, x), Integrate)", //
        "True");
    check(
        "Abs(N((D(Integrate(Log(x)/(1+Log(x))^3, x), x) - Log(x)/(1+Log(x))^3) /. x->1.7)) < 10^(-10)", //
        "True");
  }

  /**
   * The native rational stage now covers irreducible denominator factors of degree 3 and 4 (via a
   * RootSum over the factor's roots) instead of declining them; before, only degree 1/2 and the
   * inert degree &gt;= 5 RootSum were handled. Exercised through the {@code Method -> "Rational"}
   * form, which forces just this stage. The explicit-radical form is verified by differentiating
   * back rather than by pinning it, since it is written over complex roots.
   */
  @Test
  public void testIntegrateRationalDegree34() {
    // x^6+1 = (x^2+1)(x^4-x^2+1): an irreducible degree-4 factor
    check("FreeQ(Integrate(1/(1+x^6), x, Method->\"Rational\"), Integrate)", //
        "True");
    check(
        "Abs(N((D(Integrate(1/(1+x^6), x, Method->\"Rational\"), x) - 1/(1+x^6)) /. x->0.6)) < 10^(-10)", //
        "True");
    // x^4+1: irreducible degree-4 factor alone
    check("FreeQ(Integrate(1/(1+x^4), x, Method->\"Rational\"), Integrate)", //
        "True");
    check(
        "Abs(N((D(Integrate(1/(1+x^4), x, Method->\"Rational\"), x) - 1/(1+x^4)) /. x->0.6)) < 10^(-10)", //
        "True");
  }

  @Test
  public void testIntegrateIssue330() {
    check("Limit(x/Sqrt(1-x^2),x->1)", //
        "Indeterminate");
    check("Integrate(x*(1/2*Pi-ArcSin(x)),x)", //
        "-1/4*x*Sqrt(1-x^2)+1/4*x^2*(Pi-2*ArcSin(x))+ArcTan(x/Sqrt(1-x^2))/4");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNIntegrateIssue1419() {
    check("N(Integrate(x^x, {x, 0, 1}))", //
        "0.783431");
    check("NIntegrate(x^x, {x, 0, 1})", //
        "0.783431");
  }

  @Test
  public void testIntegratePower() {
    check("Integrate((x+1)^3 ,x)", //
        "(1+x)^4/4");
  }

  @Test
  @Tag(TestTags.SLOW)
  @Timeout(value = 5, unit = TimeUnit.MINUTES)
  public void testIntegrateIssue1528() {
    // did not return: the rules of a nested Integrate ran without their time budget, inside a
    // polynomial GCD which neither ended nor looked at the interrupt flag. The timeout interrupts
    // this thread, so a relapse fails here instead of holding up the whole tier. What is tested is
    // that the budgets end it, not how long they are: a tenth of them saves 20 seconds.
    double scale = MachineProfile.getScale();
    MachineProfile.setScale(scale / 10.0);
    try {
      check("Integrate(Sin(Cos(Tan(x))),{x,1,3})", //
          "Integrate(Sin(Cos(Tan(x))),{x,1,3})");
    } finally {
      MachineProfile.setScale(scale);
    }
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateIssue851() {
    check("Integrate(x^n*Haversine(m*x^p),x)", //
        "(x^(1+n)*(2*p*(m^2*x^(2*p))^((1+n)/p)+(1+n)*(I*m*x^p)^((1+n)/p)*Gamma((1+n)/p,-I*m*x^p)+(\n" //
            + "1+n)*(-I*m*x^p)^((1+n)/p)*Gamma((1+n)/p,I*m*x^p)))/(4*(1+n)*p*(m^2*x^(2*p))^((1+n)/p))");
    check("Integrate(x^n*ArcSin(m*x^p),x)", //
        "(x^(1+n)*ArcSin(m*x^p))/(1+n)+(-m*p*x^(1+n+p)*Hypergeometric2F1(1/2,(1+n+p)/(2*p),\n"
            + "1+(1+n+p)/(2*p),m^2*x^(2*p)))/((1+n)*(1+n+p))");
    check("Integrate(x^n*ArcSinh(m*x^p),x)", //
        "(x^(1+n)*ArcSinh(m*x^p))/(1+n)+(-m*p*x^(1+n+p)*Hypergeometric2F1(1/2,(1+n+p)/(2*p),\n"
            + "1+(1+n+p)/(2*p),-m^2*x^(2*p)))/((1+n)*(1+n+p))");

    check("Integrate(PolyGamma(m*x),x)", //
        "LogGamma(m*x)/m");

    check("Integrate(LogisticSigmoid(m*x),x)", //
        "-Log(1-LogisticSigmoid(m*x))/m");
    check("Integrate(Haversine(m*x),x)", //
        "x/2-Sin(m*x)/(2*m)");
    check("Integrate(x^n*Haversine(m*x),x)", //
        "1/4*x^n*((2*x)/(1+n)+(x*Gamma(1+n,-I*m*x))/(-I*m*x)^(1+n)+(x*Gamma(1+n,I*m*x))/(I*m*x)^(\n"//
            + "1+n))");
    check("Integrate(InverseHaversine(m*x),x)", //
        "(Sqrt(m*x*(1-m*x))+(-1+2*m*x)*ArcSin(Sqrt(m*x)))/m");
    check("Integrate(x^n*InverseHaversine(m*x),x)", //
        "(2*x^(1+n)*((3+2*n)*ArcSin(Sqrt(m*x))-Sqrt(m*x)*Hypergeometric2F1(1/2,3/2+n,5/2+n,m*x)))/((\n"//
            + "1+n)*(3+2*n))");

    check("Integrate(InverseErf(m*x),x)", //
        "-1/(E^InverseErf(m*x)^2*m*Sqrt(Pi))");
    check("Integrate(InverseErfc(m*x),x)", //
        "1/(E^InverseErfc(m*x)^2*m*Sqrt(Pi))");

    check("Integrate(EllipticE(m*x),x)", //
        "2/3*((1+m*x)*EllipticE(m*x)+(-1+m*x)*EllipticK(m*x))/m");
    check("Integrate(EllipticK(m*x),x)", //
        "(2*(EllipticE(m*x)+(-1+m*x)*EllipticK(m*x)))/m");
    check("Integrate(x*EllipticE(m*x),x)", //
        "1/4*Pi*x^2*HypergeometricPFQ({-1/2,1/2,2},{1,3},m*x)");
    check("Integrate(x*EllipticK(m*x),x)", //
        "1/4*Pi*x^2*HypergeometricPFQ({1/2,1/2,2},{1,3},m*x)");
    check("Integrate(x^n*EllipticE(m*x),x)", //
        "(Pi*x^(1+n)*HypergeometricPFQ({-1/2,1/2,1+n},{1,2+n},m*x))/(2+2*n)");
    check("Integrate(x^n*EllipticK(m*x),x)", //
        "(Pi*x^(1+n)*HypergeometricPFQ({1/2,1/2,1+n},{1,2+n},m*x))/(2+2*n)");

    check("Integrate(x^n*CubeRoot(m*x),x)", //
        "(x^(1+n)*Surd(m*x,3))/(4/3+n)");
    check("Integrate(Surd(m*x,7),x)", //
        "7/8*x*Surd(m*x,7)");
    check("Integrate(x^n*Surd(m*x,7),x)", //
        "(x^(1+n)*Surd(m*x,7))/(8/7+n)");

    check("Integrate(x^n*ArcCot(11*Sin(s)*x),x)", //
        "(x^(1+n)*ArcCot(11*x*Sin(s)))/(1+n)+(11*x^(2+n)*Hypergeometric2F1(1,1/2*(2+n),1/\n"//
            + "2*(4+n),-121*x^2*Sin(s)^2)*Sin(s))/(2+3*n+n^2)");

    check("Integrate(ArcSin(x),x)", //
        "Sqrt(1-x^2)+x*ArcSin(x)");
    check("Integrate(x^(-3)*ArcSin(x),x)", //
        "(-x*Sqrt(1-x^2)-ArcSin(x))/(2*x^2)");

    check("Integrate(x*ArcSin(x),{x,0,1})", //
        "Pi/8");
    check("Integrate(x*ArcSin(x),x)", //
        "1/6*x^2*(3/2*(x*Sqrt(1-x^2)-ArcSin(x))/x^2+3*ArcSin(x))");
    check("Integrate(x^n*ArcSin(m*x),x)", //
        "(x^(1+n)*ArcSin(m*x))/(1+n)+(-m*x^(2+n)*Hypergeometric2F1(1/2,1/2*(2+n),1/2*(4+n),m^\n" //
            + "2*x^2))/(2+3*n+n^2)");

    check("Integrate(x^n*ArcTanh(m*x),x)", //
        "(x^(1+n)*ArcTanh(m*x))/(1+n)+(-m*x^(2+n)*Hypergeometric2F1(1,1/2*(2+n),1/2*(4+n),m^\n"
            + "2*x^2))/(2+3*n+n^2)");
    check("Integrate(x*ArcTanh(3*x),{x,0,1})", //
        "1/6+4/9*ArcTanh(3)");
  }

  @Test
  public void testIntegrateExponentialTimesTrigOfTheSameFrequency() {
    // the generic rule divides by the difference of the two frequencies, and answered
    // ComplexInfinity where they agree; written as Cos and Sin the integrand is 1 - I*Tan(a*x)
    check("Integrate(E^(-I*a*x)*Sec(a*x), x)", //
        "x+(I*Log(Cos(a*x)))/a");
    check("Integrate(E^(-I*a*x)*Csc(a*x), x)", //
        "-I*x+Log(Sin(a*x))/a");
    check("Integrate(E^(-2*x)*Sech(2*x), x)", //
        "2*x-Log(1+E^(4*x))/2");
    // two different frequencies keep the hypergeometric answer
    check("Integrate(E^(-I*a*x)*Sec(b*x), x)", //
        "(I*2*Hypergeometric2F1(1,1/2*(1-a/b),1/2*(3-a/b),-E^(I*2*b*x)))/((a-b)*E^(I*(a-b)*x))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateRuleCycleAndZeroCondition() {
    // a rule's Integrate(Rubi`ExpandToSum(u,x)^w*Rubi`ExpandToSum(v,x)^1,x) asked for the integral
    // it came from and was returned with its unevaluated integrand
    check("Integrate((g+h*x+k*x^2)^w*(-2*n*h^2+2*n*g*k+3*m*h*k-n*h^2*w+2*m*h*k*w+2*m*k^2*(3+2*w)*x"
        + "+2*n*k^2*(3+2*w)*x^2), x)", //
        "((3*k*m-2*h*n+2*k*m*w-h*n*w)*(g+h*x+k*x^2)^(1+w))/(1+w)+2*k*n*x*(g+h*x+k*x^2)^(1+w)");
    // NeQ was true for a zero with cube roots, and the rule it chose lost the factor -2
    check("Integrate((1+Sqrt(3)+(v/u)^(1/3)*x)/((1-Sqrt(3)+(v/u)^(1/3)*x)*Sqrt(u+v*x^3)), x)", //
        "(-2*ArcTanh((Sqrt(-3+2*Sqrt(3))*Sqrt(u)*(1+(v/u)^(1/3)*x))/Sqrt(u+v*x^3)))/(Sqrt(-\n"
            + "3+2*Sqrt(3))*Sqrt(u)*(v/u)^(1/3))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateRubiCorrectedRules() {
    // rules 5388/5389 integrated x^m*(a+b*ArcTan(c*x))^p in place of x^m*(a+b*ArcTan(c*x^n))^p
    check("Integrate(Sqrt(d*x)*ArcTan(2*x^(3/2)), x)", //
        "2/3*x*Sqrt(d*x)*ArcTan(2*x^(3/2))+(-Sqrt(d*x)*Log(1+4*x^3))/(6*Sqrt(x))");
    check("Integrate((d*x)^(5/2)*ArcCot(Sqrt(x)), x)", //
        "1/7*d^2*Sqrt(x)*Sqrt(d*x)-1/14*d^2*x^(3/2)*Sqrt(d*x)+1/21*d^2*x^(5/2)*Sqrt(d*x)+\n"
            + "2/7*d^2*x^3*Sqrt(d*x)*ArcCot(Sqrt(x))+(-d^2*Sqrt(d*x)*Log(1+x))/(7*Sqrt(x))");
    // rules 4202/4203 had the sign of the substitution u = Cot(d+e*x)/g, u = Tan(d+e*x)/g swapped
    check("Integrate(Cot(2*x+1)^(3/2)/(2+3*Tan(2*x+1)^2+Tan(2*x+1)^4), x)", //
        "-1/13*AppellF1(13/4,2,1,17/4,-Cot(1+2*x)^2,-2*Cot(1+2*x)^2)*Cot(1+2*x)^(13/2)");
    check("Integrate(Sqrt(Tan(x))/(2+3*Cot(x)^2+Cot(x)^4), x)", //
        "2/11*AppellF1(11/4,2,1,15/4,-Tan(x)^2,-2*Tan(x)^2)*Tan(x)^(11/2)");
  }

  @Test
  public void testIntegrateWithInertIntegralOfTheVariable() {
    // Inactive(f)[...] holds its arguments: TrigSimplifyRecur was left in the inert integral,
    // E^(2*Inactive(Integrate)[Rubi`trigsimplifyrecur(w(s)),{s,0,x}])/2
    String[] integrals = {"Integrate(w(x)*E^(2*Inactive(Integrate)[w(s),{s,0,x}]), x)",
        "Integrate(x^2*Inactive(Integrate)[Cos(s^3),{s,0,x}], x)"};
    for (String integral : integrals) {
      String result = evaluator.eval(integral).toString();
      assertFalse(result.contains("Rubi`"), integral + " => " + result);
    }
    // the derivative of the inert integral is a factor of the integrand
    check("Integrate(w(x)*E^(2*Inactive(Integrate)[w(s),{s,0,x}]), x)", //
        "E^(2*Inactive(Integrate)[w(s),{s,0,x}])/2");
    check("Integrate(Inactive(Integrate)[w(s),{s,0,x}]^2*w(x), x)", //
        "Inactive(Integrate)[w(s),{s,0,x}]^3/3");
    // a limit which is not the variable: a constant factor
    check("Integrate(Inactive(Integrate)[Cos(s^3),{s,0,b}]*x, x)", //
        "1/2*x^2*Inactive(Integrate)[Cos(s^3),{s,0,b}]");
  }

  @Test
  public void testIntegratePiecewiseFactorDeclines() {
    // used to leak Rubi's utility function into the unevaluated integral:
    // Integrate(E^t*Piecewise({{2,0<=t<=1}},Rubi`trigsimplifyrecur(0)),t).
    // TrigSimplifyRecur maps itself over the arguments of the HoldAll Piecewise, where the calls
    // are never evaluated.
    String[] integrals = {"Integrate(E^t*Piecewise({{2,0<=t<=1}},0), t)",
        "Integrate(Log(t)*Piecewise({{2,0<=t<=1}},3), t)"};
    for (String integral : integrals) {
      String result = evaluator.eval(integral).toString();
      assertFalse(result.contains("Rubi`"), integral + " => " + result);
    }
    // the continuous antiderivative, branch by branch
    check("Integrate(E^t*Piecewise({{2,0<=t<=1}},0), t)", //
        "Piecewise({{0,t<=0},{-2+2*E^t,0<t<=1}},-2+2*E)");
    // the rules used to return part of an antiderivative around the leaked integral
    check("Integrate(Log(t)*Piecewise({{2,0<=t<=1}},3), t)", //
        "Piecewise({{3*(-t+t*Log(t)),t<=0},{2*(-t+t*Log(t)),0<t<=1}},1+3*(-t+t*Log(t)))");
    check("Integrate(x*Piecewise({{Sin(x),x<1}},Cos(x)), x)", //
        "Piecewise({{-x*Cos(x)+Sin(x),x<=1}},-2*Cos(1)+Cos(x)+x*Sin(x))");
  }

  @Test
  public void testIntegrateMessage() {
    // message Integrate: Invalid integration variable or limit(s) in {x}.
    check("Integrate(x^2,{x})", //
        "Integrate(x^2,{x})");
    check("Integrate(Cos(x^3), x)", //
        "(-x*Gamma(1/3,-I*x^3))/(6*(-I*x^3)^(1/3))+(-x*Gamma(1/3,I*x^3))/(6*(I*x^3)^(1/3))");
    // used to leak Rubi's internal substitution wrapper into the answer:
    // 100000/123787*Rubi`subst[Integrate(Round(m,1/100),m),m,154439/125000+123787/100000*m].
    // A rule rewrote the integrand and the sub-integral stayed unevaluated, so Rubi`subst survived
    // into a result the caller can neither use nor feed back in; the unevaluated integral is
    // returned instead - like the two neighbouring cases here.
    check("Integrate(Round(1.235512+1.23787m, 0.01),m)", //
        "Integrate(Round(1.23551+1.23787*m,0.01),m)");
    check("Integrate(Tan(x),Cos(x))", //
        "Integrate(Tan(x),Cos(x))");

  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateIncomplete() {
    check("Integrate(Csch(x)/x,x)", //
        "Integrate(Csch(x)/x,x)");
    check("Integrate((Sinh(x)-x)/(x^2*Sinh(x)),x)", //
        "-1/x-Integrate(Csch(x)/x,x)");
    check("Refine(Integrate(Abs(E+Pi*x^(-8)),x), Element(x,Reals))", //
        "-Pi/(7*x^7)+E*x");

    check("Refine(Integrate(Abs(Pi+42*x^6),x), Element(x,Reals))", //
        "Pi*x+6*x^7");
    // sign-indefinite argument (root at x^6 == Pi/42) - dropping Abs() would be wrong here
    check("Refine(Integrate(Abs(-Pi+42*x^6),x), Element(x,Reals))", //
        "Integrate(Abs(-Pi+42*x^6),x)");
    // antiderivatives are real and continuous at the root -Pi/E resp. -2/E
    check("Refine(Integrate(Abs(E+Pi*x^(-1)),x), Element(x,Reals))", //
        "Piecewise({{-E*x+2*Pi*(-2+Log(Pi))-Pi*Log(Abs(x)),-Pi/E<x&&x<=0}},E*x+Pi*Log(Abs(x)))");
    check("Refine(Integrate(Abs(E+2*x^(-1)),x), Element(x,Reals))", //
        "Piecewise({{-E*x+4*(-2+Log(2))-2*Log(Abs(x)),-2/E<x&&x<=0}},E*x+2*Log(Abs(x)))");
  }

  @Test
  public void testIntegratePiecewiseDefinite() {
    // the interval is split at the break points and the active branches are integrated
    check("Integrate(Piecewise({{0, x < 0}}, Pi), {x,-Pi,Pi})", //
        "Pi^2");
    check("Integrate(Piecewise({{0, x < 0}}, Pi*Sin(3*x)), {x,-Pi,Pi})", //
        "2/3*Pi");
    check("Integrate(UnitStep(x)*Pi*Sin(3*x), {x,-Pi,Pi})", //
        "2/3*Pi");
    check("Integrate(Abs(x)*Cos(3*x), {x,-Pi,Pi})", //
        "-4/9");
    // the pole of Tan at Pi/2 is a break point although it's no zero of a denominator
    check("Integrate(Sign(Tan(x)), {x,0,3})", //
        "-3+Pi");
    check("Integrate(Sign(Sin(x)), {x,0,10})", //
        "-10+4*Pi");
    // the jumps of Floor, Ceiling, Round, FractionalPart of a linear argument are break points
    check("Integrate(Abs(Floor(x)-1), {x,0,3})", //
        "2");
    check("Integrate(Floor(x), {x,0,3})", //
        "3");
    check("Integrate(Floor(2*x+1/3)*x, {x,-1,2})", //
        "139/24");
    check("Integrate(Round(x), {x,0,3})", //
        "9/2");
    check("Integrate(FractionalPart(x), {x,-1,5/2})", //
        "5/8");
    check("Integrate(Ceiling(x/3)^2, {x,0,7})", //
        "24");
    check("Integrate(Sign(Floor(x)-2)*x, {x,0,4})", //
        "3/2");
    check("Integrate(UnitStep(Floor(x)-1)*x, {x,0,3})", //
        "4");
    // jumps of a polynomial argument: the zeros of x^2-k
    check("Integrate(Floor(x^2), {x,0,2})", //
        "5-Sqrt(2)-Sqrt(3)");
    check("Integrate(Round(x^2-x), {x,-1,2})", //
        "6-Sqrt(3)-Sqrt(7)");
    // infinitely many jumps
    check("Integrate(Floor(x), {x,0,Infinity})", //
        "Integrate(Floor(x),{x,0,Infinity})");
    check("Integrate(HeavisideTheta(x-1)*x^2, {x,0,3})", //
        "26/3");
    check("Integrate(Sign(x-1/2)*x, {x,0,1})", //
        "1/4");
    check("Integrate(Max(x,1-x), {x,0,1})", //
        "3/4");
    check("Integrate(Min(x^2,x), {x,0,2})", //
        "11/6");
    check("Integrate(Abs(x^2-2*x), {x,-10,10})", //
        "2008/3");
    // break points from a transcendental argument
    check("Integrate(Abs(Sin(x)), {x,0,10})", //
        "7+Cos(10)");
    check("Integrate(UnitStep(x)*E^(-x), {x,-Infinity,Infinity})", //
        "1");
    check("Integrate(Piecewise({{x^2,x<1/3},{1-x,x>=1/3}}),{x,0,1})", //
        "19/81");
    // nested piecewise functions
    check("Integrate(Piecewise({{Abs(x), x<1}}, Max(x,2)), {x,-1,3})", //
        "11/2");
    // reversed limits
    check("Integrate(Abs(x), {x,1,-2})", //
        "-5/2");

    // one symbolic break point: the cases of its position are combined with UnitStep
    check("Integrate(UnitStep(x-a)*x, {x,0,1})", //
        "1/2*UnitStep(1-a)*(1-a^2+a^2*UnitStep(-a))");
    check("Integrate(UnitStep(x-a)*x, {x,0,1}, Assumptions -> 0<a<1)", //
        "1/2-a^2/2");
    check("Integrate(UnitStep(x-a)*x, {x,0,1}, Assumptions -> a>2)", //
        "0");

    check("Integrate(UnitStep(x-a)*E^(-x), {x,0,Infinity})", //
        "(1+(-1+E^a)*UnitStep(-a))/E^a");
    // without UnitStep the cases are returned as a Piecewise
    check("Integrate(Max(x,a), {x,0,2})", //
        "Piecewise({{2,a<=0},{2*a,a>=2}},1/2*(4+a^2))");
    // Piecewise({{1/3,a>0},{1/2,a<=-1/2},{(1+2*a)^3/3,a==0}},(1+6*a^2+8*a^3)/3)
    check("Integrate(Piecewise({{x^2, x<2*a+1}}, x), {x,0,1})", //
        "Piecewise({{1/2,a<=-1/2},{1/3,a>=0}},1/3*(1+6*a^2+8*a^3))");
    // ConditionalExpression(1/2*(-((-1+a)*Abs(1-a))+a*Abs(a)),a==1||(-1+a)^2>=0)
    check("Integrate(Abs(x-a), {x,0,1})", //
        "Piecewise({{1/2*(1-2*a),a<=0},{1/2*(-1+2*a),a>=1}},1/2*(1-2*a+2*a^2))");
    // compare with the integrals for numeric values of the parameter
    check(
        "Simplify(Table((Integrate(UnitStep(x-a)*x, {x,0,1}) /. a -> v) - Integrate(UnitStep(x-v)*x, {x,0,1}), {v, {-1, 1/2, 2}}))", //
        "{0,0,0}");
    check(
        "Simplify(Table((Integrate(Abs(x-a), {x,0,1}) /. a -> v) - Integrate(Abs(x-v), {x,0,1}), {v, {-1, 1/2, 2}}))", //
        "{0,0,0}");
    check(
        "Simplify(Table((Integrate(Max(x,a), {x,0,2}) /. a -> v) - Integrate(Max(x,v), {x,0,2}), {v, {-1, 1/2, 2}}))", //
        "{0,0,0}");
    check(
        "Simplify(Table((Integrate(Piecewise({{x^2, x<2*a+1}}, x), {x,0,1}) /. a -> v) - Integrate(Piecewise({{x^2, x<2*v+1}}, x), {x,0,1}), {v, {-1, 1/2, 2}}))", //
        "{0,0,0}");
    check(
        "Simplify(Table((Integrate(UnitStep(x-a)*Abs(x-1/2), {x,0,1}) /. a -> v) - Integrate(UnitStep(x-v)*Abs(x-1/2), {x,0,1}), {v, {-1, 1/2, 2}}))", //
        "{0,0,0}");
    check(
        "Simplify(Table((Integrate(UnitStep(x-a)*E^(-x), {x,0,Infinity}) /. a -> v) - Integrate(UnitStep(x-v)*E^(-x), {x,0,Infinity}), {v, {-1, 1/2, 2}}))", //
        "{0,0,0}");
    // several symbolic break points or a condition on the parameter alone
    check("Integrate(UnitStep(x-a)*UnitStep(x-b), {x,0,1})", //
        "Integrate(UnitStep(-a+x)*UnitStep(-b+x),{x,0,1})");
    check("Integrate(Piecewise({{x, x<a && a>1/2}}, 0), {x,0,1})", //
        "Integrate(Piecewise({{x,x<a&&a>1/2}},0),{x,0,1})");
    // a piece which doesn't converge: Integrate::idiv for the whole integral
    // Integrate: Integral of 1/Abs(x) does not converge on {x,-1,1}.
    check("Integrate(Abs(1/x),{x,-1,1})", //
        "Integrate(1/Abs(x),{x,-1,1})");
    check("Integrate(1/Abs(x),{x,0,2})", //
        "Integrate(1/Abs(x),{x,0,2})");
    check("Integrate(Sign(x)/x,{x,-3,1})", //
        "Integrate(Sign(x)/x,{x,-3,1})");
    check("Integrate(UnitStep(x)/x,{x,-2,1})", //
        "Integrate(UnitStep(x)/x,{x,-2,1})");
    check("Integrate(x-Abs(1/x),{x,-1,1})", //
        "Integrate(x-1/Abs(x),{x,-1,1})");
    check("Integrate(UnitStep(x-1),{x,0,Infinity})", //
        "Integrate(UnitStep(-1+x),{x,0,Infinity})");
    // pieces which diverge to Infinity and -Infinity, and a pole inside a piece
    check("Integrate(Abs(x)/x^3,{x,-1,1})", //
        "Integrate(Abs(x)/x^3,{x,-1,1})");
    check("Integrate(Abs(x)/(x-1/3)^2,{x,-1,1})", //
        "Integrate(Abs(x)/(1/3-x)^2,{x,-1,1})");
    check("Integrate(Abs(x)/(x-1/2),{x,-1,1})", //
        "Integrate(Abs(x)/(-1/2+x),{x,-1,1})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrate() {

    // a condition which isn't an interval of x: branch by branch
    check("Integrate(Piecewise({{1/(2 x^2), Abs(x) > 1} },4),x)", //
        "Piecewise({{-1/(2*x),Abs(x)>1}},4*x)");
    // the antiderivative is continuous at the break points
    check("Integrate(Piecewise({{x^2, x <= 0}, {x, x > 0}}),x)", //
        "Piecewise({{x^3/3,x<=0}},x^2/2)");


    // u*Abs(u)/(2*l1) is the antiderivative of Abs(u), u==l0+l1*x, which is continuous through
    // the root of u - definite integrals across the kink stay correct:
    // Integrate(Abs(E+2*x),{x,-E,0}) == E^2/2
    check("Refine(Integrate(Abs(E+2*x),x), Element(x,Reals))", //
        "1/4*(E+2*x)*Abs(E+2*x)");
    check("Refine(Integrate(Abs(E+Pi*x),x), Element(x,Reals))", //
        "((E+Pi*x)*Abs(E+Pi*x))/(2*Pi)");
    check("N(Refine(Integrate(Abs(E+2*x),{x,-E,0}), Element(x,Reals)))", //
        "3.69453");
    // without sign information about a and b the integral stays unevaluated
    check("Refine(Integrate(Abs(a+b*x),x), Element(x,Reals))", //
        "Integrate(Abs(a+b*x),x)");
    check("Refine(Integrate(Abs(x),x), Element(x,Reals))", //
        "1/2*x*Abs(x)");
    check("Refine(Integrate(Abs(t+1),t), Element(t,Reals))", //
        "1/2*(1+t)*Abs(1+t)");
    check("Refine(Integrate(Abs(x^3),x), Element(x,Reals))", //
        "1/4*x^3*Abs(x)");
    check("Refine(Integrate(Abs(x^2),x), Element(x,Reals))", //
        "x^3/3");
    check("Refine(Integrate(Abs(x^4),x), Element(x,Reals))", //
        "x^5/5");

    check("Refine(Integrate(Abs(x^(-1)),x), Element(x,Reals))", //
        "Log(Abs(x))*Sign(x)");
    check("Refine(Integrate(Abs(x^(-5)),x), Element(x,Reals))", //
        "-Abs(x)/(4*x^5)");
    check("Refine(Integrate(Abs(x^(-7)),x), Element(x,Reals))", //
        "-Abs(x)/(6*x^7)");

    check("Refine(Integrate(Abs(x^(-2)),x), Element(x,Reals))", //
        "-1/x");
    check("Refine(Integrate(Abs(x^(-4)),x), Element(x,Reals))", //
        "-1/(3*x^3)");
    check("Refine(Integrate(Abs(x^(-6)),x), Element(x,Reals))", //
        "-1/(5*x^5)");

    // see github #155
    check("Integrate(x^2,{x,-2,2})", //
        "16/3");
    check("Integrate((x-1)^2,{x,-2,2})", //
        "28/3");
    check("Integrate(x^3,{x,-2,2})", //
        "0");
    check("Integrate((x-1)^3,{x,-2,2})", //
        "-20");

    // see github #153
    check("Integrate(E^(-x^2.0),{x,-1/2,1/2})", //
        "0.922562");
    check("Integrate(E^(-x^2.0),{x,-1/2,1/2}) //N", //
        "0.922562");
    check("N(Integrate(E^(-x^2),{x,-1/2,1/2}))", //
        "0.922562");

    check("Integrate(Log(x^3)/E^(2+x),{x,1,2})", //
        "(3*ExpIntegralEi(-2))/E^2+(-3*ExpIntegralEi(-1))/E^2-Log(8)/E^4");
    // check("Limit(1/9*x*(9-x^2)^(3/2)*Hypergeometric2F1(1,2,3/2,x^2/9),x->3)", //
    // "");

    // see github #128
    // check("Apart(a/((8/3*a*b^(2/3)-16/9*b)^2*(4/3*a*b^(2/3)+16/9*b)))", //
    // "a/(a^3-4/3*a*b^(2/3)+16/27*b)");
    // the Rubi 4.17.3 rules return the first summand already reduced;
    // Simplify(old - new) == 0, and the check below differentiates exactly this form
    check("Integrate(a/(a^3-4/3*a*b^(2/3)+16/27*b),a)", //
        "-1/(3*a-2*b^(1/3))+Log(3*a-2*b^(1/3))/(3*b^(1/3))-Log(3*a+4*b^(1/3))/(3*b^(1/3))");
    check(
        "Simplify(D(-1/(3*a-2*b^(1/3))+Log(3*a-2*b^(1/3))/(3*b^(1/3))-Log(3*a+4*b^(1/3))/(3*b^(1/3)),a))", //
        "(27*a)/(27*a^3-36*a*b^(2/3)+16*b)"); // "3/(3*a-2*b^(1/3))^2+1/(3*a*b^(1/3)-2*b^(2/3))-1/(3*a*b^(1/3)+4*b^(2/3))");
    // expensive JUnit test
    // check("Integrate(((a+b)/(a^(1/3)+b^(1/3))-(a*b)^(1/3))/(a^(1/3)-b^(1/3))^2,a)", //
    // "a+3/2*a^(2/3)*b^(1/3)+6*a^(1/3)*b^(2/3)+(-3*b^(4/3))/(a^(1/3)-b^(1/3))-3/2*a^(1/\n" +
    // "3)*(a*b)^(1/3)-6*b^(1/3)*(a*b)^(1/3)+(3*b*(a*b)^(1/3))/(a^(1/3)*(a^(1/3)-b^(1/3)))+\n" +
    // "3*b*Log(a^(1/3)-b^(1/3))+(-9*b^(2/3)*(a*b)^(1/3)*Log(a^(1/3)-b^(1/3)))/a^(1/3)-3*b*Log(a^(\n"
    // +
    // "1/3)+b^(1/3))+3*b*Log(a-a^(2/3)*b^(1/3)-a^(1/3)*b^(2/3)+b)");

    // see github #120
    check("Integrate(Ln(x)^2, x)", //
        "2*x-2*x*Log(x)+x*Log(x)^2");
    check("Integrate(Ln(x)^2, {x,0,2})", //
        "4-4*Log(2)+2*Log(2)^2");
    checkNumeric("Integrate(Ln(x)^2, {x,0,2}) // N", //
        "2.1883173055966214");
    checkNumeric("NIntegrate(Ln(x)^2, {x,0,2}) // N", //
        "2.188317305596199");

    // see github #116
    // should give (2*ArcTan((1 + 2*x)/Sqrt(3)))/Sqrt(3)
    check(" Integrate(1/(x^2+x+1),x) ", //
        "(2*ArcTan((1+2*x)/Sqrt(3)))/Sqrt(3)");

    // see github #109
    check("Int(1/Sqrt(9*x^4+1),{x,0,999})//N", //
        "1.07012");
    check("Integrate(x^n,x)", //
        "x^(1+n)/(1+n)");
    check("Integrate(x^n,{x,0,1})", //
        "ConditionalExpression(1/(1+n),Re(n)>-1)");
    // https://github.com/RuleBasedIntegration/Rubi/issues/12
    // the Rubi 4.17.3 rules distribute the leading I; Simplify(old - new) == 0
    check("Integrate(Tan(Log(x)),x)", //
        "-I*x+I*2*x*Hypergeometric2F1(-I*1/2,1,1-I*1/2,-x^(I*2))");

    check("Integrate(5*E^(3*x),{x,2,a})", //
        "1/3*(-5*E^6+5*E^(3*a))");
    check("Integrate(Sqrt(9-x^2),x)", //
        "1/2*x*Sqrt(9-x^2)+9/2*ArcSin(x/3)");
    check("Integrate(Sqrt(9-x^2),{x,0,3})", //
        "9/4*Pi");
    check("Integrate({Sin(x),Cos(x)},x)", //
        "{-Cos(x),Sin(x)}");
    check("Integrate({Sin(x),Cos(x)},{x,a,b})", //
        "{Cos(a)-Cos(b),-Sin(a)+Sin(b)}");
    check("Integrate(2*x,x)", //
        "x^2");
    check("Integrate(Tan(x) ^ 5, x)", //
        "-Log(Cos(x))-Tan(x)^2/2+Tan(x)^4/4");
    check("Integrate(x*Sin(x),{x,1.0,2*Pi})", //
        "-6.58435");

    // check("Integrate(x/(1+x+x^7),x)", "");
    check("Integrate(1/y(x)^2,y(x))", //
        "-1/y(x)");
    check("Integrate(f(x,y),x)", //
        "Integrate(f(x,y),x)");
    check("Integrate(f(x,x),x)", //
        "Integrate(f(x,x),x)");

    if (Config.PROFILE_MODE) {
      BuiltinFunctionCalls.printStatistics();
    }
  }

  @Test
  public void testNIntegrateComplex() {
    checkNumeric("NIntegrate(Sqrt(x), {x, I, 3-I})", //
        "3.792139934711127+I*(-2.2113136245269325)");
    checkNumeric(
        "NIntegrate(1.25+I*2.0+(-3.25+I*0.125)*x+(I*3.0)*x^2,{x, -1.75+I*4.0, 1.5+I*(-12.0)})", //
        "-1427.4921875+I*(-709.06640625)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateProductOfLogsOfProportionalLinears() {
    // the substitution d+e*x -> x applies when g+h*x is a multiple of d+e*x, not when only the
    // constant terms are proportional
    check("Simplify(D(Integrate(Log(2-3*x)*Log(1+2*x),x),x)-Log(2-3*x)*Log(1+2*x))", //
        "0");
    check("Simplify(D(Integrate(Log(4+6*x)*Log(2+3*x)^2,x),x)-Log(4+6*x)*Log(2+3*x)^2)", //
        "0");
  }

  @Test
  public void testNIntegrateTinyIntegrand() {
    // the default absolute goal is relative to the integrand's size, and the value is rounded to
    // significant digits
    checkNumeric("NIntegrate(10^-35/(10^-6+x^2), {x, -1, 1})", //
        "3.13959265425646E-32");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateExponentialOverPeriod() {
    // z == E^(I*t) on the unit circle: 2*Pi*I times the residue at 0 of an integrand which is
    // analytic off the origin, where the antiderivative of ExpIntegralEi jumps across its cut
    check("Integrate(Exp(2*Exp(I*t)), {t, 0, 2*Pi})", //
        "2*Pi");
    check("Integrate(Exp(Exp(-I*t))*Exp(3*I*t), {t, 0, 2*Pi})", //
        "Pi/3");
    check("Integrate(Exp(b*Cos(t)), {t, 0, 2*Pi})", //
        "2*Pi*BesselI(0,b)");
    // a pole of the rational factor at 3: declined
    check("Integrate(Exp(Exp(I*t))/(3-Exp(I*t)), {t, 0, 2*Pi})", //
        "Integrate(E^E^(I*t)/(3-E^(I*t)),{t,0,2*Pi})");
  }

  @Test
  public void testNIntegrateComplexValuedIntegrand() {
    // real limits, an integrand with complex values: the real and imaginary parts are integrated
    // numerically, not through an antiderivative which jumps across a branch cut
    checkNumeric("Chop(NIntegrate(Exp(3*Exp(I*t)), {t, 0, 2*Pi}))", //
        "6.2831853071795685");
    checkNumeric("Chop(NIntegrate(Exp(Exp(-I*t))*Exp(2*I*t), {t, 0, 2*Pi}))", //
        "3.141592653589793");
    checkNumeric("NIntegrate(Sqrt(x-2), {x, 0, 3})", //
        "0.6666666666666665+I*1.8856180831641272");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNIntegrate() {
    checkNumeric(
        "NIntegrate(ln(x^2), {x, -5, 99}, Method->Romberg, MaxPoints->400, MaxIterations->10000000)", //
        "717.9282476448197");

    // avoid Indeterminate at 0
    checkNumeric("NIntegrate(1/Sqrt(x), {x, 0.001, 1}, Method -> \"GaussLobattoRule\")", //
        "1.9367544467966324");
    checkNumeric("NIntegrate(1/Sqrt(x), {x, 0.001, 1}, Method -> \"NewtonCotesRule\")", //
        "1.936754446797901");
    checkNumeric("NIntegrate(Sqrt(x), {x, 0, 1}, Method -> \"ClenshawCurtisRule\")", //
        "0.6666666666773636");

    // "tanh-sinh" strategy
    checkNumeric("NIntegrate(Exp(x)/x, {x, -Infinity, -1}, Method ->DoubleExponential)", //
        "-0.2193839343955203");
    // message NIntegrate failed to converge after 1000 refinements in x in the region
    // {-Infinity,-1}.
    checkNumeric("NIntegrate(x, {x, -Infinity, -1}, Method ->DoubleExponential)", //
        "NIntegrate(x,{x,-Infinity,-1},Method->doubleexponential)");

    // https://github.com/Hipparchus-Math/hipparchus/issues/279
    checkNumeric("NIntegrate(Exp(-x),{x,0,Infinity})", //
        "1.0");
    checkNumeric("NIntegrate(Exp(-x^2),{x,0,Infinity})", //
        "0.8862269254527579");
    checkNumeric("NIntegrate(Exp(-x^2),{x,-Infinity,Infinity})", //
        "1.772453850905516");

    // integrable singularity at x==0
    // exact 2 - the QUADPACK extrapolation
    checkNumeric("NIntegrate(1/Sqrt(x),{x,0,1}, Method->GaussKronrod)", //
        "2.0000000000000004");
    checkNumeric("NIntegrate(1/Sqrt(x),{x,0,1}, Method->LegendreGauss )", //
        "1.9913364016175945");
    checkNumeric("NIntegrate(Cos(200*x),{x,0,1}, Method->GaussKronrod)", //
        "-0.0043664864860701");
    checkNumeric("NIntegrate(Cos(200*x),{x,0,1}, Method->LegendreGauss )", //
        "-0.0043664864860699");

    // github #150
    // NIntegrate: (method=LegendreGauss) 1,001 is larger than the maximum (1,000)
    checkNumeric("NIntegrate(1/x, {x, 0, 1}, MaxPoints->1001)", //
        "NIntegrate(1/x,{x,0,1},MaxPoints->1001)");
    // wrong result
    checkNumeric("NIntegrate(1/x, {x,0,5}, Method->LegendreGauss)", //
        "10.374755035279286");

    // github #61
    // these methods correctly show "NIntegrate(method=method-nsme) maximal count (xxxxx) exceeded"
    checkNumeric("NIntegrate(1/x, {x,0,5}, Method->Romberg)", //
        "NIntegrate(1/x,{x,0,5},Method->romberg)");
    checkNumeric("NIntegrate(1/x, {x,0,5}, Method->Simpson)", //
        "NIntegrate(1/x,{x,0,5},Method->simpson)");
    checkNumeric("NIntegrate(1/x, {x,0,5}, Method->Trapezoid)", //
        "NIntegrate(1/x,{x,0,5},Method->trapezoid)");

    // github #26
    checkNumeric(
        "NIntegrate(ln(x^2), {x, -5, 99}, Method->Romberg, MaxPoints->400, MaxIterations->10000000)", //
        "717.9282476448197");

    checkNumeric("NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1})", //
        "-0.0208333333333333");
    // LegendreGauss is default method
    checkNumeric("NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method->LegendreGauss)", //
        "-0.0208333333333333");
    checkNumeric("NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method->Simpson)", //
        "-0.0208333320915699");
    checkNumeric("NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method->Trapezoid)", //
        "-0.0208333271245165");
    checkNumeric(
        "NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method->Trapezoid, MaxIterations->5000)", //
        "-0.0208333271245165");
    checkNumeric("NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method->Romberg)", //
        "-0.0208333333333333");
    checkNumeric("NIntegrate (x, {x, 0,2}, Method->Simpson)", //
        "2.0");
    // the exact value is 0; the rounding noise of the quadrature differs between platforms
    checkNumeric("Chop(NIntegrate(Cos(x), {x, 0, Pi}))", //
        "0");
    checkNumeric("NIntegrate(1/Sin(Sqrt(x)), {x, 0, 1}, PrecisionGoal->10)", //
        "2.1195255867");
  }

  @Test
  public void testNIntegrateOscillatory() {
    // check("Limit(Erfi((-1)^(1/4)*x),x->Infinity)", //
    // "I");
    check("Limit(Erfi((-1)^(1/4)*x),x->-Infinity)", //
        "-I");
    check("Limit(Erfi((-1)^(1/4)*x),x->Infinity)", //
        "I");
    check("Integrate(Exp(I*x^2), {x, -Infinity, Infinity})", //
        "(-1)^(1/4)*Sqrt(Pi)");

    check("NIntegrate(Cos(x^2),{x,-Infinity,Infinity})", //
        "1.25331");
    check("NIntegrate(Cos(x^2),{x,0,Infinity})", //
        "0.626657");
  }

  @Test
  public void testSystem171() {
    check("N(Integrate(Sin(x),x))", //
        "-Cos(x)");
    check("N(Sin(x))", //
        "Sin(x)");
    check("Cancel((1*x+1/2*2)^((-1)*2)*1^(-1)^(-1))", //
        "1/(1+x)^2");
    check("Integrate(1/(a+b*x),x)", //
        "Log(a+b*x)/b");
    check("Integrate((a+b*x)^(1/3),x)", //
        "3/4*(a+b*x)^(4/3)/b");
  }

  @Test
  public void testSystem171a() {
    check("Integrate(1/(x^5+x-7),x)", //
        "RootSum(-7+#1+#1^5&,Log(x-#1)/(1+5*#1^4)&)");

    check("Rubi`PolyQ(x/(2*Sqrt(2)),x,1)", //
        "True");
    check("Rubi`PolyQ((2+2*x)/(2*Sqrt(2)),x)", //
        "True");
    // check("Rubi`PolyQ(2+2 *x,x,1)", //
    // "True");
    // check("Rubi`PolyQ(-(ArcTan((1+x)/Sqrt(2))/(2 Sqrt(2))),x )", //
    // "True");
    check("Rubi`substaux(-ArcTan(x/(2*Sqrt(2)))/(2*Sqrt(2)),x,2+2*x,True)", //
        "-ArcTan((1+x)/Sqrt(2))/(2*Sqrt(2))");
    check("Integrate((x^2+2*x+3)^(-1),x)", //
        "ArcTan((1+x)/Sqrt(2))/Sqrt(2)");

    check("Integrate((x-2)^(-3),x)", "-1/(2*(2-x)^2)");
    check("D(-1/(2*(2-x)^2),x)", "-1/(2-x)^3");
    check("Integrate(Log(x)*x^2,x)", //
        "-x^3/9+1/3*x^3*Log(x)");
    // check("Integrate((x^2+1)*Log(x),x)", //
    // "-x-x^3/9+x*Log(x)+1/3*x^3*Log(x)");
    // "1/3*(-3*x-x^3/3)+1/3*(3*x+x^3)*Log(x)");
    check("Simplify(D(ArcTan((2*x-1)*3^(-1/2))*3^(-1/2)+1/6*Log(x^2-x+1)-1/3*Log(x+1),x))",
        "x/(1+x^3)");

    check("Integrate(x/(x^3+1),x)", //
        "ArcTan((-1+2*x)/Sqrt(3))/Sqrt(3)-Log(1+x)/3+Log(1-x+x^2)/6");
    // check("Simplify(D(ArcTan((2*x-1)*3^(-1/2))*3^(-1/2)+1/6*Log(x^2-x+1)-1/3*Log(x+1),x))",
    // "x*(x^3+1)^(-1)");
    check("Integrate(x*Log(x),x)", //
        "-x^2/4+1/2*x^2*Log(x)");
    check("D(-1/2*Log(x)*x^2+3/4*x^2+x*(x*Log(x)-x),x)", //
        "x*Log(x)");
    check("integrate(x*Exp(-x^2),x)", //
        "-1/(2*E^x^2)");
    check("D(-Gamma(1,x^2)/2, x)", //
        "x/E^x^2");
    check("Simplify(x*E^(-x^2))", //
        "x/E^x^2");

    check("Integrate(x^a,x)", //
        "x^(1+a)/(1+a)");
    check("Integrate(a^x,x)", //
        "a^x/Log(a)");
    check("Integrate(x^(-1),x)", //
        "Log(x)");
    check("Integrate(x^a,x)", //
        "x^(1+a)/(1+a)");
    check("Integrate(x^10,x)", //
        "x^11/11");
    check("Simplify(1/2*(2*x+2))", //
        "1+x");
    check("Simplify(1/2*(2*x+2)*(1/2)^(1/2))", //
        "(1+x)/Sqrt(2)");
    check("Simplify(Integrate((8*x+1)/(x^2+x+1)^2,x))", //
        "-(5+2*x)/(1+x+x^2)+(-4*ArcTan((1+2*x)/Sqrt(3)))/Sqrt(3)");

    check("Apart(1/(x^3+1))", //
        "1/(3*(1+x))+(2-x)/(3*(1-x+x^2))");
    check("Integrate(1/(x^5+x-7),x)", //
        "RootSum(-7+#1+#1^5&,Log(x-#1)/(1+5*#1^4)&)");
    check("Integrate(1/(x-2),x)", //
        "Log(-2+x)");
    check("Integrate((x-2)^(-2),x)", //
        "1/(2-x)");

    check("Integrate(1/(x^2+1),x)", //
        "ArcTan(x)");
    check("Integrate((2*x+5)/(x^2-2*x+5),x)", //
        "7/2*ArcTan(1/2*(-1+x))+Log(5-2*x+x^2)");
    check("Integrate((8*x+1)/(x^2+2*x+1),x)", //
        "7/(1+x)+8*Log(1+x)");
  }

  @Test
  public void testSystem171b() {
    // check("D(2*E^x-Gamma(3,-x),x)", //
    // "2*E^x-E^x*x^2");

    // check("Simplify(Integrate(1/3*(2-x)*(x^2-x+1)^(-1),x))",
    // "ArcTan((2*x-1)*3^(-1/2))*3^(-1/2)-1/6*Log(x^2-x+1)");
    check("Integrate(1/3*(2-x)*(x^2-x+1)^(-1)+1/3*(x+1)^(-1),x)", //
        "ArcTan((-1+2*x)/Sqrt(3))/Sqrt(3)+Log(1+x)/3-Log(1-x+x^2)/6");
    check("Integrate(E^x*(2-x^2),x)", //
        "2*E^x*x-E^x*x^2");
    check("D(2*E^x-Gamma(3,-x),x)", //
        "2*E^x-E^x*x^2");
    check("D(-x-Gamma(2,-3*Log(x))/9+x*Log(x),x)", //
        "Log(x)+x^2*Log(x)");

    check("Apart(2*x^2/(x^3+1))", //
        "2/(3*(1+x))+2/3*(-1+2*x)/(1-x+x^2)");

    check("Integrate(2*x^2/(x^3+1),x)", //
        "2/3*Log(1+x^3)");
    check("Integrate(Sin(x)^3,x)", //
        "-Cos(x)+Cos(x)^3/3");

    check("Integrate(Cos(2*x)^3,x)", //
        "Sin(2*x)/2-Sin(2*x)^3/6");
    check("Integrate(x,x)", //
        "x^2/2");
    check("Integrate(2*x,x)", //
        "x^2");
    check("Integrate(h(x),x)", //
        "Integrate(h(x),x)");
    check("Integrate(f(x)+g(x)+h(x),x)", //
        "Integrate(f(x),x)+Integrate(g(x),x)+Integrate(h(x),x)");
    check("Integrate(Sin(x),x)", //
        "-Cos(x)");
    check("Integrate(Sin(10*x),x)", //
        "-Cos(10*x)/10");
    check("Integrate(Sin(Pi+10*x),x)", //
        "Cos(10*x)/10");
    check("Integrate(E^(a*x),x)", //
        "E^(a*x)/a");
    check("Integrate(x*E^(a*x),x)", //
        "-E^(a*x)/a^2+(E^(a*x)*x)/a");
    check("Integrate(x*E^x,x)", //
        "-E^x+E^x*x");
    check("Integrate(x^2*E^x,x)", //
        "2*E^x-2*E^x*x+E^x*x^2");
    check("Integrate(x^2*E^(a*x),x)", //
        "(2*E^(a*x))/a^3+(-2*E^(a*x)*x)/a^2+(E^(a*x)*x^2)/a");
    check("Integrate(x^3*E^(a*x),x)", //
        "(-6*E^(a*x))/a^4+(6*E^(a*x)*x)/a^3+(-3*E^(a*x)*x^2)/a^2+(E^(a*x)*x^3)/a");
    check("(-1.0)/48", //
        "-0.0208333");

    // to low max points
    checkNumeric("NIntegrate(1/(x^2), {x, 1, 1000}, Method->LegendreGauss, MaxPoints->7)", //
        "0.1045310822478281");
    checkNumeric("NIntegrate(1/(x^2), {x, 1, 1000}, Method->LegendreGauss, MaxPoints->100)", //
        "0.9988852159737875");

    checkNumeric("NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1),{x,0,1},Method->Trapezoid)", //
        "-0.0208333271245165");
    // fallback to symbolic integration
    checkNumeric(
        "NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1),{x,0,1},Method->Simpson, MaxIterations->10)", //
        "-0.0208333333333333");
    checkNumeric("NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1),{x,0,1},Method->Simpson)", //
        "-0.0208333320915699");

    checkNumeric(
        "NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1),{x,0,1},Method->Romberg, MaxIterations->10)", //
        "-0.0208333333333333");
    checkNumeric("NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1),{x,0,1},Method->Romberg)", //
        "-0.0208333333333333");
    checkNumeric("NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1),{x,0,1})", //
        "-0.0208333333333333");
  }

  // @Test
  // public void testSystem171c() {
  // check("Integrate(ArcCoth(x^16)^2,x)", //
  // "1");
  // }

  @Test
  @Tag(TestTags.SLOW)
  public void testSystem172() {
    check("Cos((a-b)*x)/(2*(a-b))-Cos((a+b)*x)/(2*(a+b))", //
        "Cos((a-b)*x)/(2*(a-b))-Cos((a+b)*x)/(2*(a+b))");
    check("Integrate(Cos(a*x)*Sin(b*x),x)", //
        "Cos((a-b)*x)/(2*(a-b))-Cos((a+b)*x)/(2*(a+b))");
    check("Integrate(Cos(a*x)*Sin(b*x),x)", //
        "Cos((a-b)*x)/(2*(a-b))-Cos((a+b)*x)/(2*(a+b))");

    check("Csc(b*x)^0", //
        "1");
    check("Integrate(Cos(x*(a+b)),x)", //
        "Sin((a+b)*x)/(a+b)");
    // Integrate[Cos[a*x]*Sin[b*x]^2,x]
    check("Integrate(Cos(a*x)*Sin(b*x)^2,x)", //
        "Sin(a*x)/(2*a)-Sin((a-2*b)*x)/(4*(a-2*b))-Sin((a+2*b)*x)/(4*(a+2*b))");
    check("Integrate(Cos(a*x)^2*Sin(b*x),x)", //
        "Cos((2*a-b)*x)/(4*(2*a-b))-Cos(b*x)/(2*b)-Cos((2*a+b)*x)/(4*(2*a+b))");
    check("Integrate(Cos(b*x)^2*Sin(a*x)^2,x)", //
        "x/4-Sin(2*a*x)/(8*a)-Sin(2*(a-b)*x)/(16*(a-b))+Sin(2*b*x)/(8*b)-Sin(2*(a+b)*x)/(\n"
            + "16*(a+b))");
  }

  @Test
  public void testPowerTimesPower() {
    check("Integrate(f^(a + b/x^2)*x^8, x)", //
        "1/2*f^a*x^9*Gamma(-9/2,(-b*Log(f))/x^2)*((-b*Log(f))/x^2)^(9/2)");
  }

  @Test
  public void testCosLog() {
    check("Integrate(Cos(Log(x)), x)", //
        "1/2*x*Cos(Log(x))+1/2*x*Sin(Log(x))");
  }

  @Test
  public void testFundamentalTheoremOfCalculus() {
    // https://en.wikipedia.org/wiki/Fundamental_theorem_of_calculus#First_part
    check("D(Integrate(f(t)+g(t), {t, a, x}),x)", //
        "f(x)+g(x)");

    // The definite integral of the derivative of an unknown function stays unevaluated, which shows
    // up as Integrate(Derivative(1)[f][x], {x,a,b}; Symja prints the
    // Derivative(1)[f][x] in prime form f'(x)): f(b)-f(a) would assume f' is integrable on [a,b].
    // The indefinite integral and known derivatives still evaluate.
    check("Integrate(f'(x), {x, a, b})", //
        "Integrate(f'(x),{x,a,b})");
    check("Integrate(f'(x), x)", //
        "f(x)");
    check("Integrate(Sin'(x), {x, a, b})", //
        "-Sin(a)+Sin(b)");
  }

  @Test
  public void testN_Integrate() {
    check("N(Integrate(E^(3*x-x^4),{x,0,Infinity}))", //
        "6.36777");
  }

  @Test
  public void testNIntegrateMultidimensional() {
    // nested integration: the first iterator is the outermost integral
    check("NIntegrate(x*y, {x,0,1}, {y,0,1})", //
        "0.25");
    // inner limits may depend on the outer variable
    check("NIntegrate(x*y, {x,0,1}, {y,0,x})", //
        "0.125");
  }

  @Test
  public void testNIntegrateReversedLimits() {
    // Integrate(f,{x,a,b}) == -Integrate(f,{x,b,a})
    check("NIntegrate(x, {x,1,0})", //
        "-0.5");
    check("NIntegrate(x, {x,1,0}, Method->\"DoubleExponential\")", //
        "-0.5");
  }

  @Test
  public void testNIntegrateNonNumericalLimits() {
    // message NIntegrate: x = a is not a valid limit of integration.
    check("NIntegrate(1/x, {x,a,1})", //
        "NIntegrate(1/x,{x,a,1})");
  }

  @Test
  public void testNIntegrateComplexValued() {
    // the integrand is complex-valued on (0,1); solved through the symbolic fallback instead of
    // silently integrating 0.0 for every non-real sample point
    check("NIntegrate(Sqrt(x-2), {x,0,1}, Method->\"DoubleExponential\")", //
        "I*1.21895");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testXReciprocalIssue1064() {
    // message - NIntegrate: maximal count (10,000) exceeded.
    check("NIntegrate(1/x, {x,0,1},Method->\"GaussKronrod\")", //
        "NIntegrate(1/x,{x,0,1},Method->GaussKronrod)");
    check("NIntegrate(1/x, {x,0,1},Method->\"LegendreGauss\")", //
        "10.37476");
    // stays unevaluated (and doesn't run into $RecursionLimit anymore, see the old
    // Hold(N(Integrate(1/x,{x,0,1}))) result of this test)
    check("N(Integrate(1/x, {x,0,1}))", //
        "Integrate(1/x,{x,0,1})");

    // message - Integrate: Integral of 1/x does not converge on {x,0,1}.
    check("Integrate(1/x, {x,0,1})", //
        "Integrate(1/x,{x,0,1})");

    // 2008/3 - the integrand is split at the kinks x==0 and x==2
    checkNumeric("Integrate(Abs(x^2-2*x), {x, -10, 10}) // N", //
        "669.3333333333334");

  }

  @Test
  public void testNIntegrateAutomaticSplitting() {
    // the integrand is split where its symbolic form has a kink or a jump
    check("NIntegrate(Sign(x-1/4),{x,0,1})", //
        "0.5");
    check("NIntegrate(UnitStep(x-1/2)*x,{x,0,1})", //
        "0.375");
    check("NIntegrate(Floor(x),{x,0,5})", //
        "10.0");
    // 1/81 + 2/9
    check("NIntegrate(Piecewise({{x^2,x<1/3},{1-x,x>=1/3}}),{x,0,1})", //
        "0.234568");
    check("NIntegrate(Max(x,1-x),{x,0,1})", //
        "0.75");
    check("NIntegrate(Clip(3*x-1),{x,-1,1})", //
        "-0.666667");
    // an odd integrand with a pole at the centre node of [-1,1]: 0, with the messages that the
    // half [0,1] diverges and the odd integrand is taken as zero
    check("Check(NIntegrate(1/Sin(x),{x,-1,1}), failed)", //
        "failed");
    check("Quiet(NIntegrate(1/Sin(x),{x,-1,1}))", //
        "0.0");
    // the same for an odd integrand without a limit at infinity
    check("Check(NIntegrate(x,{x,-Infinity,Infinity}), failed)", //
        "failed");
  }

  @Test
  public void testNIntegrateAutomaticSingularities() {
    // the QUADPACK epsilon extrapolation at endpoint singularities
    checkNumeric("NIntegrate(1/Sqrt(x),{x,0,1})", //
        "2.0000000000000004");
    // 2*(Log(2)^2-2*Log(2)+2)
    check("NIntegrate(Log(x)^2,{x,0,2})", //
        "2.18832");
    check("NIntegrate(x^x,{x,0,1},Method->GlobalAdaptive)", //
        "0.783431");
    // message - NIntegrate failed to converge to prescribed accuracy after 237 recursive
    // bisections in x near {x} = {2.26392*10^-72}. NIntegrate obtained 171.9885 and 9.35056 for
    // the integral and error estimates.
    check("NIntegrate(1/x,{x,0,1})", //
        "NIntegrate(1/x,{x,0,1})");
  }

  @Test
  public void testNIntegrateAutomaticOscillatory() {
    // half periods summed with Wynn epsilon acceleration
    check("NIntegrate(Sin(x)/x,{x,0,Infinity})", //
        "1.5708");
    check("NIntegrate(Sin(x)/x,{x,-Infinity,Infinity})", //
        "3.14159");
    // Pi/(2*E)
    check("NIntegrate(Cos(x)/(1+x^2),{x,0,Infinity})", //
        "0.577864");
    check("NIntegrate(Exp(-x)*Sin(x),{x,0,Infinity})", //
        "0.5");
    // divergent - an accelerated sum of the half periods would be 1
    // message - Numerical integration converging too slowly; ...
    check("NIntegrate(Sin(x),{x,0,Infinity})", //
        "NIntegrate(Sin(x),{x,0,Infinity})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNIntegratePeriodicEnvelope() {
    // a periodic factor which is no sine or cosine: whole periods summed with the Levin
    // transformation
    // 0.48941603111194684837...
    check("NIntegrate(1/((3+Cos(x))*(1+x^2)),{x,0,Infinity})", //
        "0.489416");
    // 0.28621263547586564665...
    check("NIntegrate(1/((3+Cos(x))*(1+x^2)),{x,-Infinity,-1})", //
        "0.286213");
    // the frequencies 2 and 3 share the period 2*Pi; 0.33771114764819571537...
    check("NIntegrate(x/((4+Cos(2*x)+Sin(3*x))*(1+x^3)),{x,0,Infinity})", //
        "0.337711");
    // an envelope like 1/Sqrt(x) diverges: no value
    check("NIntegrate(1/((3+Cos(x))*Sqrt(1+x)),{x,0,Infinity})", //
        "NIntegrate(1/((3+Cos(x))*Sqrt(1+x)),{x,0,Infinity})");
    // the first periods are 0: 0.0606296403...
    check("NIntegrate(UnitStep(x-10)/((2+Sin(x))*(1+x^2)),{x,0,Infinity})", //
        "0.0606296");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNIntegrateOscillatoryWorkingPrecision() {
    // the periods in arbitrary precision: the value has the working precision
    check("NIntegrate(Sin(2*x)/x,{x,0,Infinity},WorkingPrecision->20)", //
        "1.5707963267948966192");
    // Pi/(2*E^2)
    check("NIntegrate(Cos(x)/(4+x^2),{x,-Infinity,Infinity},WorkingPrecision->25)", //
        "0.2125841657938181642195612");
    // an exponential which underflows far out: E*ExpIntegralE(1,1)
    check("NIntegrate(Exp(-x)/(1+x),{x,0,Infinity},WorkingPrecision->25)", //
        "0.5963473623231940743410785");
    check("NIntegrate(Exp(-x^2),{x,-Infinity,Infinity},WorkingPrecision->20)", //
        "1.7724538509055160273");
    // a periodic factor under an envelope which decays faster than exponentially: the sum over the
    // periods converges by itself, Sqrt(Pi)/E
    check("NIntegrate(Exp(-x^2)*Cos(2*x),{x,-Infinity,Infinity},WorkingPrecision->30)", //
        "0.652049332173292183059158613247");
  }

  @Test
  public void testNIntegrateGoals() {
    check("NIntegrate(Sin(x^3),{x,0,2},PrecisionGoal->4)", //
        "0.4519");
    check("NIntegrate(Sin(x),{x,-1,1},AccuracyGoal->Infinity)", //
        "0.0");
    // message - Inappropriate parameter: AccuracyGoal.
    check("NIntegrate(x,{x,0,1},AccuracyGoal->-1)", //
        "NIntegrate(x,{x,0,1},AccuracyGoal->-1)");
  }

  @Test
  public void testIntegrateDivergentInteriorPole() {
    // the antiderivatives -ArcTanh(Cos(x)) and ExpIntegralEi(x) report no singularities, split
    // at the poles of the integrand - Newton-Leibniz across them gave the principal values 0 and
    // -ExpIntegralEi(-1)+ExpIntegralEi(1)
    // message - Integrate: Integral of 1/Sin(x) does not converge on {x,-1,1}.
    check("Integrate(1/Sin(x),{x,-1,1})", //
        "Integrate(Csc(x),{x,-1,1})");
    // message - Integrate: Integral of E^x/x does not converge on {x,-1,1}.
    check("Integrate(Exp(x)/x,{x,-1,1})", //
        "Integrate(E^x/x,{x,-1,1})");
    check("Integrate(Cot(x),{x,-1,1})", //
        "Integrate(Cot(x),{x,-1,1})");
    // the NIntegrate symbolic fallback no longer returns 2.1145; the odd 1/Sin(x) is 0 with
    // the message NIntegrate::oidiv
    check("Check(NIntegrate(1/Sin(x),{x,-1,1}), failed)", //
        "failed");
    check("NIntegrate(Exp(x)/x,{x,-1,1})", //
        "NIntegrate(E^x/x,{x,-1,1})");

    // no pole inside, or a removable one
    check("Integrate(1/Sin(x),{x,1/2,1})", //
        "ArcTanh(Cos(1/2))-ArcTanh(Cos(1))");
    check("Integrate(Exp(x)/x,{x,1,2})", //
        "-ExpIntegralEi(1)+ExpIntegralEi(2)");
    check("Integrate(Sin(x)/x,{x,-1,1})", //
        "2*SinIntegral(1)");
    check("Integrate(1/(2+Sin(x)),{x,0,2*Pi})", //
        "(2*Pi)/Sqrt(3)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNumericIntegralWithSymbolicLimit() {
    // the numeric integral stays and evaluates once the limit is a number
    check("N(Integrate(E^Cos(x),{x,0,b}))", //
        "NIntegrate(E^Cos(x),{x,0,b})");
    check("N(Integrate(E^Cos(x)+1/5,{x,1,b}))", //
        "NIntegrate(1/5+E^Cos(x),{x,1,b})");
    check("N(Integrate(E^Cos(x),{x,0,b}))/.b->2", //
        "3.45435");
    check("N(Integrate(E^Cos(x),{x,0,2}))", //
        "3.45435");
  }

  @Test
  public void testNIntegrateAbsDivergent() {
    // gives NIntegrate::ncvb for these divergent integrals, the fixed-order LegendreGauss
    // rule used to return a finite number
    // message - NIntegrate failed to converge after 10000 refinements in x in the region {-1,1}.
    check("NIntegrate(Abs(1/x),{x,-1,1})", //
        "NIntegrate(Abs(1/x),{x,-1,1})");
    check("NIntegrate(RealAbs(1/x),{x,-1,1})", //
        "NIntegrate(RealAbs(1/x),{x,-1,1})");
    check("NIntegrate(1/Abs(x),{x,-1,2})", //
        "NIntegrate(1/Abs(x),{x,-1,2})");
    check("NIntegrate(Abs(1/(x-1/3)),{x,0,1})", //
        "NIntegrate(Abs(1/(x-1/3)),{x,0,1})");
    check("N(Integrate(Abs(1/x),{x,-1,1}))", //
        "Integrate(1/Abs(x),{x,-1,1})");
    check("NIntegrate(1/x^2,{x,-1,1})", //
        "NIntegrate(1/x^2,{x,-1,1})");
  }

  @Test
  public void testNIntegrateAbsKinks() {
    // 2008/3 - no Gauss-Kronrod node of [-10,10] falls into (0,2), where x^2-2*x < 0
    checkNumeric("NIntegrate(Abs(x^2-2*x),{x,-10,10})", //
        "669.3333333333334");
    checkNumeric("NIntegrate(Abs(x^2-2*x),{x,-10,10},Method->Romberg)", //
        "669.3333333333334");
    checkNumeric("NIntegrate(Abs(x),{x,-1,2})", //
        "2.5");
    checkNumeric("NIntegrate(Abs(x^3-x),{x,-2,2})", //
        "5.0");
    // 6+Cos(10)
    checkNumeric("NIntegrate(Abs(Sin(x)),{x,0,10})", //
        "6.160928470923547");
    // integrable singularity
    check("NIntegrate(1/Sqrt(Abs(x)),{x,-1,1})", //
        "4.0");
    checkNumeric("NIntegrate(RealAbs(x-1/3),{x,0,1})", //
        "0.2777777777777778");
  }

  @Test
  public void testIntegrateBoole() {
    check("Integrate(Boole(!(-x<Log(3)))/(E^(x^2/2)*Sqrt(2*Pi)),{x,-Infinity,Infinity})", //
        "1/2-Erf(Log(3)/Sqrt(2))/2");
    check("Integrate(Boole(True)*x,{x,100,200})", //
        "15000");
    check("Integrate(Boole(True)*x,{x,-Infinity,Infinity})", //
        "Integrate(x,{x,-Infinity,Infinity})");
    check("Integrate(Boole(False)*x,{x,-Infinity,Infinity})", //
        "0");
    check("Integrate(Boole(65<=x<=80||100<=x<=200)*x,{x,-Infinity,Infinity})", //
        "32175/2");

    check("Integrate(Boole(-x<Log(3))/(E^(x^2/2)*Sqrt(2*Pi)),{x,-Infinity,Infinity})", //
        "1/2+Erf(Log(3)/Sqrt(2))/2");
    check("Integrate(Boole(E^x<3)/(E^(x^2/2)*Sqrt(2*Pi)),{x,-Infinity,Infinity})", //
        "1/2+Erf(Log(3)/Sqrt(2))/2");
    check("Integrate(Boole(x<Log(3))/(E^(x^2/2)*Sqrt(2*Pi)),{x,-Infinity,Infinity})", //
        "1/2+Erf(Log(3)/Sqrt(2))/2");
    check("Integrate(Boole(65<=x<=80)*x,{x,-Infinity,Infinity})", //
        "2175/2");
    check("Integrate(Boole(100<=x<=200)*x,{x,-Infinity,Infinity})", //
        "15000");
    check("Integrate(Boole(65<=x<=80),{x,-Infinity,Infinity})", //
        "15");
  }

  @Test
  public void testNIntegrateBoole() {
    check("NIntegrate(Boole(!(-x<Log(3)))/(E^(x^2/2)*Sqrt(2*Pi)),{x,-Infinity,Infinity})", //
        "0.135969");
    check("NIntegrate(Boole(-x<Log(3))/(E^(x^2/2)*Sqrt(2*Pi)),{x,-Infinity,Infinity})", //
        "0.864031");
    check("NIntegrate(Boole(65<=x<=80)*x,{x,65,80})", //
        "1087.5");
    check("NIntegrate(Boole(65<=x<=80)*x,{x,-Infinity,Infinity})", //
        "1087.5");
    check("NIntegrate(Boole(True)*x,{x,100,200})", //
        "15000.0");
    check("NIntegrate(Boole(True)*x,{x,-Infinity,Infinity})", //
        "NIntegrate(Boole(True)*x,{x,-Infinity,Infinity})");
    check("NIntegrate(Boole(False)*x,{x,-Infinity,Infinity})", //
        "0.0");

    check("NIntegrate(Boole(65<=x<=80||100<=x<=200)*x,{x,-Infinity,Infinity})", //
        "16087.5");
    check("NIntegrate(Boole(x>-Log(3))/(E^(x^2/2)*Sqrt(2*Pi)),{x,-Infinity,Infinity})", //
        "0.864031");
    check("NIntegrate(Boole(-x<Log(3))/(E^(x^2/2)*Sqrt(2*Pi)),{x,-Infinity,Infinity})", //
        "0.864031");
    check("NIntegrate(Boole(E^x<3)/(E^(x^2/2)*Sqrt(2*Pi)),{x,-Infinity,Infinity})", //
        "0.864031");
    check("NIntegrate(Boole(x<Log(3))/(E^(x^2/2)*Sqrt(2*Pi)),{x,-Infinity,Infinity})", //
        "0.864031");
    check("NIntegrate(Boole(100<=x<=200)*x,{x,-Infinity,Infinity})", //
        "15000.0");
    check("NIntegrate(Boole(65<=x<=80),{x,-Infinity,Infinity})", //
        "15.0");
  }

  @Test
  public void testExampleIssue003() {
    // https://github.com/axkr/symja-example/issues/3
    check("Integrate(Sin(x^2),x)", //
        "Sqrt(Pi/2)*FresnelS(Sqrt(2/Pi)*x)");
  }

  @Test
  public void testIntegrateDiverging() {
    // Message: Integral of `1` does not converge on `2`.

    check("Integrate(1/(x * Log(x)), {x, 2, Infinity})", //
        "Integrate(1/(x*Log(x)),{x,2,Infinity})");

    check("Integrate(Cos(x), {x, 0, Infinity})", //
        "Integrate(Cos(x),{x,0,Infinity})");

    check("Integrate(1/Sqrt(x), {x, 1, Infinity})", //
        "Integrate(1/Sqrt(x),{x,1,Infinity})");

    check("Integrate(1/(x^2),{x,-2,1})", //
        "Integrate(1/x^2,{x,-2,1})");

    // Integrate: Integral of Tan(x) does not converge on {x,2,7}.
    check("Integrate(Tan(x),{x,2,7})", //
        "Integrate(Tan(x),{x,2,7})");
    check("Integrate(Tan(x),{x,3,4})", //
        "Log(-Cos(3))-Log(-Cos(4))");
  }

  @Test
  public void testExpIntegralDirectRules() {
    // Basic Rule: E^(k*x)/x
    check("Integrate(E^(2*x)/x, x)", //
        "ExpIntegralEi(2*x)");
    check("Integrate(E^(-3*x)/x, x)", //
        "ExpIntegralEi(-3*x)");

    // Fractional Powers: E^(k*x)/x^m -> -x^(1-m) * ExpIntegralE(m, -k*x)
    check("Integrate(E^(3*x)/x^2, x)", //
        "-E^(3*x)/x+3*ExpIntegralEi(3*x)");
    check("Integrate(E^(-5*x)/x^3, x)", //
        "-1/(2*E^(5*x)*x^2)+5/(2*E^(5*x)*x)+25/2*ExpIntegralEi(-5*x)");

    // Constants inside integral
    check("Integrate(5*E^(2*x)/x, x)", //
        "5*ExpIntegralEi(2*x)");

    // Constant shift in exponential
    check("Integrate(E^(2*x+3)/x, x)", //
        "E^3*ExpIntegralEi(2*x)");

    // Complex variables
    check("Integrate(I*E^(I*x)/x^2, x)", //
        "I*(-E^(I*x)/x+I*ExpIntegralEi(I*x))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testExponentOfExpandedPowerOfLinear() {
    // Symja extension, a rule of Rubi 4.16 which 4.17.3 dropped: an exponent which is an expanded
    // power of a linear polynomial is factored back, F^(8+12*x+6*x^2+x^3) -> F^(2+x)^3
    check("Integrate(E^(8+12*x+6*x^2+x^3), x)", //
        "((-2-x)*Gamma(1/3,-(2+x)^3))/(3*(-(2+x)^3)^(1/3))");
    check("Integrate(2^(1-3*x+3*x^2-x^3), x)", //
        "((1-x)*Gamma(1/3,-(1-x)^3*Log(2)))/(3*((-1+x)^3)^(1/3)*Log(2)^(1/3))");
    // with a polynomial factor
    check("Integrate(x*E^(8+12*x+6*x^2+x^3), x)", //
        "2/3*((2+x)*Gamma(1/3,-(2+x)^3))/(-(2+x)^3)^(1/3)+(-(2+x)^2*Gamma(2/3,-(2+x)^3))/(\n"
            + "3*(-(2+x)^3)^(2/3))");
    // not a power of a linear polynomial
    check("Integrate(E^(x+x^3), x)", //
        "Integrate(E^(x+x^3),x)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDilogarithmIntegrationByParts() {
    // Symja extension, proposed upstream in RuleBasedIntegration/Rubi#63 by benruijl: an
    // integration-by-parts rule for Int(PolyLog(2,u),x) where u is a rational function whose
    // numerator and denominator both have degree <= 2. Rubi 4.17.3 leaves all of these
    // unevaluated. The identity is D(PolyLog(2,u)) == -Log(1-u)*D(u)/u, so
    // Int(PolyLog(2,u)) == x*PolyLog(2,u) + Int(x*D(u)*Log(1-u)/u).
    check("Integrate(PolyLog(2,x/(1+x)), x)", //
        "-Log(1/(1+x))^2/2+x*PolyLog(2,x/(1+x))");

    // the motivating case of the issue - a quotient of two linear factors. Only the shape is
    // asserted here; the closed form is large and its exact rendering is not the point.
    check("FreeQ(Integrate(PolyLog(2,(a+b*x)/(c+d*x)), x), Integrate)", //
        "True");

    // the rule must not take over the cases which already had their own rules
    check("Integrate(PolyLog(2,x), x)", //
        "-x+(-1+x)*Log(1-x)+x*PolyLog(2,x)");

    // a non-rational argument is declined and stays unevaluated as before
    check("FreeQ(Integrate(PolyLog(2,Sin(x)), x), Integrate)", //
        "False");

    // so is an argument outside the degree bound of the condition - the issue notes that going
    // beyond it would need RootSum
    check("FreeQ(Integrate(PolyLog(2,1/(1+x^3)), x), Integrate)", //
        "False");
    check("FreeQ(Integrate(PolyLog(2,x^3/(1+x)), x), Integrate)", //
        "False");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testLogOverQuadratic() {
    // Rubi 3044 integrates Log(u)/Qx by parts with v=IntHide(1/Qx,x), which leaves
    // Int(ArcTan(x)*2/(x*(1+x^2))). That one is finished by rule 2898, whose
    // C=FullSimplify(Pq^m*(1-u)/D(u,x)) contributes the PolyLog term. FullSimplify used to
    // return 0 for C because Apart() - one of the rewrite candidates it ranks by complexity -
    // returned 0 for a Gaussian-integer fraction (see AlgebraTest#testApartGaussianDenominator),
    // and nothing is simpler than 0. The PolyLog term was silently dropped.
    check("Integrate(ArcTan(x)/(x*(1+x^2)), x)", //
        "-I*1/2*ArcTan(x)^2+ArcTan(x)*Log(2-2/(1-I*x))-I*1/2*PolyLog(2,-1+2/(1-I*x))");
    check("Integrate(Log(x^2/(1+x^2))/(1+x^2), x)", //
        "I*ArcTan(x)^2-2*ArcTan(x)*Log(2-2/(1-I*x))+ArcTan(x)*Log(x^2/(1+x^2))+I*PolyLog(\n"
            + "2,-1+2/(1-I*x))");

    // neighbouring shapes that were already correct - verified byte-identical before and after
    // the Apart fix, so they pin down how far its blast radius reaches
    check("Integrate(x^2*Log(1+x^2)/(1+x^2), x)", //
        "-2*x+2*ArcTan(x)-I*ArcTan(x)^2-2*ArcTan(x)*Log(2/(1+I*x))+x*Log(1+x^2)-ArcTan(x)*Log(\n"
            + "1+x^2)-I*PolyLog(2,1-2/(1+I*x))");
    check("Integrate(Log(x)/(1+x^2), x)", //
        "ArcTan(x)*Log(x)-I*1/2*PolyLog(2,-I*x)+I*1/2*PolyLog(2,I*x)");
    check("Integrate(x*Log(x^2/(1+x^2))/(1+x^2), x)", //
        "PolyLog(2,1-x^2/(1+x^2))/2");
  }

  @Test
  public void testDefiniteIntegralOfSqrtOfSquare() {
    // Sqrt(f^2) is Abs(f). Its antiderivative -Cot(u)*Sqrt(Sin(u)^2) is only piecewise continuous:
    // it is Indeterminate at the ends of the range, so the Newton-Leibniz step falls back to a
    // one-sided Limit, and it jumps wherever Sin(u) changes sign, so the range has to be split
    // there. Both used to go wrong and the integral came out as 0.
    check("Integrate(Sqrt(Sin(u)^2), {u,0,Pi})", //
        "2");
    check("Integrate(Sqrt(Sin(u)^2), {u,Pi,2*Pi})", //
        "2");
    // the interior zero of Sin(u) at Pi splits the range
    check("Integrate(Sqrt(Sin(u)^2), {u,0,2*Pi})", //
        "4");
    check("Integrate(Sqrt(Sin(u)^2), {u,-Pi,Pi})", //
        "4");
    check("Integrate(Sqrt(Sin(u)^2), {u,0,3*Pi/2})", //
        "3");
    check("Integrate(Sqrt(Cos(u)^2), {u,0,Pi/2})", //
        "1");
    check("Integrate(Sqrt(Cos(u)^2), {u,0,Pi})", //
        "2");
    check("Integrate(Sqrt(Cos(u)^2), {u,0,2*Pi})", //
        "4");

    // the polynomial radical was already right and stays right
    check("Integrate(Sqrt(x^2), {x,-1,1})", //
        "1");
    check("Integrate(Sqrt(x^2), {x,-2,3})", //
        "13/2");
    check("Integrate(Sqrt(x^2), x)", //
        "1/2*x*Sqrt(x^2)");

    // a genuinely divergent integral must still be reported as such rather than split away
    check("Integrate(1/x, {x,-1,1})", //
        "Integrate(1/x,{x,-1,1})");
    check("Integrate(1/x^2, {x,-1,1})", //
        "Integrate(1/x^2,{x,-1,1})");
  }

  /**
   * Regression: an exponential over a quadratic which is a perfect square. Rubi's own rule for a
   * polynomial power (2007) builds the candidate root as {@code Rt(a0,n) + Rt(an,n)*x}, whose
   * middle term is always positive, so it sees {@code (1+x)^2} in {@code 1+2*x+x^2} but misses
   * {@code (1-x)^2} in {@code 1-2*x+x^2}. The next rule which matched (2698) then rewrote the
   * integrand to itself and was applied again until the endless-iteration guard stopped it.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testExponentialOverPerfectSquare() {
    check("Integrate(E^x/(x^2-2*x+1), x)", //
        "E^x/(1-x)+E*ExpIntegralEi(-1+x)");
    // the sign the rules already read correctly, unchanged
    check("Integrate(E^x/(x^2+2*x+1), x)", //
        "-E^x/(1+x)+ExpIntegralEi(1+x)/E");
    check("Integrate(E^(2*x)/(x^2-2*x+1), x)", //
        "E^(2*x)/(1-x)+2*E^2*ExpIntegralEi(-2*(1-x))");

    // Factoring is no use for these: Factor leaves them alone, so the square has to be found
    // through the discriminant instead.
    check("Integrate(E^x/(6*(3+2*Sqrt(3)) - 6*(1+Sqrt(3))*x + Sqrt(3)*x^2), x)", //
        "E^x/(Sqrt(3)*(3+Sqrt(3)-x))+(E^(3+Sqrt(3))*ExpIntegralEi(-3-Sqrt(3)+x))/Sqrt(3)");

    // The composite these came from used to come back partly evaluated, with four unevaluated
    // Integrate() subexpressions left inside an otherwise closed form.
    check("Cases(Integrate(E^x/(x^2*(6-6*x+x^2)^2), x), Integrate(__), Infinity) // Length", //
        "0");
    check(
        "Max(Abs(N(Table(D(Integrate(E^x/(x^2*(6-6*x+x^2)^2), x), x)"
            + " - E^x/(x^2*(6-6*x+x^2)^2) /. x->pt, {pt, {17/13, -7/5, 11/3}})))) < 10^-8", //
        "True");
  }

  /**
   * The rules integrate <code>ArcTan(x+Sqrt(1-x^2))</code> by parts and leave two algebraic
   * integrals they could not finish in their budget; each is asked for again with a budget of its
   * own (Charlwood problem 12). A partial answer remembered on the way used to come back to every
   * later request of the same integral.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateFinishesPartialRubiAnswer() {
    check("r = Integrate(ArcTan(x+Sqrt(1-x^2)), x); {FreeQ(r, Integrate), "
        + "Max(Abs(N(Table(D(r, x) - ArcTan(x+Sqrt(1-x^2)) /. x->pt, {pt, {1/7, 3/8, 3/5}})))) < 10^-8}", //
        "{True,True}");
    check("FreeQ(Integrate(x^2*Sqrt(1-x^2)/(1-x^2+x^4), x), Integrate)", //
        "True");
  }

  /**
   * An integral which re-enters itself: the rules write {@code Tan(Sqrt(1+x^2))} with exponentials,
   * a post-Rubi stage wrote those as {@code Cos} and {@code Sin} again, and a rule asked for the
   * original integral once more, until the recursion limit ended it with a {@code Hold(...)}.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateReentersItself() {
    check("Integrate(Tan(Sqrt(x^2+1)),x)", //
        "Integrate(Tan(Sqrt(1+x^2)),x)");
    check("Integrate(1/(x*Log(x+Sqrt(x^2+1))),x)", //
        "Integrate(1/(x*Log(x+Sqrt(1+x^2))),x)");
    // the shape the exponential-times-trig stage is for, unchanged
    check("Integrate(E^(-I*a*x)*Sec(a*x),x)", //
        "x+(I*Log(Cos(a*x)))/a");
    check("Integrate(Tan(Sqrt(x))/Sqrt(x),x)", //
        "-2*Log(Cos(Sqrt(x)))");
    check("Integrate(1/(x*(Log(x)^2+1)),x)", //
        "ArcTan(Log(x))");
    check(
        "Max(Abs(N(Table(D(Integrate(x^3*ArcSin(x)/Sqrt(1-x^4),x),x)"
            + " - x^3*ArcSin(x)/Sqrt(1-x^4) /. x->pt, {pt, {1/7, 3/8, 3/5}})))) < 10^-8", //
        "True");
  }

  /**
   * Definite integrals done by differentiating under the integral sign, through the ordinary
   * cascade and by asking for the stage by name. The stage itself is tested in
   * {@code IntegrateDiffUnderIntTest}; what is checked here is that the cascade reaches it, that a
   * symbolic exponent brings its convergence condition with it, and that ordinary definite
   * integrals are unchanged by its being there.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateDiffUnderInt() {
    check("Integrate(Log(1+x)/(x*Sqrt(1-x^2)), {x,0,1})", //
        "Pi^2/8");
    check("Integrate(Log(1+x/2)/(x*Sqrt(1-x^2)), {x,0,1})", //
        "5/72*Pi^2");
    check("Integrate(Log(1+x^2)/(x*Sqrt(1-x^4)), {x,0,1})", //
        "Pi^2/16");
    check("Integrate(Sec(2*x)*Log(1+Sqrt(1-Tan(x)^2)), {x,0,Pi/4})", //
        "Pi^2/8");
    check("Integrate(Csc(2*x)^2*Log(1+Tan(x)^3), {x,0,Pi/4})", //
        "1/4*(-3+(2*Pi)/Sqrt(3))");
    check("Integrate(Log(1+Tan(x)^a)/Sin(2*x)^2, {x,0,Pi/4})", //
        "ConditionalExpression(1/4*(-a+Pi*Csc(Pi/a)),a>1)");

    check("Integrate(Log(1+x)/(x*Sqrt(1-x^2)), {x,0,1}, Method->\"DiffUnderInt\")", //
        "Pi^2/8");
    // the stage does not apply, and forcing it does not fall back to the cascade
    check("Integrate(x^2, {x,0,1}, Method->\"DiffUnderInt\")", //
        "Integrate(x^2,{x,0,1},Method->DiffUnderInt)");

    // unchanged: an ordinary definite integral, and a near miss the stage must not claim
    check("Integrate(x^2, {x,0,1})", //
        "1/3");
    check("Integrate(Sin(x), {x,0,Pi/4})", //
        "1-1/Sqrt(2)");
    check("Integrate(Log(1+x)/(x*Sqrt(1-x^3)), {x,0,1})", //
        "Integrate(Log(1+x)/(x*Sqrt(1-x^3)),{x,0,1})");
  }

  /**
   * A factor <code>UnitStep(p*x+q)</code> or <code>HeavisideTheta(p*x+q)</code>: the antiderivative
   * of the other factors, taken from the break point.
   */
  @Test
  public void testStepFunctionFactor() {
    check("Integrate(UnitStep(t-b),t)", //
        "(-b+t)*UnitStep(-b+t)");
    check("Integrate(t^2*UnitStep(t-2),t)", //
        "(-8/3+t^3/3)*UnitStep(-2+t)");
    check("Integrate(E^(-2*t)*HeavisideTheta(3*t-b),t)", //
        "(1/(2*E^(2/3*b))-1/(2*E^(2*t)))*HeavisideTheta(-b+3*t)");
    check("Integrate(Cos(t)*UnitStep(2-t),t)", //
        "(-Sin(2)+Sin(t))*UnitStep(2-t)");
    // not of this form
    check("Integrate(UnitStep(t-b)*UnitStep(t-c),t)", //
        "Integrate(UnitStep(-b+t)*UnitStep(-c+t),t)");
    check("Integrate(UnitStep(t^2-b),t)", //
        "Integrate(UnitStep(-b+t^2),t)");
  }

  /**
   * Piecewise defined integrands between limits with a parameter: a linear change of the variable
   * maps the limits onto numbers, the assumptions decide the signs.
   */
  @Test
  public void testPiecewiseWithSymbolicLimits() {
    // the break point b lies inside the interval for b > 0
    check("Integrate(Piecewise({{x^2, x<b}}, b^2), {x,0,3*b}, Assumptions->b>0)", //
        "7/3*b^3");
    // without the assumption the position is not known
    check("Integrate(Piecewise({{x^2, x<b}}, b^2), {x,0,3*b})", //
        "Integrate(Piecewise({{x^2,x<b}},b^2),{x,0,3*b})");
    check("Integrate(Abs(x-b), {x,0,3*b}, Assumptions->b>0)", //
        "5/2*b^2");
    // the limits in reverse order
    check("Integrate(Abs(x-b), {x,0,3*b}, Assumptions->b<0)", //
        "-5/2*b^2");
    // the order of the limits isn't known: constant factors are taken out of Abs and Sign
    check("Integrate(Abs(x-b), {x,0,3*b})", //
        "5/2*b*Abs(b)");
    check("Integrate(x*Sign(x-2*c), {x,c,5*c})", //
        "9*c^2*Sign(c)");
    check("Integrate(Abs(x-b)*x, {x,-b,2*b})", //
        "1/6*b^2*Abs(b)");
    // UnitStep(b*(3*t-1)) == UnitStep(b)*UnitStep(3*t-1) + UnitStep(-b)*UnitStep(1-3*t)
    check("Integrate(UnitStep(x-b), {x,0,3*b})", //
        "b*UnitStep(-b)+2*b*UnitStep(b)");
    check("Integrate(x*UnitStep(x-c), {x,-c,2*c})", //
        "3/2*c^2*UnitStep(c)");
    check("Integrate(Sign(x-2*b), {x,0,3*b}, Assumptions->b>0)", //
        "-b");
    check("Integrate(Min(x,b), {x,0,4*b}, Assumptions->b>0)", //
        "7/2*b^2");
    check("Integrate(Max(x,b), {x,0,4*b}, Assumptions->b>0)", //
        "17/2*b^2");
    check("Integrate(x^2*UnitStep(x-b), {x,0,2*b}, Assumptions->b>0)", //
        "7/3*b^3");
    // the break point outside of the interval
    check("Integrate(Abs(x-b), {x,0,2}, Assumptions->b>3)", //
        "1/2*(-(2-b)^2+b^2)");
    check("Integrate(Abs(x-b)*Exp(-2*x), {x,0,Infinity}, Assumptions->b>0)", //
        "-1/4+b/2+1/(2*E^(2*b))");
    check("Integrate(Abs(x), {x,-c,2*c}, Assumptions->c>0)", //
        "5/2*c^2");
  }

  /**
   * A Frullani integral with ArcTan, the Gaussian with an imaginary coefficient, and Cauchy
   * principal values from an antiderivative.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testFrullaniGaussianPrincipalValue() {
    // was 0
    check("Integrate((ArcTan(4*x)-ArcTan(5*x))/x, {x,0,Infinity})", //
        "-1/2*Pi*Log(5/4)");
    check("Integrate((ArcTan(c*x)-ArcTan(d*x))/x, {x,0,Infinity}, Assumptions->c>0&&d>0)", //
        "1/2*Pi*Log(c)-1/2*Pi*Log(d)");
    // was 0
    check("Integrate(Exp(-I*c*x^2), {x,-Infinity,Infinity}, Assumptions->c>0)", //
        "(-(-1)^(3/4)*Sqrt(Pi))/Sqrt(c)");
    // the principal value at the interior poles
    check("Integrate(1/x, {x,-2,3}, PrincipalValue->True)", //
        "Log(3/2)");
    check("Integrate(1/x, {x,-c,d}, PrincipalValue->True, Assumptions->c>0&&d>0)", //
        "Log(d/c)");
    check("Integrate(1/(x-c), {x,0,3*c}, PrincipalValue->True, Assumptions->c>0)", //
        "Log(2)");
    check("Integrate(Tan(x), {x,0,2*Pi/3}, PrincipalValue->True)", //
        "Log(2)");
    check("Integrate(Cot(x), {x,-Pi/3,Pi/2}, PrincipalValue->True)", //
        "Log(4/3)/2");
    check("Integrate(x/(x^2-c^2), {x,0,3*c}, PrincipalValue->True, Assumptions->c>0)", //
        "Log(8)/2");
    check("Integrate(Exp(x)/x, {x,-c,c}, PrincipalValue->True, Assumptions->c>0)", //
        "-ExpIntegralEi(-c)+ExpIntegralEi(c)");
    check("Integrate(1/(x^2-9), {x,0,5}, PrincipalValue->True)", //
        "-Log(4)/6");
    // a double pole has no principal value
    check("Integrate(1/x^2, {x,-1,2}, PrincipalValue->True)", //
        "Integrate(1/x^2,{x,-1,2},PrincipalValue->True)");
    // a pole at a limit of integration has none
    check("Integrate(1/x, {x,0,2}, PrincipalValue->True)", //
        "Integrate(1/x,{x,0,2},PrincipalValue->True)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegratePowersOfTwoLinearFactors() {
    // the partial fractions have coefficients over powers of q*r-p*s, which the common
    // denominator of their sums keeps as a power (a sum of such fractions with the expanded
    // power as denominator used to run for minutes)
    check("Integrate(1/((p+q*x)^3*(r+s*x)^5),x)", //
        "-q^4/(2*(q*r-p*s)^5*(p+q*x)^2)+(5*q^4*s)/((q*r-p*s)^6*(p+q*x))+s^2/(4*(q*r-p*s)^\n3*(r+s*x)^4)+(q*s^2)/((q*r-p*s)^4*(r+s*x)^3)+(3*q^2*s^2)/((q*r-p*s)^5*(r+s*x)^2)+(\n10*q^3*s^2)/((q*r-p*s)^6*(r+s*x))+(15*q^4*s^2*Log(p+q*x))/(q*r-p*s)^7+(-15*q^4*s^\n2*Log(r+s*x))/(q*r-p*s)^7");
    check("Simplify(D(Integrate(1/((p+q*x)^3*(r+s*x)^5),x),x)-1/((p+q*x)^3*(r+s*x)^5))", //
        "0");
    // the same integral inside another function: the rules get the same depth as at the top level
    check("Simplify(D(Identity(Integrate(1/((p+q*x)^3*(r+s*x)^8),x)),x)-1/((p+q*x)^3*(r+s*x)^8))", //
        "0");
    // Apart divides over Q(p,q,r,s); a coefficient denominator (q*r-p*s)^2 has to be expanded for
    // the conversion to JAS, otherwise ExpandIntegrand stays unevaluated
    check("Integrate(1/(x^2*(p+q*x)*(r+s*x)^2),x)", //
        "-1/(p*r^2*x)+s^2/(r^2*(q*r-p*s)*(r+s*x))+(-(q*r+2*p*s)*Log(x))/(p^2*r^3)+(q^3*Log(p+q*x))/(p^\n"
            + "2*(q*r-p*s)^2)+(s^2*(-3*q*r+2*p*s)*Log(r+s*x))/(r^3*(q*r-p*s)^2)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateBranchCutJump() {
    // the antiderivative has a derivative which is right, but jumps between the limits: the
    // difference of its limits is off by a constant and is not returned
    check("Integrate(ArcTan(z)^2/(z^4-2*z^2+10),{z,0,3})", //
        "Integrate(ArcTan(z)^2/(10-2*z^2+z^4),{z,0,3})");
    check("N(Integrate(ArcTan(z)^2/(z^4-2*z^2+10),{z,0,3}))", //
        "0.150509");
    // the antiderivative of an integrand without such a jump is kept
    check("r=Integrate(ArcTan(z)^2/(z^2+9),{z,0,Infinity}); {FreeQ(r,Integrate), Chop(N(r))}", //
        "{True,0.735503}");
    // a parameter gets sample values of its sign
    check("Integrate(Log(x)/(x^2+a^2),{x,0,Infinity},Assumptions->a>0)", //
        "(Pi*Log(a))/(2*a)");
    // the sample values lie in the interval of the assumptions: a==7/3 would put the branch
    // point of Log(a-Sqrt(x)) into the interval
    check("Integrate(Log(a-Sqrt(x)),{x,0,16},Assumptions->a>5)", //
        "-8-4*a+16*Log(-4+a)-a^2*Log(-4+a)+a^2*Log(a)");
  }

  /** Products of Bessel and Airy functions by the ansatz in their differential module. */
  @Test
  public void testIntegrateHolonomicProducts() {
    check("Integrate(x^3*BesselJ(1,x)^2,x)", //
        "1/6*x^4*BesselJ(1,x)^2+1/6*x^4*BesselJ(2,x)^2");
    check("Integrate(x*BesselJ(0,x)*BesselJ(0,2*x),x)", //
        "-1/3*x*BesselJ(0,2*x)*BesselJ(1,x)+2/3*x*BesselJ(0,x)*BesselJ(1,2*x)");
    check("Integrate(x*BesselJ(0,x)*BesselY(0,x),x)", //
        "1/2*x^2*BesselJ(0,x)*BesselY(0,x)+1/2*x^2*BesselJ(1,x)*BesselY(1,x)");
    check("Integrate(x^3*AiryBi(x)^2,x)", //
        "1/7*x^4*AiryBi(x)^2+3/7*x^2*AiryBi(x)*AiryBiPrime(x)+1/7*(-3-x^3)*AiryBiPrime(x)^\n2");
    // orders nu and nu+1 of one family, and a power of x which is not an integer
    check("Chop(N(D(Integrate(BesselJ(2,x)^4/x^3,x),x)-BesselJ(2,x)^4/x^3 /. x->7/10))", //
        "0");
    check("Chop(N(D(Integrate(BesselJ(n,x)^2/x^2,x),x)-BesselJ(n,x)^2/x^2 /. {x->7/10,n->5/3}))", //
        "0");
  }

  /** A Bessel function of a symbolic order times a trigonometric function. */
  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateHolonomicBesselTrig() {
    check("Chop(N(D(Integrate(BesselJ(n,x)*Cos(x)/x^(3/2),x),x)-BesselJ(n,x)*Cos(x)/x^(3/2) /. {x->7/10,n->4/3}))", //
        "0");
  }

  /** A single Bessel or Airy function times a power of x. */
  @Test
  public void testIntegrateHolonomicSingleKernel() {
    check("Integrate(BesselJ(1,x),x)", //
        "-BesselJ(0,x)");
    check("Integrate(BesselK(1,x),x)", //
        "-BesselK(0,x)");
    check("Integrate(BesselI(1,3*x),x)", //
        "BesselI(0,3*x)/3");
    check("Integrate(x^(-n)*BesselJ(n+1,x),x)", //
        "-BesselJ(n,x)/x^n");
    check("Integrate(x^5*BesselJ(0,2*x),x)", //
        "(-2*x^2+x^4)*BesselJ(0,2*x)+1/2*(4*x-4*x^3+x^5)*BesselJ(1,2*x)");
    check("Integrate(x^2*AiryAi(x),x)", //
        "-AiryAi(x)+x*AiryAiPrime(x)");
  }

  /** <code>W*g(y1,y2)</code> with <code>g</code> homogeneous of degree -2 in a pair of solutions. */
  @Test
  public void testIntegrateHolonomicWronskian() {
    check("Integrate(1/(x*BesselY(2,x)^2),x)", //
        "(-Pi*BesselJ(2,x))/(2*BesselY(2,x))");
    check("Integrate(1/(x*BesselI(1,x)^2),x)", //
        "-BesselK(1,x)/BesselI(1,x)");
    check("Integrate(1/AiryBi(2*x)^2,x)", //
        "(-Pi*AiryAi(2*x))/(2*AiryBi(2*x))");
    check("Integrate(AiryAi(x)/AiryBi(x)^3,x)", //
        "(-Pi*AiryAi(x)^2)/(2*AiryBi(x)^2)");
  }

  /** A polynomial times a rational function of E^(b*x): partial fractions and PolyLog ladders. */
  @Test
  @Tag(TestTags.SLOW)
  public void testIntegratePolyLogLadder() {
    check("Chop(N(D(Integrate(x*Cos(x)/(Cos(x)+Sin(x)),x),x)-x*Cos(x)/(Cos(x)+Sin(x)) /. x->7/10))", //
        "0");
    check("Chop(N(D(Integrate(x/(Cos(x)-Sin(x)),x),x)-x/(Cos(x)-Sin(x)) /. x->3/10))", //
        "0");
    check("Chop(N(D(Integrate(x*Sinh(x)/(Cosh(x)+2*Sinh(x)),x),x)-x*Sinh(x)/(Cosh(x)+2*Sinh(x)) /. x->3/10))", //
        "0");
    // without a polynomial weight it is a rational function of E^(I*x) only
    check("Integrate(Sin(x)/(Cos(x)+Sin(x)),x,Method->\"PolyLogLadder\")", //
        "Integrate(Sin(x)/(Cos(x)+Sin(x)),x,Method->PolyLogLadder)");
  }

  /**
   * The limits of an antiderivative with polylogarithms, term by term, and the value of the
   * integral of a real integrand in real form.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateLogSineDefinite() {
    check("Integrate(Log(Sin(x)),{x,0,Pi})", //
        "-Pi*Log(2)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateLogSineDefiniteSlow() {
    check("Integrate(x^2*Log(Sin(x)),{x,0,Pi})", //
        "-1/3*Pi^3*Log(2)-1/2*Pi*Zeta(3)");
    check("Integrate((x+1)*Log(Sin(x)),{x,0,Pi})", //
        "-Pi*Log(2)-1/2*Pi^2*Log(2)");
  }

  /** Integrands whose antiderivative is not in the module of the kernels. */
  @Test
  public void testIntegrateHolonomicDeclines() {
    // Struve functions
    check("Integrate(x*BesselJ(1,x),x,Method->\"Holonomic\")", //
        "Integrate(x*BesselJ(1,x),x,Method->Holonomic)");
    // a pole away from 0
    check("Integrate(BesselJ(0,x)/(2+x),x,Method->\"Holonomic\")", //
        "Integrate(BesselJ(0,x)/(2+x),x,Method->Holonomic)");
    // no Bessel or Airy function
    check("Integrate(x*Sin(x)^2,x,Method->\"Holonomic\")", //
        "Integrate(x*Sin(x)^2,x,Method->Holonomic)");
  }

  /** Log(x) times a power decaying faster than 1/x converges on [a, Infinity). */
  @Test
  public void testIntegrateLogTimesDecayingPower() {
    check("Integrate(Log(x)/x^2, {x, 1, Infinity})", //
        "1");
    check("Integrate(Log(x)/x^4, {x, 1, Infinity})", //
        "1/9");
    check("Integrate(Log(x)^2/x^3, {x, 1, Infinity})", //
        "1/4");
    // still divergent
    check("Integrate(Log(x)/x, {x, 1, Infinity})", //
        "Integrate(Log(x)/x,{x,1,Infinity})");
  }

  /**
   * An odd integrand over a range symmetric about 0 is 0; NIntegrate::oidiv follows when the
   * integral over the right half doesn't converge.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testNIntegrateOddIntegrandSymmetricRange() {
    check("Check(NIntegrate(x^5*Exp(-x^2), {x, -Infinity, Infinity}), failed)", //
        "0.0");
    check("Check(NIntegrate(Sin(x)^3, {x, -2, 2}), failed)", //
        "0.0");
    check("Check(NIntegrate(1/x^5, {x, -3, 3}), failed)", //
        "failed");
    check("Quiet(NIntegrate(1/x^5, {x, -3, 3}))", //
        "0.0");
    check("NIntegrate(x^4, {x, -1, 1})", //
        "0.4");
    check("Quiet(NIntegrate(1/x^3, {x, 2, -2}))", //
        "0.0");
    // a zero known to the working precision behind the decimal point
    check("NIntegrate(x^3*Exp(-x^2), {x, -2, 2}, WorkingPrecision->30)", //
        "0.0*10^-30");
    check("Check(NIntegrate(1/x^3, {x, -1, 1}, WorkingPrecision->30), failed)", //
        "failed");
    // limits with equal machine values are no symmetric range: the integral is 10^-20+5*10^-41
    check("Abs(10^20*NIntegrate(x, {x, -1, 1 + 10^-20}, WorkingPrecision->30) - 1) < 10^-15", //
        "True");
    // nor are limits too large for a machine number: the integral is Log(10)
    check("Abs(NIntegrate(x/(1 + x^2), {x, -10^400, 10^401}) - Log(10)) < 10^-6", //
        "True");
    check("NIntegrate(x^3, {x, -1/3, 1/3})", //
        "0.0");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateRationalPoleWithRadicalFactor() {
    // 2*x^4-5 vanishes inside [1,2], the radical factor doesn't: a pole of order 1, found before
    // the search for an antiderivative
    // message - Integrate: Integral of ... does not converge on {x,1,2}.
    check("Integrate(x^2*(x^2-1)^(1/3)/(2*x^4-5),{x,1,2})", //
        "Integrate((x^2*(-1+x^2)^(1/3))/(-5+2*x^4),{x,1,2})");
    check("Check(N(Integrate(x^2*(x^2-1)^(1/3)/(2*x^4-5),{x,1,2})), failed)", //
        "failed");
    check("Check(NIntegrate(x^2*(x^2-1)^(1/3)/(2*x^4-5),{x,1,2}), failed)", //
        "failed");
    // a pole at a bound
    check("Integrate((x+2)^(1/3)/(x^2-x),{x,1,3})", //
        "Integrate((2+x)^(1/3)/(-x+x^2),{x,1,3})");
    // the numerator vanishes at the root: no pole, no message
    check("Integrate((x^2-3)^(1/3)*Sin(x^2-3)/(x^2-3),{x,0,2})", //
        "Integrate(-Sin(3-x^2)/(-3+x^2)^(2/3),{x,0,2})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateRadicalVanishingAtIrrationalPole() {
    // the cube root vanishes at Sqrt(2) like |x-Sqrt(2)|^(1/3): the integrand is ~|x-Sqrt(2)|^(-2/3)
    // and integrable, although the cube root of the rounding error at the machine root isn't small
    check("r=Check(Integrate(Surd(x-Sqrt(2),3)/(x^2-2),{x,0,2}),failed);"
        + "{FreeQ(r,Integrate),Chop(N(r)-NIntegrate(Surd(x-Sqrt(2),3)/(x^2-2),{x,0,Sqrt(2),2}))}", //
        "{True,0}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateRootNextToBoundIsNoPole() {
    // Sqrt(2) lies just below the lower bound; the upper bound 2 is a root of the denominator, but
    // the numerator vanishes there too: no pole, no message
    check("Check(Integrate(Sin(Pi*x/2)/((x-2)*(x^2-2)),{x,14142135624/10^10,2}),failed)", //
        "Integrate(Sin(1/2*Pi*x)/((-2+x)*(-2+x^2)),{x,1767766953/1250000000,2})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIntegrateRadicandRootSplit() {
    // the radicand is negative on [4,4.152...) and changes its sign at a root of a quartic: the
    // split point is a Root object, a limit at its Ferrari radicals didn't finish
    check("r=Integrate(x/Sqrt(x^4+10*x^2-96*x-71),{x,4,9});"
        + "{FreeQ(r,Integrate),Chop(N(r)-NIntegrate(x/Sqrt(x^4+10*x^2-96*x-71),{x,4,9}))}", //
        "{True,0}");
    // on [3,6] the argument of the logarithm of the antiderivative crosses the negative real axis
    // near x == 3.55: the antiderivative jumps, the integral stays unevaluated
    check("Integrate(x/Sqrt(x^4+10*x^2-96*x-71),{x,3,6})", //
        "Integrate(x/Sqrt(-71-96*x+10*x^2+x^4),{x,3,6})");
  }

  @Test
  public void testIntegrateReversedBoundsAcrossPole() {
    // the singular points are searched between the limits in increasing order
    check("Integrate(Tan(x), {x, 1, -3})", //
        "Integrate(Tan(x),{x,1,-3})");
    check("Integrate(1/(x-2), {x, 3, 1})", //
        "Integrate(1/(-2+x),{x,3,1})");
    check("Integrate(Tan(x), {x, 1, -1})", //
        "0");
  }

  @Test
  public void testIntegratePeriodicPolesOnBothSidesOfSymbolicBound() {
    // the symbolic bound may lie below the numeric one: the poles on both sides count
    check("Integrate(Sec(x)^2, {x, 0, t})", //
        "ConditionalExpression(Tan(t),t>-Pi/2&&t<Pi/2)");
    check("Integrate(Cot(x), {x, 2, t})", //
        "ConditionalExpression(Log(Csc(2)*Sin(t)),t>0&&t<Pi)");
    // two symbolic limits: any pole of the family may lie between them
    check("Integrate(Sec(x)^2, {x, p, q})", //
        "Integrate(Sec(x)^2,{x,p,q})");
    // a family of removable singularities is no pole
    check("Integrate(1/(1+Tan(x)^2), {x, p, q})", //
        "-p/2+q/2-1/2*Cos(p)*Sin(p)+1/2*Cos(q)*Sin(q)");
  }

  @Test
  public void testIntegrateRescaledSymbolicBound() {
    // x == c*u on {u,0,1}: the value holds for every c
    check("Integrate(Sqrt(c*x-x^2), {x, 0, c})", //
        "1/8*c*Sqrt(c^2)*Pi");
    check("Integrate(Log(c-x), {x, 0, c})", //
        "-c+c*Log(c)");
    check("Integrate(x^2*Sqrt(s^2-x^2), {x, -s, s})", //
        "1/8*Pi*s^3*Sqrt(s^2)");
    check("Integrate(Sqrt(s^2+x^2), {x, 0, s})", //
        "s*Sqrt(s^2)*(1/Sqrt(2)+ArcSinh(1)/2)");
    // a parameter which isn't the bound
    check("Integrate(Sqrt(d^2-x^2), {x, 0, s})", //
        "Integrate(Sqrt(d^2-x^2),{x,0,s})");
  }

  @Test
  public void testInexactIntegrand() {
    check("{Integrate(2.5,x),Integrate(2.5*x^2,x),Integrate(1.5*a*x,x),Integrate(x^2.0,x)}", //
        "{2.5*x,0.833333*x^3,0.75*a*x^2,0.333333*x^3}");
    check("{Integrate(Sin(1.25*x),x),Integrate(1.5*E^x,x),Integrate(1.5*Sin(Pi*x),x)}", //
        "{-0.8*Cos(1.25*x),1.5*E^x,-0.477465*Cos(Pi*x)}");
    check("{Integrate(2.5,{x,1,3}),Integrate(2.5,{x,u,v}),Integrate(1.5*x*y,x,y)}", //
        "{5.0,-2.5*u+2.5*v,0.375*x^2*y^2}");
    check("Precision(Integrate(2.5`30*x,{x,0,1}))", //
        "30");
    check("{Integrate({1.5*x,x},x),Integrate(1.5*f(x),x),Integrate(1.5*f(x),{x,0,1})}", //
        "{{0.75*x^2,x^2/2},1.5*Integrate(f(x),x),Integrate(1.5*f(x),{x,0,1})}");
    // the exact summands have an exact integral
    check("{Integrate(Cos(x)+0.25*Sin(y)+x^2,x),Integrate(x+1.5*x,x),Integrate(1.5*x+2.5,x)}", //
        "{x^3/3+Sin(x)+0.25*x*Sin(y),1.25*x^2,2.5*x+0.75*x^2}");
    // the parts have no elementary integral, the sum has one
    check("Integrate(1.0*E^x*Log(x)+E^x/x,x)", //
        "E^x*Log(x)");
  }

  @Test
  public void testInexactIntegrandCancellation() {
    // the exact value is a difference of much greater terms
    check("Integrate(1.5*x^12*E^x,{x,0,1})", //
        "0.29265");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInexactIntegrandCancellationSlow() {
    check("{Integrate(1.5*x^15*E^x,{x,0,1}),Integrate(1.5*x^20*E^x,{x,0,1})}", //
        "{0.240639,0.185706}");
    check("{Integrate(x^12*Sin(1.0*x),{x,0,1}),Integrate(1.5*x^12*E^(I*x),{x,0,1})}", //
        "{0.0614651,0.0689532+I*0.0921976}");
  }

  @Test
  public void testInexactIntegrandExactArguments() {
    // the arguments of the functions in the integrand stay as they are
    check("{Integrate(1.5*c(1)*x,x),Integrate(1.5*x*Indexed(a,1),x),Integrate(1.5*x*Subscript(a,2),x)}", //
        "{0.75*x^2*c(1),0.75*x^2*Indexed(a,{1}),0.75*x^2*Subscript(a,2)}");
    check("Integrate(1.5*c(1)*x,x)/.c(1)->4", //
        "3.0*x^2");
    check("Integrate(1.5*f(2)*x+g(1)*Sin(x),x)", //
        "0.75*x^2*f(2)-Cos(x)*g(1)");
    check("{Integrate(1.5*f(2.5)*x,x),Integrate(1.5*f(1/2)*x,x),Integrate(1.5*x*f(Pi,{1,2}),x)}", //
        "{0.75*x^2*f(2.5),0.75*x^2*f(1/2),0.75*x^2*f(Pi,{1,2})}");
    // orders
    check("{Integrate(1.5*BesselJ(1,x),x),Integrate(1.5*Gamma(3,x),x)}", //
        "{-1.5*BesselJ(0,x),1.5*x*Gamma(3,x)-1.5*Gamma(4,x)}");
    // limits of the integral
    check("Integrate(1.5*x,{x,f(1/2),g(2)})", //
        "-0.75*f(1/2)^2+0.75*g(2)^2");
    check("{Integrate(1.5*x*Sin(x/3),x),Integrate(1.5*(Sin(x/3)+1/3),x)}", //
        "{-4.5*x*Cos(x/3)+13.5*Sin(x/3),0.5*x-4.5*Cos(x/3)}");
  }
}
