package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Solutions, limit points and Fourier coefficients of special inputs. */
public class SolutionsAndLimitPointsTest extends ExprEvaluatorTestCase {

  @Test
  public void testFindInstanceWithSeveralInstances() {
    check("FindInstance(x^2 == 9, x, 2)", //
        "{{x->-3},{x->3}}");
    check("FindInstance({x + y == 7, x*y == 12}, {x, y}, 2)", //
        "{{x->3,y->4},{x->4,y->3}}");
    check("FindInstance(x^2 == 9 || x == 8, x, 3)", //
        "{{x->8},{x->-3},{x->3}}");
    check("FindInstance(x + y == 5, {x, y}, 3, Modulus -> 7)", //
        "{{x->0,y->5},{x->1,y->4},{x->2,y->3}}");
  }

  @Test
  public void testSolveWithInequationOverComplexes() {
    check("Solve(x^3 == 5 && x != 0, x)", //
        "{{x->-(-5)^(1/3)},{x->5^(1/3)},{x->(-1)^(2/3)*5^(1/3)}}");
    check("Solve(x^2 == -7 && x != 0, x)", //
        "{{x->-I*Sqrt(7)},{x->I*Sqrt(7)}}");
    check("Solve((x == 2*I || x == 6) && x != 6, x)", //
        "{{x->I*2}}");
  }

  @Test
  public void testSolveBetweenParameters() {
    check("Solve(3*x == 7, z)", //
        "{}");
    check("Solve(a == 2*b, x)", //
        "{}");
    check("Solve(a == b, x, Reals)", //
        "{}");
    check("Solve(a == a, x)", //
        "{{}}");
    check("Solve(a > 0, x)", //
        "{}");
  }

  @Test
  public void testReduceKeepsNonRealAlternatives() {
    check("Reduce(x == 2*I || x > 3, x)", //
        "x==I*2||x>3");
    check("Reduce(x^2 == -4 || x > 3, x)", //
        "x==-I*2||x==I*2||x>3");
  }

  @Test
  public void testOrderingOfNonRealNumbers() {
    check("-(-1)^(1/5) > 0", //
        "-(-1)^(1/5)>0");
    check("-(-1)^(1/5)*a > 0", //
        "-(-1)^(1/5)*a>0");
  }

  @Test
  public void testFunctionContinuous() {
    check("FunctionContinuous({ArcCos(x), -1 < x < 1}, x)", //
        "True");
    check("FunctionContinuous({IntegerPart(x), -1 < x < 1}, x)", //
        "True");
    check("FunctionContinuous({Mod(x, 3, 1), 1 < x < 5}, x)", //
        "False");
  }

  @Test
  public void testFourierCoefficientOfHarmonics() {
    check("FourierCoefficient(Cos(3*t), t, n)", //
        "Piecewise({{1/2,n==-3||n==3}},0)");
    check("FourierCoefficient(2 + Sin(t), t, n)", //
        "Piecewise({{I*1/2,n==-1},{2,n==0},{-I*1/2,n==1}},0)");
    check("FourierCoefficient(t^2*Cos(2*t), t, n)", //
        "Piecewise({{1/16+Pi^2/6,n==-2||n==2},{1/2,n==0}},(2*(-1)^n*(4+n^2))/((2-n)^2*(2+"
            + "n)^\n2))");
    check("FourierCoefficient(Cos(2*Pi*t), t, n, FourierParameters -> {1, 2*Pi})", //
        "Piecewise({{1/2,n==-1||n==1}},0)");
    check("FourierSinCoefficient(Sin(3*t), t, n)", //
        "Piecewise({{1,n==3}},0)");
    check("FourierCosCoefficient(5*Cos(2*t), t, n)", //
        "Piecewise({{5,n==2}},0)");
  }

  @Test
  public void testTransformsOfConstants() {
    check("FourierSinTransform(7, t, w)", //
        "(7*Sqrt(2/Pi))/w");
    check("FourierCosTransform(7, t, w)", //
        "7*Sqrt(2*Pi)*DiracDelta(w)");
    check("FourierSinTransform(a, t, w)", //
        "(a*Sqrt(2/Pi))/w");
  }

