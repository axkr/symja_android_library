package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Roots of exact constants in one radicand, extrema of objectives with <code>Abs</code>,
 * <code>Max</code> and <code>Min</code>, of constants and over regions, values of solutions of
 * differential equations, stationary processes and one-sided convolutions.
 */
public class ConstantRadicalsAndPiecewiseExtremaTest extends ExprEvaluatorTestCase {

  @Test
  public void testRootsOfConstants() {
    check("Sqrt(3)/Sqrt(Pi)", //
        "Sqrt(3/Pi)");
    check("Sqrt(5*Pi^2)", //
        "Sqrt(5)*Pi");
    check("Pi*Sqrt(3*Pi)", //
        "Sqrt(3)*Pi^(3/2)");
    check("1/Sqrt(3/Pi)", //
        "Sqrt(Pi/3)");
    check("1/Sqrt(3*Pi)", //
        "1/Sqrt(3*Pi)");
    check("Sqrt(3*Pi)/6", //
        "Sqrt(Pi/3)/2");
    check("Sqrt(Log(5))/Sqrt(Log(7))", //
        "Sqrt(Log(5)/Log(7))");
    check("(5*E)^(1/3)*E^(2/3)", //
        "5^(1/3)*E");
    // the content of a complex coefficient
    check("-3*I*Sqrt(Pi/3)", //
        "-I*Sqrt(3*Pi)");
    check("(2+I)*Sqrt(3*Pi)", //
        "(2+I)*Sqrt(3*Pi)");
    check("Sqrt(3+3*E)/Sqrt(1+E)", //
        "Sqrt(3)");
    // symbols keep their own roots
    check("Sqrt(u)/Sqrt(v)", //
        "Sqrt(u)/Sqrt(v)");
  }

  @Test
  public void testExtremaOfConstants() {
    check("Minimize(b,t)", //
        "{b,{t->0}}");
    check("Maximize(b^3,{s,t})", //
        "{b^3,{s->0,t->0}}");
    check("Minimize({6,t>4},t)", //
        "{6,{t->5}}");
    check("Minimize({6,s^2+t^2<=4},{s,t})", //
        "{6,{s->0,t->0}}");
  }

  @Test
  public void testPiecewiseLinearExtrema() {
    check("Minimize(Max(2*t,3-t),t)", //
        "{2,{t->1}}");
    check("Maximize(Min(t+1,5-3*t),t)", //
        "{2,{t->1}}");
    check("Minimize(Max(t^2,t+6),t)", //
        "{4,{t->-2}}");
    // a point inside of the stretch where the value is attained
    check("Minimize(Abs(t-2)+Abs(t-8),t)", //
        "{6,{t->5}}");
    check("Minimize(Max(t,5),t)", //
        "{5,{t->4}}");
    check("Minimize(Abs(s+1)+Abs(3*t-6),{s,t})", //
        "{0,{s->-1,t->2}}");
    check("Minimize(Max(s,t,4-s-t),{s,t})", //
        "{4/3,{s->4/3,t->4/3}}");
    check("Maximize(5-Abs(s)-Abs(s-t),{s,t})", //
        "{5,{s->0,t->0}}");
  }

  @Test
  public void testExtremaWithEquation() {
    check("Maximize({s*t,s+3*t==6},{s,t})", //
        "{3,{s->3,t->1}}");
    check("Minimize({s+t,s*t==9&&s>0&&t>0},{s,t})", //
        "{6,{s->3,t->3}}");
  }

  @Test
  public void testExtremaOverRegions() {
    check("Maximize(s+t,Element({s,t},Disk({0,0},3)))", //
        "{3*Sqrt(2),{s->3/Sqrt(2),t->3/Sqrt(2)}}");
    check("Minimize((t-7/3)^2,Element(t,Integers))", //
        "{1/9,{t->2}}");
    check("ArgMin((t-7/3)^2,Element(t,Integers))", //
        "2");
    check("ArgMax(s-t,Element({s,t},Disk()))", //
        "{1/Sqrt(2),-1/Sqrt(2)}");
  }

