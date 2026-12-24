package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * SquaresR at zero, at negative and at large arguments, Cyclotomic at roots of unity, Drop and Take
 * with UpTo on every level, ZTransform with UnitStep factors, FourierTransform of rational
 * functions, the normal form of trigonometric functions with a shift by a multiple of Pi, and the
 * sign and the constant cases of Resultant.
 */
public class SquaresResultantTransformTest extends ExprEvaluatorTestCase {

  @Test
  public void testSquaresR() {
    check("Table(SquaresR(d, 0), {d, 1, 12})", //
        "{1,1,1,1,1,1,1,1,1,1,1,1}");
    check("Table(SquaresR(d, -3), {d, 1, 12})", //
        "{0,0,0,0,0,0,0,0,0,0,0,0}");
    check("Table(SquaresR(d, 30), {d, 1, 12})", //
        "{0,0,48,576,2720,14144,71120,395136,2057280,10216320,47430768,201364416}");
    check("{SquaresR(2, 10^20), SquaresR(8, 10^12)}", //
        "{84,18433179722999357768604832300696645424}");
    // the convolution of the counts for 3 and for 4 squares
    check("Total(Table(SquaresR(3, k)*SquaresR(4, 20-k), {k, 0, 20})) == SquaresR(7, 20)", //
        "True");
  }

  @Test
  public void testCyclotomicAtRootsOfUnity() {
    // p for a power of the prime p, otherwise 1
    check("Table(Cyclotomic(n, 1), {n, 1, 12})", //
        "{0,2,3,2,5,1,7,2,3,1,11,1}");
    check("Table(Cyclotomic(n, -1), {n, 1, 12})", //
        "{-2,0,1,2,1,3,1,2,1,5,1,1}");
    check("{Cyclotomic(33, 1), Cyclotomic(45, 1), Cyclotomic(45, -1), Cyclotomic(45, 1.0)}", //
        "{1,1,1,1.0}");
    check("{Cyclotomic(6, I), Cyclotomic(6, a+b), Coefficient(Cyclotomic(105, x), x, 7)}", //
        "{-I,1-a-b+(a+b)^2,-2}");
  }

  @Test
  public void testDropUpTo() {
    check("{Drop({a,b,c,d}, UpTo(2)), Drop({a,b,c}, UpTo(5)), Drop({a,b,c}, UpTo(0)), "
        + "Drop({}, UpTo(3))}", //
        "{{c,d},{},{a,b,c},{}}");
    check("{Drop({{1,2,3},{4,5,6}}, UpTo(1), UpTo(2)), Take({{1,2,3},{4,5,6}}, UpTo(5), UpTo(2))}", //
        "{{{6}},{{1,2},{4,5}}}");
    check("{Drop(<|a->1,b->2|>, UpTo(1)), Drop(<|a->1,b->2|>, UpTo(4))}", //
        "{<|b->2|>,<||>}");
    check("Take({a,b,c}, UpTo(-1))", //
        "Take({a,b,c},UpTo(-1))");
  }

  @Test
  public void testZTransformUnitStep() {
    check("ZTransform(n*UnitStep(n-1), n, z)", //
        "z/(1-z)^2");
    check("ZTransform((n-2)*UnitStep(n-2), n, z)", //
        "1/((1-z)^2*z)");
    check("ZTransform(3^(n-1)*UnitStep(n-1), n, z)", //
        "1/(-3+z)");
    check("{ZTransform(UnitStep(n-1)^2, n, z), ZTransform(UnitStep(n-1)*UnitStep(n-3), n, z)}", //
        "{1/(-1+z),1/((-1+z)*z^2)}");
  }

  @Test
  public void testFourierTransformQuadraticDenominator() {
    check("FourierTransform(1/((t-3)^2+4), t, w)", //
        "(E^(I*3*w-2*Abs(w))*Sqrt(Pi))/(2*Sqrt(2))");
    check("FourierTransform(1/(t^2+2*t+5), t, w)", //
        "Sqrt(Pi)/(2*Sqrt(2)*E^(I*w+2*Abs(w)))");
    // two real poles: the principal value
    check("FourierTransform(1/(t^2-4), t, w)", //
        "(-Sqrt(Pi)*Cos(Abs(w))*Sin(Abs(w)))/Sqrt(2)");
    check("FourierTransform(t/(t^2+4), t, w)", //
        "(I*Sqrt(Pi)*Sign(w))/(Sqrt(2)*E^(2*Abs(w)))");
    check("FourierTransform(t^2/(t^2+4), t, w)", //
        "((-2*Pi)/E^(2*Abs(w))+2*Pi*DiracDelta(w))/Sqrt(2*Pi)");
    check("FourierTransform(Sinc(t-3), t, w)", //
        "(E^(I*3*w)*Sqrt(Pi)*(Sign(1-w)+Sign(1+w)))/(2*Sqrt(2))");
  }