  @Test
  public void testLimitsAtTrigonometricPoles() {
    check("Limit(Exp(-x)*Cot(x), x -> Infinity)", //
        "Indeterminate");
    check("Limit(Sec(3*x), x -> Infinity)", //
        "Indeterminate");
    check("Limit(Csc(x) + x^2, x -> Infinity)", //
        "Indeterminate");
    check("Limit(Tan(1/x), x -> 0)", //
        "Indeterminate");
    check("Limit(x*Tan(3/x), x -> Infinity)", //
        "3");
    check("Limit(g, {})", //
        "g");
  }

  @Test
  public void testExtremeLimits() {
    check("MaxLimit(1/Sin(2*x), x -> Infinity)", //
        "Infinity");
    check("MinLimit(1/Sin(2*x), x -> Infinity)", //
        "-Infinity");
    check("MaxLimit(3*Tan(x) + 1/x, x -> Infinity)", //
        "Infinity");
  }

  @Test
  public void testListsInSumBounds() {
    check("Sum(k, {k, 1, {3, 5}})", //
        "{6,15}");
    check("Sum(k^3, {k, {2, 3}})", //
        "35");
    check("Product(k, {k, 1, {3, 5}})", //
        "{6,120}");
    check("Sum(0^(3*n), {n, 1, Infinity})", //
        "0");
    check("Sum(0^n, {n, 0, Infinity})", //
        "1");
  }

  @Test
  public void testSumConvergenceOfPeriodicTerms() {
    check("SumConvergence(Cos(n), n)", //
        "False");
    check("SumConvergence(Sin(3*n), n)", //
        "False");
  }

  @Test
  public void testFunctionRangeOfSpecialFunctions() {
    check("FunctionRange(4, x, y)", //
        "y==4");
    check("FunctionRange(ArcTanh(x), x, y)", //
        "True");
    check("FunctionRange(ArcSec(x), x, y)", //
        "0<=y<Pi/2||Pi/2<y<=Pi");
  }

  @Test
  public void testConvolution() {
    check("Convolve(3*UnitBox(x), 5*UnitBox(x), x, y)", //
        "15*UnitTriangle(y)");
  }

  @Test
  public void testSumConvergenceNearPoles() {
    check("SumConvergence(Csc(n)/n^17, n)", //
        "True");
    check("SumConvergence(Csc(n)/n^6, n)", //
        "SumConvergence(Csc(n)/n^6,n)");
    check("SumConvergence(1/((3 + 4*Cos(n))*n^15), n)", //
        "SumConvergence(1/(n^15*(3+4*Cos(n))),n)");
    check("SumConvergence(n*Tan(2*n), n)", //
        "False");
  }

  @Test
  public void testLimitsOfBoundedFunctionsOfTan() {
    check("Limit(ArcTan(Tan(2*x))/x, x -> Infinity)", //
        "0");
    check("Limit(Exp(-x)*ArcTan(Cot(x)), x -> Infinity)", //
        "0");
    check("Limit(Erf(Tan(3*x)), x -> Infinity)", //
        "Indeterminate");
  }

  @Test
  public void testLimitsOfTanAtIntegers() {
    check("Limit(Tan(Pi*Round(x))/x^2, x -> Infinity)", //
        "0");
    check("MaxLimit(Sec(4*Pi*Floor(x)), x -> Infinity)", //
        "1");
  }

  @Test
  public void testFindInstanceWithParameters() {
    check("FindInstance({x == 4, x == a}, x, Reals)", //
        "FindInstance({x==4,x==a},x,Reals)");
    check("FindInstance(a == 2*b, x, Reals)", //
        "FindInstance(a==2*b,x,Reals)");
    check("FindInstance(x == 4 && x != a, x)", //
        "FindInstance(x==4&&x!=a,x)");
    check("FindInstance(x == 4 && a != 2 || x == 6, x)", //
        "{{x->6}}");
    check("FindInstance(x^2 == 7, x, Reals)", //
        "{{x->-Sqrt(7)}}");
  }

