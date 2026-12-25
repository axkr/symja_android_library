package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Series at a logarithmic singularity or with a symbolic power in front, and limits of quotients of logarithms with symbolic constants. */
public class LogarithmicSeriesTest extends ExprEvaluatorTestCase {

  @Test
  public void testExponentialIntegrals() {
    check("Series(CosIntegral(2*x),{x,0,4})", //
        "EulerGamma+Log(2)+Log(x)-x^2+x^4/6+O(x)^5");
    check("Series(CoshIntegral(x),{x,0,4})", //
        "EulerGamma+Log(x)+x^2/4+x^4/96+O(x)^5");
    check("Series(ExpIntegralEi(3*x),{x,0,2})", //
        "EulerGamma-I*Pi*Floor((Pi+Arg(x))/(2*Pi))+Log(3)+Log(x)+3*x+9/4*x^2+O(x)^3");
    check("Series(CosIntegral(Sqrt(x)),{x,0,2})", //
        "EulerGamma+Log(x)/2-x/4+x^2/96+O(x)^3");
    check("Series(Gamma(0,2*x),{x,0,3})", //
        "-EulerGamma-Log(2)-Log(x)+2*x-x^2+4/9*x^3+O(x)^4");
    check("Series(Gamma(-2,x),{x,0,1})", //
        "1/(2*x^2)-1/x+1/4*(3-2*EulerGamma-2*Log(x))+x/6+O(x)^2");
  }

  @Test
  public void testBesselY() {
    check("Series(BesselY(1,2*x),{x,0,1})", //
        "-1/(Pi*x)+((-1+2*EulerGamma+2*Log(x))*x)/Pi+O(x)^2");
    check("Chop(N((BesselY(2,x)-Normal(Series(BesselY(2,x),{x,0,7})))/.x->1/20),10^-9)", //
        "0");
  }

  /** The derivatives of x^a don't exist at 0. */
  @Test
  public void testSymbolicPower() {
    check("Series(Gamma(a,x),{x,0,2})", //
        "(-1/a+x/(1+a)-x^2/(2*(2+a))+O(x)^3)*x^a+Gamma(a)");
    check("Series(BesselI(v,x),{x,0,3})", //
        "(1/(2^v*Gamma(1+v))+x^2/(2^(2+v)*(1+v)*Gamma(1+v))+O(x)^4)*x^v");
    check("Series(x*BesselJ(v,2*x),{x,0,3})", //
        "(x/Gamma(1+v)-x^3/((1+v)*Gamma(1+v))+O(x)^4)*x^v");
    check("SeriesCoefficient(Gamma(a,x),{x,0,1})", //
        "SeriesCoefficient(Gamma(a,x),{x,0,1})");
  }

  @Test
  public void testBesselOfSymbolicOrder() {
    check("Series(BesselK(v,x),{x,0,1})", //
        "(Gamma(v)/2^(1-v)+O(x)^2)/x^v+(Gamma(-v)/2^(1+v)+O(x)^2)*x^v");
    check("Chop(N((Normal(Series(BesselY(v,x),{x,0,6}))-BesselY(v,x))/.{v->1/3,x->1/10}),10^-8)", //
        "0");
    check("Chop(N((Normal(Series(BesselJ(v,Sin(x)),{x,0,6}))-BesselJ(v,Sin(x)))/.{v->1/3,x->1/10}),10^-8)", //
        "0");
    // x^(2*v) is another function on the negative axis
    check("Series(BesselJ(v,x^2),{x,0,2})", //
        "(1/(2^v*Gamma(1+v))+O(x)^3)*(x^2)^v");
    check("Series(x^2*(b+x^a),{x,0,3})", //
        "b*x^2+O(x)^4+(x^2+O(x)^4)*x^a");
  }

  /** At the logarithmic branch point 1 of the argument. */
  @Test
  public void testSeriesAtOne() {
    check("Series(PolyLog(2,x),{x,1,2})", //
        "Pi^2/6+(1-Log(1-x))*(-1+x)+1/4*(-1+2*Log(1-x))*(1-x)^2+O(-1+x)^3");
    check("Series(EllipticK(x),{x,1,1})", //
        "1/2*(4*Log(2)-Log(1-x))+1/8*(2-4*Log(2)+Log(1-x))*(-1+x)+O(-1+x)^2");
    check("SeriesCoefficient(EllipticE(x),{x,1,1})", //
        "1/4*(1-4*Log(2)+Log(1-x))");
    check("Chop(N((Normal(Series(PolyLog(3,x),{x,1,5}))-PolyLog(3,x))/.x->101/100),10^-9)", //
        "0");
  }