  @Test
  public void testDSolveValueOfExpression() {
    check("DSolveValue({y'(x)==3*y(x),y(0)==2},y(1),x)", //
        "2*E^3");
    check("DSolveValue({y''(x)==-4*y(x),y(0)==1,y'(0)==0},{y(Pi/2),y'(Pi/4)},x)", //
        "{-1,-2}");
    check("RSolveValue({a(n+1)==3*a(n),a(0)==2},a(4),n)", //
        "162");
  }

  @Test
  public void testSeparableExponential() {
    check("DSolve(y'(x)==E^(3*x-y(x)),y(x),x)", //
        "{{y(x)->Log(E^(3*x)/3+C(1))}}");
    check("DSolve(y'(x)==E^(x+y(x)),y(x),x)", //
        "{{y(x)->-Log(-E^x-C(1))}}");
  }

  @Test
  public void testStationaryProcessSlices() {
    check("Variance(ARProcess({1/3},2)[t])", //
        "9/4");
    check("Mean(ARProcess(c,{a},v)[t])", //
        "c/(1-a)");
    check("Variance(MAProcess({2,3},1)[t])", //
        "14");
    check("ARMAProcess({1/2},{1/3},1)[t]", //
        "NormalDistribution(0,2/3*Sqrt(13/3))");
    check("CovarianceFunction(WienerProcess(m,3),s,t)", //
        "9*Min(s,t)");
    check("CorrelationFunction(OrnsteinUhlenbeckProcess(m,s0,2),1,4)", //
        "1/E^6");
  }

  @Test
  public void testConvolutions() {
    check("Convolve(UnitStep(x),E^(-3*x^2),x,y)", //
        "1/2*Sqrt(Pi/3)*(1+Erf(Sqrt(3)*y))");
    check("Convolve(HeavisideTheta(x),E^(-2*x)*HeavisideTheta(x),x,y)", //
        "(1/2-1/(2*E^(2*y)))*HeavisideTheta(y)");
    check("DiscreteConvolve(KroneckerDelta(n-2),3^n,n,m)", //
        "3^(-2+m)");
    check("DiscreteConvolve(5*KroneckerDelta(n,4),n,n,m)", //
        "5*(-4+m)");
  }

  @Test
  public void testInverseLaplaceOfLog() {
    check("InverseLaplaceTransform(Log((s+3)/(s+1)),s,t)", //
        "(-1/E^(3*t)+E^(-t))/t");
    check("InverseLaplaceTransform(ArcTanh(3/s),s,t)", //
        "Sinh(3*t)/t");
    check("InverseLaplaceTransform(ArcCoth((2*s+1)/3),s,t)", //
        "Sinh(3/2*t)/(E^(t/2)*t)");
    check("InverseLaplaceTransform(ArcTan(5/s),s,t)", //
        "Sin(5*t)/t");
  }

  @Test
  public void testHaarFunctions() {
    check("WaveletPhi(HaarWavelet(),x)", //
        "Piecewise({{1,0<=x&&x<1}},0)");
    check("{WaveletPsi(HaarWavelet(),0),WaveletPsi(HaarWavelet(),1/2),WaveletPsi(HaarWavelet(),2/3)}", //
        "{0.0,0.0,-1.0}");
    // the Daubechies function of order 1 is continuous from the right
    check("{WaveletPsi(DaubechiesWavelet(1),1/2),WaveletPsi(DaubechiesWavelet(1),0),WaveletPhi(DaubechiesWavelet(1),Sqrt(3)/2)}", //
        "{-1.0,1.0,1.0}");
  }

  @Test
  public void testNormsAndIntegralsWithConstants() {
    check("Norm({{E,0},{0,2}})", //
        "E");
    check("SingularValueList({{E,1},{1,E}})", //
        "{1+E,-1+E}");
    check("Integrate(Cos(3*x)/(x^2+1),{x,-Infinity,Infinity})", //
        "Pi/E^3");
  }