  @Test
  public void testSolveWithNonRealParameters() {
    check("Solve(x == 2*I*a && x > 0, x)", //
        "{{x->ConditionalExpression(I*2*a,I*2*a>0)}}");
    check("Solve(x^2 == -4*a^2 && x > 0, x, Reals)", //
        "{}");
    check("Solve(x^3 == a && x > 0, x)", //
        "{{x->ConditionalExpression(a^(1/3),a>0)}}");
  }

  @Test
  public void testContinuousEndsOfDomain() {
    check("FunctionContinuous({ArcSin(x), -1 <= x <= 1}, x)", //
        "True");
    check("FunctionContinuous({ArcCosh(x), x >= 1}, x)", //
        "True");
    check("FunctionContinuous({ArcSech(x), 0 < x <= 1}, x)", //
        "True");
    check("FunctionContinuous({ArcTanh(x), 0 <= x <= 1}, x)", //
        "False");
    check("FunctionContinuous(ArcSin(x), x)", //
        "False");
  }

  @Test
  public void testFunctionRangeOfNoRealNumber() {
    check("FunctionRange({3, 4}, x, y)", //
        "FunctionRange({3,4},x,y)");
    check("FunctionRange(3*I, x, y)", //
        "y==I*3");
    check("FunctionRange(b+2*I, x, y)", //
        "y==I*2+b");
    check("FunctionRange(Infinity, x, y)", //
        "False");
  }

  @Test
  public void testSolveRestrictingParameters() {
    check("Solve(b > 3, x)", //
        "{}");
    check("Solve(b > 3 && c == 2, x)", //
        "{}");
    check("Solve(b > 3 && x == 7, x)", //
        "{{x->ConditionalExpression(7,b>3)}}");
  }

  @Test
  public void testSolveSquareRootOfSquare() {
    check("Solve(Sqrt(x^2) == b, x)", //
        "{{x->-b},{x->b}}");
    check("Solve(Sqrt(9*x^2) == b, x)", //
        "{{x->-b/3},{x->b/3}}");
  }

  @Test
  public void testModulusWithParameter() {
    check("Solve(3*x + b == 2, x, Modulus->7)", //
        "{{x->3+2*b}}");
    check("Solve(2*x + b == 1, x, Modulus->6)", //
        "Solve(b+2*x==1,x,Modulus->6)");
    check("Reduce(x + 2*b == 0, x, Modulus->5)", //
        "x==3*b");
    check("Reduce(m^2 == 2, x, Modulus->7)", //
        "m==3||m==4");
  }

  @Test
  public void testReduceBetweenTwoWindows() {
    check("Reduce(Sin(Pi*x) == 0 && x != 1 && 1/2 < x < 7/2, x, Reals)", //
        "x==2||x==3");
    check("Reduce(Cos(x) == 0 && x != 2 && 0 < x < 5, x, Reals)", //
        "x==Pi/2||x==3/2*Pi");
  }

  @Test
  public void testReduceNonrealPoint() {
    check("Reduce(x == 3*I, x)", //
        "x==I*3");
    check("Reduce(x == 3*I || x > 5, x)", //
        "x==I*3||x>5");
    check("Reduce(x == 3*I && x < 5, x)", //
        "False");
  }

  @Test
  public void testLimitWithComplexShift() {
    check("Limit(Tan(x + 2*I), x->Infinity)", //
        "Indeterminate");
    check("Limit(Tan(x + 2*I)/x, x->Infinity)", //
        "0");
    check("Limit(Tanh(1 - 2*I*x), x->Infinity)", //
        "Indeterminate");
    check("Limit(Csch(I*x + 2)/Sqrt(x), x->Infinity)", //
        "0");
    check("Limit(Cosh(3 + 2*I*x)/x, x->Infinity)", //
        "0");
    check("Limit(Sin(x + I)/x, x->Infinity)", //
        "0");
    check("Limit(Tanh(x + I), x->Infinity)", //
        "1");
  }