  @Test
  public void testFourierTransformRealPoles() {
    // the principal value, and its derivatives for a pole of higher order
    check("{FourierTransform(1/t, t, w), FourierTransform(1/(t-2)^2, t, w), "
        + "FourierTransform(1/(t^2-4*t+4), t, w)}", //
        "{(I*Sqrt(Pi)*Sign(w))/Sqrt(2),(-E^(I*2*w)*Sqrt(Pi)*w*Sign(w))/Sqrt(2),(-E^(I*2*w)*Sqrt("
            + "Pi)*w*Sign(w))/Sqrt(\n2)}");
    check("InverseFourierTransform(1/w, w, t)", //
        "(-I*Sqrt(Pi)*Sign(t))/Sqrt(2)");
    // a real exponential has no transform next to a function of a real frequency
    check("Head(FourierTransform(E^t/(t-1), t, w))", //
        "FourierTransform");
  }

  @Test
  public void testFourierTransformPolynomials() {
    check("{FourierTransform(t, t, w), FourierTransform(t^2, t, w)}", //
        "{-I*Sqrt(2*Pi)*DiracDelta'(w),-Sqrt(2*Pi)*DiracDelta''(w)}");
    check("InverseFourierTransform(FourierTransform(t^2, t, w), w, t)", //
        "t^2");
    check("FourierTransform(t^3/(t^2+4), t, w)", //
        "((-I*4*Pi*Sign(w))/E^(2*Abs(w))-I*2*Pi*DiracDelta'(w))/Sqrt(2*Pi)");
  }

  @Test
  public void testZTransformShift() {
    // the values before the start of the sequence belong to the transform
    check("{ZTransform(f(n-1), n, z), ZTransform(f(n-3), n, z)}", //
        "{f(-1)+ZTransform(f(n),n,z)/z,f(-3)+f(-2)/z+f(-1)/z^2+ZTransform(f(n),n,z)/z^3}");
    check("ZTransform(f(n-1)*UnitStep(n-1), n, z)", //
        "ZTransform(f(n),n,z)/z");
    check("ZTransform(Fibonacci(n-1), n, z)", //
        "1+1/(-1-z+z^2)");
    check("ZTransform(UnitStep(n-3)/n!, n, z)", //
        "-1+E^(1/z)-1/(2*z^2)-1/z");
  }

  @Test
  public void testRSolveBackwardShifts() {
    check("RSolve({f(n) == 2*f(n-1)+3*f(n-2)+4, f(0) == 1, f(1) == 2}, f(n), n)", //
        "{{f(n)->1/4*(-4+3*(-1)^n+5*3^n)}}");
    check("RSolve({u(n) == u(n-1)+v(n-1), v(n) == 2*v(n-1), u(0) == 0, v(0) == 1}, {u(n),v(n)}, n)", //
        "{{u(n)->-1+2^n,v(n)->2^n}}");
  }

  @Test
  public void testTanOfNegativeShift() {
    check("{Tan(Pi/4-5*x), Tan(-Pi/4+5*x), Tan(-Pi/4+5*x)+Tan(Pi/4-5*x)}", //
        "{Tan(Pi/4-5*x),-Tan(Pi/4-5*x),0}");
    check("{Cot(-Pi/4+5*x), Tan(-Pi/4+5*x)*Cot(-Pi/4+5*x), Tan(5*x-Pi/2)}", //
        "{-Cot(Pi/4-5*x),1,-Cot(5*x)}");
  }

  @Test
  public void testShiftByMultipleOfPi() {
    // the shift which remains is in the range 0..Pi/4
    check("Table(Sin(k*Pi/12+5*x), {k, -7, 7})", //
        "{-Cos(Pi/12-5*x),-Cos(5*x),-Cos(Pi/12+5*x),-Cos(Pi/6+5*x),-Sin(Pi/4-5*x),-Sin(Pi/\n"
            + "6-5*x),-Sin(Pi/12-5*x),Sin(5*x),Sin(Pi/12+5*x),Sin(Pi/6+5*x),Sin(Pi/4+5*x),Cos(Pi/\n"
            + "6-5*x),Cos(Pi/12-5*x),Cos(5*x),Cos(Pi/12+5*x)}");
    check("Table(Tan(k*Pi/12+5*x), {k, 0, 12})", //
        "{Tan(5*x),Tan(Pi/12+5*x),Tan(Pi/6+5*x),Tan(Pi/4+5*x),Cot(Pi/6-5*x),Cot(Pi/12-5*x),-Cot(\n"
            + "5*x),-Cot(Pi/12+5*x),-Cot(Pi/6+5*x),-Tan(Pi/4-5*x),-Tan(Pi/6-5*x),-Tan(Pi/12-5*x),Tan(\n"
            + "5*x)}");
    check("{Tan(3*Pi/4-5*x), Cot(3*Pi/4-5*x), Tan(a-Pi/3), Cot(a-Pi/3)}", //
        "{-Tan(Pi/4+5*x),-Cot(Pi/4+5*x),-Cot(a+Pi/6),-Tan(a+Pi/6)}");
    check("{Sec(x-Pi/4), Csc(x-Pi/4), Sec(Pi/4-x), Csc(Pi/4-x)}", //
        "{Sec(Pi/4-x),-Csc(Pi/4-x),Sec(Pi/4-x),Csc(Pi/4-x)}");
    // both ways to write an angle have the same normal form
    check("Union(Flatten(Table({Sin(x+k*Pi/30)-Cos(x+k*Pi/30-Pi/2), "
        + "Sec(x+k*Pi/30)-Csc(Pi/2-x-k*Pi/30), Tan(x+k*Pi/30)-Cot(Pi/2-x-k*Pi/30)}, "
        + "{k, -70, 70})))", //
        "{0}");
  }