  /** The Taylor coefficients of ArcTan(1/z) and SinIntegral(1/z) at 0 don't exist. */
  @Test
  public void testSeriesAtInfinity() {
    check("Asymptotic(SinIntegral(x),{x,Infinity,2})", //
        "Pi/2-Cos(x)/x-Sin(x)/x^2");
    check("Asymptotic(CosIntegral(3*x),x->Infinity)", //
        "Sin(3*x)/(3*x)");
    // the prefactor has the value of the function for a negative x
    check("Series((1/x+1)^m,{x,0,2})", //
        "(1+m*x+1/2*(-1+m)*m*x^2+O(x)^3)*(1/x)^m");
    check("Chop(N((1/x+1)^m-Normal(Series((1/x+1)^m,{x,0,4}))/.{x->-1/100,m->1/3}),10^(-8))", //
        "0");
    check("Chop(N(Cot(x)^m-Normal(Series(Cot(x)^m,{x,0,4}))/.{x->-1/100,m->1/3}),10^(-8))", //
        "0");
    check("Asymptotic(Erf(x),x->Infinity)", //
        "1");
    check("Normal(Series(x*CosIntegral(x),{x,Infinity,2}))", //
        "-Cos(x)/x+(1-2/x^2)*Sin(x)");
    check("{Asymptotic(ArcTan(2*x),x->Infinity),Asymptotic(Tanh(x),x->Infinity)}", //
        "{Pi/2,1}");
  }

  @Test
  public void testSeriesCoefficient() {
    check("SeriesCoefficient(SinhIntegral(x),{x,0,n})", //
        "Piecewise({{1/(n^2*Gamma(n)),Mod(n,2)==1&&n>=1}},0)");
    check("Table(SeriesCoefficient(SinIntegral(3*x),{x,0,n})/.n->k,{k,0,5})", //
        "{0,3,0,-3/2,0,81/200}");
    check("{SeriesCoefficient(SinIntegral(x),{x,0,5}),SeriesCoefficient(SinhIntegral(2*x),{x,0,3}),SeriesCoefficient(CosIntegral(x),{x,0,4}),SeriesCoefficient(BesselK(2,3*x),{x,0,-2})}", //
        "{1/600,4/9,1/96,2/9}");
  }

  /** 0*(b+Infinity) is no value of the quotient. */
  @Test
  public void testLimitOfLogarithms() {
    check("Limit((b+c*Log(t))/Log(t),t->0,Direction->\"FromAbove\")", //
        "c");
    check("Limit((b+2*Log(t))/(1+5*Log(t)),t->Infinity)", //
        "2/5");
    check("Limit((b+Gamma(t))/(1+4*Gamma(t)),t->Infinity)", //
        "1/4");
    check("Limit(7+(b-3*Log(t))/(d+Log(t)),t->Infinity)", //
        "4");
    check("Limit(b+b*Log(3*t),t->0,Direction->\"FromAbove\")", //
        "(-Infinity)*b");
    check("Limit(t*(b+c*Log(t)),t->0,Direction->\"FromAbove\")", //
        "0");
  }

  @Test
  public void testImpulseTransform() {
    check("{ZTransform(DiscreteDelta(n-5),n,z),ZTransform(KroneckerDelta(n,2),n,z),ZTransform(KroneckerDelta(n+4),n,z)}", //
        "{1/z^5,1/z^2,0}");
    check("ZTransform((n^2+1)*2^n*DiscreteDelta(n-3),n,z)", //
        "80/z^3");
    check("{ZTransform(DiscreteDelta(2*n-6),n,z),ZTransform(DiscreteDelta(2*n-5),n,z)}", //
        "{1/z^3,0}");
    check("{ZTransform(n*DiscreteDelta(n^2-5*n+6),n,z),ZTransform(DiscreteDelta(n^2-2),n,z)}", //
        "{3/z^3+2/z^2,0}");
    check("ZTransform(n*DiscreteDelta(n-k),n,z)", //
        "(k*UnitStep(k))/z^k");
  }

  @Test
  public void testMatrixCovariance() {
    check("Covariance({{1,2},{3,5},{4,9}},{{2},{3},{7}})", //
        "{{7/2},\n" //
            + " {9}}");
  }

  /** At a regular point the coefficients come from the derivatives, not from a series each. */
  @Test
  public void testCoefficientsAtRegularPoint() {
    check("SeriesCoefficient(SinIntegral(x),{x,2,3})", //
        "-Cos(2)/12-Sin(2)/24");
    check("SeriesCoefficient(PolyLog(2,x),{x,1/2,2})", //
        "2*(1-Log(2))");
    check("SeriesCoefficient(CosIntegral(x)*Sin(x),{x,3,2})", //
        "1/18*(6*Cos(3)^2-Cos(3)*Sin(3)-9*CosIntegral(3)*Sin(3)-3*Sin(3)^2)");
    // the argument is 0 at the point 2
    check("SeriesCoefficient(SinIntegral(x-2),{x,2,3})", //
        "-1/18");
    // the argument is regular at the point 0
    check("Chop(N((SinIntegral(3+2*x)-Normal(Series(SinIntegral(3+2*x),{x,0,8})))/.x->1/50),10^-9)", //
        "0");
  }
}