  @Test
  public void testExtremeLimitOfFunctionOfOscillation() {
    check("MaxLimit(1/(3 + Cos(x)), x->Infinity)", //
        "1/2");
    check("MinLimit(1/(3 + Cos(x)), x->Infinity)", //
        "1/4");
    check("MaxLimit(Sin(x)^2 - Sin(x), x->Infinity)", //
        "2");
    check("MaxLimit(E^Sin(1/x), x->0)", //
        "E");
  }

  @Test
  public void testSumOfVanishingTerms() {
    check("SumConvergence(Sin(2*Pi*n), n)", //
        "True");
    check("SumConvergence(Cos(2*Pi*n), n)", //
        "False");
  }

  @Test
  public void testEmptySumAndListBounds() {
    check("Sum({i,3*i}, {i,5,2})", //
        "0");
    check("Sum(i, {i,{1,3},5})", //
        "Sum(i,{i,{1,3},5})");
    check("Sum(i, {i,2,{3,4}})", //
        "{5,9}");
  }

  @Test
  public void testFractionalPartOfInterval() {
    check("FractionalPart(Interval({1/4,3/4}))", //
        "Interval({1/4,3/4})");
    check("FractionalPart(Interval({9/4,11/4}))", //
        "Interval({1/4,3/4})");
    check("FractionalPart(Interval({1/2,5/4}))", //
        "Interval({0,1/4},{1/2,1})");
    check("FractionalPart(Interval({0,3}))", //
        "Interval({0,1})");
    check("FractionalPart(Interval({-1/2,4}))", //
        "Interval({-1/2,1})");
    check("FractionalPart(Interval({-7/2,-5/2}))", //
        "Interval({-1,0})");
  }

  @Test
  public void testExtremeLimitOfNonrealArgument() {
    check("MaxLimit(1/(5+Cos(Log(x))), x->-Infinity)", //
        "MaxLimit(1/(5+Cos(Log(x))),x->-Infinity)");
    check("MinLimit(Tan(Sqrt(x)), x->-Infinity)", //
        "MinLimit(Tan(Sqrt(x)),x->-Infinity)");
    check("MaxLimit(3*Sin(Log(x)), x->-Infinity)", //
        "MaxLimit(3*Sin(Log(x)),x->-Infinity)");
    check("MaxLimit(1/(5+Cos(Log(x))), x->Infinity)", //
        "1/4");
    check("MinLimit(Tan(Sqrt(-x)), x->-Infinity)", //
        "-Infinity");
    check("MaxLimit(3*Sin(Log(x)), x->0)", //
        "3");
  }

  @Test
  public void testIrreduciblePolynomialOfStatement() {
    check("IrreduciblePolynomialQ(y==3)", //
        "IrreduciblePolynomialQ(y==3)");
    check("IrreduciblePolynomialQ(y<=3)", //
        "IrreduciblePolynomialQ(y<=3)");
    check("IrreduciblePolynomialQ(p||q)", //
        "IrreduciblePolynomialQ(p||q)");
    check("IrreduciblePolynomialQ(p->q)", //
        "IrreduciblePolynomialQ(p->q)");
    check("IrreduciblePolynomialQ(Cos(y)^2+3)", //
        "True");
  }

  @Test
  public void testModulusWithoutResidue() {
    check("Solve(x+b+E==0, x, Modulus->7)", //
        "Solve(b+E+x==0,x,Modulus->7)");
    check("Reduce(x+b+E==0, x, Modulus->7)", //
        "Reduce(b+E+x==0,x,Modulus->7)");
    // the condition on b would have to be read modulo 7
    check("Solve(x+b==0 && x!=2, x, Modulus->7)", //
        "Solve(b+x==0&&x!=2,x,Modulus->7)");
    check("Solve(x==3 && y==3 && x!=y+7, {x,y}, Modulus->7)", //
        "{}");
    check("Solve(x+b==0, x, Modulus->7)", //
        "{{x->6*b}}");
  }