  @Test
  public void testUnixTimeZone() {
    check("UnixTime({1970,1,3},TimeZone->0)", //
        "172800");
    check("UnixTime({1970,1,3},TimeZone->-1)", //
        "176400");
    // an hour ahead of GMT in winter, two in summer
    check("{UnixTime({1970,1,4},TimeZone->\"Europe/Vienna\"),UnixTime({2022,7,1},TimeZone->\"Europe/Vienna\")-UnixTime({2022,7,1},TimeZone->0)}", //
        "{255600,-7200}");
    check("UnixTime({1970,1,4},TimeZone->\"No/Zone\")", //
        "UnixTime({1970,1,4},TimeZone->No/Zone)");
  }

  @Test
  public void testRootsOfEqualSumsCancel() {
    check("Sqrt(3)*Sqrt(2+E)-Sqrt(6+3*E)", //
        "0");
    check("Sqrt(5)*Sqrt(1+Sqrt(3))===Sqrt(5+5*Sqrt(3))", //
        "True");
    check("Together(1/(t+Sqrt(2)*Sqrt(1+Pi)-Sqrt(2+2*Pi)))", //
        "1/t");
  }

  @Test
  public void testInfeasibleExtrema() {
    // the reduced problem has no point, too
    check("Minimize({s^4+Cos(t),s+t==2&&s^2<-3},{s,t})", //
        "{Infinity,{s->Indeterminate,t->Indeterminate}}");
    check("Maximize({s^2+Cos(t),s+t==2&&s^2<-3},{s,t})", //
        "{-Infinity,{s->Indeterminate,t->Indeterminate}}");
    check("Minimize({s^3+t,s+t==2},{s,t})", //
        "{-Infinity,{s->Indeterminate,t->Indeterminate}}");
    // a constant objective
    check("Minimize({7,s^2+t^2<=-9},{s,t})", //
        "{Infinity,{s->Indeterminate,t->Indeterminate}}");
  }

  @Test
  public void testManyPiecewiseLinearTerms() {
    check(
        "TimeConstrained(Minimize(Max(x,y,z,2-x,3-y)+Max(-x,3*y,4-z)+Max(x-y,y-x,2)+Abs(x)+Abs(y)+Abs(z-2),{x,y,z}),20)", //
        "{7,{x->0,y->0,z->2}}");
  }

  @Test
  public void testProcessArguments() {
    // a list of times has a joint distribution
    check("ARProcess({1/4},3)[{1,2}]", //
        "ARProcess({1/4},3)[{1,2}]");
    check("ARMAProcess({1/4},{1/5},3)[{1,2}]", //
        "ARMAProcess({1/4},{1/5},3)[{1,2}]");
    // not stationary
    check("CovarianceFunction(OrnsteinUhlenbeckProcess(0,2,-3),s,t)", //
        "CovarianceFunction(OrnsteinUhlenbeckProcess(0,2,-3),s,t)");
    check("CorrelationFunction(WienerProcess(0,2),0,3)", //
        "CorrelationFunction(WienerProcess(0,2),0,3)");
    check("CovarianceFunction(WienerProcess(0,2),-2,3)", //
        "CovarianceFunction(WienerProcess(0,2),-2,3)");
    check("CorrelationFunction(WienerProcess(0,2),1,9)", //
        "1/3");
  }

  @Test
  public void testTransformsAtSpecialArguments() {
    check("InverseLaplaceTransform(ArcTan(7/s),s,0)", //
        "7");
    check("InverseLaplaceTransform(Log((s+5)/(s+2)),s,0)", //
        "3");
    // no integer reaches the shift
    check("DiscreteConvolve(KroneckerDelta(n-1/3),5^n,n,m)", //
        "0");
    check("DiscreteConvolve(n^2,DiscreteDelta(n-3/2),n,m)", //
        "0");
    check("DiscreteConvolve(KroneckerDelta(n,j),n^2,n,m)", //
        "(-j+m)^2");
  }