  @Test
  public void testShiftByMultipleOfPiKeepsTheValue() {
    check("Select(Flatten(Table({f, k}, {f, {Sin, Cos, Tan, Cot, Sec, Csc}}, {k, -61, 61}), 1), "
        + "Abs((#[[1]][x+#[[2]]*Pi/28] /. x->0.3)-#[[1]][0.3+N(#[[2]]*Pi/28)]) > 10^-9 &)", //
        "{}");
  }

  @Test
  public void testSimplifyToShiftedFunction() {
    check("Simplify(Sqrt(6)*Cos(x)+Sqrt(2)*Sin(x))", //
        "2*Sqrt(2)*Cos(Pi/6-x)");
  }

  @Test
  public void testPeriodicSolutionsWithPositivePeriod() {
    check("Reduce(Sin(x-Pi/4) == 1/3, x)", //
        "C(1)∈Integers&&(x==Pi/4+ArcSin(1/3)+2*Pi*C(1)||x==5/4*Pi-ArcSin(1/3)+2*Pi*C(1))");
    check("Reduce(Cos(3-2*x) == 1/2, x)", //
        "C(1)∈Integers&&(x==3/2-Pi/6+Pi*C(1)||x==3/2+Pi/6+Pi*C(1))");
    check("Solve(Tan(1-x) == 2, x)", //
        "{{x->ConditionalExpression(1-ArcTan(2)+Pi*C(1),C(1)∈Integers)}}");
    check("Solve(Sin(x+Pi/3) == 1/2 && 0 < x < 10, x)", //
        "{{x->Pi/2},{x->11/6*Pi},{x->5/2*Pi}}");
  }

  @Test
  public void testFourierTransformComplexPoles() {
    // a pole beside the real axis gives a one-sided exponential
    check("{FourierTransform(1/(t-I), t, w), FourierTransform(1/(t+2*I), t, w)}", //
        "{(I*Sqrt(2*Pi)*HeavisideTheta(w))/E^w,-I*E^(2*w)*Sqrt(2*Pi)*HeavisideTheta(-w)}");
    check("InverseFourierTransform(FourierTransform(1/(t-2*I), t, w), w, t)", //
        "1/(-I*2+t)");
    // a symbolic pole covers both cases
    check("FourierTransform(1/(t-a), t, w) /. {{a->2}, {a->1-3*I}}", //
        "{(I*E^(I*2*w)*Sqrt(Pi)*Sign(w))/Sqrt(2),-I*E^((3+I)*w)*Sqrt(2*Pi)*HeavisideTheta(-w)}");
    check("FourierTransform(1/(t-a), t, w, Assumptions->Element(a,Reals))", //
        "(I*E^(I*a*w)*Sqrt(Pi)*Sign(w))/Sqrt(2)");
    // the frequency must stay real
    check("Head(FourierTransform(E^t/(t-I), t, w))", //
        "FourierTransform");
  }

  @Test
  public void testResultantSign() {
    // Resultant(p,q,x) == (-1)^(m*n)*Resultant(q,p,x) for the degrees m and n
    check("{Resultant(a*x+b, -7-x, x), Resultant(-7-x, a*x+b, x)}", //
        "{-7*a+b,7*a-b}");
    check("{Resultant(x^3+a*x+1, 2*x-b, x), Resultant(2*x-b, x^3+a*x+1, x)}", //
        "{-8-4*a*b-b^3,8+4*a*b+b^3}");
    check("Resultant(-9*x^6+6*x^3+6*x^2-3*x, -54*x^5+18*x^2+12*x-3, x)", //
        "-633432499515");
    check("Discriminant(-9*x^6+6*x^3+6*x^2-3*x, x)", //
        "-70381388835");
  }

  @Test
  public void testResultantOfConstants() {
    // a polynomial free of the variable is raised to the degree of the other one
    check("{Resultant(a, c*x^2+1, x), Resultant(c*x^2+1/2, a, x), Resultant(a, b, x), "
        + "Resultant(3, x^3+1, x)}", //
        "{a^2,a^2,1,27}");
  }

  @Test
  public void testResultantSymbolicCoefficients() {
    check("Resultant(Expand((-6+8*x-x^2-6*x^3)*(a*x+b)), 7+8*x-8*x^2+9*x^3+6*x^4-5*x^5, x)", //
        "-85900507*a^5+98172008*a^4*b+98172008*a^3*b^2+110443509*a^2*b^3-73629006*a*b^4-\n"
            + "61357505*b^5");
  }
}