  @Test
  public void testLimitOfTrigOfStepFunction() {
    check("Limit(Tan(Pi*Round(x))/x, x->Infinity)", //
        "0");
    check("Limit(Sec(3*Pi*Ceiling(x))/x^2, x->Infinity)", //
        "0");
    check("Limit(Sec(Pi*(4*Floor(x)+3)), x->Infinity)", //
        "-1");
    check("MinLimit(Sec(6*Pi*Floor(x)), x->Infinity)", //
        "1");
    check("Limit(Cos(Pi*Floor(x)), x->Infinity)", //
        "Indeterminate");
  }

  @Test
  public void testEndsOfRealDomain() {
    check("FunctionDiscontinuities(ArcCsc(x), x)", //
        "-1<=x<=1");
    check("FunctionDiscontinuities(ArcCos(x), x)", //
        "x<=-1||x>=1");
    check("FunctionDiscontinuities(ArcSech(x), x)", //
        "x<=0||x>=1");
    check("FunctionContinuous({ArcCsc(x), x>=1}, x)", //
        "True");
  }

  @Test
  public void testSolveNonrealMultipleOfParameter() {
    check("Solve(x^2 == -9*b^2 && x >= 0, x, Reals)", //
        "{}");
    check("Solve(x == 3*b && x >= 0, x, Reals)", //
        "{{x->ConditionalExpression(3*b,b>=0)}}");
  }

  @Test
  public void testExponentOfPowerOfSum() {
    check("Exponent(Sqrt(7+x^4)+x^3, x, List)", //
        "{2,3}");
    check("Exponent(1/(5+x^3), x)", //
        "Exponent(1/(5+x^3),x)");
    check("Exponent(x^2/(5+x^3), x)", //
        "2");
  }

  @Test
  public void testComplementOfAssociations() {
    check("Complement(<|a->3, b->8|>, <|c->3|>)", //
        "<|a->3,b->8|>");
    check("Complement(<|a->3, b->8, c->1|>, <|a->3|>, <|c->1, b->9|>)", //
        "<|b->8|>");
  }

  @Test
  public void testSolveRootOfQuadraticWithParameter() {
    check("Solve(Sqrt((x-2)^2) == c, x)", //
        "{{x->2-c},{x->2+c}}");
    check("Solve(Sqrt(4*x^2) == c, x)", //
        "{{x->-c/2},{x->c/2}}");
  }

  @Test
  public void testModulusWithParameters() {
    check("Reduce(b*x == 2, x, Modulus->3)", //
        "(b==1&&x==2)||(b==2&&x==1)");
    check("Reduce(x + 3*b == 0, x, Modulus->5)", //
        "x==2*b");
    check("Solve(c^2 == 3, x, Modulus->11)", //
        "{}");
  }

  @Test
  public void testSumWithZeroToTheZero() {
    check("Sum(0^k, {k, 0, 7})", //
        "Indeterminate");
    check("Sum(0^k, {k, 2, 7})", //
        "0");
    check("Product({k, 2*k}, {k, 4, 1})", //
        "1");
    check("Sum(k, {k, 1, {2, 4}})", //
        "{3,10}");
    check("Sum(k, {k, 1, 8, {1, 3}})", //
        "Sum(k,{k,1,8,{1,3}})");
  }

  @Test
  public void testNoPolynomial() {
    check("IrreduciblePolynomialQ(Sqrt(z)+2)", //
        "IrreduciblePolynomialQ(2+Sqrt(z))");
    check("IrreduciblePolynomialQ(Cos(z)+Sqrt(y))", //
        "IrreduciblePolynomialQ(Sqrt(y)+Cos(z))");
    check("IrreduciblePolynomialQ(Cos(z)^2+3)", //
        "True");
  }

