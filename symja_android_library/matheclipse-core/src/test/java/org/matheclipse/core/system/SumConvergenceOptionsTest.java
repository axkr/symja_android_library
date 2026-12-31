package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** <code>SumConvergence</code> with options, several variables, phases and symbolic exponents. */
public class SumConvergenceOptionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testAssumptions() {
    check("SumConvergence(x^k/(k*5^k), k, Assumptions -> x \u2208 Reals)", //
        "x>=-5&&x<5");
    check("SumConvergence(1/k^(2*p), k, Assumptions -> p > 0)", //
        "p>1/2");
    check("SumConvergence(1/k^p, k, Assumptions -> p > 3)", //
        "True");
    check("Assuming(x > 0, SumConvergence(x^k/k, k))", //
        "x<1");
    check("SumConvergence({x^k, 1/k^p}, k, Assumptions -> x > 0)", //
        "{x<1,Re(p)>1}");
  }

  @Test
  public void testDirection() {
    check("SumConvergence(3^k, k)", //
        "False");
    check("SumConvergence(3^k, k, Direction -> -1)", //
        "True");
    check("SumConvergence(x^k/k, k, Direction -> -1)", //
        "Abs(x)>=1&&x!=1");
  }

  @Test
  public void testMethod() {
    check("SumConvergence(k*x^k, k, Method -> \"RatioTest\")", //
        "Abs(x)<1");
    check("SumConvergence(1/k^4, k, Method -> \"RatioTest\")", //
        "SumConvergence(1/k^4,k,Method->RatioTest)");
    check("SumConvergence(k/7^k, k, Method -> \"RootTest\")", //
        "True");
    check("SumConvergence(1/k^4, k, Method -> \"RaabeTest\")", //
        "True");
    check("SumConvergence(1/k, k, Method -> \"RaabeTest\")", //
        "False");
    check("SumConvergence(1/k^p, k, Method -> \"RaabeTest\")", //
        "Re(p)>1");
    check("SumConvergence(1/(k*Log(k)^2), k, Method -> \"RaabeTest\")", //
        "SumConvergence(1/(k*Log(k)^2),k,Method->RaabeTest)");
    check("SumConvergence(1/k^p, k, Method -> \"IntegralTest\")", //
        "Re(p)>1");
    check("SumConvergence(1/(k*Log(k)^p), k, Method -> \"IntegralTest\")", //
        "Re(p)>1");
    check("SumConvergence(1/(k*Log(k)^3), k, Method -> \"IntegralTest\")", //
        "True");
    check("SumConvergence((-1)^k/k, k, Method -> \"IntegralTest\")", //
        "SumConvergence((-1)^k/k,k,Method->IntegralTest)");
    check("SumConvergence(1/k^4, k, Method -> \"NoSuchTest\")", //
        "SumConvergence(1/k^4,k,Method->NoSuchTest)");
  }

  @Test
  public void testSeveralVariables() {
    check("SumConvergence(x^j/k^3, {j, k})", //
        "Abs(x)<1");
    check("SumConvergence(x^(j + k), {j, k})", //
        "Abs(x)<1");
    check("SumConvergence(1/(j*k^2), {j, k})", //
        "False");
    check("SumConvergence(1/(2*j^2 + j*k + 3*k^2)^s, {j, k})", //
        "Re(s)>1");
    check("SumConvergence(1/(j^4 + k^2), {j, k})", //
        "True");
    check("SumConvergence(1/(j^2 + k^2), {j, k})", //
        "False");
    // the coefficients have to be positive
    check("SumConvergence(1/(j^2 - j*k + k^2)^2, {j, k})", //
        "SumConvergence(1/(j^2-j*k+k^2)^2,{j,k})");
  }

  @Test
  public void testSymbolicExponents() {
    check("SumConvergence(Log(k)^q/k^p, k)", //
        "Re(p)>1||(Re(p)==1&&((p==1&&Re(q)<-1)||(Im(p)!=0&&Re(q)<0)))");
    check("SumConvergence(x^k*Log(k)^q/k, k)", //
        "Abs(x)<1||(Abs(x)==1&&x!=1)||(x==1&&Re(q)<-1)");
    check("SumConvergence(x^Log(k), k)", //
        "Abs(x)<1/E");
    check("SumConvergence(E^(-a*Sqrt(k))/k, k)", //
        "Re(a)>0||(Re(a)==0&&a!=0)");
    check("SumConvergence(1/k^a + 1/k^b, k)", //
        "Re(a)>1&&Re(b)>1");
    check("SumConvergence(k^(-1 + 2*I), k)", //
        "False");
    check("SumConvergence(k^(-1 + 2*I)/Log(k), k)", //
        "True");
  }

  /** The base tends to 1, while the exponent grows faster than the variable. */
  @Test
  public void testPowerOfQuotient() {
    check("SumConvergence((1 + 2/k)^(-k^2), k)", //
        "True");
    check("SumConvergence((1 + 1/k)^(k^2)/E^k, k)", //
        "False");
    check("SumConvergence((1 + 1/k)^(k^2)/(E^k*k^2), k)", //
        "True");
  }

  @Test
  public void testPeriodicFactors() {
    // the mean value of the periodic factor decides
    check("SumConvergence(Cos(6*Pi*k)/k, k)", //
        "False");
    check("SumConvergence(Sin(5*k)^2/k, k)", //
        "False");
    check("SumConvergence(Sin(5*k)^3/Sqrt(k), k)", //
        "True");
    check("SumConvergence((Mod(k, 5) - 2)/Sqrt(k), k)", //
        "True");
    check("SumConvergence(Mod(k, 5)/k, k)", //
        "False");
    check("SumConvergence(Sin(2*k)^2/k - 1/(2*k), k)", //
        "True");
  }

  @Test
  public void testSymbolicFrequency() {
    check("SumConvergence(Sin(k*x)/Sqrt(k), k)", //
        "Im(x)==0");
    check("SumConvergence(Cos(k*x)/Sqrt(k), k)", //
        "Im(x)==0&&x/(2*Pi)\u2209Integers");
    check("SumConvergence(Sin(k*x)/3^k, k)", //
        "Abs(Im(x))<Log(3)");
  }

  @Test
  public void testPhases() {
    // Sin(k^e), 0<e<1, needs a factor which is smaller than k^(e-1)
    check("SumConvergence(Sin(Sqrt(k))/Sqrt(k), k)", //
        "False");
    check("SumConvergence(Sin(Sqrt(k))/(Sqrt(k)*Log(k)), k)", //
        "True");
    check("SumConvergence(Cos(k^(1/3))/k^p, k)", //
        "Re(p)>2/3");
    check("SumConvergence(Sin(k^(4/3))/k^(3/4), k)", //
        "True");
    check("SumConvergence(Sin(k^3), k)", //
        "False");
    check("SumConvergence(k^(2*I*k)/k^(3/5), k)", //
        "True");
  }

  @Test
  public void testSmallDivisors() {
    check("SumConvergence(Tan(k)/k^8, k)", //
        "True");
    check("SumConvergence(Tan(k)/k^7, k)", //
        "SumConvergence(Tan(k)/k^7,k)");
    check("SumConvergence(Sec(k)^2/k, k)", //
        "False");
  }

  @Test
  public void testStepFunctions() {
    check("SumConvergence(Piecewise({{1/k, k < 50}}, 1/k^3), k)", //
        "True");
    check("SumConvergence(Max(k, 30)/k^2, k)", //
        "False");
    check("SumConvergence(Boole(k > 10)/k, k)", //
        "False");
    check("SumConvergence(k*UnitStep(8 - k), k)", //
        "True");
    check("SumConvergence(1/(k*(2 + Abs(k - 9))), k)", //
        "True");
  }

  @Test
  public void testSpecialFunctions() {
    check("SumConvergence(x^k*Fibonacci(k), k)", //
        "Abs(x)<1/GoldenRatio");
    check("SumConvergence(1/Prime(k), k)", //
        "False");
    check("SumConvergence(PolyGamma(2, k), k)", //
        "True");
    check("SumConvergence(ArcTan(k)/k, k)", //
        "False");
    check("SumConvergence(1 - Cos(3/k), k)", //
        "True");
    check("SumConvergence(5^k/Cosh(2*k), k)", //
        "True");
  }

  @Test
  public void testSumGenerateConditions() {
    check("Sum(x^k/k, {k, 1, Infinity}, GenerateConditions -> True)", //
        "ConditionalExpression(-Log(1-x),Abs(x)<=1&&x!=1)");
    check("Sum(x^j*y^k, {j, 0, Infinity}, {k, 0, Infinity}, GenerateConditions -> True)", //
        "ConditionalExpression(1/((1-x)*(1-y)),Abs(x)<1&&Abs(y)<1)");
    check("Sum(1/k^4, {k, 1, Infinity}, GenerateConditions -> True)", //
        "Pi^4/90");
    check("Sum(x^k, {k, 0, Infinity}, GenerateConditions -> True, Assumptions -> x > 0)", //
        "ConditionalExpression(1/(1-x),x<1)");
    check("Sum(x^k, {k, 0, Infinity}, GenerateConditions -> False)", //
        "1/(1-x)");
    // the terms x^(3*j) of every third index
    check("Sum(x^k, {k, 0, Infinity, 3}, GenerateConditions -> True)", //
        "ConditionalExpression(1/(1-x^3),Abs(x)<1)");
    check("Sum(1/3^k, {k, 1, Infinity}, {j, 1, k}, GenerateConditions -> True)", //
        "3/4");
    check("Sum(x^k, {k, 1, 3}, GenerateConditions -> True)", //
        "x+x^2+x^3");
  }

  /** The limit <code>-Infinity</code> is held, and the variable of the sum may have a value. */
  @Test
  public void testSumGenerateConditionsHeldIterator() {
    check("Sum(x^k, {k, -Infinity, 0}, GenerateConditions -> True)", //
        "ConditionalExpression(x/(-1+x),Abs(x)>1)");
    check("Sum(3^k, {k, -Infinity, 0}, GenerateConditions -> True)", //
        "3/2");
    check("k=7;Sum(x^k, {k, 0, Infinity}, GenerateConditions -> True)", //
        "ConditionalExpression(1/(1-x),Abs(x)<1)");
    check("k=7;Sum(x^k, {k, 0, Infinity, 2}, GenerateConditions -> True)", //
        "ConditionalExpression(1/(1-x^2),Abs(x)<1)");
  }

  /** Divergent parts of a sum may cancel, if one of them has a periodic factor. */
  @Test
  public void testCancellingParts() {
    check("SumConvergence(Sin(2*k)^2/k - 1/(2*k + 5), k)", //
        "True");
    check("SumConvergence(Sin(2*k)^2/k + 1/(2*k + 5), k)", //
        "False");
    check("SumConvergence(Sin(2*k)^2/k - 1/(3*k + 5), k)", //
        "False");
    check("SumConvergence(Mod(k, 5)/k - 2/(k + 3), k)", //
        "SumConvergence(-2/(3+k)+Mod(k,5)/k,k)");
    check("SumConvergence(Cos(3*k) + 1/k, k)", //
        "False");
    check("Check(Sum(Sin(2*k)^2/k - 1/(2*k + 5), {k, 1, Infinity}), \"divergent\", Sum::div)", //
        "Sum(-1/(5+2*k)+Sin(2*k)^2/k,{k,1,Infinity})");
  }

  /** <code>Sin(x)*E^(I*x)</code> has a part without a phase. */
  @Test
  public void testCancellingPhases() {
    check("SumConvergence(Cos(k^(1/3))*E^(I*k^(1/3))/k, k)", //
        "False");
    check("SumConvergence(Cos(k^(1/3))*E^(I*k^(1/3))/k^2, k)", //
        "True");
    check("SumConvergence(Cos(k^(1/3))*E^(2*I*k^(1/3))/k, k)", //
        "True");
  }

  /** The phase is a multiple of <code>Pi</code> or repeats itself. */
  @Test
  public void testPeriodicPhases() {
    check("SumConvergence(Sin(3*Pi*k^2), k)", //
        "True");
    check("SumConvergence(Sin(Pi*k^3 + Pi*k)*Sqrt(k), k)", //
        "True");
    check("SumConvergence(Cos(2*Pi*k^2)/k, k)", //
        "False");
    check("SumConvergence(Cos(Pi*k^2)/k, k)", //
        "True");
    check("SumConvergence(Sin(2*Pi*k^2/3)/Sqrt(k), k)", //
        "False");
    check("SumConvergence(x^k*Sin(3*Pi*k), k)", //
        "True");
    check("Check(Sum(Sin(3*Pi*k^2), {k, 1, Infinity}), \"divergent\", Sum::div)", //
        "Sum(Sin(3*k^2*Pi),{k,1,Infinity})");
  }

  /** The period 202 is too long to know the values. */
  @Test
  @Tag(TestTags.SLOW)
  public void testLongPeriod() {
    check("SumConvergence(Sin(Pi*k^2/101)/k, k)", //
        "SumConvergence(Sin(1/101*k^2*Pi)/k,k)");
  }

  /** A step function whose value isn't known for large <code>k</code>. */
  @Test
  public void testUnknownSteps() {
    check("SumConvergence(UnitStep(Log(k))/k, k)", //
        "False");
    check("SumConvergence(UnitStep(Cos(2*k))/k, k)", //
        "SumConvergence(UnitStep(Cos(2*k))/k,k)");
    check("SumConvergence(HeavisideTheta(Mod(k, 3) - 1)/k, k)", //
        "SumConvergence(HeavisideTheta(-1+Mod(k,3))/k,k)");
    check("SumConvergence(UnitStep(Cos(2*k), 9 - k), k)", //
        "True");
    check("SumConvergence(k*KroneckerDelta(k), k)", //
        "True");
    check("SumConvergence(KroneckerDelta(k - 8)/k, k)", //
        "True");
    check("SumConvergence(Abs(x*k)/3^k, k)", //
        "True");
    check("SumConvergence(Sign(x*k)/k!, k)", //
        "True");
  }

  /** The divergence is found also if the terms change their sign. */
  @Test
  public void testDivergentSum() {
    check("Check(Sum(Sin(3*k)^2/k, {k, 1, Infinity}), \"divergent\", Sum::div)", //
        "divergent");
  }

  @Test
  public void testRange() {
    check("SumConvergence(1/k^2, {k, 1, Infinity})", //
        "True");
    check("SumConvergence(1/k^2, {k, 0, Infinity})", //
        "False");
    check("SumConvergence(1/(k - 4)^2, {k, 1, Infinity})", //
        "False");
    check("SumConvergence(1/(k - 4)^2, {k, 5, Infinity})", //
        "True");
    check("SumConvergence(1/(k^2 - 2), {k, 0, Infinity})", //
        "True");
    check("SumConvergence(1/(k*Log(k)^2), {k, 1, Infinity})", //
        "False");
    check("SumConvergence(1/(k*Log(k)^2), {k, 2, Infinity})", //
        "True");
    check("SumConvergence(x^k/k!, {k, 0, Infinity})", //
        "True");
    check("SumConvergence(x^k/k, {k, 1, Infinity})", //
        "Abs(x)<=1&&x!=1");
    check("SumConvergence(1/(2*k + a)^3, {k, 1, Infinity})", //
        "-a/2\u2209Integers||a>-2");
    check("SumConvergence(1/(k^2 + a), {k, 0, Infinity})", //
        "SumConvergence(1/(a+k^2),{k,0,Infinity})");
    check("SumConvergence(1/k^2, {k, 1, 10})", //
        "SumConvergence(1/k^2,{k,1,10})");
  }

  @Test
  public void testTwoPowers() {
    check("SumConvergence(1/k^a - 1/k^b, k)", //
        "a==b||(Re(a)>1&&Re(b)>1)");
    check("SumConvergence(1/k^a - 2/k^b, k)", //
        "Re(a)>1&&Re(b)>1");
    check("SumConvergence(1/k - 1/k^b, k)", //
        "b==1");
    check("SumConvergence(1/k^3 - 1/k^b, k)", //
        "Re(b)>1");
    check("SumConvergence(Cos(Log(k))/k, k)", //
        "False");
    check("SumConvergence(Sin(2*Log(k))/k^p, k)", //
        "Re(p)>1");
  }

  @Test
  public void testDistanceToLimit() {
    check("SumConvergence(Zeta(k) - 1, k)", //
        "True");
    check("SumConvergence(3^k*(Zeta(k) - 1), k)", //
        "False");
    check("SumConvergence(3^k*(1 - Zeta(2*k)), k)", //
        "True");
    check("SumConvergence(5^k*(Coth(k) - 1), k)", //
        "True");
    check("SumConvergence(10^k*(Coth(k) - 1), k)", //
        "False");
  }

  @Test
  public void testEnclosedFactors() {
    check("SumConvergence(1/(k*(2 + Sin(k))), k)", //
        "False");
    check("SumConvergence(1/(k^2*(3 + Cos(2*k))), k)", //
        "True");
    check("SumConvergence(1/(k^2*(Sin(k)^2 + 3*Cos(k) - 5)), k)", //
        "True");
    check("SumConvergence(1/(k^p*(2 + Sin(k))), k, Assumptions -> p > 0)", //
        "p>1");
    check("SumConvergence((-1)^k/(k*(2 + Sin(k))), k)", //
        "SumConvergence((-1)^k/(k*(2+Sin(k))),k)");
  }

  @Test
  public void testSumGenerateConditionsFiniteSums() {
    check("Sum(x^k, {k, 1, Infinity}, {j, 1, k}, GenerateConditions -> True)", //
        "ConditionalExpression(x/(1-x)^2,Abs(x)<1)");
    check("Sum(x^k*j^2, {k, 1, Infinity}, {j, 1, 3}, GenerateConditions -> True)", //
        "ConditionalExpression((-14*x)/(-1+x),Abs(x)<1)");
    check("Sum(k, {k, 1, m}, GenerateConditions -> True)", //
        "ConditionalExpression(1/2*m*(1+m),m\u2208Integers&&m>=1)");
    check("Sum(k, {k, 1, m}, GenerateConditions -> True, Assumptions -> m \u2208 Integers && m > 3)", //
        "1/2*m*(1+m)");
    check("Sum(k, {k, 1, m}, GenerateConditions -> False)", //
        "1/2*m*(1+m)");
    check("Sum(k, {k, 1, 10}, GenerateConditions -> True)", //
        "55");
  }

  @Test
  public void testSumVerifyConvergence() {
    check("Sum((-1)^k, {k, 0, Infinity}, VerifyConvergence -> False)", //
        "1/2");
    check("Sum(3^k, {k, 1, Infinity}, VerifyConvergence -> False)", //
        "-3/2");
    check("Sum(1/5^k, {k, 0, Infinity}, VerifyConvergence -> False)", //
        "5/4");
    check("Sum(1/5^k, {k, 0, Infinity}, VerifyConvergence -> True)", //
        "5/4");
    check("Sum(1/k, {k, 1, Infinity}, VerifyConvergence -> False)", //
        "Sum(1/k,{k,1,Infinity},VerifyConvergence->False)");
  }

  @Test
  public void testSumRegularization() {
    check("Sum((-1)^k, {k, 0, Infinity}, Regularization -> \"Abel\")", //
        "1/2");
    check("Sum((-1)^k*k, {k, 1, Infinity}, Regularization -> \"Abel\")", //
        "-1/4");
    check("Sum(1/7^k, {k, 0, Infinity}, Regularization -> \"Abel\")", //
        "7/6");
    check("Sum(3^k, {k, 0, Infinity}, Regularization -> \"Abel\")", //
        "Sum(3^k,{k,0,Infinity},Regularization->Abel)");
    check("Sum(1/k, {k, 1, Infinity}, Regularization -> \"Abel\")", //
        "Sum(1/k,{k,1,Infinity},Regularization->Abel)");
    check("Sum(k, {k, 1, Infinity}, Regularization -> \"Dirichlet\")", //
        "-1/12");
    check("Sum(k^3, {k, 1, Infinity}, Regularization -> \"Dirichlet\")", //
        "1/120");
    check("Sum(1/7^k, {k, 0, Infinity}, Regularization -> None)", //
        "7/6");
  }
}