  @Test
  public void testHaarFunctionsOfOtherArguments() {
    check("WaveletPhi(HaarWavelet(),{1/5,3})", //
        "{1.0,0.0}");
    check("WaveletPsi(HaarWavelet(),{1/5,{4/5,-1}})", //
        "{1.0,{-1.0,0.0}}");
    check("WaveletPhi(HaarWavelet(),2*I)", //
        "WaveletPhi(HaarWavelet(),I*2)");
  }

  @Test
  public void testAntiderivativeWithNegativeConstant() {
    // the constant 1-Sqrt(5) is negative, its square is not
    check("f=(1+x^2)/(((1-Sqrt(5))^2-4/5*x^2)*Sqrt(1+x^4));r=Integrate(f,x);" //
        + "Table(Abs(N((D(r,x)-f)/.x->p))<10^-8,{p,{1/4,3/2}})", //
        "{True,True}");
    // a negative constant with an even and with an odd power times a square root
    check("Integrate(x^2,x);Rubi`FixSimplify(x*(1-Sqrt(3))^2*Sqrt(2+Sqrt(3)))", //
        "Sqrt(8-4*Sqrt(3))*x");
    check("Integrate(x^2,x);Rubi`FixSimplify(x*(1-Sqrt(2))^3*Sqrt(3+2*Sqrt(2)))", //
        "-Sqrt(17-12*Sqrt(2))*x");
  }

  @Test
  public void testExtremaByBranches() {
    check("Maximize(Abs(s)+2*Abs(t),{s,t})", //
        "{Infinity,{s->Indeterminate,t->Indeterminate}}");
    check("Maximize({Abs(s)+Abs(t),s^2+t^2<=9},{s,t})", //
        "{3*Sqrt(2),{s->-3/Sqrt(2),t->-3/Sqrt(2)}}");
    check("Maximize({Abs(s),s^2+t^2<=-9},{s,t})", //
        "{-Infinity,{s->Indeterminate,t->Indeterminate}}");
    check("Minimize(Abs(Abs(s)-2)+Abs(t-1),{s,t})", //
        "{0,{s->-2,t->1}}");
    // the region of the linear program has no vertex
    check("Minimize(Abs(s-2*t),{s,t})", //
        "{0,{s->0,t->0}}");
    // a flat stretch between two kinks under a constraint
    check("Minimize({Abs(t-3)+Abs(t-7),t>=1},t)", //
        "{4,{t->5}}");
  }

  @Test
  public void testDSolveValueWithoutUnknown() {
    check("DSolveValue({y'(x)==2*y(x),y(0)==1},b+5,x)", //
        "5+b");
  }

  @Test
  public void testConvolutionsWithOneCausalSignal() {
    // the variable of the convolution is real
    check("Convolve(UnitStep(x),1/(9+x^2),x,y)", //
        "1/6*(Pi+2*ArcTan(y/3))");
    check("Convolve(E^(-2*x)*UnitStep(x),E^(-x^2),x,y)", //
        "1/2*E^(1-2*y)*Sqrt(Pi)*Erfc(1-y)");
    check("Convolve(UnitStep(x),E^(-c*x^2),x,y)", //
        "(Sqrt(Pi)*(1+Erf(Sqrt(c)*y)))/(2*Sqrt(c))");
    // the same signal in both orders
    check("r=Convolve(HeavisideTheta(x),UnitBox(x),x,y);" //
        + "{r===Convolve(UnitBox(x),HeavisideTheta(x),x,y),r/.{{y->-2},{y->1/4},{y->3}}}", //
        "{True,{0,3/4,1}}");
  }

  @Test
  public void testWienerCorrelation() {
    check("CorrelationFunction(WienerProcess(),s,t)", //
        "Min(s,t)/Sqrt(s*t)");
    check("CorrelationFunction(WienerProcess(),t,t)", //
        "1");
    check("CorrelationFunction(WienerProcess(1,2),3,12)", //
        "1/2");
  }
}
