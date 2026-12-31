package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Series of fast decreasing terms, sums with characters and hyperbolic functions, Pell equations
 * with large fundamental solutions, infinite continued fractions and integrals of the integer part
 * of <code>1/x</code>.
 */
public class FastSeriesAndPellTest extends ExprEvaluatorTestCase {

  @Tag(TestTags.SLOW)
  @Test
  public void testFastSeriesOfPrimes() {
    check("NSum(1/Product(Prime(k),{k,1,n}),{n,1,Infinity})", //
        "0.70523");
    check("NSum(1/Prime(n)!,{n,1,Infinity})", //
        "0.675198");
    check("N(Sum(1/Prime(n)!,{n,1,Infinity}))", //
        "0.675198");
    check(
        "Abs(NSum(1/Fibonacci(Prime(n)),{n,1,Infinity},WorkingPrecision->25)-N(Sum(1/Fibonacci(Prime(n)),{n,1,40}),30))<10^-24", //
        "True");
    check("Abs(NSum((-1)^n/Prime(n)!,{n,1,Infinity})-N(Sum((-1)^n/Prime(n)!,{n,1,20})))<10^-14", //
        "True");
    // the terms of this series decrease too slowly to be added
    check("NSum(1/(Prime(k)*Log(k+1)^3),{k,1,Infinity})", //
        "NSum(1/(Prime(k)*Log(k+1)^3),{k,1,Infinity})");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testFastSeriesOfPowers() {
    // the rest of a series of terms like n^-p isn't the one of a geometric series
    for (String term : new String[] {"EulerPhi(n)/(n^11+4)", "(-1)^PrimeOmega(n)/(n^12+1)",
        "DivisorSigma(1,n)/(n^14+3)", "EulerPhi(n)/((n-15)^12+2)"}) {
      check("Abs(NSum(" + term + ",{n,1,Infinity})/N(Sum(N(" + term
          + ",30),{n,1,500}),25)-1)<10^-15", //
          "True");
    }
    check(
        "Abs(NSum(EulerPhi(n)/(n^20+1),{n,1,Infinity},WorkingPrecision->30)/N(Sum(N(EulerPhi(n)/(n^20+1),45),{n,1,300}),40)-1)<10^-29", //
        "True");
    // the rest behind the first terms isn't below 30 digits
    check("NSum(EulerPhi(n)/(n^9+1),{n,1,Infinity},WorkingPrecision->30)", //
        "NSum(EulerPhi(n)/(n^9+1),{n,1,Infinity},WorkingPrecision->30)");
  }

  @Test
  public void testPellWithLongPeriod() {
    check("Reduce(x^2-394*y^2==-1&&x>0&&y>0&&y<10^20,{x,y},Integers)", //
        "x==395023035&&y==19900973");
    check("Reduce(x^2-421*y^2==-12&&x>0&&y>0&&y<10^14,{x,y},Integers)", //
        "(x==82&&y==4)||(x==7239602387&&y==352836631)||(x==16240838127673&&y==\n"
            + "791530018261)");
    check("Reduce(x^2-478*y^2==-1,{x,y},Integers)", //
        "False");
    check("Length(Solve(x^2+1==394*y^2,{x,y},Integers))", //
        "4");
  }

  @Test
  public void testPellClassesAgreeWithSearch() {
    // both ways of finding the classes, compared with all the points of a box
    check(
        "Table(Module({s=Select(Range(0,3000),IntegerQ(Sqrt(n+d*#^2))&)},"
            + "s==Sort({ToRules(Reduce(x^2-d*y^2==n&&x>=0&&y>=0&&y<=3000,{x,y},Integers))}[[All,2,2]])),"
            + "{d,{109,181}},{n,{36,-27,45}})", //
        "{{True,True,True},{True,True,True}}");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testSumWithCharacter() {
    check("Sum(KroneckerSymbol(5,k)/k^2,{k,1,Infinity})", //
        "4/25*Pi^2/Sqrt(5)");
    check("Sum(JacobiSymbol(k,3)/k,{k,1,Infinity})", //
        "Pi/(3*Sqrt(3))");
    check("Sum(KroneckerSymbol(-3,2*k+1)/(2*k+1),{k,0,Infinity})", //
        "Pi/(2*Sqrt(3))");
    check("Sum(DirichletCharacter(4,2,k)/k^3,{k,1,Infinity})", //
        "Pi^3/32");
    check("Sum(GCD(k,4)/k^2,{k,1,Infinity})", //
        "11/48*Pi^2");
    check("Sum(GCD(k,6)/2^k,{k,0,Infinity})", //
        "482/63");
    // KroneckerSymbol(3,k) isn't periodic in k, only for the odd k
    check("Sum(KroneckerSymbol(3,k)*x^k,{k,1,Infinity})", //
        "Sum(x^k*KroneckerSymbol(3,k),{k,1,Infinity})");
    check("Sum(KroneckerSymbol(-1,3*k+1)/7^k,{k,0,Infinity})", //
        "Sum(KroneckerSymbol(-1,1+3*k)/7^k,{k,0,Infinity})");
    check("Sum(JacobiSymbol(5,k)*x^k,{k,1,Infinity})", //
        "Sum(x^k*JacobiSymbol(5,k),{k,1,Infinity})");
    check("With({s=Sum(KroneckerSymbol(3,4*k+2)*x^k,{k,0,Infinity})},"
        + "FreeQ(s,Sum)&&CoefficientList(Normal(Series(s,{x,0,20})),x)=="
        + "Table(KroneckerSymbol(3,4*k+2),{k,0,20}))", //
        "True");
    check("Sum(JacobiSymbol(-1,2*k+1)/5^k,{k,0,Infinity})", //
        "5/6");
    // the harmonic part doesn't cancel
    check("Sum(GCD(k,4)/k,{k,1,Infinity})", //
        "Sum(GCD(4,k)/k,{k,1,Infinity})");
  }

  @Test
  public void testReflectionOfPolyGamma() {
    check("FunctionExpand(PolyGamma(1,1/5)+PolyGamma(1,4/5))", //
        "(2+2/Sqrt(5))*Pi^2");
    check("FunctionExpand(PolyGamma(1/3)-PolyGamma(2/3))", //
        "-Pi/Sqrt(3)");
    check("FunctionExpand(PolyGamma(2,1/4)-PolyGamma(2,7/4)+x)", //
        "-128/27-4*Pi^3+x");
    // the same sign for an even order doesn't reflect
    check("FunctionExpand(PolyGamma(2,1/5)+PolyGamma(2,4/5))", //
        "PolyGamma(2,1/5)+PolyGamma(2,4/5)");
  }

  @Test
  public void testHyperbolicZetaSums() {
    check("Sum(1/(k^3*(E^(2*Pi*k)-1)),{k,1,Infinity})", //
        "7/360*Pi^3-Zeta(3)/2");
    check("Sum(Coth(Pi*k)/k^7,{k,1,Infinity})", //
        "19/56700*Pi^7");
    check("Sum((-1)^k*Csch(Pi*k)/k^3,{k,1,Infinity})", //
        "-Pi^3/360");
    check("Sum(3*k/(E^(2*Pi*k)-1),{k,2,Infinity})", //
        "3*(1/24-1/(-1+E^(2*Pi))-1/(8*Pi))");
    // no such value for this exponent
    check("Sum(Coth(Pi*k)/k^5,{k,1,Infinity})", //
        "Sum(Coth(k*Pi)/k^5,{k,1,Infinity})");
  }

  @Test
  public void testLogarithmOfProduct() {
    check("Sum(1/(k*(2^k-1)),{k,1,Infinity})", //
        "-Log(QPochhammer(1/2,1/2))");
    check("Sum(Log(1-1/3^k),{k,1,Infinity})", //
        "Log(QPochhammer(1/3,1/3))");
    check("Abs(N(Sum(2*Log(1-1/3^k),{k,2,Infinity}))-NSum(2*Log(1-1/3^k),{k,2,Infinity}))<10^-12", //
        "True");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testInfiniteContinuedFraction() {
    check("ContinuedFractionK(1,k,{k,1,Infinity})", //
        "BesselI(1,2)/BesselI(0,2)");
    check("ContinuedFractionK(1,2*k+1,{k,1,Infinity})", //
        "-1+Coth(1)");
    check("ContinuedFractionK(-1,2*k+1,{k,1,Infinity})", //
        "-1+Cot(1)");
    check("ContinuedFractionK(1,2,{k,1,Infinity})", //
        "-1+Sqrt(2)");
    check("N(ContinuedFractionK(k,1,{k,1,Infinity}))", //
        "0.525135");
    // 4/Pi == 1+1/(3+4/(5+9/(7+...)))
    check("Abs(N(ContinuedFractionK(k^2,2*k+1,{k,1,Infinity}),30)-N(4/Pi-1,30))<10^-29", //
        "True");
    check("Abs(N(ContinuedFractionK(-3,-2*k-5,{k,2,Infinity}))"
        + "-N(Fold(-3/(-2*#2-5+#1)&,0,Reverse(Range(2,30)))))<10^-10", //
        "True");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testContinuedFractionWithLinearNumerators() {
    // error function
    check("ContinuedFractionK(2*k,2,{k,1,Infinity})", //
        "-2+2/(E*Sqrt(Pi)*Erfc(1))");
    check("ContinuedFractionK(2*k,-2,{k,1,Infinity})", //
        "2-2/(E*Sqrt(Pi)*Erfc(1))");
    // confluent hypergeometric function
    check("ContinuedFractionK(k,k+1,{k,1,Infinity})", //
        "(3-E)/(-2+E)");
    check("ContinuedFractionK(-k,k+3,{k,1,Infinity})", //
        "-3+E");
    // hypergeometric function
    check("ContinuedFractionK(k^2/4,2*k+1,{k,1,Infinity})", //
        "1/2*(-2+1/ArcTan(1/2))");
    check("ContinuedFractionK(-k^2/4,2*k+1,{k,1,Infinity})", //
        "1/2*(-2+1/ArcTanh(1/2))");
    check("Table(Abs(N(ContinuedFractionK(3*(k+1),d,{k,m,Infinity}),25)"
        + "-N(Fold(3*(#2+1)/(d+#1)&,0,Reverse(Range(m,m+1200))),30))<10^-23,{d,{4,-3}},{m,{0,2}})", //
        "{{True,True},{True,True}}");
    check("ContinuedFractionK(k^2+1,2*k+1,{k,1,Infinity})", //
        "ContinuedFractionK(k^2+1,2*k+1,{k,1,Infinity})");
  }

  @Test
  public void testIntegerPartOfReciprocal() {
    check("Integrate(FractionalPart(1/x),{x,0,1})", //
        "1-EulerGamma");
    check("Integrate(x^2*FractionalPart(1/x),{x,0,1})", //
        "1/2-Zeta(3)/3");
    check("Integrate(x*Floor(1/x),{x,0,1})", //
        "Pi^2/12");
    check("Integrate(x*Log(x)*Floor(1/x),{x,0,1})", //
        "-Pi^2/24+Zeta'(2)/2");
    // the integral diverges
    check("Integrate(Floor(1/x),{x,0,1})", //
        "Integrate(Floor(1/x),{x,0,1})");
  }

  @Test
  public void testPolynomialOverExponential() {
    check("Integrate(x*(x-3)/(E^x-1),{x,0,Infinity})", //
        "-Pi^2/2+2*Zeta(3)");
    check("Integrate((x^3+2*x-1)/(E^(2*x)+1),{x,0,Infinity})", //
        "Pi^2/24+7/1920*Pi^4-Log(2)/2");
  }

  @Test
  public void testSeriesOfHypergeometricFunction() {
    check("Series(1/(2-Hypergeometric2F1(-1/2,-1/2,1,4*x)),{x,0,5})", //
        "1+x+5/4*x^2+7/4*x^3+173/64*x^4+295/64*x^5+O(x)^6");
    check("Series(Hypergeometric2F1(1/2,1/2,1,x),{x,0,3})", //
        "1+x/4+9/64*x^2+25/256*x^3+O(x)^4");
  }

  @Test
  public void testIdentitiesInSolve() {
    check("Solve({0,0}==0,x)", //
        "{{}}");
    check("Solve({{0,x-3},{0,0}}==0,x)", //
        "{{x->3}}");
    check("NSolve({0,0}==0,x)", //
        "{{}}");
    check("Solve({0,1}==0,x)", //
        "{}");
    check("FindInstance({0,0}==0,{x,y},Integers)", //
        "{{x->0,y->0}}");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testBoundedPerturbationOfPolynomial() {
    check("Solve(Cos(x)==x,x,Reals)", //
        "{{x->Root({-#1+Cos(#1)&,0.739085})}}");
    check("Solve(Cos(x)==x^2,x,Reals)", //
        "{{x->Root({-#1^2+Cos(#1)&,-0.824132})},{x->Root({-#1^2+Cos(#1)&,0.824132})}}");
    check("SolveValues(x+Sin(x)==2,x,Reals)", //
        "{Root({-2+#1+Sin(#1)&,1.10606})}");
    check("Length(Solve(Sin(5*x)==x/2,x,Reals))", //
        "7");
    check("Solve(Sin(x)==a*x,x,Reals)", //
        "Solve(Sin(x)==a*x,x,Reals)");
  }

  @Test
  public void testMaximumOfShiftedSine() {
    check("MaxValue(3+Sin(5*x+1),x)", //
        "4");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testMaximumOfTrigonometricPolynomial() {
    // a rational function of Tan(x/2)
    check("MaxValue(Sin(x)+Cos(2*x)+Cos(3*x),x)", //
        "Root(-54+1080*#1+16569*#1^2+8528*#1^3-19532*#1^4-432*#1^5+2916*#1^6&,6,0)");
    check("m=Minimize(Sin(x)-Sin(2*x)+Sin(3*x),x);"
        + "N(m[[1]]-(Sin(x)-Sin(2*x)+Sin(3*x)/.m[[2]]),20)//Chop", //
        "0");
    // the value at Pi is the limit for Tan(x/2)->Infinity
    check("Maximize(Cos(2*x)-3*Cos(x),x)", //
        "{4,{x->Pi}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNumericalSumOfPeriodicTerms() {
    // Sum(DirichletCharacter(23,2,k)/k^3,{k,1,23*1000}) up to 10^(-9)
    check("Chop(NSum(DirichletCharacter(23,2,k)/k^3,{k,1,Infinity})"
        + "-Sum(N(DirichletCharacter(23,2,k))/k^3,{k,1,2300}),10^(-6))", //
        "0");
    check("NSum(KroneckerSymbol(k,19)/k^2,{k,1,Infinity},WorkingPrecision->20)", //
        "0.76885127439924648969");
    // the terms don't tend to 0
    check("NSum(KroneckerSymbol(k,7),{k,1,Infinity})", //
        "NSum(KroneckerSymbol(k,7),{k,1,Infinity})");
  }

  @Test
  public void testNumericalSumOfDoublyExponentialTerms() {
    check("NSum(1/(1+3^(2^k)),{k,0,Infinity})", //
        "0.362348");
    check("NSum(1/LucasL(2^k),{k,1,Infinity})-N(Sum(1/LucasL(2^k),{k,1,7}))", //
        "0.0");
    check("NSum(k/3^(3^k),{k,0,Infinity},WorkingPrecision->20)", //
        "0.037138647564281030553");
    check("NSum(3^(3^k),{k,0,Infinity})", //
        "ComplexInfinity");
  }

  @Test
  public void testInstancesOfPellFamilies() {
    check("FindInstance(x^2-29*y^2==1&&y>10^8,{x,y},Integers)", //
        "{{x->3765920568201,y->699313893460}}");
    check("FindInstance(x^2-13*y^2==-1&&x>100&&y>0,{x,y},Integers,2)", //
        "{{x->23382,y->6485},{x->30349818,y->8417525}}");
    // no condition: numbers, not the truth values
    check("FindInstance(True,{u,v})", //
        "{{u->0,v->0}}");
  }

  @Test
  public void testRealZerosWithoutInterval() {
    check("Solve(x^2+Cos(x)==-2,x,Reals)", //
        "{}");
    check("SolveValues(2*x+Cos(x)==3,x,Reals)", //
        "{Root({-3+2*#1+Cos(#1)&,1.42967})}");
    check("Reduce(2*x+Cos(x)==3,x,Reals)", //
        "x==Root({-3+2*#1+Cos(#1)&,1.42967})");
    check("Reduce(x^2+Cos(x)==-2,x,Reals)", //
        "False");
  }

  @Test
  public void testLimitOfRealAndImaginaryPart() {
    // Gamma(2*I*w) == -I/(2*w)-EulerGamma+...
    check("Limit(Re(Gamma(2*I*w)),w->0)", //
        "-EulerGamma");
    check("Limit(w*Im(Zeta(1+2*I*w)),w->0)", //
        "-1/2");
    check("Limit(Re(Zeta(1+I*w))+Re(Gamma(I*w)),w->0)", //
        "0");
    // Re isn't differentiable
    check("Limit(Re((1+I*w)*BesselJ(0,w)/(I*w)),w->0)", //
        "1");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNumericalSumOfOscillatingPeriods() {
    // a period times I^k isn't smooth
    check("Chop(NSum(I^k*Mod(k,5)/k^3,{k,1,Infinity})"
        + "-Sum(N(I^k*Mod(k,5)/k^3),{k,1,2000}),10^(-6))", //
        "0");
    check("Chop(NSum(E^(I*k)*KroneckerSymbol(k,11)/k^3,{k,1,Infinity})"
        + "-Sum(N(E^(I*k)*KroneckerSymbol(k,11)/k^3),{k,1,2000}),10^(-6))", //
        "0");
    // the residue classes are summed one by one
    check("Chop(NSum(KroneckerSymbol(k,13)*Sqrt(k)/(k^2+3),{k,1,Infinity})"
        + "-Sum(N(KroneckerSymbol(k,13)*Sqrt(k)/(k^2+3)),{k,1,13*400}),10^(-5))", //
        "0");
    // this one converges only as a whole
    check("NSum(KroneckerSymbol(k,5)/k,{k,1,Infinity})-N(2*Log(GoldenRatio)/Sqrt(5))//Chop", //
        "0");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testMaximumOfHighFrequency() {
    // the polynomial in Tan(x/2) would have the degree 80
    check("TimeConstrained(Maximize(Cos(40*x)+3*Sin(x),x),60,slow)", //
        "Maximize(Cos(40*x)+3*Sin(x),x)");
  }
}