  @Test
  public void testCancellingLogarithmsOfRoots() {
    // the logarithms tend to Infinity, their coefficients add up to 0
    check("TimeConstrained(Limit(2*Log(3+4*(x+7)^(1/9)+(x+7)^(2/9))"
        + "-2*Log(3+(x+7)^(1/9)+(x+7)^(2/9))+5*Log(1+6*(x+7)^(1/9)+(x+7)^(2/9))"
        + "-5*Log(2+8*(x+7)^(1/9)+(x+7)^(2/9)), x->Infinity), 20)", //
        "0");
    check("Limit(x^(1/9)*(Log(3+4*(x+7)^(1/9)+(x+7)^(2/9))"
        + "-Log(3+(x+7)^(1/9)+(x+7)^(2/9))), x->Infinity)", //
        "3");
  }

  @Test
  public void testSolvePolynomialInOneRadical() {
    // the roots u of the polynomial are not real or negative
    check("Solve(3+(x+5)^(1/8)+(x+5)^(1/4)==0, x, Reals)", //
        "{}");
    check("Solve(3^(1/4)+((1+Sqrt(7))*(x+5)^(1/8))/3^(1/8)+(x+5)^(1/4)==0, x, Reals)", //
        "{}");
    check("Solve(6-5*(x-4)^(1/8)+(x-4)^(1/4)==0, x, Reals)", //
        "{{x->260},{x->6565}}");
  }

  @Test
  public void testSolveInOneRadicalStaysExact() {
    check("Solve(2+(x+3)^(1/2)-(x+3)^(7/2)==0, x, Reals) // FreeQ(#, _Real) &", //
        "True");
    check("Solve(1+(x+4)^(1/3)-(x+4)^(5/3)==0, x, Reals) // N", //
        "{{x->-2.409433259518371}}");
  }

  @Test
  public void testSumConvergenceOfCancellingTerms() {
    check("SumConvergence(3*Sin(n)*Cos(n)-3/2*Sin(2*n), n)", //
        "True");
    check("SumConvergence(2*Cos(n)^2-Cos(2*n)-1+1/n^3, n)", //
        "True");
    check("SumConvergence(2*Cos(n)^2-Cos(2*n), n)", //
        "False");
    check("SumConvergence(Sin(n)*Cos(n), n)", //
        "False");
  }

  @Test
  public void testDecomposeWithParametersAndLargeExponent() {
    check("Decompose(a*x^90000000+b*x^3, x)", //
        "{b*x+a*x^30000000,x^3}");
    check("Decompose(a*x^6+b*x^6+c*x^3+d, x)", //
        "{d+c*x+(a+b)*x^2,x^3}");
  }

  @Test
  public void testSquareNumberInDiscriminant() {
    check("Solve(x^2+6*x+b==0, x)", //
        "{{x->-3-Sqrt(9-b)},{x->-3+Sqrt(9-b)}}");
    check("Solve(Sqrt(x^2+4*x+7)==b, x)", //
        "{{x->-2-Sqrt(-3+b^2)},{x->-2+Sqrt(-3+b^2)}}");
    check("Solve(x^2+2*b*x+c==0, x)", //
        "{{x->-b-Sqrt(b^2-c)},{x->-b+Sqrt(b^2-c)}}");
    check("Solve(x^2+5*x+b==0, x)", //
        "{{x->1/2*(-5-Sqrt(25-4*b))},{x->1/2*(-5+Sqrt(25-4*b))}}");
  }

  @Test
  public void testSumWithZeroToTheZeroAndSymbolicBound() {
    check("Sum(y*0^k, {k, 0, n})", //
        "Sum(y*0^k,{k,0,n})");
    check("Sum(0^k, {k, 1, n})", //
        "0");
  }

  @Test
  public void testExponentOfRootAndDenominator() {
    check("Exponent(Sqrt(7+x^6)+x^4, x, Min)", //
        "3");
    check("Exponent(x*Sqrt(x+x^3), x, Min)", //
        "5/2");
    check("Exponent(x^3+1/(2+x)^2, x)", //
        "Exponent(x^3+1/(2+x)^2,x)");
  }
}
