package org.matheclipse.core.reflection.system;

import org.junit.jupiter.api.Test;
import org.matheclipse.core.system.ExprEvaluatorTestCase;

/**
 * A rational summand of <code>RootSum</code> whose parameter is a kernel like <code>Sin(y)</code>
 * or <code>E^x</code> rather than a symbol. Its sum is a rational function of the kernel, found as
 * fast as with a symbol.
 */
public class RootSumKernelParameterTest extends ExprEvaluatorTestCase {

  @Test
  public void testSumOverRoots() {
    // the sum of s/(s-r) over the roots r of p is s*p'(s)/p(s)
    check("Together(RootSum(2+#+#^3&, Sin(y)/(Sin(y)-#)&)-Sin(y)*(1+3*Sin(y)^2)/(2+Sin(y)+Sin(y)^3))", //
        "0");
    check("Together(RootSum(5-#+#^3&, E^(2*x)/(E^(2*x)-#)&)-E^(2*x)*(3*E^(4*x)-1)/(5-E^(2*x)+E^(6*x)))", //
        "0");
  }

  @Test
  public void testKernelHeldInTheFunction() {
    // the function holds Exp(x), its evaluated polynomial has E^x
    check("Together(RootSum(#^3+Exp(t)*#+1&, Exp(t)/(Exp(t)-#)&))", //
        "(E^(2*t)+3*E^(3*t))/(1+E^(2*t)+E^(3*t))");
  }

  @Test
  public void testDerivative() {
    // the sum of 1/(p'(r)*(c-r)) over the roots r of p is 1/p(c)
    check("D(RootSum(3+#+#^3&, Log(Cos(x)-#)/(1+3*#^2)&),x)", //
        "-Sin(x)/(3+Cos(x)+Cos(x)^3)");
    check("D(RootSum(4+#^2+#^3&, Log(E^x-#)/(2*#+3*#^2)&),x)", //
        "E^x/(4+E^(2*x)+E^(3*x))");
  }

  @Test
  public void testDerivativeOfRadicalKernel() {
    // the powers of the root and of x are dependent, only the derivative in the root is rational
    check("D(RootSum(#^9-2&, Log((x^4+2)^(1/9)-#)/#&)/4,x)", //
        "1/(x*(2+x^4)^(1/9))");
    check("Simplify(D(RootSum(#^5-#-1&, Log((x^2+3)^(1/5)-#)&),x)"
        + "-2/5*x*(5*(3+x^2)^(4/5)-1)/((3+x^2)^(4/5)*(3+x^2-(3+x^2)^(1/5)-1)))", //
        "0");
    // a power of the root in front of the logarithm
    check("f=RootSum(#^7-3&, Log((2*x+1)^(1/7)-#)*(2*x+1)^(2/7)&); "
        + "Chop(N((D(f,x)-(f /. x->x+10^(-12))*10^12/2+(f /. x->x-10^(-12))*10^12/2) /. x->3, 40), 10^(-15))", //
        "0");
  }

  @Test
  public void testDerivativeStaysFactored() {
    check("D(RootSum(#^7-#-2&, Log(Sqrt(x^2+5)-#)&),x)", //
        "(x*(-1+7*(5+x^2)^3))/(Sqrt(5+x^2)*(-2-Sqrt(5+x^2)+(5+x^2)^(7/2)))");
    check("D(RootSum(#^5-#+3&, Log(x+Sqrt(x^2+2)-#)&),x)", //
        "((1+x/Sqrt(2+x^2))*(-1+5*(x+Sqrt(2+x^2))^4))/(3-x-Sqrt(2+x^2)+(x+Sqrt(2+x^2))^5)");
  }

  @Test
  public void testDerivativeOfSumKernel() {
    // Log(x+Sqrt(x^2+2)-#) depends on x through x+Sqrt(x^2+2)
    check("f=RootSum(#^5-#+3&, Log(x+Sqrt(x^2+2)-#)&); "
        + "Chop(N((D(f,x)-(f /. x->x+10^(-12))*10^12/2+(f /. x->x-10^(-12))*10^12/2) /. x->3/2, 40), 10^(-15))", //
        "0");
  }

  @Test
  public void testMachineNumberWithKernelOfTheRoot() {
    // a machine number next to Sqrt(8-#^2): the summand isn't put over a common denominator
    check("r=RootSum(#^3+3*#+4&, (2+#)/(Sqrt(9-#^2)*(3+3*#^2))*(Log(x-#)"
        + "-Log(2*(9-#^2)-2*#*(x-#)+2*Sqrt(9-#^2)*Sqrt(9-x^2)))&); "
        + "Chop(TimeConstrained(N(D(r,x) /. x->0.3), 5, t)-N(D(r,x) /. x->3/10, 25), 10^(-10))", //
        "0");
  }

  @Test
  public void testLimitAtInfinity() {
    // the sum of 1/r^3 over the roots is 0
    check("Limit(RootSum(#^8-5&, Log((x^3+1)^(1/8)-#)/#^3&), x->Infinity)", //
        "0");
    check("Limit(RootSum(#^4+#+3&, Log(x-#)/(4*#^3+1)&), x->Infinity)", //
        "0");
    // the sum of the squares of the roots remains
    check("Limit(RootSum(#^3+2*#+5&, #^2+Log(x-#)/(2+3*#^2)&), x->Infinity)", //
        "-4");
    // the coefficients of the logarithms cancel for each root
    check("Limit(RootSum(#^3+#+4&, (Log(x+Sqrt(x^2+1)-#)-Log(x+Sqrt(x^2+1)+2*#))/Sqrt(1+#^2)&), x->Infinity)", //
        "0");
    // the sum of the coefficients is 3
    check("Limit(RootSum(#^3+2*#+5&, Log(x-#)&), x->Infinity)===0", //
        "False");
  }
}
