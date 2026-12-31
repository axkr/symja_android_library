package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;

public class SeriesTest extends ExprEvaluatorTestCase {

  /**
   * A series is an object, not a six element collection, but it answers a size of seven and serves
   * every position, so the generic parts of the engine rearrange and rebuild it. What comes out is
   * then no series at all, and saying so is better than throwing from inside the representation.
   */
  @Test
  public void testMalformedSeriesData() {
    // the power denominator was read through whatever toMachineInt answered and became part of the
    // exponents: this used to evaluate to 1+1/O(x)^(3/2147483648)
    check("Activate(SeriesData(x,0,{1},0,3,Undefined))", "SeriesData(x,0,{1},0,3,Undefined)");
    check("SeriesData(x,0,{1},0,3,Undefined)", "SeriesData(x,0,{1},0,3,Undefined)");
    check("SeriesData(x,0,{1},0,3,0)", "SeriesData(x,0,{1},0,3,0)");
    check("SeriesData(x,0,{1},0,3,-1)", "SeriesData(x,0,{1},0,3,-1)");
    // a coefficient specification which is not a list
    check("SeriesData(x,0,3,0,3,1)", "SeriesData(x,0,3,0,3,1)");
    // sorting a series yields the plain expression it stands for; this used to throw
    check("Intersection(SeriesData(x,0,{1},0,3,1))", "{0,1,3,x,{1}}");
    // and a well formed series is unaffected
    check("SeriesData(x,0,{1},0,3,1)", "1+O(x)^3");
    check("Series(Exp(x),{x,0,3})", "1+x+x^2/2+x^3/6+O(x)^4");
  }

  @Test
  public void testComposeSeries() {
    check("ComposeSeries(Series(1/(1-y), {y, 0, 2}), Series(x^2, {x, 0, 5})) // InputForm", //
        "SeriesData(x,0,{1,0,1},0,4,1)");
    check("ComposeSeries(Series(Exp(x), {x, 0, 10}), Series(Sin(x), {x, 0, 10}))", //
        "1+x+x^2/2-x^4/8-x^5/15-x^6/240+x^7/90+31/5760*x^8+x^9/5670-2951/3628800*x^10+O(x)^\n"
            + "11");
    check("ComposeSeries(Series(x*Exp(x), {x, 0, 10}), Series(Sin(x), {x, 0, 10}))", //
        "x+x^2+x^3/3-x^4/6-x^5/5-7/120*x^6+13/630*x^7+37/1680*x^8+2/405*x^9-4043/1814400*x^\n"
            + "10+O(x)^11");
    check("Series(Sin(x)*Exp(Sin(x)), {x, 0, 10}) // InputForm", //
        "SeriesData(x,0,{1,1,1/3,-1/6,-1/5,-7/120,13/630,37/1680,2/405,-4043/1814400},1,\n"
            + "11,1)");
    check("Series(Log(x), {x, 1, 1}) ", //
        "(-1+x)+O(-1+x)^2");
    check("Series(Log(x), {x, 1, 5}) ", //
        "(-1+x)-(1-x)^2/2+(-1+x)^3/3-(1-x)^4/4+(-1+x)^5/5+O(-1+x)^6");
    check("SeriesData(x, 0, {1,3,0,0,0}, 0, 5, 1)", //
        "1+3*x+O(x)^5");
    // the remainder O(-1+x)^2 of the logarithm bounds the composition
    check("ComposeSeries(Series(Log(x), {x, 1, 1}), SeriesData(x, 0, {1,3,0,0,0}, 0, 5, 1))", //
        "3*x+O(x)^2");
    check("ComposeSeries(Series(Log(x), {x, 1, 2}), SeriesData(x, 0, {1,3,0,0,0}, 0, 5, 1))", //
        "3*x-9/2*x^2+O(x)^3");
    check("ComposeSeries(Series(Log(x), {x, 1, 5}), SeriesData(x, 0, {1,3,0,0,0}, 0, 5, 1))", //
        "3*x-9/2*x^2+9*x^3-81/4*x^4+O(x)^5");

    check("s2 = Series(Sin(x), {x, 0, 10})", //
        "x-x^3/6+x^5/120-x^7/5040+x^9/362880+O(x)^11");
    // a series to the power 0 is the exact 1
    check("s2^0", //
        "1");
    check("s1 = Series(Exp(x), {x, 0, 10})", //
        "1+x+x^2/2+x^3/6+x^4/24+x^5/120+x^6/720+x^7/5040+x^8/40320+x^9/362880+x^10/\n"
            + "3628800+O(x)^11");
    check("ComposeSeries(s1, s2)", //
        "1+x+x^2/2-x^4/8-x^5/15-x^6/240+x^7/90+31/5760*x^8+x^9/5670-2951/3628800*x^10+O(x)^\n"
            + "11");

    check("s1=SeriesData(x, 0, {1, 1,1,1}, 0, 4, 1)", //
        "1+x+x^2+x^3+O(x)^4");
    check("s2=SeriesData(x, 0, {1, 3}, 2, 4, 1)", //
        "x^2+3*x^3+O(x)^4");
    check("ComposeSeries(s2, s1)", "ComposeSeries(x^2+3*x^3+O(x)^4,1+x+x^2+x^3+O(x)^4)");
    check("ComposeSeries(s2, s1-1)", "x^2+5*x^3+O(x)^4");

    check("s1=SeriesData(x, 0, {1, 1,0,0}, 0, 4, 1)", //
        "1+x+O(x)^4");
    check("s2=SeriesData(x, 0, {1, 3}, 2, 4, 1)", //
        "x^2+3*x^3+O(x)^4");
    check("ComposeSeries(s2, s1-1)", //
        "x^2+3*x^3+O(x)^4");

    check(
        "ComposeSeries(SeriesData(x, 0, {1, 3}, 2, 4, 1), SeriesData(x, 0, {1, 1,0,0}, 0, 4, 1) - 1)", //
        "x^2+3*x^3+O(x)^4");
  }

  @Test
  public void testInverseSeries001() {
    check("InverseSeries(Sin(x), x)", //
        "x+x^3/6+3/40*x^5+O(x)^6");

    check("Series(a1*x+a2*x^2+a3*x^3+a4*x^4+a5*x^5+a6*x^6+a7*x^7, {x, 0, 7})", //
        "a1*x+a2*x^2+a3*x^3+a4*x^4+a5*x^5+a6*x^6+a7*x^7+O(x)^8");
    check("InverseSeries(Series(a1*x+a2*x^2+a3*x^3+a4*x^4+a5*x^5+a6*x^6+a7*x^7, {x, 0, 3}))", //
        "x/a1+(-a2*x^2)/a1^3+((2*a2^2-a1*a3)*x^3)/a1^5+O(x)^4");
    check("InverseSeries(Series(a1*x+a2*x^2+a3*x^3+a4*x^4+a5*x^5+a6*x^6+a7*x^7, {x, 0, 6}))", //
        "x/a1+(-a2*x^2)/a1^3+((2*a2^2-a1*a3)*x^3)/a1^5+((-5*a2^3+5*a1*a2*a3-a1^2*a4)*x^4)/a1^\n" //
            + "7+((14*a2^4-21*a1*a2^2*a3+3*a1^2*a3^2+6*a1^2*a2*a4-a1^3*a5)*x^5)/a1^9+((-42*a2^5+\n" //
            + "84*a1*a2^3*a3-28*a1^2*a2*a3^2-28*a1^2*a2^2*a4+7*a1^3*a3*a4+7*a1^3*a2*a5-a1^4*a6)*x^\n" //
            + "6)/a1^11+O(x)^7");

    // needs Puiseux/Laurent series to handle this
    check("InverseSeries(Series(x*Sin(x), {x, 0, 10}))", //
        "Sqrt(x)+x^(3/2)/12+29/1440*x^(5/2)+263/40320*x^(7/2)+23479/9676800*x^(9/2)+O(x)^\n" //
            + "5");
    check("InverseSeries(Series(x*Sin(x), {x, 0, 10})) // InputForm", //
        "SeriesData(x,0,{1,0,1/12,0,29/1440,0,263/40320,0,23479/9676800},1,10,2)");

    // 2nd arg is new result variable
    check("InverseSeries(SeriesData(x,0,{1,2,3},0,5,1),y)", //
        "1/2*(-1+y)-3/8*(1-y)^2+9/16*(-1+y)^3-135/128*(1-y)^4+O(-1+y)^5");

    check("Series(E^x,{x,0,4})^(-1)", //
        "1-x+x^2/2-x^3/6+x^4/24+O(x)^5");

    check("InverseSeries(SeriesData(x,0,{1,1,1},0,3,1))", //
        "(-1+x)-(1-x)^2+O(-1+x)^3");
    check("InverseSeries(SeriesData(x,x0,{1,1,1},0,3,1))", //
        "x0+(-1+x)-(1-x)^2+O(-1+x)^3");
    check("InverseSeries(Series(Sin(x), {x, 0, 9}))", //
        "x+x^3/6+3/40*x^5+5/112*x^7+35/1152*x^9+O(x)^10");

    check("InverseSeries(Series(Exp(x), {x, 0, 6}))", //
        "(-1+x)-(1-x)^2/2+(-1+x)^3/3-(1-x)^4/4+(-1+x)^5/5-(1-x)^6/6+O(-1+x)^7");
    check("InverseSeries(SeriesData(x,x0,{1,2,3},0,5,1))", //
        "x0+1/2*(-1+x)-3/8*(1-x)^2+9/16*(-1+x)^3-135/128*(1-x)^4+O(-1+x)^5");
    check("InverseSeries(SeriesData(x,0,{1,2,3},0,5,1))", //
        "1/2*(-1+x)-3/8*(1-x)^2+9/16*(-1+x)^3-135/128*(1-x)^4+O(-1+x)^5");
    check("InverseSeries(SeriesData(x,-4,{1,2,3},0,5,1))", //
        "-4+1/2*(-1+x)-3/8*(1-x)^2+9/16*(-1+x)^3-135/128*(1-x)^4+O(-1+x)^5");
    check("InverseSeries(Series(Log(x+1), {x, 0, 9}))", //
        "x+x^2/2+x^3/6+x^4/24+x^5/120+x^6/720+x^7/5040+x^8/40320+x^9/362880+O(x)^10");

    check("Series((x+1),{x, 0, 9})", //
        "1+x+O(x)^10");
    check("InverseSeries(Series((x+1),{x, 0, 9}))", //
        "(-1+x)+O(-1+x)^10");

    check("InverseSeries(Series(ArcSin(x), {x, 0, 9}))", //
        "x-x^3/6+x^5/120-x^7/5040+x^9/362880+O(x)^10");
    check("InverseSeries(Series(Log(x+1), {x, 0, 9}))", //
        "x+x^2/2+x^3/6+x^4/24+x^5/120+x^6/720+x^7/5040+x^8/40320+x^9/362880+O(x)^10");
  }

  @Test
  public void testNormal() {
    check("Normal(Series(Product((1+x^(k*(k+1)/2)), {k, 3}), {x, 0,6}))", //
        "1+x+x^3+x^4+x^6");
    check("Normal(SeriesData(x, 0, {1, 0, -1, -4, -17, -88, -549}, -1, 6, 1))", //
        "1/x-x-4*x^2-17*x^3-88*x^4-549*x^5");
    check("Normal(Series(Exp(x),{x,0,5}))", //
        "1+x+x^2/2+x^3/6+x^4/24+x^5/120");
    check("Normal(SeriesData(x, 0,{1,0,-1/6,0,1/120,0,-1/5040,0,1/362880}, 1, 11, 2))", //
        "Sqrt(x)-x^(3/2)/6+x^(5/2)/120-x^(7/2)/5040+x^(9/2)/362880");
    // symbolic Taylor coefficients like f'(0) must survive Normal()
    check("Normal(Series(f(x), {x, 0, 3}))", //
        "f(0)+x*f'(0)+1/2*x^2*f''(0)+1/6*x^3*Derivative(3)[f][0]");
    check("Normal(Series(f(x)/x, {x, 0, 2}))", //
        "f(0)/x+f'(0)+1/2*x*f''(0)+1/6*x^2*Derivative(3)[f][0]");
  }

  @Test
  public void testSeriesIncompleteGammaPuiseux() {
    // Gamma(a,x) == Gamma(a) - Sum((-1)^k*x^(a+k)/(k!*(a+k))) for a non-integer a
    check("Series(Gamma(5/2,x),{x,0,4})", //
        "3/4*Sqrt(Pi)-2/5*x^(5/2)+2/7*x^(7/2)+O(x)^(9/2)");
    check("Series(Gamma(-1/2,x),{x,0,2})", //
        "2/Sqrt(x)-2*Sqrt(Pi)+2*Sqrt(x)-x^(3/2)/3+O(x)^(5/2)");
    // divided by a high power: enough terms of the sum for the order
    check("Series(Gamma(5/2,x)/x^4,{x,0,1})", //
        "3/4*Sqrt(Pi)/x^4-2/(5*x^(3/2))+2/(7*Sqrt(x))-Sqrt(x)/9+O(x)^(3/2)");
  }

  @Test
  public void testSeriesNegativeOrderTerm() {
    // the O-term of a negative order isn't a reciprocal
    check("Series((x^3+x^4+O(x)^5)/x^6,{x,0,1})", //
        "1/x^3+1/x^2+O(x)^(-1)");
    check("O(y)^(-3/2)", //
        "O(y)^(-3/2)");
    check("Series(Cos(x)/x^6,{x,0,-4})", //
        "1/x^6-1/(2*x^4)+O(x)^(-3)");
  }

  @Test
  public void testSeriesPuiseuxTimesPole() {
    // the factor with the Puiseux powers is needed beyond the order n
    check("Series((1+x^(5/2))/x^4,{x,0,1})", //
        "1/x^4+1/x^(3/2)+O(x)^(3/2)");
    check("Series((2-x^(9/2)+x^(11/2))/x^6,{x,0,0})", //
        "2/x^6-1/x^(3/2)+1/Sqrt(x)+O(x)^(1/2)");
    check("Series(Sin(Sqrt(x))/x^2,{x,0,1})", //
        "1/x^(3/2)-1/(6*Sqrt(x))+Sqrt(x)/120+O(x)^(3/2)");
  }

  @Test
  public void testSeriesArc() {
    check("Series(ArcTan(x),  {x, I, 3})  // InputForm", //
        "Pi*Floor((Pi/2 - Arg(-I + x))/(2*Pi)) + SeriesData(x,I,{1/4*(Pi+I*2*Log(2)-I*2*Log(-I+x)),1/4,I*1/16,-1/48},0,4,1)");
    check("Series(ArcCot(x),  {x, I, 3})  // InputForm", //
        "-Pi*Floor((Pi - Arg(-I + x) - Arg(1/x))/(2*Pi)) + SeriesData(x,I,{1/4*(Pi-I*2*Log(2)+I*2*Log(-I+x)),-1/4,-I*1/16,1/48},0,4,1)");
    check("Series(ArcCoth(x), {x, -1, 3}) // InputForm", //
        "(-I)*(-Pi*Floor((Pi - Arg(1/x) - Arg(1 + x))/(2*Pi)) - Pi*Floor(Arg((1 + x)/x)/(2*Pi)) + SeriesData(x,-1,{1/2*(-Pi-I*Log(2)+I*Log(1+x)),I*1/4,I*1/16,I*1/48},0,4,1))");

    check("Series(ArcSin(x), {x, 1, 1})//InputForm", //
        "SeriesData(x,1,{Pi/2,(-Sqrt(2)*Sqrt(1-x))/Sqrt(-1+x)},0,3,2)");
    check("Series(ArcSin(x), {x, -1, 1})//InputForm", //
        "SeriesData(x,-1,{-Pi/2,Sqrt(2)},0,3,2)");
    check("Series(ArcCos(x), {x, -1, 1})//InputForm", //
        "SeriesData(x,-1,{Pi,-Sqrt(2)},0,3,2)");

    // 1-x at the branch point 1: ArcCos(u) == Pi-ArcCos(-u)
    check("Series(ArcCos(1-x), {x, 0, 2})", //
        "Sqrt(2)*Sqrt(x)+x^(3/2)/(6*Sqrt(2))+O(x)^(5/2)");
    check("Series(ArcSin(4-x), {x, 3, 1})", //
        "Pi/2-Sqrt(2)*Sqrt(-3+x)+O(-3+x)^(3/2)");
    // slopes other than 1
    check("Series(ArcCosh(1+2*x), {x, 0, 2})", //
        "2*Sqrt(x)-x^(3/2)/3+O(x)^(5/2)");
    check("Series(ArcSin(1-3*x), {x, 0, 1})", //
        "Pi/2-Sqrt(6)*Sqrt(x)+O(x)^(3/2)");
    // the degree of the polynomial drops at x == 0: the root has no power series by its number
    check("Series(Root(-1+x+#^3+x*#^7&, 1), {x, 0, 2})", //
        "Series(Root(-1+#1^3+x+#1^7*x&,1,0),{x,0,2})");

    check("Series(ArcSinh(x), {x, I, 3})//InputForm", //
        "(-I)*((-1)^Floor((Pi/2 - Arg(-I + x))/(2*Pi))*SeriesData(x,I,{1+I,0,-1/12+I*1/12,0,-3/160-I*3/160},1,7,2) - Pi/2)");

    check("Series(ArcTanh(x), {x, 1, 3})//InputForm", //
        "(-I)*(-Pi*Ceiling(Arg(-1 + x)/(2*Pi)) + SeriesData(x,1,{1/2*(Pi+I*Log(2)-I*Log(-1+x)),I*1/4,-I*1/16,I*1/48},0,4,1))");

    check("Series(ArcCosh(x+1), {x, 0, 5})//InputForm", //
        "SeriesData(x,0,{Sqrt(2),0,-1/(6*Sqrt(2)),0,3/(80*Sqrt(2)),0,-5/(448*Sqrt(2)),0,\n"
            + "35/(9216*Sqrt(2))},1,11,2)");
  }

  @Test
  public void testSeriesTaylor() {
    // issue #545
    check("Series(((x^3 + 72*x^2 + 600*x + 720)/(12*x^2 + 240*x+720)),{x,0,6})", //
        "1+x/2-x^2/12+x^3/48-x^4/180+13/8640*x^5-53/129600*x^6+O(x)^7");
    check("Series(1/(1-x),{x,0,2})", //
        "1+x+x^2+O(x)^3");
  }

  @Test
  public void testCoefficientList() {
    // the half powers of Sqrt(x) cancel: the coefficients of the integer powers
    check("CoefficientList(Series(((1+Sqrt(x))^6+(1-Sqrt(x))^6)/(1-x), {x, 0, 4}), x)", //
        "{2,32,62,64,64}");
    // a term with a fractional exponent belongs to the coefficient of the integer power below it
    check("CoefficientList(Series(Sqrt(x)*(2+Sqrt(x))^2, {x, 0, 2}), x)", //
        "{4*Sqrt(x)+x^(3/2),4}");
    check("CoefficientList(Series(x^(1/3)+3*x, {x, 0, 2}), x)", //
        "{x^(1/3),3}");
    check("CoefficientList(Series(Log(1-x), {x, 0, 9}), x)", //
        "{0,-1,-1/2,-1/3,-1/4,-1/5,-1/6,-1/7,-1/8,-1/9}");
    check("CoefficientList(Series(Log(1-x), {x, 0, 9}), x)", //
        "{0,-1,-1/2,-1/3,-1/4,-1/5,-1/6,-1/7,-1/8,-1/9}");
    check("CoefficientList(Series(Sin(x), {x, 0, 5}),x)", //
        "{0,1,0,-1/6,0,1/120}");

    check("Series(Sin(x), {x, 1, 5})", //
        "Sin(1)+Cos(1)*(-1+x)-1/2*Sin(1)*(1-x)^2-1/6*Cos(1)*(-1+x)^3+1/24*Sin(1)*(1-x)^4+\n" //
            + "1/120*Cos(1)*(-1+x)^5+O(-1+x)^6");
    check("CoefficientList(Series(Sin(x), {x, 1, 5}), x)", //
        "{-101/120*Cos(1)+13/24*Sin(1),13/24*Cos(1)+5/6*Sin(1),5/12*Cos(1)-Sin(1)/4,-Cos(\n"//
            + "1)/12-Sin(1)/6,-Cos(1)/24+Sin(1)/24,Cos(1)/120}");
  }

  @Test
  public void testSeriesExponentialOfSeries() {
    // b^g(x) by the recurrence of f'==g'*f instead of the derivatives of the whole expression
    check("SeriesCoefficient(Exp(Exp(x)-1),{x,0,32})*32!-BellB(32)", //
        "0");
    check("SeriesCoefficient(Exp(2*x/(1-x-x^2)),{x,0,36})", //
        "68726859141997946582151755924988602910748/1665604725219941632947523828125");
    check("Series(3^(x/(1-x)),{x,0,2})", //
        "1+Log(3)*x+1/2*(2*Log(3)+Log(3)^2)*x^2+O(x)^3");
    check("Series(Exp(a*x/(1-x)),{x,0,3})", //
        "1+a*x+1/2*(2*a+a^2)*x^2+1/6*(6*a+6*a^2+a^3)*x^3+O(x)^4");
    check("Series(Exp((Cosh(x)-1)/x^2),{x,0,6})", //
        "Sqrt(E)+1/24*Sqrt(E)*x^2+13/5760*Sqrt(E)*x^4+55/580608*Sqrt(E)*x^6+O(x)^7");
    // base and exponent depend on x: Exp(exponent*Log(base))
    check("Series((1+2*x)^(1/x),{x,0,3})", //
        "E^2-2*E^2*x+14/3*E^2*x^2-32/3*E^2*x^3+O(x)^4");
    check("Series((1+Sinh(x))^(1/x),{x,0,4})", //
        "E-1/2*E*x+5/8*E*x^2-11/16*E*x^3+99/128*E*x^4+O(x)^5");
    // an exponent with a pole: an essential singularity, the Taylor coefficients of the flat
    // function on the real line don't describe it
    // the rational content of a coefficient in front of the parentheses
    check("Series(I^Sin(x),{x,0,3})", //
        "1+I*1/2*Pi*x-1/8*Pi^2*x^2-I*1/48*(4*Pi+Pi^3)*x^3+O(x)^4");
    check("Series((2+x)^(x^2),{x,0,4})", //
        "1+Log(2)*x^2+x^3/2+1/8*(-1+4*Log(2)^2)*x^4+O(x)^5");
    // base and exponent depend on x: E^(g*Log(f)) with a pole in the exponent
    check("Series((1+x^2)^(1/x^3),{x,0,2})", //
        "E^(1/x-x/2+O(x)^3)");
    check("Series((2+x)^(1/x),{x,0,1})", //
        "E^(Log(2)/x+1/2-x/8+O(x)^2)");
    check("Series(Exp(-1/x^2),{x,0,4})", //
        "E^(-1/x^2+O(x)^5)");
    check("Series(x*Exp(-2/x^2),{x,0,3})", //
        "(x+O(x)^4)*E^(-2/x^2+O(x)^4)");
    check("Series(Exp(-1/x^4)+Cos(x),{x,0,4})", //
        "1-x^2/2+x^4/24+O(x)^5+E^(-1/x^4+O(x)^5)");
  }

  @Test
  public void testSeries() {
    check("Series(Log(x) * x, {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{Log(x)},1,4,1)");
    check("Series(Sin(x)^2,{x,0,5})//InputForm", //
        "SeriesData(x,0,{1,0,-1/3},2,6,1)");

    check("Series(b ,{x,0,5}) // InputForm", //
        "b");
    check("Series(b *x ,{x,0,5}) // InputForm", //
        "SeriesData(x,0,{b},1,6,1)");

    check("Series(Sin(x),{x,2,3})", //
        "Sin(2)+Cos(2)*(-2+x)-1/2*Sin(2)*(2-x)^2-1/6*Cos(2)*(-2+x)^3+O(-2+x)^4");
    check("Series(Sqrt(Sin(x)), {x, 0, 10}) // InputForm", //
        "SeriesData(x,0,{1,0,0,0,-1/12,0,0,0,1/1440,0,0,0,-1/24192,0,0,0,-67/29030400},1,\n" //
            + "21,2)");

    check("Series(1/Sin(x)^10, {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1,0,5/3,0,13/9,0,164/189,0,128/315,0,14797/93555,0,6803477/\n" //
            + "127702575},-10,3,1)");

    // check("Series(Gamma(x), {x, 0, 3}) // InputForm", //
    // "");
    // check("Series(1/(x^3+x), {x, 0, 3})", //
    // "");
    // check("Series((x^3-2x^2-9x+18)/(x^3+x), {x, 0, 3})", //
    // "");

    check("Series((1 + x)^n, {x, 0, 4}) // InputForm", //
        "SeriesData(x,0,{1,n,1/2*(-1+n)*n,1/6*(-2+n)*(-1+n)*n,1/24*(-3+n)*(-2+n)*(-1+n)*n},\n"
            + "0,5,1)");
    check("Series(x^x, {x, 0, 4})", //
        "1+Log(x)*x+1/2*Log(x)^2*x^2+1/6*Log(x)^3*x^3+1/24*Log(x)^4*x^4+O(x)^5");
    // https://oeis.org/A053614
    check(
        "nn=10; t=Rest(CoefficientList(Series(Product((1+x^(k*(k+1)/2)), {k, nn}), {x, 0, nn*(nn+1)/2}), x)); Flatten(Position(t, 0))",
        "{2,5,8,12,23,33}");
    // check("InverseSeries(Series(x,{x,0,3})) // FullForm", //
    // "Log(a)+(-a+x)/a-(-a+x)^2/(2*a^2)+(-a+x)^3/(3*a^3)+O(-a+x)^4");
    // check("Series(1/(3*x^2),{x,0,10})", //
    // "1/(3*x^2)+O(x)^11");
    // check("Series(x^a ,{x,0,5})",//
    // "");
    // check("Series(x^a*Sin(x),{x,0,5})",//
    // "");
    check("Series(ProductLog(x), {x, 0, 3}) ", //
        "x-x^2+3/2*x^3+O(x)^4");
    check("Series(Exp(Sin(x)), {x, 0, 10})", //
        "1+x+x^2/2-x^4/8-x^5/15-x^6/240+x^7/90+31/5760*x^8+x^9/5670-2951/3628800*x^10+O(x)^\n"
            + "11");

    check("Series(Sin(x)^3,{x,0,5})//InputForm", //
        "SeriesData(x,0,{1,0,-1/2},3,6,1)");

    check("Series(Sin(x) ,{x,0,-2})//InputForm", //
        "SeriesData(x,0,{},1,1,1)");
    check("Series(b*Sin(x) ,{x,0,-2})//InputForm", //
        "SeriesData(x,0,{},1,1,1)");

    check("Series(b*x ,{x,0,-2})//InputForm", //
        "SeriesData(x,0,{},1,1,1)");
    check("Series(b*x ,{x,0,5})//InputForm", //
        "SeriesData(x,0,{b},1,6,1)");

    check("Series(b*Sin(x) ,{x,0,5})//InputForm", //
        "SeriesData(x,0,{b,0,-b/6,0,b/120},1,6,1)");
    check("Series(b+Sin(x) ,{x,0,5})//InputForm", //
        "SeriesData(x,0,{b,1,0,-1/6,0,1/120},0,6,1)");
    check("Series(f(b) ,{x,0,5})", //
        "f(b)");
    check("Series(x,{x,0,5})", //
        "x+O(x)^6");
    check("Series(f(b)^(x^(1/3)),{x,0,5})", //
        "1+Log(f(b))*x^(1/3)+1/2*Log(f(b))^2*x^(2/3)+1/6*Log(f(b))^3*x+1/24*Log(f(b))^4*x^(\n"
            + "4/3)+1/120*Log(f(b))^5*x^(5/3)+1/720*Log(f(b))^6*x^2+1/5040*Log(f(b))^7*x^(7/3)+\n"
            + "1/40320*Log(f(b))^8*x^(8/3)+1/362880*Log(f(b))^9*x^3+1/3628800*Log(f(b))^10*x^(\n"
            + "10/3)+1/39916800*Log(f(b))^11*x^(11/3)+1/479001600*Log(f(b))^12*x^4+1/6227020800*Log(f(b))^\n"
            + "13*x^(13/3)+1/87178291200*Log(f(b))^14*x^(14/3)+1/1307674368000*Log(f(b))^15*x^5+O(x)^(\n"
            + "16/3)");
    check("Series(E^(x^(2/3)),{x,0,5})", //
        "1+x^(2/3)+x^(4/3)/2+x^2/6+x^(8/3)/24+x^(10/3)/120+x^4/720+x^(14/3)/5040+O(x)^(16/\n"
            + "3)");
    check("Series(E^(x^(1/3)),{x,0,5})", //
        "1+x^(1/3)+x^(2/3)/2+x/6+x^(4/3)/24+x^(5/3)/120+x^2/720+x^(7/3)/5040+x^(8/3)/\n"
            + "40320+x^3/362880+x^(10/3)/3628800+x^(11/3)/39916800+x^4/479001600+x^(13/3)/\n"
            + "6227020800+x^(14/3)/87178291200+x^5/1307674368000+O(x)^(16/3)");
    check("Series(E^Sqrt(x),{x,0,5})", //
        "1+Sqrt(x)+x/2+x^(3/2)/6+x^2/24+x^(5/2)/120+x^3/720+x^(7/2)/5040+x^4/40320+x^(9/2)/\n"
            + "362880+x^5/3628800+O(x)^(11/2)");

    check("s1=Series(Sin(x),{x,0,10})", //
        "x-x^3/6+x^5/120-x^7/5040+x^9/362880+O(x)^11");
    check("s2=Series(Cos(x),{x,0,10})", //
        "1-x^2/2+x^4/24-x^6/720+x^8/40320-x^10/3628800+O(x)^11");

    check("s1^2+s2^2 // InputForm", //
        "SeriesData(x,0,{1},0,11,1)");
    check("Series(Sin(x^5)/x^10,{x,0,15})// InputForm", //
        "SeriesData(x,0,{1,0,0,0,0,0,0,0,0,0,-1/6,0,0,0,0,0,0,0,0,0,1/120},-5,16,1)");
    check("Series(E^x,{x,0,5})", //
        "1+x+x^2/2+x^3/6+x^4/24+x^5/120+O(x)^6");

    check("Series(1/(3*x^2),{x,0,10})", //
        "1/(3*x^2)+O(x)^11");
    check("Series(ArcSin(x)/(3*x^2),{x,0,10})", //
        "1/(3*x)+x/18+x^3/40+5/336*x^5+35/3456*x^7+21/2816*x^9+O(x)^11");
    check("Series(ArcSin(x)/x,{x,0,10})", //
        "1+x^2/6+3/40*x^4+5/112*x^6+35/1152*x^8+63/2816*x^10+O(x)^11");
    check("Series(ArcSin(x)/x,{x,0,3})", //
        "1+x^2/6+O(x)^4");
    check("Series(Log(x),{x,a,3})", //
        "Log(a)+(-a+x)/a-(-a+x)^2/(2*a^2)+(-a+x)^3/(3*a^3)+O(-a+x)^4");
    check("Series(f(x),{x,a,3})", //
        "f(a)+f'(a)*(-a+x)+1/2*f''(a)*(-a+x)^2+1/6*Derivative(3)[f][a]*(-a+x)^3+O(-a+x)^4");
    check("s1=SeriesData(x, 0, {1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1}, 2, 9, 1)", //
        "x^2+x^3+x^4+x^5+x^6+x^7+x^8+O(x)^9");
    check("s2=SeriesData(x, 0, {1, 1, 2, 6, 24, 120, 720, 5040, 40320, 362880, 3628800}, 3, 11, 1)", //
        "x^3+x^4+2*x^5+6*x^6+24*x^7+120*x^8+720*x^9+5040*x^10+O(x)^11");
    // SeriesData[x, 0, {1, 2, 4, 10, 34, 154, 874}, 5, 12, 1]
    check("s1*s2 // InputForm", //
        "SeriesData(x,0,{1,2,4,10,34,154,874},5,12,1)");
    check("s1+s2", //
        "x^2+2*x^3+2*x^4+3*x^5+7*x^6+25*x^7+121*x^8+O(x)^9");

    check("s1=SeriesData(x, 0, {1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1}, 0, 11, 1)", //
        "1+x+x^2+x^3+x^4+x^5+x^6+x^7+x^8+x^9+x^10+O(x)^11");
    check("s2=SeriesData(x, 0, {1, 1, 2, 6, 24, 120, 720, 5040, 40320, 362880, 3628800}, 0, 11, 1)", //
        "1+x+2*x^2+6*x^3+24*x^4+120*x^5+720*x^6+5040*x^7+40320*x^8+362880*x^9+3628800*x^\n" //
            + "10+O(x)^11");
    // check("s1*s2 // FullForm",
    // "1+2*x+4*x^2+10*x^3+34*x^4+154*x^5+874*x^6+5914*x^7+46234*x^8+409114*x^9+4037914*x^\n" +
    // "10+O(x)^11");
    check("s1", //
        "1+x+x^2+x^3+x^4+x^5+x^6+x^7+x^8+x^9+x^10+O(x)^11");
    check("s2", //
        "1+x+2*x^2+6*x^3+24*x^4+120*x^5+720*x^6+5040*x^7+40320*x^8+362880*x^9+3628800*x^\n" + //
            "10+O(x)^11");

    check("s1*s2 // InputForm", //
        "SeriesData(x,0,{1,2,4,10,34,154,874,5914,46234,409114,4037914},0,11,1)");

    check("Series(x*4+x^2-y*x^10, {x, 0, 10})// InputForm", //
        "SeriesData(x,0,{4,1,0,0,0,0,0,0,0,-y},1,11,1)");
    check("Series(x*4+x^2-y*x^11, {x, 0, 10}) // InputForm", //
        "SeriesData(x,0,{4,1},1,11,1)");

    check("D(Csc(x),{x,2})", //
        "Cot(x)^2*Csc(x)+Csc(x)^3");
    check("D(Tan(x)/Sin(x),x)", //
        "Sec(x)*Tan(x)");
    check("D(Tan(x)/Sin(x),{x,2})", //
        "Sec(x)^3+Sec(x)*Tan(x)^2");
    check("Series(Tan(x)/Sin(x),{x,a,2})", //
        "Sec(a)+Sec(a)*Tan(a)*(-a+x)+1/2*(Sec(a)^3+Sec(a)*Tan(a)^2)*(-a+x)^2+O(-a+x)^3");
    check("Series(Tan(x)*Csc(x),{x,a,2})", //
        "Sec(a)+Sec(a)*Tan(a)*(-a+x)+1/2*(Sec(a)^3+Sec(a)*Tan(a)^2)*(-a+x)^2+O(-a+x)^3");
    check("Series(f(x)+g(x),{x,a,2})", //
        "f(a)+g(a)+(f'(a)+g'(a))*(-a+x)+(f''(a)/2+g''(a)/2)*(-a+x)^2+O(-a+x)^3");

    check("Series(Sin(f(x)),{x,0,2}) // InputForm",
        "SeriesData(x,0,{Sin(f(0)),Cos(f(0))*f'(0),-1/2*Sin(f(0))*f'(0)^2+1/2*Cos(f(0))*f''(\n" //
            + "0)},0,3,1)");
    check("Series(Sin(x),{x,0,2})", "x+O(x)^3");

    check("Series(f(x),{x,a,3})",
        "f(a)+f'(a)*(-a+x)+1/2*f''(a)*(-a+x)^2+1/6*Derivative(3)[f][a]*(-a+x)^3+O(-a+x)^4");
    check("Series(Exp(x),{x,0,2})", //
        "1+x+x^2/2+O(x)^3");
    check("Series(Exp(f(x)),{x,0,2})",
        "E^f(0)+E^f(0)*f'(0)*x+1/2*E^f(0)*(f'(0)^2+f''(0))*x^2+O(x)^3");
    check("Series(Exp(x),{x,0,5})", //
        "1+x+x^2/2+x^3/6+x^4/24+x^5/120+O(x)^6");
    check("Series(100,{x,a,5})", //
        "100");
    check("Series(y,{x,a,5})", //
        "y");
  }

  @Test
  public void testSeries0() {
    check("Series[(1/w)*Log[(a^w+b^w)/2],w->0]", //
        "1/2*(Log(a)+Log(b))+O(w)^1");
  }

  @Test
  public void testSeriesPlus() {
    check("Series(f(x)^2, {x, 0, 2}) - 2 - x // InputForm", //
        "SeriesData(x,0,{-2+f(0)^2,-1+2*f(0)*f'(0),f'(0)^2+f(0)*f''(0)},0,3,1)");
  }


  @Test
  public void testSeriesMrv() {
    check("Series((-1/E^(E^(-E^x*t^0)-1/x)+E^(E^(-x)+(E^(-E^x*t^0))^0/E^x^2+1/x))*E^x*t^0,{t,0,1})", //
        "E^x*(-1/E^(E^(-E^x)-1/x)+E^(E^(-x)+E^(-x^2)+1/x))");
    check("Series((1+1/(1/t))^2/((-1+1+1/(1/t))*(1+1+1/(1/t))),{t,0,1})", //
        "1/(2*t)+3/4+t/8+O(t)^2");
  }

  @Test
  public void testSeriesRational() {
    check("Series((x + x^2 + 2x^3 + x^4 - x^5)/(1 + 4x^3 - x^6), {x, 0, 7})", //
        "x+x^2+2*x^3-3*x^4-5*x^5-8*x^6+13*x^7+O(x)^8");
    check("Series((x + x^2 + 2x^3 + x^4 - x^5)/(1 + 4x^3 - x^6), {x, 0, 50})", //
        "x+x^2+2*x^3-3*x^4-5*x^5-8*x^6+13*x^7+21*x^8+34*x^9-55*x^10-89*x^11-144*x^12+233*x^\n"
            + "13+377*x^14+610*x^15-987*x^16-1597*x^17-2584*x^18+4181*x^19+6765*x^20+10946*x^21-\n"
            + "17711*x^22-28657*x^23-46368*x^24+75025*x^25+121393*x^26+196418*x^27-317811*x^28-\n"
            + "514229*x^29-832040*x^30+1346269*x^31+2178309*x^32+3524578*x^33-5702887*x^34-\n"
            + "9227465*x^35-14930352*x^36+24157817*x^37+39088169*x^38+63245986*x^39-102334155*x^\n"
            + "40-165580141*x^41-267914296*x^42+433494437*x^43+701408733*x^44+1134903170*x^45-\n"
            + "1836311903*x^46-2971215073*x^47-4807526976*x^48+7778742049*x^49+12586269025*x^50+O(x)^\n"
            + "51");
    check("SeriesData(x, 0, {1, 1, 2, -3, -5}, 1, 6, 1)", //
        "x+x^2+2*x^3-3*x^4-5*x^5+O(x)^6");
  }

  @Test
  public void testSeriesData() {
    // x^(1/3)+x^(4/3)+x^(7/3)/2+O(x)^(10/3): the last coefficient used to be dropped and the
    // truncation order reported as 7/3
    check("Series(Exp(x),{x,0,2})*x^(1/3) // InputForm", //
        "SeriesData(x,0,{1,0,0,1,0,0,1/2},1,10,3)");

    check("Series(Exp(x), {x,0,2}) // InputForm", //
        "SeriesData(x,0,{1,1,1/2},0,3,1)");

    check(
        "s1=SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1)*SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1) //InputForm", //
        "SeriesData(x,0,{1,0,-1/3,0,2/45,0,-1/360,0,1/14400},2,12,1)");

    check("SeriesData(x, 0,{1,0,-1/6,0,1/120}, -2, 11, 1)^2", //
        "1/x^4-1/(3*x^2)+2/45-x^2/360+x^4/14400+O(x)^9");
    check("SeriesData(x, 0,{1,0,-1/6,0,1/120}, -2, 11, 3)^2", //
        "1/x^(4/3)-1/(3*x^(2/3))+2/45-x^(2/3)/360+x^(4/3)/14400+O(x)^3");

    check(
        "SeriesData(x, 0,{1,1,1,1,1}, 1, 11,3) + SeriesData(x, 0,{1,1,1,1,1}, 1, 4,3) // InputForm",
        "SeriesData(x,0,{2,2,2},1,4,3)");
    check(
        "SeriesData(x, 0,{1,1,1,1,1}, 1, 11,3) + SeriesData(x, 0,{1,1,1,1,1}, 1, 4,5) // InputForm",
        "SeriesData(x,0,{1,0,1,1,0,0,1,1},3,12,15)");
    // if (ToggleFeature.SERIES_DENOMINATOR) {

    check(
        "SeriesData(x, 0, {1, 0, -1/3, 0, 2/45, 0, -1/360, 0, 1/14400}, 2, 12, 3)*SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 3) // InputForm", //
        "SeriesData(x,0,{1,0,-1/2,0,13/120,0,-7/540,0,13/14400},3,13,3)");
    // }
    check("SeriesData(x, 0,{1,1,1,1,1}, 1, 11)", //
        "x+x^2+x^3+x^4+x^5+O(x)^11");
    check("SeriesData(x, 0,{1,1,1,1,1}, 1, 11)^2 // InputForm", //
        "SeriesData(x,0,{1,2,3,4,5,4,3,2,1},2,12,1)");
    // check("SeriesData(x, 0,{1,1,1,1,1}, 1, 11)*SeriesData(x, 0,{1,1,1,1,1}, 1, 5)", //
    // "x^2+2*x^3+3*x^4+4*x^5+O(x)^6");
    // check("SeriesData(x, 0,{1,1,1,1,1}, 1, 11, 3)*SeriesData(x, 0,{1,1,1,1,1}, 1, 5, 3)", //
    // "x^(2/3)+2*x+3*x^(4/3)+4*x^(5/3)+O(x)^2");

    check("s1=SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1)^2//InputForm", //
        "SeriesData(x,0,{1,0,-1/3,0,2/45,0,-1/360,0,1/14400},2,12,1)");
    // if (ToggleFeature.SERIES_DENOMINATOR) {
    check("SeriesData(x, 0,{1,0,-1/6,0,1/120}, -2, 11, 3)", //
        "1/x^(2/3)-1/6+x^(2/3)/120+O(x)^(11/3)");
    check("SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 3)^2", //
        "x^(2/3)-x^(4/3)/3+2/45*x^2-x^(8/3)/360+x^(10/3)/14400+O(x)^4");
    check("SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 3)^3", //
        "x-x^(5/3)/2+13/120*x^(7/3)-7/540*x^3+13/14400*x^(11/3)+O(x)^(13/3)");
    check("SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 3)", //
        "x^(1/3)-x/6+x^(5/3)/120+O(x)^(11/3)");
    // }

    check("s1=SeriesData(x, 0, {1, 0, -1, -4, -17, -88, -549}, -1, 6, 1)", //
        "1/x-x-4*x^2-17*x^3-88*x^4-549*x^5+O(x)^6");
    check("s1[[1]]", //
        "x");
    check("s1[[2]]", //
        "0");
    check("s1[[3]]", //
        "{1,0,-1,-4,-17,-88,-549}");
    check("s1[[4]]", //
        "-1");
    check("s1[[5]]", //
        "6");
    check("s1[[6]]", //
        "1");
    check("s1=SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1)", //
        "x-x^3/6+x^5/120+O(x)^11");
    check("SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1)^3 // InputForm", //
        "SeriesData(x,0,{1,0,-1/2,0,13/120,0,-7/540,0,13/14400},3,13,1)");

    // check("SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1)^12", //
    // "x^12-2*x^14+29/15*x^16-649/540*x^18+3883/7200*x^20+O(x)^22");

    check(
        "SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1)*SeriesData(x, 0,{1,0,-1/5,0,1/110}, 1, 11, 1) // InputForm", //
        "SeriesData(x,0,{1,0,-11/30,0,67/1320,0,-7/2200,0,1/13200},2,12,1)");
    check(
        "SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1)*SeriesData(x, 0,{1,0,-1/5,0,1/110}, 1, 11, 1)", //
        "x^2-11/30*x^4+67/1320*x^6-7/2200*x^8+x^10/13200+O(x)^12");
    check(
        "SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1)-SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1)", //
        "O(x)^11");
    check(
        "SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1)+SeriesData(x, 0,{1,0,-1/6,0,1/120}, 1, 11, 1)", //
        "2*x-x^3/3+x^5/60+O(x)^11");
    // if (ToggleFeature.SERIES_DENOMINATOR) {
    check("SeriesData(x, 0,{1,0,-1/6,0,1/120,0,-1/5040,0,1/362880}, 1, 11, 2)*7",
        "7*Sqrt(x)-7/6*x^(3/2)+7/120*x^(5/2)-x^(7/2)/720+x^(9/2)/51840+O(x)^(11/2)");
    check("SeriesData(x, 0,{1,0,-1/6,0,1/120,0,-1/5040,0,1/362880}, 1, 11, 2)+4", //
        "4+Sqrt(x)-x^(3/2)/6+x^(5/2)/120-x^(7/2)/5040+x^(9/2)/362880+O(x)^(11/2)");
    check("SeriesData(x, 0,{1,0,-1/6,0,1/120,0,-1/5040,0,1/362880}, 1, 11, 2)",
        "Sqrt(x)-x^(3/2)/6+x^(5/2)/120-x^(7/2)/5040+x^(9/2)/362880+O(x)^(11/2)");
    // }

    check("SeriesData(100, 0, Table(i^2, {i, 10}), 0, 10, 1)", //
        "Indeterminate");
    check("SeriesData(x, 0, Table(i^2, {i, 10}), 0, 10, 1)", //
        "1+4*x+9*x^2+16*x^3+25*x^4+36*x^5+49*x^6+64*x^7+81*x^8+100*x^9+O(x)^10");
    check("D(SeriesData(x, 0, Table(i^2, {i, 10}), 0, 10, 1), x)", //
        "4+18*x+48*x^2+100*x^3+180*x^4+294*x^5+448*x^6+648*x^7+900*x^8+O(x)^9");
    check("Integrate(SeriesData(x, 0, Table(i^2, {i, 10}), 0, 10, 1), x)", //
        "x+2*x^2+3*x^3+4*x^4+5*x^5+6*x^6+7*x^7+8*x^8+9*x^9+10*x^10+O(x)^11");

    check("D(SeriesData(x, 0,{ -1}, 4, 1),x)// InputForm", //
        "SeriesData(x,0,{},0,0,1)");
    check("D(SeriesData(x, 0,{1,2}, -1, 4, 1),x)// InputForm", //
        "SeriesData(x,0,{-1},-2,3,1)");
  }

  @Test
  public void testDSeriesData() {
    check("D(SeriesData(x, 0, Table(i^2, {i, 10}), 0, 10, 1), x)", //
        "4+18*x+48*x^2+100*x^3+180*x^4+294*x^5+448*x^6+648*x^7+900*x^8+O(x)^9");
    check("D(Series(Log(x),{x,a,5}), x)", //
        "1/a-(-a+x)/a^2+(-a+x)^2/a^3-(-a+x)^3/a^4+(-a+x)^4/a^5+O(-a+x)^5");
  }

  @Test
  public void testIntegrateSeriesData() {
    check("Integrate(SeriesData(x, 0, Table(i^2, {i, 10}), 0, 10, 1), x)", //
        "x+2*x^2+3*x^3+4*x^4+5*x^5+6*x^6+7*x^7+8*x^8+9*x^9+10*x^10+O(x)^11");
    check("Integrate(Series(Log(x),{x,a,5}), x)", //
        "Log(a)*(-a+x)+(-a+x)^2/(2*a)-(-a+x)^3/(6*a^2)+(-a+x)^4/(12*a^3)-(-a+x)^5/(20*a^4)+(-a+x)^\n"
            + "6/(30*a^5)+O(-a+x)^7");
  }

  @Test
  public void testSeriesCoefficientTruncatedProduct() {
    // the denominator has 2^40 terms, only the ones up to the order are computed
    check("SeriesCoefficient(Product(1/(1-x^j), {j, 1, 40}), {x, 0, 40})", //
        "37338");
    check("SeriesCoefficient(x^3*(1+x)^2/Product(1-x^(2*j), {j, 1, 35}), {x, 0, 13})", //
        "12");
    check("SeriesCoefficient(1/(x^2*Product(1-2*x^j, {j, 1, 30})), {x, 0, 4})", //
        "166");
    // no single quotient: the series of the sums, products and powers are truncated
    check("SeriesCoefficient(Product(1+x^(3*j)/(1-x^j), {j, 1, 10}), {x, 0, 25})", //
        "41");
    check("SeriesCoefficient(x/(1-x)+1/(2-x)^2, {x, 0, 5})", //
        "67/64");
    check("SeriesCoefficient((1+x^2/(1+x))^3, {x, 0, 6})", //
        "13");
    check("SeriesCoefficient((1+1/x)*(1+x), {x, 0, 1})", //
        "1");
  }

  @Test
  public void testSeriesSubstitution() {
    // a series in which the variable is replaced by a series: the composition
    check("(1-x+3*x^2+O(x)^3) /. x -> (y+2*y^2+O(y)^5)", //
        "1-y+y^2+O(y)^3");
    check("(x+2*x^2+O(x)^4) /. x -> (y^2-y^3+O(y)^5)", //
        "y^2-y^3+2*y^4+O(y)^5");
    check("(1/x+x+O(x)^2) /. x -> (2*y+y^2+O(y)^4)", //
        "1/(2*y)-1/4+17/8*y+O(y)^2");
    check("s=InverseSeries(x-2*x^2+O(x)^6); s /. x -> (s /. x -> x)", //
        "x+4*x^2+24*x^3+168*x^4+1280*x^5+O(x)^6");
    check("SeriesData(y+y^3+O(y)^5, 0, {2, 0, 1}, 1, 4, 1)", //
        "2*y+3*y^3+O(y)^4");
    // the constant term 1 isn't the expansion point 0
    check("(1+x+O(x)^3) /. x -> (1+y+O(y)^3) // InputForm", //
        "SeriesData(1+y+O(y)^3,0,{1,1},0,3,1)");
    check("(1+2*x+O(x)^3) /. x -> 3*y // InputForm", //
        "SeriesData(3*y,0,{1,2},0,3,1)");
  }

  @Test
  public void testSeriesCoefficient() {
    // the constant term of a polynomial at a point other than 0
    check("{SeriesCoefficient(2+x,{x,1,0}), SeriesCoefficient(5+x^2,{x,1,0}), "
        + "SeriesCoefficient(2+Sin(-x),{x,-1/3,0}), SeriesCoefficient(x+1/x,{x,2,3})}", //
        "{3,6,2+Sin(1/3),-1/16}");
    // a polynomial: every coefficient of (x-a)^k on its own
    check("SeriesCoefficient(3+x^2,{x,a,n})", //
        "Piecewise({{1,n==2},{2*a,n==1},{3+a^2,n==0}},0)");
    check("SeriesCoefficient(x^3+x,{x,2,n})", //
        "Piecewise({{1,n==3},{6,n==2},{13,n==1},{10,n==0}},0)");
    check("SeriesCoefficient(x^2+Sqrt(x),{x,1,n})", //
        "Piecewise({{Binomial(1/2,n)+Binomial(2,n),n>0},{2,n==0}},0)");
    check("SeriesCoefficient(x+1/x^2,{x,a,n})", //
        "Piecewise({{(((-1)^n*(1+n))/a^2+a*Binomial(1,n))/a^n,n>=0}},0)");
    check("SeriesCoefficient(Sqrt(2+x)*Sin(x),{x,1/3,1})", //
        "1/6*(2*Sqrt(21)*Cos(1/3)+3*Sqrt(3/7)*Sin(1/3))");
    // powers with exponents beyond the int range, truncated at the requested degree
    check("SeriesCoefficient((1 + t)^(10^12)*(1 - t^3)^(10^9), {t, 0, 4})", //
        "41666666666416666666667123999999999750000000000");
    check("SeriesCoefficient(1/((1 - t)^(10^12)*(1 + t^2)^(10^9)), {t, 0, 3})", //
        "166666666667165666666667000000000000");
    // the products and powers of a polynomial are truncated at the requested degree
    check("SeriesCoefficient(Product((1 - x^j)^(25*j), {j, 1, 25}), {x, 0, 9})", //
        "-13225");
    check("SeriesCoefficient((1 + a*x)^4*(3 + x^2)^30, {x, 0, 2})", //
        "2058911320946490+1235346792567894*a^2");
    // a factor free of x isn't multiplied out
    check("SeriesCoefficient((c + d)^3*x^2*(1 + x)^7, {x, 0, 3})", //
        "7*(c+d)^3");
    check("SeriesCoefficient(SeriesData(x, c, Table(i^2, {i, 10}), 7, 17, 3), 14/3)", //
        "64");
    check("SeriesCoefficient(SeriesData(x, c, Table(i^2, {i, 10}), 7, 17, 3), 6/3)", //
        "0");
    check("SeriesCoefficient(SeriesData(x, c, Table(i^2, {i, 10}), 7, 17, 3), 17/3)", //
        "Indeterminate");
    check("SeriesCoefficient(EllipticK(x),{x,2,3}) // Simplify", //
        "1/64*(-9*EllipticE(2)-5*EllipticK(2))");

    if (Config.EXPENSIVE_JUNIT_TESTS) {
      check(
          "SeriesCoefficient((-1/2-x+x^2-2*x^3-5/2*x^5)/(-1/2-x/2+5/2*x^2-5/2*x^3+x^5+x^6),{x,0,11})", //
          "12");
    }

    check("SeriesCoefficient(Cot(x),{x,0,3})", //
        "-1/45");

    check("SeriesCoefficient((-x-2*x^2)/(-1+x^3),{x,0,4})", //
        "1");
    check("SeriesCoefficient(f(x),{x,a,2})", //
        "f''(a)/2");
    check("SeriesCoefficient(f(x),{x,2,4})", //
        "Derivative(4)[f][2]/24");
    check("SeriesCoefficient(x^x,{x,2,4})", //
        "1/6*(4+9*Log(2)+9*Log(2)^2+4*Log(2)^3+Log(2)^4)");

    check("SeriesCoefficient(ArcTan(x),{x,n,12})", //
        "-I*1/24*(-1/(I-n)^12+1/(I+n)^12)");
    // "(3*n-55*n^3+198*n^5-198*n^7+55*n^9-3*n^11)/(3*(1+12*n^2+66*n^4+220*n^6+495*n^8+\n" //
    // + "792*n^10+924*n^12+792*n^14+495*n^16+220*n^18+66*n^20+12*n^22+n^24))");

    check("SeriesCoefficient(Fibonacci(z), {z, 0, n})", //
        "Piecewise({{(-(-I*Pi-ArcCsch(2))^n-(I*Pi-ArcCsch(2))^n+2*ArcCsch(2)^n)/(2*Sqrt(5)*n!),n>=\n" //
            + "1}},0)");

    check("SeriesCoefficient(1/x,{x,0,n})", //
        "Piecewise({{1,n==-1}},0)");
    check("SeriesCoefficient(f(x),{x,a,7/3})", //
        "0");
    check("SeriesCoefficient(f(x),{x,0,4})", //
        "Derivative(4)[f][0]/24");
    check("SeriesCoefficient(b^(a+c*x), {x, 0, n})", //
        "Piecewise({{(b^a*(c*Log(b))^n)/n!,n>=0}},0)");
    check("SeriesCoefficient(E^x, {x, 0, n})", //
        "Piecewise({{1/n!,n>=0}},0)");
    check("SeriesCoefficient(E^(-x), {x, 0, n})", //
        "Piecewise({{(-1)^n/n!,n>=0}},0)");

    check("SeriesCoefficient(Series(Exp(Sin(x)), {x, 0, 10}), 8)", //
        "31/5760");
    check("SeriesCoefficient(Series(Exp(Sin(x)), {x, 0, 10}), 10)", //
        "-2951/3628800");
    check("SeriesCoefficient(Series(Exp(Sin(x)), {x, 0, 10}), 11)", //
        "Indeterminate");
    check("SeriesCoefficient(a^x, {x, 0, n})", //
        "Piecewise({{Log(a)^n/n!,n>=0}},0)");

    check("SeriesCoefficient(x^x,{x,0,4})", //
        "Log(x)^4/24");

    // "1/2*k^2*Cos(1/2*(-2+k)*Pi)");
    check("SeriesCoefficient(d+4*x^e+7*x^f,{x, a, n})", //
        "Piecewise({{(4*a^e*Binomial(e,n)+7*a^f*Binomial(f,n))/a^n,n>0},{4*a^e+7*a^f+d,n==\n"
            + "0}},0)");

    check("SeriesCoefficient(d+4*x^e+7*x^f+Sin(x),{x, a, 10})", //
        "(4*a^e*Binomial(e,10)+7*a^f*Binomial(f,10))/a^10-Sin(a)/3628800");
    check("SeriesCoefficient(x^42,{x, a, n})", //
        "Piecewise({{a^(42-n)*Binomial(42,n),0<=n<=42}},0)");

    check("SeriesCoefficient(f(x),{x, a, n})", //
        "SeriesCoefficient(f(x),{x,a,n})");
    check("SeriesCoefficient(b^x,{x, a, n})", //
        "Piecewise({{(b^a*Log(b)^n)/n!,n>=0}},0)");

    check("SeriesCoefficient(Sin(b),{x,a,2})", //
        "0");
    check("SeriesCoefficient(f(42),{x,a,n})", //
        "Piecewise({{f(42),n==0}},0)");
    check("SeriesCoefficient(f(x),{x,a,2})", //
        "f''(a)/2");

    check("SeriesCoefficient(Cos(x),{x,0,n})", //
        "Piecewise({{(I^n*(1+(-1)^n))/(2*n!),n>=0}},0)");
    check("SeriesCoefficient(Cos(x),{x,Pi/2,n})", //
        "Piecewise({{(-I*1/2*I^n*(-1+(-1)^n))/n!,n>=0}},0)");
    check("SeriesCoefficient(Cos(x),{x,f+g,n})", //
        "Piecewise({{Cos(f+g+1/2*n*Pi)/n!,n>=0}},0)");

    check("SeriesCoefficient(Sin(x),{x,0,n})", //
        "Piecewise({{(I*1/2*I^n*(-1+(-1)^n))/n!,n>=0}},0)");
    check("SeriesCoefficient(Sin(x),{x,Pi/2,n})", //
        "Piecewise({{(I^n*(1+(-1)^n))/(2*n!),n>=0}},0)");
    check("SeriesCoefficient(Sin(x),{x,f+g,n})", //
        "Piecewise({{Sin(f+g+1/2*n*Pi)/n!,n>=0}},0)");

    check("SeriesCoefficient(Tan(x),{x,0,n})", //
        "Piecewise({{(I^(1+n)*2^n*(-1+(-1)^n)*(-1+2^(1+n))*BernoulliB(1+n))/(1+n)!,n>=1}},\n"
            + "0)");
    check("SeriesCoefficient(Tan(x),{x,0,3})", //
        "1/3");
    check("SeriesCoefficient(Tan(x),{x,Pi/2,n})", //
        "Piecewise({{-1,n==-1},{(I^(1+n)*2^n*(-1+(-1)^n)*BernoulliB(1+n))/(1+n)!,n>=0}},0)");

    check("SeriesCoefficient(Cot(x),{x,0,n})", //
        "Piecewise({{1,n==-1},{(-I*(I*2)^n*(-1+(-1)^n)*BernoulliB(1+n))/(1+n)!,n>=0}},0)");

    check("SeriesCoefficient(Cot(x),{x,Pi/2,n})", //
        "Piecewise({{(-I*(I*2)^n*(-1+(-1)^n)*(-1+2^(1+n))*BernoulliB(1+n))/(1+n)!,n>=1}},\n"
            + "0)");
    check("SeriesCoefficient(Cot(x),{x,Pi/2,3})", //
        "-1/3");
    check("SeriesCoefficient(d+4*x^e+7*x^f,{x, a,3})", //
        "(2/3*a^e*(-2+e)*(-1+e)*e+7/6*a^f*(-2+f)*(-1+f)*f)/a^3");
    check("SeriesCoefficient(d+4*x^e+7*x^f,{x, a, n})", //
        "Piecewise({{(4*a^e*Binomial(e,n)+7*a^f*Binomial(f,n))/a^n,n>0},{4*a^e+7*a^f+d,n==\n"
            + "0}},0)");
  }

  @Test
  public void testSeriesCoefficientBinomial() {
    // Finite binomial powers (a+b*x)^p with a symbolic index n now return a closed Binomial
    // Piecewise instead of an opaque DifferenceRoot .
    check("SeriesCoefficient((1+x)^5, {x, 0, n})", //
        "Piecewise({{Binomial(5,n),0<=n<=5}},0)");
    check("SeriesCoefficient((1+2*x)^3, {x, 0, n})", //
        "Piecewise({{2^n*Binomial(3,n),0<=n<=3}},0)");
    check("SeriesCoefficient((x+2)^3, {x, 0, n})", //
        "Piecewise({{2^(3-n)*Binomial(3,n),0<=n<=3}},0)");

    // Fractional exponent: infinite series bounded by n>=0 (previously returned unevaluated).
    check("SeriesCoefficient(Sqrt(1+x), {x, 0, n})", //
        "Piecewise({{Binomial(1/2,n),n>=0}},0)");

    // Symbolic exponent p (not known to be a non-negative integer) => n>=0.
    check("SeriesCoefficient((1+x)^p, {x, 0, n})", //
        "Piecewise({{Binomial(p,n),n>=0}},0)");
    // Symbolic constant term in the base.
    check("SeriesCoefficient((c+x)^3, {x, 0, n})", //
        "Piecewise({{c^(3-n)*Binomial(3,n),0<=n<=3}},0)");

    // A concrete index still returns the plain numeric coefficient (no Piecewise).
    check("SeriesCoefficient((1+x)^5, {x, 0, 3})", //
        "10");
    check("SeriesCoefficient((1+x)^5, {x, 0, 7})", //
        "0");

    // Negative-integer exponents stay on the rational-function path (cleaner (-1)^n form).
    check("SeriesCoefficient((1+x)^(-1), {x, 0, n})", //
        "Piecewise({{(-1)^n,n>=0}},0)");
  }

  @Test
  public void testSeriesCoefficientDLMF() {
    check("SeriesCoefficient(BesselK(4,x), {x, 0, 3})", //
        "0");
    check("SeriesCoefficient(BesselK(4,x), {x, 0, 4})", //
        "1/768*(25/12-2*EulerGamma+2*Log(2)-2*Log(x))");

    check("SeriesCoefficient(BesselJ(42,x), {x, Infinity, n})", //
        "Piecewise({{-1/((I*1/2)^n*(1/2*(-42-n))!*Gamma(1/2*(44-n))),Mod(-42-n,2)==0&&n<=-\n"
            + "42}},0)");
  }

  @Test
  public void testSeriesCoefficientArcCoth() {

    // Should return the complex constant term: (I*Pi)/2
    check("SeriesCoefficient(ArcCoth(x),{x,0,0})", //
        "I*1/2*Pi");
    check("SeriesCoefficient(ArcCoth(x),{x,0,3})", //
        "1/3");
    check("SeriesCoefficient(ArcCoth(x),{x,0,4})", //
        "0");
    check("SeriesCoefficient(ArcCoth(x),{x,0,5})", //
        "1/5");
    check("SeriesCoefficient(ArcCoth(x),{x,0,6})", //
        "0");
  }

  @Test
  public void testSeriesCoefficientChebyshevU() {

    // ChebyshevU(1, x) is mathematically `2x`. The x^1 coefficient must be 2.
    check("SeriesCoefficient(ChebyshevU(1, x), {x, 0, 1})", //
        "2");

    check("SeriesCoefficient(ChebyshevU(k, x), {x, xp, ord})", //
        "Piecewise({{DifferenceRoot[Function({y,n},{-(k-n)*(2+k+n)*y(n)+(1+n)*(3+2*n)*xp*y(1+n)+(1+n)*(2+n)*(-1+xp)*(\n" //
            + "1+xp)*y(2+n)==0,y(0)==ChebyshevU(k,xp),y(1)==(-(1+k)*ChebyshevU(-1+k,xp)+k*xp*ChebyshevU(k,xp))/(-\n" //
            + "1+xp^2)})][ord],ord>=\n" //
            + "0}},0)");
    check("SeriesCoefficient(ChebyshevU(k, x), {x, 0, 1})", //
        "(1+k)*Cos(1/2*(-1+k)*Pi)");

    // // ChebyshevU(2, x) is mathematically `4x^2 - 1`. The x^0 coefficient must be -1.
    check("SeriesCoefficient(ChebyshevU(2, x), {x,0,0})", //
        "-1");
    check("SeriesCoefficient(-4*x+8*x^3, {x,0,1})", //
        "-4");
    check("SeriesCoefficient(ChebyshevU(3, x), {x,0,1})", //
        "-4");
  }

  @Test
  public void testSeriesCoefficientChebyshevT() {
    check("SeriesCoefficient(ChebyshevT(k, x), {x, 0, 2})", //
        "-1/2*k^2*Cos(1/2*k*Pi)");
    check("SeriesCoefficient(ChebyshevT(k, x), {x, xp, ord})", //
        "Piecewise({{DifferenceRoot[Function({y,n},{(-k^2+n^2)*y(n)+(1+n)*(1+2*n)*xp*y(1+n)+(1+n)*(2+n)*(-1+xp)*(1+xp)*y(\n" //
            + "2+n)==0,y(0)==ChebyshevT(k,xp),y(1)==k*ChebyshevT(-1+k,xp)})][ord],ord>=\n" //
            + "0}},0)");
    check("SeriesCoefficient(ChebyshevT(2, x), {x,0,0})", //
        "-1");
    check("SeriesCoefficient(-3*x+4*x^3, {x,0,1})", //
        "-3");
    check("SeriesCoefficient(ChebyshevT(3, x), {x,0,1})", //
        "-3");
  }

  @Test
  public void testPoleSeriesCoefficients() {
    // Rule: Sec(x) simple pole at Pi/2 (Sec(Pi/2+t) = -Csc(t))
    check("Series(Sec(x), {x, Pi/2, 5}) // InputForm", //
        "SeriesData(x,Pi/2,{-1,0,-1/6,0,-7/360,0,-31/15120},-1,6,1)");

    // Shift rule: Cot(x) at Pi (same coefficients as Cot at 0)
    check("Series(Cot(x), {x, Pi, 5}) // InputForm", //
        "SeriesData(x,Pi,{1,0,-1/3,0,-1/45,0,-2/945},-1,6,1)");

    // Shift rule: Csc(x) at Pi (= -Csc at 0)
    check("Series(Csc(x), {x, Pi, 5}) // InputForm", //
        "SeriesData(x,Pi,{-1,0,-1/6,0,-7/360,0,-31/15120},-1,6,1)");
  }


  @Test
  public void testDivisionByZero() {
    // message: General: -1 is not a valid variable.
    check("Series(1/0,{-1,-2,3})", //
        "Series(ComplexInfinity,{-1,-2,3})");
  }

  @Test
  public void testExpSeries() {
    check("SeriesCoefficient(Exp(x), {x, a, n})", //
        "Piecewise({{E^a/n!,n>=0}},0)");
    check("Series(Exp(1/x), {x, 0, 2}) // InputForm", //
        "E^SeriesData(x,0,{1},-1,3,1)");

    check("Series(Exp(1/x), {x, Infinity, 3}) // InputForm", //
        "SeriesData(x,Infinity,{1,1,1/2,1/6},0,4,1)");
    check("Series(Exp(1/x), {x, -Infinity, 3}) // InputForm", //
        "SeriesData(x,-Infinity,{1,1,1/2,1/6},0,4,1)");
  }

  @Test
  public void testLogSeries() {
    check("SeriesCoefficient(Log(x), {x, a, n})", //
        "Piecewise({{(-1)^(1+n)/(a^n*n),n>=1},{Log(a),n==0}},0)");
    check("SeriesCoefficient(Log(b+c*x), {x, a, n})", //
        "Piecewise({{-(-c/(b+a*c))^n/n,n>0},{Log(b+a*c),n==0}},0)");
    check("Series(Log(x), {x, 0, 3})", //
        "Log(x)+O(x)^4");
    check("Series(Exp(2*x)*Log(x), {x, 0, 2})", //
        "Log(x)+2*Log(x)*x+2*Log(x)*x^2+O(x)^3");
    check("Series(Log(x), {x, 0, 3})", //
        "Log(x)+O(x)^4");
  }

  @Test
  public void testSinSeries() {
    check("Series(Sin(x)/x^2, {x, 0, 3})", //
        "1/x-x/6+x^3/120+O(x)^4");
  }

  @Test
  public void testGammaSinSeries() {
    check("Series(Gamma(Sin(z) - z)^3, {z,0,1}) // InputForm", //
        "SeriesData(z,0,{-216,0,-162/5,-108*EulerGamma,-432/175,-54/5*EulerGamma,-177/\n" //
            + "1400-27*EulerGamma^2-3/2*Pi^2,-387/700*EulerGamma,-10449/2156000-27/20*EulerGamma^\n" //
            + "2-3/40*Pi^2,-19/1000*EulerGamma-9/2*EulerGamma^3-3/4*EulerGamma*Pi^2+PolyGamma(2,\n" //
            + "1)/2,-409469/2802800000-99/2800*EulerGamma^2-11/5600*Pi^2},-9,2,1)");

    check("Series(Gamma(Sin(x) - x)^3, x -> 0) // InputForm", //
        "SeriesData(x,0,{-216},-9,-7,1)");

  }

  @Test
  public void testGammaPowerAnomaly() {
    // Check the innermost argument to ensure the base polynomial is correct
    check("Series(Sin(z) - z, {z, 0, 5}) // InputForm", //
        "SeriesData(z,0,{-1/6,0,1/120},3,6,1)");

    // Check the raw inversion of the inner argument
    check("Series(1 / (Sin(z) - z), {z, 0, 1})// InputForm", //
        "SeriesData(z,0,{-6,0,-3/10,0,-11/1400},-3,2,1)");

    // Check the cubed inversion
    check("Series(1 / (Sin(z) - z)^3, {z, 0, -5})// InputForm", //
        "SeriesData(z,0,{-216,0,-162/5,0,-432/175},-9,-4,1)");

    // different from WMA
    check("Series(Gamma(Sin(z) - z), {z, 0, 0})// InputForm", //
        "SeriesData(z,0,{-6,0,-3/10,-EulerGamma},-3,1,1)");

    // Check the manual rewrite rule that our code applies internally
    check("Series(Gamma(Sin(z) - z + 1) / (Sin(z) - z), {z, 0, 0})// InputForm", //
        "SeriesData(z,0,{-6,0,-3/10,-EulerGamma},-3,1,1)");
  }

  @Test
  public void testLeadingTermRule() {
    check("Series(Exp(u),{u,Infinity,4})// InputForm", //
        "E^SeriesData(u,Infinity,{1},-1,5,1)");
    check("Series(-u, u -> Infinity) // InputForm", //
        "SeriesData(u,Infinity,{-1},-1,2,1)");
    check("Series(u, u -> Infinity) // InputForm", //
        "SeriesData(u,Infinity,{1},-1,2,1)");
    check("Series(Exp(u), u -> Infinity) // InputForm", //
        "E^SeriesData(u,Infinity,{1},-1,2,1)");
    check("Series(Sin(x), x -> 0) // InputForm", //
        "SeriesData(x,0,{1},1,2,1)");
    check("Series(Cos(x) - 1, x -> 0) // InputForm", //
        "SeriesData(x,0,{-1/2},2,3,1)");
    check("Series(Exp(x) - 1 + x^2, x -> 0) // InputForm", //
        "SeriesData(x,0,{1},1,2,1)");
  }

  // @Test
  // public void testLeadingTermRuleSlowTest() {
  // check("Series(Gamma(Sin(x) - x)^3, x -> 0) // InputForm", //
  // "SeriesData(x,0,{-216},-9,-7,1)");
  // }

  @Test
  public void testSeriesInfinity() {
    check("Series(ArcTan(x), {x, Infinity, 5}) // InputForm", //
        "SeriesData(x,Infinity,{Pi/2,-1,0,1/3,0,-1/5},0,6,1)");
    check("Series(ArcTan(x), {x, -Infinity, 5})", //
        "-Pi/2-1/x+1/(3*x^3)-1/(5*x^5)+O(1/x)^6");

    check("SeriesData(x,Infinity,{1,0,-1/6,0,1/120},1,6,1)", //
        "1/x-1/(6*x^3)+1/(120*x^5)+O(1/x)^6");
    check("Series(Sin(1/x), {x, -Infinity, 5})", //
        "1/x-1/(6*x^3)+1/(120*x^5)+O(1/x)^6");

    check("Series(Exp(1/x), {x, Infinity, 5})", //
        "1+1/x+1/(2*x^2)+1/(6*x^3)+1/(24*x^4)+1/(120*x^5)+O(1/x)^6");

    check("Series((x^2+1)/(x-1), {x, Infinity, 3})", //
        "x+1+2/x+2/x^2+2/x^3+O(1/x)^4");

    check("Series(x * Sin(1/x), {x, Infinity, 4})", //
        "1-1/(6*x^2)+1/(120*x^4)+O(1/x)^5");
  }


  @Test
  public void testPadeApproximant() {
    // a zero of high order at x0 is found beyond the first search window
    check("PadeApproximant(x^17,{x,0,{1,1}})", //
        "PadeApproximant(x^17,{x,0,{1,1}})");
    check("PadeApproximant(Sin(x)^25,{x,0,{2,2}})", //
        "PadeApproximant(Sin(x)^25,{x,0,{2,2}})");
    // degenerate orders: the cancelled quotient of a null space solution
    check("PadeApproximant(Cos(x),{x,0,{1,1}})", //
        "1");
    check("PadeApproximant(0,{x,0,{1,1}})", //
        "0");
    // a zero of an order greater than the numerator degree: message degnum
    check("PadeApproximant(4*x^3,{x,0,{0,0}})", //
        "PadeApproximant(4*x^3,{x,0,{0,0}})");
    check("PadeApproximant(5*x^3,{x,0,{1,2}})", //
        "PadeApproximant(5*x^3,{x,0,{1,2}})");
    check("PadeApproximant(ArcTan(x)*Cos(x),{x,0,{0,2}})", //
        "PadeApproximant(ArcTan(x)*Cos(x),{x,0,{0,2}})");
    check("PadeApproximant(Sin(x),{x,0,{1,2}})", //
        "x/(1+x^2/6)");
    check("PadeApproximant(Sin(Cos(x)),{x,0,{1,2}})", //
        "Sin(1)/(1+1/2*x^2*Cot(1))");
    // a symbolic function with a pole of order 1 at the expansion point: the {2,2} approximant of
    // f(x)/x is the {2,1} approximant of f(x), divided by x
    check("PadeApproximant(f(x)/x, {x, 0, 2})", //
        "(f(0)+(x*(3*f'(0)*f''(0)-f(0)*Derivative(3)[f][0]))/(3*f''(0))+(x^2*(3*f''(0)^2-\n" //
            + "2*f'(0)*Derivative(3)[f][0]))/(6*f''(0)))/(x*(1+(-x*Derivative(3)[f][0])/(3*f''(\n" //
            + "0))))");
    // a single order `n` is the diagonal approximant {n,n}
    check("PadeApproximant(f(x)/x, {x, 0, {2, 2}})", //
        "(f(0)+(x*(3*f'(0)*f''(0)-f(0)*Derivative(3)[f][0]))/(3*f''(0))+(x^2*(3*f''(0)^2-\n" //
            + "2*f'(0)*Derivative(3)[f][0]))/(6*f''(0)))/(x*(1+(-x*Derivative(3)[f][0])/(3*f''(\n" //
            + "0))))");
    check("PadeApproximant(f(x), {x, 0, {2, 1}})", //
        "(f(0)+(x*(3*f'(0)*f''(0)-f(0)*Derivative(3)[f][0]))/(3*f''(0))+(x^2*(3*f''(0)^2-\n" //
            + "2*f'(0)*Derivative(3)[f][0]))/(6*f''(0)))/(1+(-x*Derivative(3)[f][0])/(3*f''(0)))");

    check("PadeApproximant(Exp(x)/x, {x, 0, {2, 3}})", //
        "(1+x/2+x^2/12)/(x*(1-x/2+x^2/12))");
    check("PadeApproximant(Exp(x), {x, 0, {2, 3}})", //
        "(1+2/5*x+x^2/20)/(1-3/5*x+3/20*x^2-x^3/60)");
    check("PadeApproximant(Sin(x), {x, 0, {3,1}})", //
        "x-x^3/6");
    // rank-deficient Padé system
    check("PadeApproximant(1/(1-x), {x, 0, {2, 2}})", //
        "1/(1-x)");

    // message PadeApproximant: lbcf not invertible {{-1,-2,3}}
    check("PadeApproximant({{-1,-2,3}},{0,0,{0,0}})", //
        "PadeApproximant({{-1,-2,3}},{0,0,{0,0}})");

    // TODO https://github.com/kredel/java-algebra-system/issues/29
    check("PadeApproximant(((x^3 + 72*x^2 + 600*x + 720)/(12*x^2 + 240*x+720)),{x,0,{3,1}})", //
        "(1+23/30*x+x^2/20-x^3/720)/(1+4/15*x)");
    check("PadeApproximant( x^3 + 72*x^2 + 600*x + 720 , {x, 0, {3,1}})", //
        "720+600*x+72*x^2+x^3");
    check("PadeApproximant(x, {x, 0, {3,1}})", //
        "x");
    check("PadeApproximant(x^3, {x, 0, {3,1}})", //
        "x^3");
    check("PadeApproximant(x*y^2, {x, 0, {3,1}})", //
        "x*y^2");

  }

  @Test
  public void testPolyGammaSeries() {
    check("Series(PolyGamma[x], {x, 1, 4})", //
        "-EulerGamma+1/6*Pi^2*(-1+x)+1/2*PolyGamma(2,1)*(1-x)^2+1/90*Pi^4*(-1+x)^3+1/24*PolyGamma(\n"
            + "4,1)*(1-x)^4+O(-1+x)^5");
  }

  @Test
  public void testPowerSeries() {
    check("Series((a + x)^n, {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{a^n,n/a^(1-n),((-1+n)*n)/(2*a^(2-n))},0,3,1)");
    // "a^n+(n*x)/a^(1-n)+((-1+n)*n*x^2)/(2*a^(2-n))+O(x)^3");
    check("Series((a(x) + x)^n, {x, 0, 2})", //
        "a(0)^n+(n*(1+a'(0))*x)/a(0)^(1-n)+1/2*(((-1+n)*n*(1+a'(0))^2)/a(0)^(2-n)+(n*a''(\n"
            + "0))/a(0)^(1-n))*x^2+O(x)^3");
    check("Series(x^x, {x, 0, 4})", //
        "1+Log(x)*x+1/2*Log(x)^2*x^2+1/6*Log(x)^3*x^3+1/24*Log(x)^4*x^4+O(x)^5");
  }

  @Test
  public void testPowerConstantSeries() {
    check("3^Series(x, {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1,Log(3),Log(3)^2/2,Log(3)^3/6},0,4,1)");
    check("f(x)^Series(x, {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1,Log(f(0)),Log(f(0))^2/2+f'(0)/f(0),Log(f(0))^3/6+(Log(f(0))*f'(\n"
            + "0))/f(0)-f'(0)^2/(2*f(0)^2)+f''(0)/(2*f(0))},0,4,1)");
  }

  @Test
  public void testSeriesIntegrate() {
    check("Integrate(SeriesData(x, 0,{-1}, 4, 1),x)// InputForm", //
        "SeriesData(x,0,{},2,2,1)");
    check("Integrate(SeriesData(x,0,{1,2},-1,4,1),x)// InputForm", //
        "SeriesData(x,0,{Log(x),2},0,5,1)");
    check("Integrate(Series(Exp(x), {x, 0, 8}), x) // InputForm", //
        "SeriesData(x,0,{1,1/2,1/6,1/24,1/120,1/720,1/5040,1/40320,1/362880},1,10,1)");
    check("D(Integrate(Series(Exp(x), {x, 0, 8}), x),x) // InputForm", //
        "SeriesData(x,0,{1,1,1/2,1/6,1/24,1/120,1/720,1/5040,1/40320},0,9,1)");
    check("Integrate(Series(Exp(a*x), {x, 0, 3}), a) // InputForm", //
        "SeriesData(x,0,{a,a^2/2,a^3/6,a^4/24},0,4,1)");
    check("Integrate(Series(1/x^2 + 1, {x, 0, 3}), x) // InputForm", //
        "SeriesData(x,0,{-1,0,1},-1,5,1)");
    check("Integrate(Series(1/x+1, {x, 0, 3}), x) // InputForm", //
        "SeriesData(x,0,{Log(x),1},0,5,1)");

  }

  @Test
  public void testLaurentSeries() {
    // Test basic Laurent series generation with negative exponents

    check("Series(1/x + x, {x, 0, 2})", //
        "1/x+x+O(x)^3");

    check("Series(Cos(x)/x^2, {x, 0, 3})", //
        "1/x^2-1/2+x^2/24+O(x)^4");
  }

  @Test
  public void testPuiseuxSeriesFractionalPower() {
    // Test Puiseux series with explicit fractional powers causing denominator > 1

    // Series(Sqrt(x), (x, 0, 2))
    check("Series(Sqrt(x), {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1},1,5,2)");

    // Series(1/Sqrt(x), (x, 0, 2)) -> Laurent and Puiseux combined
    check("Series(1/Sqrt(x), {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1},-1,5,2)");

    // Series(x^(3/2) + x^(5/2), (x, 0, 3))
    check("Series(x^(3/2) + x^(5/2), {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1,0,1},3,7,2)");
  }

  @Test
  public void testPuiseuxTruncationOrder() {
    // The O(...) term sits on the first exponent beyond the requested order which can actually
    // occur, i.e. on the lattice `leadingExponent + Integers`. A single power x^(p/q) therefore
    // truncates at n + p/q, not at n + 1/q.
    check("Series(x^(2/3), {x, 0, 1}) // InputForm", //
        "SeriesData(x,0,{1},2,5,3)");
    check("Series(x^(3/4), {x, 0, 1}) // InputForm", //
        "SeriesData(x,0,{1},3,7,4)");
    check("Series(x^(5/6), {x, 0, 1}) // InputForm", //
        "SeriesData(x,0,{1},5,11,6)");

    // A sum unions the lattices of its summands, so the truncation is the smallest of their
    // next-possible exponents: Min(1+1/3, 1+1/2) == 4/3 == 8/6
    check("Series(x^(1/3) + x^(1/2), {x, 0, 1}) // InputForm", //
        "SeriesData(x,0,{1,1},2,8,6)");
    // Min(1+2/3, 1+1/2) == 3/2 == 9/6 - the numerator of the exponent matters, not only the
    // denominator
    check("Series(x^(2/3) + x^(1/2), {x, 0, 1}) // InputForm", //
        "SeriesData(x,0,{1,1},3,9,6)");
    check("Series(x^(1/3) + x^(1/2), {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1,1},2,14,6)");
    check("Series(x^(1/2) + x^(1/4), {x, 0, 1}) // InputForm", //
        "SeriesData(x,0,{1,1},1,5,4)");
    check("Series(Exp(x)*x^(1/3) + x^(1/2), {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1,1,0,0,0,0,1},2,14,6)");
    check("Series(Sin(x^(1/3))+Sin(x^(1/2)), {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1,1,0,0,-1/6,0,0,-1/6,1/120},2,14,6)");

    // a leading exponent of 1 or more ends on the first multiple of 1/q beyond n, not on its
    // lattice: x^(4/3)*Cos(x) to the order 2 is x^(4/3)+O(x^(7/3)), not O(x^(10/3))
    check("Series(x^(4/3)*Cos(x), {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1},4,7,3)");
    check("Series(x^(7/4)*Exp(x), {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1},7,9,4)");
    check("Series(x^(8/5)*(1+x+x^2), {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1,0,0,0,0,1},8,16,5)");
    // below 1 the lattice again
    check("Series(x^(3/5)*Exp(x), {x, 0, 1}) // InputForm", //
        "SeriesData(x,0,{1},3,8,5)");
    // in a sum each group of exponents uses the grid of its own denominator: Min(2+1/3, 2+1/4)
    check("Series(x^(5/3) + x^(7/4), {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1,1},20,27,12)");
    check("Series(x^2 + x^(8/3), {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1,0,1},6,10,3)");
    // a product x^q*g ends where the first of x^q and g ends: Min(4, 10/3+2)
    check("Series(x^2*(1 + x^(1/3)), {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1,1},6,12,3)");
    check("Series(x*(1 + x^(1/2)), {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1,1},2,6,2)");
    // x^(1/2)*Sin(x)*Cos(x) is x^(3/2)*(Sin(x)/x)*Cos(x): Min(3+1/2, 4+3/2)
    check("Series(x^(1/2)*Sin(x)*Cos(x), {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1},3,7,2)");
    // no term beyond the order is kept but the leading one: x^(7/6) ends the series
    check("Series(x^(1/3)*(1+x^(5/6)), {x, 0, 1}) // InputForm", //
        "SeriesData(x,0,{1},2,7,6)");
    // a sum ends with the first of its summands
    check("Series(x*(1+x^(2/3)) + x^5, {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1,0,1},3,12,3)");
  }

  @Test
  public void testInverseSeriesPuiseux() {
    // Test InverseSeries yielding a Puiseux series (Lagrange inversion with fractional roots)

    // InverseSeries(Series(x^2, (x, 0, 4))) -> should yield Sqrt(x)
    check("InverseSeries(Series(x^2, {x, 0, 4})) // InputForm", //
        "SeriesData(x,0,{1},1,4,2)");

    // InverseSeries(Series(x^2 - x^4, (x, 0, 4)))
    // Reversion of w = x^2 - x^4 yields x = w^(1/2) + 1/2 w^(3/2) + ...
    check("InverseSeries(Series(x^2 - x^4, {x, 0, 4})) // InputForm", //
        "SeriesData(x,0,{1,0,1/2},1,4,2)");

    // InverseSeries(Series(x^3 + x^4, (x, 0, 4)))
    // Reversion of a cubic leading term yields a denominator of 3
    check("InverseSeries(Series(x^3 + x^4, {x, 0, 4})) // InputForm", //
        "SeriesData(x,0,{1,-1/3},1,3,3)");
  }

  @Test
  public void testLogarithmicPoles() {
    // Inverse of a logarithmic singularity yielding a Laurent series starting at x^-1
    // 1 / (x - x^2/2 + x^3/3 - ...) = x^-1 + 1/2 - x/12 + x^2/24 + ...
    check("Series(1/Log(1+x), {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1,1/2,-1/12,1/24},-1,3,1)");

    // Cancellation of the pole by multiplying with x
    check("Series(x/Log(1+x), {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1,1/2,-1/12,1/24},0,4,1)");

    // Logarithmic expansion around x0 = 1, generating a pole due to the denominator
    check("Series(Log(x)/(x-1)^2, {x, 1, 2}) // InputForm", //
        "SeriesData(x,1,{1,-1/2,1/3,-1/4},-1,3,1)");
  }

  @Test
  public void testLogarithmicExpansionsAtInfinity() {
    // Logarithmic mapping x -> 1/x at Infinity
    check("Series(Log(1+1/x), {x, Infinity, 3}) // InputForm",
        "SeriesData(x,Infinity,{1,-1/2,1/3},1,4,1)");

    // Infinity limit where leading term is a constant (x^0)
    check("Series(x * Log(1+1/x), {x, Infinity, 2}) // InputForm",
        "SeriesData(x,Infinity,{1,-1/2,1/3},0,3,1)");

    // Series combining Exponentials and Logarithms at Infinity yielding poles
    check("Series(Exp(1/x) / Log(1+1/x), {x, Infinity, 2}) // InputForm",
        "SeriesData(x,Infinity,{1,3/2,11/12,3/8},-1,3,1)");
  }

  @Test
  public void testLogarithmicTrigonometricPoles() {
    // Multiplying a Laurent trigonometric pole (Cot) with a standard Taylor Log expansion
    // Cot(x) = x^-1 - x/3 ... multiplied by Log(1+x) = x - x^2/2 ...
    // Yields an exact integer bounded series starting at x^0
    check("Series(Cot(x)*Log(1+x), {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1,-1/2},0,3,1)");

    // Deeper pole interplay: Csc(x)^2 generates an x^-2 pole, neutralized heavily by Log(1+x)^2
    check("Series(Csc(x)^2 * Log(1+x)^2, {x, 0, 2}) // InputForm", //
        "SeriesData(x,0,{1,-1,5/4},0,3,1)");
  }

  @Test
  public void testLeadingTermInfinity() {
    // These three were marked as returning wrong values. They do not: at an infinite expansion
    // point index i means x^(-i), so {1} at index 4 is x^-4 and at index 1 is 1/x - the correct
    // leading terms of 1/(x^4+1) and Sin(1/x). Verified numerically: the ratio of each leading
    // term to its function at |x| = 1000 is 1.0.
    check("Series(1/(x^4+1), x -> -Infinity) // InputForm", //
        "SeriesData(x,-Infinity,{1},4,5,1)");
    check("Series(Sin(1/x), x -> Infinity) // InputForm", //
        "SeriesData(x,Infinity,{1},1,2,1)");
    check("Series(Sin(1/x), x -> -Infinity) // InputForm", //
        "SeriesData(x,-Infinity,{1},1,2,1)");
    check("Series((1 + x^2)/(1 - x), x -> Infinity) // InputForm", //
        "SeriesData(x,Infinity,{-1},-1,0,1)");

    check("Series(Cos(1/x), x -> Infinity) // InputForm", //
        "SeriesData(x,Infinity,{1},0,2,1)");
    check("Series(Exp(1/x) - 1, x -> Infinity) // InputForm", //
        "SeriesData(x,Infinity,{1},1,2,1)");

    check("Series((1 + x^2)/(1 - x), x -> -Infinity) // InputForm", //
        "SeriesData(x,-Infinity,{-1},-1,0,1)");
  }

  @Test
  public void testSeriesCoefficientHypergeometricPFQ() {
    check("SeriesCoefficient(HypergeometricPFQ({a, b}, {c}, x), {x, 0, n})", //
        "Piecewise({{(Gamma(c)*Gamma(a+n)*Gamma(b+n))/(n!*Gamma(a)*Gamma(b)*Gamma(c+n)),n>=\n" //
            + "0}},0)");

    check("SeriesCoefficient(HypergeometricPFQ({a, b}, {c}, x), {x, 0, 3})", //
        "(a*(1+a)*(2+a)*b*(1+b)*(2+b))/(6*c*(1+c)*(2+c))");

    check("SeriesCoefficient(HypergeometricPFQ({a}, {b}, x), {x, 0, n})", //
        "Piecewise({{(Gamma(b)*Gamma(a+n))/(n!*Gamma(a)*Gamma(b+n)),n>=0}},0)");

    check("SeriesCoefficient(HypergeometricPFQ({}, {c}, x), {x, 0, n})", //
        "SeriesCoefficient(x^(1/2-c/2)*BesselI(-1+c,2*Sqrt(x))*Gamma(c),{x,0,n})");
  }

  @Test
  public void testResidue001() {
    // Partial fraction - fastpath)
    check("Residue(1 / (x - 2), {x, 2})", //
        "1");

    // Pol 2.degree
    check("Residue(1 / (x - 2)^2, {x, 2})", //
        "0");

    check("Residue(Cos(x) / x^3, {x, 0})", //
        "-1/2");

    check("Residue(x / (x^2 - 1), {x, Infinity})", //
        "-1");

    check("Residue(1 / x, {x, Infinity})", //
        "-1");

    check("Residue(Gamma(z)*Gamma(z-1)*Gamma(z-2), {z, 0})", //
        "1/8*(-17+30*EulerGamma-18*EulerGamma^2-Pi^2)");
    check("Residue(f(z)/z^5, {z, 0})", //
        "Derivative(4)[f][0]/24");
  }

  @Test
  public void testLagrangeBurmannInversion() {

    // ArcSin(x) = x + x^3/6 + 3/40 x^5
    check("SeriesCoefficient(InverseSeries(Series(Sin(x), {x, 0, 5})), {x, 0, 5})", //
        "3/40");

    check("SeriesCoefficient(InverseFunction(Sin)[x], {x, 0, 5})", //
        "3/40");

    check("InverseFunction(Exp(#)-1)[x]", //
        "InverseFunction(-1+E^#1)[x]");
    check("SeriesCoefficient(InverseFunction(Exp(x)-1)[x], {x, 0, 3})", //
        "SeriesCoefficient(InverseFunction(-1+E^x)[x],{x,0,3})");
  }

  @Test
  public void testBellYLagrangeInversion() {
    // Series reversion coefficients are computed in closed form via the partial Bell polynomials
    // (BellY) implementation. These tests specifically target that code path.

    // Symbolic generic reversion: closed-form BellY coefficients for n = 2..6.
    // n=6 was previously computed by the generic power-series fallback; it must produce the same
    // canonical form via the BellY closed form.
    check("InverseSeries(Series(a1*x+a2*x^2+a3*x^3+a4*x^4+a5*x^5+a6*x^6, {x, 0, 6}))", //
        "x/a1+(-a2*x^2)/a1^3+((2*a2^2-a1*a3)*x^3)/a1^5+((-5*a2^3+5*a1*a2*a3-a1^2*a4)*x^4)/a1^\n" //
            + "7+((14*a2^4-21*a1*a2^2*a3+3*a1^2*a3^2+6*a1^2*a2*a4-a1^3*a5)*x^5)/a1^9+((-42*a2^5+\n" //
            + "84*a1*a2^3*a3-28*a1^2*a2*a3^2-28*a1^2*a2^2*a4+7*a1^3*a3*a4+7*a1^3*a2*a5-a1^4*a6)*x^\n" //
            + "6)/a1^11+O(x)^7");

    // Numeric reversions exercising orders n = 7 and n = 9 (beyond the former hardcoded cases).
    // ArcTan(x) is the reversion of Tan(x).
    check("InverseSeries(Series(Tan(x), {x, 0, 9}))", //
        "x-x^3/3+x^5/5-x^7/7+x^9/9+O(x)^10");
    // ArcSinh(x) is the reversion of Sinh(x).
    check("InverseSeries(Series(Sinh(x), {x, 0, 7})) // InputForm", //
        "SeriesData(x,0,{1,0,-1/6,0,3/40,0,-5/112},1,8,1)");
    // ArcSin(x) is the reversion of Sin(x).
    check("InverseSeries(Series(Sin(x), {x, 0, 9}))", //
        "x+x^3/6+3/40*x^5+5/112*x^7+35/1152*x^9+O(x)^10");

    // SeriesCoefficient Lagrange-Bürmann fast-path (BellY) for an unevaluated InverseFunction.
    check("SeriesCoefficient(InverseFunction(Sin)[x], {x, 0, 1})", //
        "1");
    check("SeriesCoefficient(InverseFunction(Sin)[x], {x, 0, 3})", //
        "1/6");
    check("SeriesCoefficient(InverseFunction(Sin)[x], {x, 0, 5})", //
        "3/40");
    check("SeriesCoefficient(InverseFunction(Sin)[x], {x, 0, 7})", //
        "5/112");

    // SeriesCoefficient of an evaluated InverseSeries (n = 7).
    check("SeriesCoefficient(InverseSeries(Series(Tan(x), {x, 0, 7})), {x, 0, 7})", //
        "-1/7");
  }

  @Test
  public void testSimplePoleAtOrigin() {
    // 1/x expanded around x=0
    check("SeriesCoefficient(1/x, {x, 0, n})", //
        "Piecewise({{1,n==-1}},0)");

    // n = -1 yields 1
    check("SeriesCoefficient(1/x, {x, 0, -1})", //
        "1");

    // n = 0 yields 0
    check("SeriesCoefficient(1/x, {x, 0, 0})", //
        "0");

    check("SeriesCoefficient(1/(3*x^2),{x,0,4})", //
        "0");
    check("SeriesCoefficient(1/(3*x^2),{x,a,4})", //
        "5/(3*a^6)");
    check("SeriesCoefficient(1/x^3,{x,0,-3})", //
        "1");
    check("SeriesCoefficient(1/x,{x,0,-1})", //
        "1");
    check("SeriesCoefficient(1/x,{x, a, n})", //
        "Piecewise({{-1/(-a)^(1+n),n>=0}},0)");
    check("SeriesCoefficient(1/x^5,{x, a, n})", //
        "Piecewise({{(-24-50*n-35*n^2-10*n^3-n^4)/(24*(-a)^(5+n)),n>=0}},0)");
    check("SeriesCoefficient(1/x^2,{x, a, n})", //
        "Piecewise({{(1+n)/(-a)^(2+n),n>=0}},0)");
    check("SeriesCoefficient(1/x^3,{x, a, n})", //
        "Piecewise({{(-2-3*n-n^2)/(2*(-a)^(3+n)),n>=0}},0)");
    check("SeriesCoefficient(x^b,{x, a, n})", //
        "Piecewise({{a^(b-n)*Binomial(b,n),n>0},{a^b,n==0}},0)");
  }

  @Test
  public void testGeometricSeries() {
    // 1/(1-x) expanded around x=0
    check("SeriesCoefficient(1/(1-x), {x, 0, n})", //
        "Piecewise({{1,n>=0}},0)");

    // Alternating geometric series 1/(1+x)
    check("SeriesCoefficient(1/(1+x), {x, 0, n})", //
        "Piecewise({{(-1)^n,n>=0}},0)");

    // 1/(1-x) at n = 5
    check("SeriesCoefficient(1/(1-x), {x, 0, 5})", //
        "1");

    // 1/(1+x) at n = 5
    check("SeriesCoefficient(1/(1+x), {x, 0, 5})", //
        "-1");
  }

  @Test
  public void testShiftedPoles() {
    // 1/(2-x) expanded around x=0
    check("SeriesCoefficient(1/(2-x), {x, 0, n})", //
        "Piecewise({{2^(-1-n),n>=0}},0)");

    // 1/(2-x) at n = 3
    check("SeriesCoefficient(1/(2-x), {x, 0, 3})", //
        "1/16");
  }

  @Test
  public void testPartialFractionDecomposition() {
    // Apart[x/((x-1)(x-2))] = 2/(x-2) - 1/(x-1) = 1/(1-x) - 1/(1-x/2)
    // General coefficient: 1 - (1/2)^n
    check("SeriesCoefficient(x/((x-1)*(x-2)), {x, 0, n}) ", //
        "Piecewise({{1-1/2^n,n>=0}},0)");

    // Evaluate directly for n = 5 -> 1 - (1/2)^5 = 31/32
    check("SeriesCoefficient(x/((x-1)*(x-2)), {x, 0, 5})", //
        "31/32");
  }

  @Test
  public void testHigherPowerPoles() {
    // 1/(1-x)^2 expanded around x=0
    // General coefficient for 1/(1-x)^m is Binomial[m+n-1, n]
    // Symja represents this natively via the Binomial limit: (-1)^n * Binomial[-2, n]
    check("SeriesCoefficient(1/(1-x)^2, {x, 0, n})", //
        "Piecewise({{1+n,n>=0}},0)");

    // 1/(1-x)^2 at n = 5 (should be 5 + 1 = 6)
    check("SeriesCoefficient(1/(1-x)^2, {x, 0, 5})", //
        "6");

    // 1/(1-x)^3 at n = 4 (should be Binomial[3+4-1, 4] = Binomial[6, 4] = 15)
    check("SeriesCoefficient(1/(1-x)^3, {x, 0, 4})", //
        "15");
  }

  @Test
  public void testNonZeroExpansionPoints() {
    // 1/x expanded around x=1
    // 1/(1 + (x-1)) -> alternating geometric series (-1)^n
    check("SeriesCoefficient(1/x, {x, 1, n})", //
        "Piecewise({{(-1)^n,n>=0}},0)");

    // 1/x at x=1 for n=3
    check("SeriesCoefficient(1/x, {x, 1, 3})", //
        "-1");

    // 1/(x-2) expanded around x=1
    // 1/((x-1) - 1) = -1 / (1 - (x-1)) -> general coefficient is -1
    check("SeriesCoefficient(1/(x-2), {x, 1, n})", //
        "Piecewise({{-1,n>=0}},0)");
  }

  @Test
  public void testInfinityExpansionPoints() {
    // Maps internally to x -> 1/x -> 1/(1 - 1/x) = -x / (1-x)
    // For expansion around infinity, standard limits apply.
    check("SeriesCoefficient(1/(1-x), {x, Infinity, -2})", //
        "0");
    check("SeriesCoefficient(1/(1-x), {x, Infinity, -3})", //
        "0");
  }

  @Test
  public void testExponentialComposition() {
    // Exp[Sin[x]] expanded around x=0
    // Taylor series: 1 + x + x^2/2 - x^4/8 - x^5/15 + O(x^6)
    check("SeriesCoefficient(Exp(Sin(x)), {x, 0, 1})", //
        "1");
    check("SeriesCoefficient(Exp(Sin(x)), {x, 0, 2})", //
        "1/2");
    check("SeriesCoefficient(Exp(Sin(x)), {x, 0, 3})", //
        "0");
    check("SeriesCoefficient(Exp(Sin(x)), {x, 0, 4})", //
        "-1/8");
    check("SeriesCoefficient(Exp(Sin(x)), {x, 0, 5})", //
        "-1/15");
  }

  @Test
  public void testLogarithmicComposition() {
    // Log[Cos[x]] expanded around x=0
    // Taylor series: -x^2/2 - x^4/12 - x^6/45 + O(x^7)
    check("SeriesCoefficient(Log(Cos(x)), {x, 0, 1})", //
        "0");
    check("SeriesCoefficient(Log(Cos(x)), {x, 0, 2})", //
        "-1/2");
    check("SeriesCoefficient(Log(Cos(x)), {x, 0, 3})", //
        "0");
    check("SeriesCoefficient(Log(Cos(x)), {x, 0, 4})", //
        "-1/12");
    check("SeriesCoefficient(Log(Cos(x)), {x, 0, 6})", //
        "-1/45");
  }

  @Test
  public void testTrigonometricComposition() {
    // Sin[Sin[x]] expanded around x=0
    // Taylor series: x - x^3/3 + x^5/10 - 8*x^7/315 + O(x^8)
    check("SeriesCoefficient(Sin(Sin(x)), {x, 0, 1})", //
        "1");
    check("SeriesCoefficient(Sin(Sin(x)), {x, 0, 3})", //
        "-1/3");
    check("SeriesCoefficient(Sin(Sin(x)), {x, 0, 5})", //
        "1/10");
    check("SeriesCoefficient(Sin(Sin(x)), {x, 0, 7})", //
        "-8/315");

    // Sin[Exp[x]] expanded around x=0
    check("SeriesCoefficient(Sin(Exp(x)), {x, 0, 1})", //
        "Cos(1)");
    check("SeriesCoefficient(Sin(Exp(x)), {x, 0, 2})", //
        "Cos(1)/2-Sin(1)/2");
  }

  @Test
  public void testShiftedExpansionPoint() {
    // Exp[Sin[x]] expanded around x=Pi
    // x -> Pi + y => Sin[Pi + y] = -Sin[y]
    // Series becomes Exp[-Sin[y]] -> 1 - y + y^2/2 - y^4/8 + y^5/15 + ...
    check("SeriesCoefficient(Exp(Sin(x)), {x, Pi, 1})", //
        "-1");
    check("SeriesCoefficient(Exp(Sin(x)), {x, Pi, 2})", //
        "1/2");
    check("SeriesCoefficient(Exp(Sin(x)), {x, Pi, 3})", //
        "0");
    check("SeriesCoefficient(Exp(Sin(x)), {x, Pi, 4})", //
        "-1/8");
    check("SeriesCoefficient(Exp(Sin(x)), {x, Pi, 5})", //
        "1/15");
  }

  @Test
  public void testNestedPolynomialComposition() {
    // (x + x^2)^3 expanded around x=0
    // (x + x^2)^3 = x^3 + 3x^4 + 3x^5 + x^6
    // This implicitly tests if the Bell Polynomials safely handle finite degree boundaries.
    check("SeriesCoefficient((x+x^2)^3, {x, 0, 3})", //
        "1");
    check("SeriesCoefficient((x+x^2)^3, {x, 0, 4})", //
        "3");
    check("SeriesCoefficient((x+x^2)^3, {x, 0, 5})", //
        "3");
    check("SeriesCoefficient((x+x^2)^3, {x, 0, 6})", //
        "1");
    check("SeriesCoefficient((x+x^2)^3, {x, 0, 7})", //
        "0");
  }

  @Test
  public void testBivariatePolynomialExpansion() {
    // Series expands right-to-left. Normal flattens the nested SeriesData objects.
    // (x+y)^3 expanded in x and then y should exactly reproduce the polynomial.
    check("Series((x+y)^3, {x, 0, 3}, {y, 0, 3}) // InputForm", //
        "SeriesData(x,0,{SeriesData(y,0,{1},3,4,1),SeriesData(y,0,{3},2,4,1),SeriesData(y,\n" //
            + "0,{3},1,4,1),1},0,4,1)");
    check("Normal(Series((x+y)^3, {x, 0, 3}, {y, 0, 3}))", //
        "x^3+3*x^2*y+3*x*y^2+y^3");

    // Exact truncation boundary testing
    // (x+y)^3 expanded up to order 2 in both variables
    // x^2 + 2xy + y^2 + (higher order terms are dropped)
    check("Expand(Normal(Series((x+y)^3, {x, 0, 2}, {y, 0, 2})))", //
        "3*x^2*y+3*x*y^2+y^3");
    // a coefficient keeps its leading term beyond the order in y
    check("Series((x+2*y)^3, {x, 0, 2}, {y, 0, 2})//InputForm", //
        "SeriesData(x,0,{SeriesData(y,0,{8},3,4,1),SeriesData(y,0,{12},2,3,1),SeriesData(y,\n"
            + "0,{6},1,3,1)},0,3,1)");
  }

  @Test
  public void testBivariateExponential() {
    // Exp[x+y] = Exp[x]*Exp[y]
    // Extracting [x^1] gives Exp[y]. Expanded up to O(y^3) it is 1 + y + y^2/2
    check("Normal(SeriesCoefficient(Series(Exp(x+y), {x, 0, 2}, {y, 0, 2}), {x, 0, 1}))",
        "1+y+y^2/2");

    // Extracting [x^2] gives Exp[y]/2 -> 1/2 + y/2 + y^2/4
    check("Normal(SeriesCoefficient(Series(Exp(x+y), {x, 0, 2}, {y, 0, 2}), {x, 0, 2}))",
        "1/2+y/2+y^2/4");

    // Double extraction: [x^2 y^1] of Exp[x+y] is 1/2
    check(
        "SeriesCoefficient(SeriesCoefficient(Series(Exp(x+y), {x, 0, 2}, {y, 0, 2}), {x, 0, 2}), {y, 0, 1})",
        "1/2");
  }

  @Test
  public void testBivariateTrigonometric() {
    // Cos[x*y] around {x,0}, {y,0}
    // Maclaurin series: 1 - (x^2 * y^2)/2 + O(x^4 y^4)

    // [x^0] coefficient is exactly 1
    check("Normal(SeriesCoefficient(Series(Cos(x*y), {x, 0, 4}, {y, 0, 4}), {x, 0, 0}))", //
        "1");

    // [x^1] coefficient is 0
    check("Normal(SeriesCoefficient(Series(Cos(x*y), {x, 0, 4}, {y, 0, 4}), {x, 0, 1}))", //
        "0");

    // [x^2] coefficient is -y^2/2
    check("Normal(SeriesCoefficient(Series(Cos(x*y), {x, 0, 4}, {y, 0, 4}), {x, 0, 2}))", "-y^2/2");

    // Double extraction: [x^2 y^2] of Cos[x*y] is -1/2
    check(
        "SeriesCoefficient(SeriesCoefficient(Series(Cos(x*y), {x, 0, 4}, {y, 0, 4}), {x, 0, 2}), {y, 0, 2})",
        "-1/2");
  }

  @Test
  public void testMultivariateLogarithm() {
    // Log[1 + x + y] expanded up to O(2)
    // Series gives: (y - y^2/2) + x*(1 - y) + x^2*(-1/2) + ...

    // [x^0] coefficient is Log[1+y] -> y - y^2/2
    check("Normal(SeriesCoefficient(Series(Log(1+x+y), {x, 0, 2}, {y, 0, 2}), {x, 0, 0}))",
        "y-y^2/2");

    // [x^1] coefficient is 1/(1+y) -> 1 - y + y^2
    check("Normal(SeriesCoefficient(Series(Log(1+x+y), {x, 0, 2}, {y, 0, 2}), {x, 0, 1}))",
        "1-y+y^2");

    // [x^2] coefficient is -1/(2*(1+y)^2) -> -1/2 + y - 3/2*y^2
    check("Normal(SeriesCoefficient(Series(Log(1+x+y), {x, 0, 2}, {y, 0, 2}), {x, 0, 2}))",
        "-1/2+y-3/2*y^2");
  }

  @Test
  public void testShiftedExpansionPoints() {
    // Sin[x + y] expanded around x=Pi, y=Pi/2
    // Sin[Pi + dx + Pi/2 + dy] = Sin[3Pi/2 + dx + dy] = -Cos[dx + dy]
    // Series gives: -1 + (dx+dy)^2 / 2

    // [x^0] coefficient is -Cos[dy] -> -1 + dy^2/2
    check("Normal(SeriesCoefficient(Series(Sin(x+y), {x, Pi, 2}, {y, Pi/2, 2}), {x, Pi, 0}))",
        "-1+(-Pi/2+y)^2/2");

    // [x^1] coefficient is Sin[dy] -> dy
    check("Normal(SeriesCoefficient(Series(Sin(x+y), {x, Pi, 2}, {y, Pi/2, 2}), {x, Pi, 1}))",
        "-Pi/2+y");

    // [x^2] coefficient is Cos[dy]/2 -> 1/2
    check("Normal(SeriesCoefficient(Series(Sin(x+y), {x, Pi, 2}, {y, Pi/2, 2}), {x, Pi, 2}))",
        "1/2-(-Pi/2+y)^2/4");
  }

  @Test
  public void testInfinityMultivariate() {
    // Expansion of rational functions at Infinity across multiple dimensions
    // Series(x/(x+y), {x, Infinity, 2}, {y, 0, 2})
    // y expands at 0 first. x expands at Infinity second.
    // Internally maps to 1/(1 + y/x) -> 1 - y(1/x) + y^2(1/x)^2

    // The leading term [x^0] at infinity (which maps internally to the constant term of 1/x) is 1
    check(
        "Normal(SeriesCoefficient(Series(x/(x+y), {x, Infinity, 2}, {y, 0, 2}), {x, Infinity, 0}))",
        "1");

    // The next term [x^(-1)] at infinity is -y
    check(
        "Normal(SeriesCoefficient(Series(x/(x+y), {x, Infinity, 2}, {y, 0, 2}), {x, Infinity, -1}))",
        "0");

    // The next term [x^(-2)] at infinity is y^2
    check(
        "Normal(SeriesCoefficient(Series(x/(x+y), {x, Infinity, 2}, {y, 0, 2}), {x, Infinity, -2}))",
        "0");
  }

  @Test
  public void testBivariatePolynomialsMulti() {
    // (x+y)^3 = x^3 + 3x^2*y + 3x*y^2 + y^3

    // Extracting [x^1] gives 3y^2. Extracting [y^2] from that gives 3.
    check("SeriesCoefficient((x+y)^3, {x, 0, 1}, {y, 0, 2})", "3");

    // Extracting [x^2] gives 3y. Extracting [y^1] from that gives 3.
    check("SeriesCoefficient((x+y)^3, {x, 0, 2}, {y, 0, 1})", "3");

    // Extracting [x^3] gives 1. Extracting [y^0] from that gives 1.
    check("SeriesCoefficient((x+y)^3, {x, 0, 3}, {y, 0, 0})", "1");

    // Extracting [x^1 y^1] should be 0 (no such term exists)
    check("SeriesCoefficient((x+y)^3, {x, 0, 1}, {y, 0, 1})", "0");
  }

  @Test
  public void testExponentialCompositionMulti() {
    // Exp[x*y] = 1 + xy + (x^2 y^2)/2 + (x^3 y^3)/6 + ...

    // [x^2 y^2] coefficient is 1/2
    check("SeriesCoefficient(Exp(x*y), {x, 0, 2}, {y, 0, 2})", "1/2");

    // [x^3 y^3] coefficient is 1/6
    check("SeriesCoefficient(Exp(x*y), {x, 0, 3}, {y, 0, 3})", "1/6");

    // [x^2 y^1] should be 0 because the powers are symmetrically tied
    check("SeriesCoefficient(Exp(x*y), {x, 0, 2}, {y, 0, 1})", "0");

    // Exp[x+y] = Exp[x]*Exp[y]
    // [x^2] gives Exp[y]/2. [y^5] of Exp[y]/2 is 1 / (2 * 5!) = 1/240
    check("SeriesCoefficient(Exp(x+y), {x, 0, 2}, {y, 0, 5})", "1/240");
  }

  @Test
  public void testTrigonometricCompositionMulti() {
    // Sin[x + y] = Sin[y] + Cos[y]*x - Sin[y]*x^2/2 - Cos[y]*x^3/6 + ...

    // [x^1] gives Cos[y]. [y^0] of Cos[y] is 1
    check("SeriesCoefficient(Sin(x+y), {x, 0, 1}, {y, 0, 0})", "1");

    // [x^1] gives Cos[y]. [y^2] of Cos[y] is -1/2
    check("SeriesCoefficient(Sin(x+y), {x, 0, 1}, {y, 0, 2})", "-1/2");

    // [x^2] gives -Sin[y]/2. [y^1] of -Sin[y]/2 is -1/2
    check("SeriesCoefficient(Sin(x+y), {x, 0, 2}, {y, 0, 1})", "-1/2");

    // [x^2] gives -Sin[y]/2. [y^3] of -Sin[y]/2 is -1/2 * (-1/6) = 1/12
    check("SeriesCoefficient(Sin(x+y), {x, 0, 2}, {y, 0, 3})", "1/12");
  }

  @Test
  public void testLogarithmicRational() {
    // Log[1 + x + y] expanded in x gives:
    // Log[1+y] + x/(1+y) - x^2/(2(1+y)^2) + x^3/(3(1+y)^3) + ...

    // [x^1] gives 1/(1+y) = 1 - y + y^2 - y^3...
    // [y^1] is -1
    check("SeriesCoefficient(Log(1+x+y), {x, 0, 1}, {y, 0, 1})", "-1");

    // [x^1 y^2] is 1
    check("SeriesCoefficient(Log(1+x+y), {x, 0, 1}, {y, 0, 2})", "1");

    // [x^2] gives -1/(2*(1+y)^2).
    // [y^1] is the linear term of -1/2 * (1 - 2y + ...) = 1
    check("SeriesCoefficient(Log(1+x+y), {x, 0, 2}, {y, 0, 1})", "1");
  }

  @Test
  public void testShiftedExpansionPointsMulti() {
    // Expanded around x=1, y=2 for the function x * y
    // Let x = 1+dx, y = 2+dy. Then x*y = (1+dx)(2+dy) = 2 + 2dx + dy + dx*dy

    // [dx^1 dy^1] coefficient is exactly 1
    check("SeriesCoefficient(x*y, {x, 1, 1}, {y, 2, 1})", "1");

    // [dx^0 dy^1] coefficient is 1
    check("SeriesCoefficient(x*y, {x, 1, 0}, {y, 2, 1})", "1");

    // [dx^1 dy^0] coefficient is 2
    check("SeriesCoefficient(x*y, {x, 1, 1}, {y, 2, 0})", "2");
  }

  @Test
  public void testInfinityExpansionsMulti() {
    // 1/(x*y) expanded around x=Infinity, y=Infinity
    // Maps internally to x -> 1/x and y -> 1/y
    // The power series represents x^(-1) y^(-1).

    // [x^(-1) y^(-1)] is 0
    check("SeriesCoefficient(1/(x*y), {x, Infinity, -1}, {y, Infinity, -1})", //
        "0");

    // [x^(-1) y^0] is 0
    check("SeriesCoefficient(1/(x*y), {x, Infinity, -1}, {y, Infinity, 0})", //
        "0");

    // (x^2 + y) / (x^3 * y^2) = 1/(x*y^2) + 1/(x^3*y)
    // [x^(-1) y^(-2)] is 0
    check("SeriesCoefficient((x^2+y)/(x^3*y^2), {x, Infinity, -1}, {y, Infinity, -2})", //
        "0");

    // [x^(-3) y^(-1)] is 0
    check("SeriesCoefficient((x^2+y)/(x^3*y^2), {x, Infinity, -3}, {y, Infinity, -1})", //
        "0");

    // 1/(x*y) is exactly (1/x)^1 * (1/y)^1
    // Querying for n=1, m=1 gives exactly 1.
    check("SeriesCoefficient(1/(x*y), {x, Infinity, 1}, {y, Infinity, 1})", //
        "1");

    // Querying for polynomial powers of x and y (which requires negative indices)
    // x^2 * y^3 is (1/x)^(-2) * (1/y)^(-3)
    check("SeriesCoefficient(x^2 * y^3, {x, Infinity, -2}, {y, Infinity, -3})", //
        "1");

    // Decomposed fractions: (x + 2*y) / (x*y) = 1/y + 2/x
    // The coefficient for (1/x)^0 * (1/y)^1 is 1
    check("SeriesCoefficient((x+2*y)/(x*y), {x, Infinity, 0}, {y, Infinity, 1})", //
        "1");
    // The coefficient for (1/x)^1 * (1/y)^0 is 2
    check("SeriesCoefficient((x+2*y)/(x*y), {x, Infinity, 1}, {y, Infinity, 0})", //
        "2");

    // Higher order rational fractions: (x^2 + y) / (x^3 * y^2) = 1/(x*y^2) + 1/(x^3*y)
    // Extracting (1/x)^1 * (1/y)^2 gives 1
    check("SeriesCoefficient((x^2+y)/(x^3*y^2), {x, Infinity, 1}, {y, Infinity, 2})", //
        "1");
    // Extracting (1/x)^3 * (1/y)^1 gives 1
    check("SeriesCoefficient((x^2+y)/(x^3*y^2), {x, Infinity, 3}, {y, Infinity, 1})", //
        "1");

    // Taylor expansion bounds at Infinity
    // Sin[1/x] * Cos[1/y] = (1/x - 1/(6x^3) + ...) * (1 - 1/(2y^2) + ...)
    // Coefficient of (1/x)^1 * (1/y)^0 is 1
    check("SeriesCoefficient(Sin(1/x)*Cos(1/y), {x, Infinity, 1}, {y, Infinity, 0})", //
        "1");
    // Coefficient of (1/x)^1 * (1/y)^2 is -1/2
    check("SeriesCoefficient(Sin(1/x)*Cos(1/y), {x, Infinity, 1}, {y, Infinity, 2})", //
        "-1/2");
  }

  @Test
  public void testFaaDiBrunoExponential() {
    // Tests compositeSeriesCoefficient -> bellY via Exp(g(x))
    // f(y) = Exp(y), f^{(k)}(0) = 1
    // SeriesCoefficient calculates: (1/n!) * Sum[ BellY(n, k, {g', g'', ...}) ]
    // This flawlessly verifies that bellY produces exact analytical expansions.

    check("Expand(SeriesCoefficient(Exp(a*x), {x, 0, 3}))", //
        "a^3/6");

    check("Expand(SeriesCoefficient(Exp(a*x + b*x^2), {x, 0, 2}))", //
        "a^2/2+b");

    check("Expand(SeriesCoefficient(Exp(a*x + b*x^2 + c*x^3), {x, 0, 3}))", //
        "a^3/6+a*b+c");

    check("Expand(SeriesCoefficient(Exp(a*x + b*x^2 + c*x^3 + d*x^4), {x, 0, 4}))",
        "a^4/24+1/2*a^2*b+b^2/2+a*c+d");
  }

  @Test
  public void testFaaDiBrunoLogarithmic() {
    // Tests compositeSeriesCoefficient -> bellY via Log(1 + g(x))
    // f(y) = Log(1+y), f'(0)=1, f''(0)=-1, f'''(0)=2
    // Verifies the outer derivative contractions against the Bell polynomials.

    check("Expand(SeriesCoefficient(Log(1 + a*x + b*x^2), {x, 0, 2}))", //
        "-a^2/2+b");

    check("Expand(SeriesCoefficient(Log(1 + a*x + b*x^2 + c*x^3), {x, 0, 3}))", //
        "a^3/3-a*b+c");
  }

  @Test
  public void testFaaDiBrunoGenericFunction() {
    // Evaluates Faà di Bruno's formula for an undefined function f(g(x)).
    // This strictly verifies that the Bell polynomials are generated and grouped
    // correctly by derivative order without any algebraic collapse.

    // n = 1
    check("SeriesCoefficient(f(g(x)), {x, 0, 1})", //
        "f'(g(0))*g'(0)");

    // n = 2
    check("SeriesCoefficient(f(g(x)), {x, 0, 2})", //
        "1/2*g'(0)^2*f''(g(0))+1/2*f'(g(0))*g''(0)");

    // n = 3
    check("SeriesCoefficient(f(g(x)), {x, 0, 3})",
        "1/2*g'(0)*f''(g(0))*g''(0)+1/6*g'(0)^3*Derivative(3)[f][g(0)]+1/6*f'(g(0))*Derivative(\n" //
            + "3)[g][0]");
  }

  @Test
  public void testFaaDiBrunoTrigonometric() {
    // Tests the combination of overlapping Bell polynomial terms
    // For f(x) = Sin(x), the even derivatives evaluate to 0, which
    // tests the skipping/filtering logic in the Faà di Bruno sum loop.

    check("Expand(SeriesCoefficient(Sin(a*x + b*x^2), {x, 0, 3}))", //
        "-a^3/6");

    check("Expand(SeriesCoefficient(Cos(a*x + b*x^2), {x, 0, 4}))", //
        "a^4/24-b^2/2");
  }

  @Test
  public void testSeriesZeta() {
    check("Series(f(x), {x, 1, 3}) // InputForm", //
        "SeriesData(x,1,{f(1),f'(1),f''(1)/2,Derivative(3)[f][1]/6},0,4,1)");
    check("Series(Zeta(x), {x, 1, 4}) // InputForm", //
        "SeriesData(x,1,{1,EulerGamma,-StieltjesGamma(1),StieltjesGamma(2)/2,-StieltjesGamma(\n"
            + "3)/6,StieltjesGamma(4)/24},-1,5,1)");
  }

  @Test
  public void testSeriesIssue1414() {
    // the common factor Pi is now cancelled; the previous "(8*Pi-Pi^3)/Pi^4" is the same value
    check("SeriesCoefficient(Sin(x)/x, {x, Pi/2, 2})", //
        "(8-Pi^2)/Pi^3");

    check("SeriesCoefficient(Sin(x)/x, {x, 0, n})", //
        "Piecewise({{(I*1/2*I^(1+n)*(-1+(-1)^(1+n)))/(1+n)!,n>=-1}},0)");
    check("SeriesCoefficient(Sinc(x), {x, 0, n})", //
        "Piecewise({{(I^n*(1+(-1)^n))/(2*(1+n)!),n>=0}},0)");
    check("SeriesCoefficient(Sin(x)/x, {x, 0, 2})", //
        "-1/6");
    check("SeriesCoefficient(Sinc(x), {x, Pi/2, n})", //
        "Piecewise({{(I^n*HypergeometricPFQ({1,-n},{},(-I*2)/Pi)-I^n*HypergeometricPFQ({1,-n},{},(\n"
            + "I*2)/Pi))/(Pi*n!),n>=0}},0)");
  }

  @Test
  public void testHolonomicSeriesCoefficient() {
    // Basic Rational Function: 1/(1-x) = Sum x^n
    // Recurrence: y(n) - y(n-1) = 0, y(0)=1
    check("SeriesCoefficient(1/(1-x), {x, 0, n})", //
        "Piecewise({{1,n>=0}},0)");

    // Geometric Series: 1/(1-2*x) = Sum 2^n * x^n
    // Recurrence: y(n) - 2*y(n-1) = 0, y(0)=1
    check("SeriesCoefficient(1/(1-2*x), {x, 0, n})", //
        "Piecewise({{2^n,n>=0}},0)");

    // Fibonacci-like Rational Function: x/(1-x-x^2)
    // The coefficients of this rational function are Fibonacci numbers.
    // Recurrence: y(n) - y(n-1) - y(n-2) = 0
    check("SeriesCoefficient(x/(1-x-x^2), {x, 0, n})", //
        "Piecewise({{Fibonacci(n),n>=0}},0)");

    // Verification of DifferenceRoot construction for symbolic n
    check("SeriesCoefficient(1/(1-3*x+x^2), {x, 0, n})", //
        "Piecewise({{ChebyshevU(n,3/2),n>=0}},0)");

    // ChebyshevT Identity
    // Generating function: (1 - a*x) / (1 - 2*a*x + x^2)
    check("SeriesCoefficient((1-a*x)/(1-2*a*x+x^2), {x, 0, n})", //
        "Piecewise({{ChebyshevT(n,a),n>=0}},0)");

    // Generic Order-2 Recurrence with arbitrary symbolic coefficients
    // 1 / (1 - a*x + b*x^2). 'Apart' cannot split this because the roots are symbolic.
    // This forces the engine into the DifferenceRoot fallback.
    check("SeriesCoefficient(1/(1 - a*x + b*x^2), {x, 0, n})", //
        "Piecewise({{(-(a-Sqrt(a^2-4*b))^(1+n)+(a+Sqrt(a^2-4*b))^(1+n))/(2^(1+n)*Sqrt(a^2-\n"
            + "4*b)),n>=0}},0)");

    // Tribonacci Sequence (Order-3 Recurrence)
    // 1 / (1 - x - x^2 - x^3). No named identity exists for this, so it must
    // generate an explicit order-3 DifferenceRoot.
    check("SeriesCoefficient(1/(1-x-x^2-x^3), {x, 0, n})", //
        "DifferenceRoot[Function({y,n},{1*y(3+n)-y(2+n)-y(1+n)-y(0+n)==0,y(0)==1,y(1)==1,y(2)==2})][n]");

    // Shifted Holonomic Function (x0 != 0)
    // Tests that the engine correctly shifts x -> (x + x0) before calculating the recurrence.
    // 1/(1 - 2*(x+1)) -> shifted around x0=1
    check("SeriesCoefficient(1/(1 - 2*x), {x, 1, n})", //
        "Piecewise({{-(-2)^n,n>=0}},0)");
  }

  @Test
  public void testHolonomicShiftedExpansion() {
    check("SeriesCoefficient(-1/(-1+x+x^2),{x,0,1})", //
        "1");
    // 5. Rational Function expanded around a point x0 != 0
    // 1/(2-x) = 1/2 * 1/(1 - x/2) = Sum (1/2)^(n+1) * x^n
    check("SeriesCoefficient(1/(2-x), {x, 0, n})", //
        "Piecewise({{2^(-1-n),n>=0}},0)");
  }

  // ==========================================================
  // PadeApproximant: functions whose Series is flagged Puiseux (because of a Sqrt)
  // but which still expand into integer powers of x. Previously these returned
  // unevaluated; now the approximant is computed from the normal Taylor polynomial.
  // ==========================================================
  @Test
  public void testPadeApproximantPuiseuxNormal() {
    check("PadeApproximant(Sqrt(1+x), {x, 0, {1, 1}})", //
        "(1+3/4*x)/(1+x/4)");
    check("PadeApproximant(Sqrt(1+x), {x, 0, {2, 2}})", //
        "(1+5/4*x+5/16*x^2)/(1+3/4*x+x^2/16)");
    // single-order spec is the diagonal approximant
    check("PadeApproximant(Sqrt(1+x), {x, 0, 1})", //
        "(1+3/4*x)/(1+x/4)");
    // Cos(Sqrt(x)) is likewise integer-power in x
    check("PadeApproximant(Cos(Sqrt(x)), {x, 0, {1, 1}})", //
        "(1-5/12*x)/(1+x/12)");
  }

  @Test
  public void testResidue002() {
    check("Residue(1/z, {z, 0})", "1");
    check("Residue(1/(z - 2), {z, 2})", "1");
    check("Residue(1/(z^2 - 1), {z, 1})", "1/2");
    check("Residue(Sin(z)/z^2, {z, 0})", "1");
    check("Residue(1/z^2, {z, 0})", "0");
    check("Residue(Exp(z)/z^3, {z, 0})", "1/2");
    check("Residue((z + 1)/(z - 1)^2, {z, 1})", "1");
    check("Residue(z^2, {z, 0})", "0");
    check("Residue(Cot(z), {z, 0})", "1");
    // -I*1/2 == -I/2
    check("Residue(1/(z^2 + 1), {z, I})", "-I*1/2");
    check("Residue(1/(z - a), {z, a})", "1");
    check("Residue(b/(z - a)^2, {z, a})", "0");
    check("Residue(1/(z^4 - 1), {z, 1})", "1/4");
    check("Residue(z/(z^2 + 1), {z, I})", "1/2");
    check("Residue(Gamma(z), {z, 0})", "1");
    check("Residue(Gamma(z), {z, -1})", "-1");
    check("Residue(Zeta(z), {z, 1})", "1");
    check("Residue(1/Sin(z), {z, Pi})", "-1");
    check("Residue(Tan(z), {z, Pi/2})", "-1");
    check("Residue(Sec(z), {z, Pi/2})", "-1");
    check("Residue(1/Sin(z)^2, {z, 0})", "0");
    check("Residue(f(z)/z, {z, 0})", "f(0)");
  }

  @Test
  public void testResidue003() {
    // essential singularities
    check("Residue(Exp(1 / z), {z, 0})", "1");
    check("Residue(Exp(2 / z), {z, 0})", "2");
    check("Residue(z * Exp(1 / z), {z, 0})", "1/2");
    check("Residue(Sin(1 / z), {z, 0})", "1");
    check("Residue(Exp(1 / z^2), {z, 0})", "0");
    check("Residue(Cos(1 / z) / z, {z, 0})", "1");
    check("Residue(z^2 * Sin(1 / z), {z, 0})", "-1/6");
    check("Residue(Exp(1 / z) + 1 / z, {z, 0})", "2");
    check("Residue(Cosh(1 / z) * z, {z, 0})", "1/2");
    // essential singularity at a point other than 0
    check("Residue(Exp(1/(z - 3)), {z, 3})", "1");
    // the expansion at Infinity must not be used if 0 isn't the only finite singularity
    check("Residue(1/(z - 2), {z, 0})", "0");
    check("Residue(Cos(z)/z^3, {z, 0})", "-1/2");
  }

  @Test
  public void testResidue004() {
    // Laurent coefficients of the Gamma pole at 0
    check("Residue(Gamma(z) / z, {z, 0})", "-EulerGamma");
    // == (6*EulerGamma^2+Pi^2)/12
    check("Residue(Gamma(z) / z^2, {z, 0})", "1/12*(6*EulerGamma^2+Pi^2)");
    // a double pole: the Laurent expansion of Gamma at -1 gives the coefficient
    check("Residue(Gamma(z) / (z + 1), {z, -1})", "-1+EulerGamma");

    check("Residue(Zeta(z), {z, 1})", "1");
    check("Residue(Zeta(z) / z, {z, 1})", "1");
    check("Residue(2 * Zeta(z), {z, 1})", "2");
    check("Residue(Zeta(z) / (z - 1), {z, 1})", "EulerGamma");
    check("Residue(Zeta(z) / (z - 1)^2, {z, 1})", "-StieltjesGamma(1)");
  }

  @Test
  public void testResidueExponentialEssentialSingularity() {
    // w^j*Exp(a*w + b/w): a BesselI value
    check("Residue(Exp(3*z + 1/z), {z, 0})", //
        "BesselI(1,2*Sqrt(3))/Sqrt(3)");
    check("Residue(z^3*Exp(z + 2/z), {z, 0})", //
        "4*BesselI(4,2*Sqrt(2))");
    check("Residue(Exp(p*z + q/z)/z^2, {z, 0})", //
        "(p*BesselI(1,2*Sqrt(p*q)))/Sqrt(p*q)");
    check("Residue(Exp(2/(z - 3) + z), {z, 3})", //
        "Sqrt(2)*E^3*BesselI(1,2*Sqrt(2))");
    // a*b < 0 or a perfect square: BesselJ, and a root without radicals
    check("Residue(Cos(2*z + 1/(2*z))/z, {z, 0})", //
        "BesselJ(0,2)");
    check("Residue(Exp(2*z - 1/z), {z, 0})", //
        "-BesselJ(1,2*Sqrt(2))/Sqrt(2)");
    // even in z: no residue
    check("Residue(Cosh(2*z + 2/z), {z, 0})", //
        "0");
    check("Residue(z^(-3)*Exp(1 + 1/z), {z, 0})", //
        "0");
  }

  @Test
  public void testResidueEssentialSingularityWithPoles() {
    // the residues of a function which is analytic at Infinity sum to 0
    check("Residue(Exp(1/z)/(z - 3), {z, 0})", //
        "1-E^(1/3)");
    check("Residue(Sin(1/z)/(z + 3), {z, 0})", //
        "Sin(1/3)");
    check("Residue(Exp(2/(z + 1))/(z - 1), {z, -1})", //
        "1-E");
    // residues at complex poles of a real function, in trigonometric form
    check("Residue(Exp(1/z)/(9 + z^2), {z, 0})", //
        "Sin(1/3)/3");
  }

  @Test
  public void testInverseSeries002() {
    // reversion of Sin gives the ArcSin series
    check("InverseSeries(Series(Sin(x), {x, 0, 5}))", //
        "x+x^3/6+3/40*x^5+O(x)^6");
    // reversion of Exp[x]-1 gives Log[1+x]
    check("InverseSeries(Series(Exp(x) - 1, {x, 0, 4}))", //
        "x-x^2/2+x^3/3-x^4/4+O(x)^5");
    // reversion of Tan gives ArcTan
    check("InverseSeries(Series(Tan(x), {x, 0, 6}))", //
        "x-x^3/3+x^5/5+O(x)^7");
    // polynomial reversion (Catalan numbers)
    check("InverseSeries(Series(x + x^2, {x, 0, 5}))", //
        "x-x^2+2*x^3-5*x^4+14*x^5+O(x)^6");
    check("InverseSeries(Series(2*x + 3*x^2, {x, 0, 4}))", //
        "x/2-3/8*x^2+9/16*x^3-135/128*x^4+O(x)^5");
    // two-argument form renames the variable
    check("InverseSeries(Series(Sin(x), {x, 0, 5}), y)", //
        "y+y^3/6+3/40*y^5+O(y)^6");
    check("Normal(InverseSeries(Series(Sin(x), {x, 0, 5})))", //
        "x+x^3/6+3/40*x^5");
  }

  /**
   * A sum which contains a series folds the remaining summands into its coefficients. This used to
   * happen only when the sum also had a constant term, because that was the only way the
   * <code>Plus</code> operator noticed it had evaluated anything.
   */
  @Test
  public void testPlusSeries() {
    check("x + O(x)^6 // InputForm", //
        "SeriesData(x,0,{1},1,6,1)");
    check("x^2 + O(x)^8 // InputForm", //
        "SeriesData(x,0,{1},2,8,1)");
    check("2*x + O(x)^6 // InputForm", //
        "SeriesData(x,0,{2},1,6,1)");
    check("a*x + b*x^2 + O(x)^3 // InputForm", //
        "SeriesData(x,0,{a,b},1,3,1)");
    // a summand which is free of the expansion variable joins the constant coefficient
    check("y + Series(Exp(x), {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1+y,1,1/2,1/6},0,4,1)");
    // the series and the `x` used to be returned as an unreduced sum
    check("InverseSeries(Series(Sin(x), {x, 0, 5})) + x // InputForm", //
        "SeriesData(x,0,{2,0,1/6,0,3/40},1,6,1)");
    // a branch discriminator is piecewise constant: expanding it would collapse it to its value at
    // the expansion point and lose the branch, so it stays an explicit summand
    check("1 + Series(ArcTan(x), {x, I, 3}) // InputForm", //
        "SeriesData(x,I,{1+1/4*(Pi+I*2*Log(2)-I*2*Log(-I+x)),1/4,I*1/16,-1/48},0,4,1) + Pi*Floor((Pi/2 - Arg(-I + x))/(2*Pi))");
    // at an infinite expansion point x is expanded in 1/x and absorbed, like in WMA
    check("x + Series(Exp(1/x), {x, Infinity, 3}) // InputForm", //
        "SeriesData(x,Infinity,{1,1,1,1/2,1/6},-1,4,1)");
  }

  /**
   * A product containing a power series multiplies through it. A factor which the Puiseux shift
   * cannot express is expanded into a series of its own instead of being kept beside the series,
   * and a bare <code>O()</code> term shifts rather than losing its order.
   */
  @Test
  public void testTimesSeries() {
    // a bare O() term used to keep its order instead of shifting it
    check("x * O(x)^4 // InputForm", //
        "SeriesData(x,0,{},5,5,1)");
    check("x^2 * O(x)^4 // InputForm", //
        "SeriesData(x,0,{},6,6,1)");
    check("Sqrt(x) * O(x)^4 // InputForm", //
        "SeriesData(x,0,{},9,9,2)");
    check("1/x * O(x)^4 // InputForm", //
        "SeriesData(x,0,{},3,3,1)");
    // a factor which the Puiseux shift cannot express is expanded into a series of its own; Sin(x)
    // has a simple zero, so it raises the order and 1+x does not
    check("Sin(x) * O(x)^4 // InputForm", //
        "SeriesData(x,0,{},5,5,1)");
    check("(1+x) * O(x)^4 // InputForm", //
        "SeriesData(x,0,{},4,4,1)");
    // a factor free of the expansion variable still goes into the coefficients
    check("y * O(x)^4 // InputForm", //
        "SeriesData(x,0,{},4,4,1)");
    check("Sin(x) * Series(Exp(x), {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1,1,1/3},1,5,1)");
    check("(1+x) * Series(Exp(x), {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1,2,3/2,2/3},0,4,1)");
    // at an infinite expansion point x is expanded in 1/x and absorbed, like in WMA
    check("x * Series(Exp(1/x), {x, Infinity, 3}) // InputForm", //
        "SeriesData(x,Infinity,{1,1,1/2,1/6},-1,3,1)");
    // a shift onto a finer lattice is exact: O(x^a)*x^(p/q) is O(x^(a+p/q)), and the last
    // coefficient used to be dropped along with a whole unit of the truncation order
    check("Sqrt(x) * Series(Exp(x), {x, 0, 3}) // InputForm", //
        "SeriesData(x,0,{1,0,1,0,1/2,0,1/6},1,9,2)");
    check("x^(1/2) * Series(Sin(x), {x, 0, 5}) // InputForm", //
        "SeriesData(x,0,{1,0,0,0,-1/6,0,0,0,1/120},3,13,2)");
  }

  @Test
  public void testComposeSeries002() {
    check("ComposeSeries(Series(Exp(x), {x, 0, 3}), Series(Sin(x), {x, 0, 3}))", //
        "1+x+x^2/2+O(x)^4");
    check("ComposeSeries(Series(Exp(y), {y, 0, 4}), Series(x + x^2, {x, 0, 4}))", //
        "1+x+3/2*x^2+7/6*x^3+25/24*x^4+O(x)^5");
    // inner nmin = 2 caps the result order
    check("ComposeSeries(Series(1/(1-y), {y, 0, 2}), Series(x^2, {x, 0, 5}))", //
        "1+x^2+O(x)^4");
    // truncation capped by inner accuracy
    check("ComposeSeries(Series(1/(1-y), {y, 0, 5}), Series(Sin(x), {x, 0, 2}))", //
        "1+x+x^2+O(x)^3");
    check("ComposeSeries(Series(Log(1+y), {y, 0, 4}), Series(x + x^3, {x, 0, 4}))", //
        "x-x^2/2+4/3*x^3-5/4*x^4+O(x)^5");
    // symbolic outer coefficients
    check("ComposeSeries(Series(f(y), {y, 0, 3}), Series(x + x^2, {x, 0, 3}))", //
        "f(0)+f'(0)*x+(f'(0)+f''(0)/2)*x^2+(f''(0)+Derivative(3)[f][0]/6)*x^3+O(x)^4");
  }

  @Test
  public void testPadeApproximant002() {
    check("PadeApproximant(Exp(x), {x, 0, {2, 2}})", //
        "(1+x/2+x^2/12)/(1-x/2+x^2/12)");
    check("PadeApproximant(Exp(x), {x, 0, {1, 1}})", //
        "(1+x/2)/(1-x/2)");
    // single-order spec is the diagonal approximant
    check("PadeApproximant(Exp(x), {x, 0, 2})", //
        "(1+x/2+x^2/12)/(1-x/2+x^2/12)");
    check("PadeApproximant(Sin(x), {x, 0, 4})", //
        "(x-31/294*x^3)/(1+3/49*x^2+11/5880*x^4)");
    check("PadeApproximant(Exp(x), {x, 0, {3, 2}})", //
        "(1+3/5*x+3/20*x^2+x^3/60)/(1-2/5*x+x^2/20)");
    check("PadeApproximant(Cos(x), {x, 0, {2, 2}})", //
        "(1-5/12*x^2)/(1+x^2/12)");
    check("PadeApproximant(Log(1 + x), {x, 0, {2, 2}})", //
        "(x+x^2/2)/(1+x+x^2/6)");
    check("PadeApproximant(ArcTan(x), {x, 0, {3, 2}})", //
        "(x+4/15*x^3)/(1+3/5*x^2)");
    // zero denominator degree is the Taylor polynomial
    check("PadeApproximant(Exp(x), {x, 0, {2, 0}})", //
        "1+x+x^2/2");
  }

  @Test
  public void testSeriesCoefficient002() {
    check("SeriesCoefficient(1/(1-x), {x, 0, 5})", "1");
    check("SeriesCoefficient(Exp(x), {x, 0, 3})", "1/6");
    check("SeriesCoefficient(Sin(x), {x, 0, 5})", "1/120");
    check("SeriesCoefficient(Log(1+x), {x, 0, 4})", "-1/4");
    // Sin has no even-order terms
    check("SeriesCoefficient(Sin(x), {x, 0, 4})", "0");
    check("SeriesCoefficient(2*x, {x, 0, 2})", "0");
    check("SeriesCoefficient(Exp(Sin(x)), {x, 0, 4})", "-1/8");
    // query a computed SeriesData with the {x, x0, n} spec
    check("SeriesCoefficient(Series(Exp(x), {x, 0, 10}), {x, 0, 5})", "1/120");
    check("SeriesCoefficient(Series(Sin(x), {x, 0, 10}), {x, 0, 3})", "-1/6");
    // symbolic index returns the general term as a Piecewise; 1/n! == n!^(-1)
    check("SeriesCoefficient(Exp(x), {x, 0, n})", //
        "Piecewise({{1/n!,n>=0}},0)");
    check("SeriesCoefficient(1/(1 - x), {x, 0, n})", //
        "Piecewise({{1,n>=0}},0)");
    check("SeriesCoefficient(1/(1 - x)^2, {x, 0, n})", //
        "Piecewise({{1+n,n>=0}},0)");
    check("SeriesCoefficient(Cosh(x), {x, 0, n})", //
        "Piecewise({{1/n!,Mod(n,2)==0&&n>=0}},0)");
    // (-1)^(1+n)/n == -((-1)^n/n)
    check("SeriesCoefficient(Log(1 + x), {x, 0, n})", //
        "Piecewise({{(-1)^(1+n)/n,n>=1}},0)");
    // an unrecognized symbolic-index form stays unevaluated
    check("SeriesCoefficient(Exp(x^2), {x, 0, n})", //
        "SeriesCoefficient(E^x^2,{x,0,n})");
  }

  @Test
  public void testSeriesThreadsOverListsAndEquations() {
    // WMA: a list of series, not a series with list coefficients
    check("Series({Sin(x), Cos(x)}, {x, 0, 2})", //
        "{x+O(x)^3,1-x^2/2+O(x)^3}");
    check("Series({{Sin(x)},{Cos(x)}}, {x, 0, 2})", //
        "{{x+O(x)^3},{1-x^2/2+O(x)^3}}");
    check("Series(Sin(x) == x, {x, 0, 3})", //
        "x-x^3/6+O(x)^4==x+O(x)^4");
    // WMA: a rule is no function of x
    check("Series(Sin(x) -> x, {x, 0, 3})", //
        "Series(Sin(x)->x,{x,0,3})");
    // neither are the other relations and logical functions
    check("Series(Sin(x) < x, {x, 0, 3})", //
        "Series(Sin(x)<x,{x,0,3})");
    check("Series(Sin(x) != x, {x, 0, 2})", //
        "Series(Sin(x)!=x,{x,0,2})");
    // an invalid variable leaves the whole call unevaluated
    check("Series({Sin(x), Cos(x)}, {5, 0, 2})", //
        "Series({Sin(x),Cos(x)},{5,0,2})", //
        "Series: 5 is not a valid variable.");
  }

  @Test
  public void testSeriesAtInfinityOfUnknownFunctions() {
    // WMA: Series(f(x), {x, Infinity, 2}) == f(x)
    check("Series(f(x), {x, Infinity, 2})", //
        "f(x)");
    // WMA: E^SeriesData(x,Infinity,{1},-1,4,1) and Sin(SeriesData(x,Infinity,{1},-1,4,1))
    check("Series(Exp(x), {x, Infinity, 3})", //
        "E^(x+O(1/x)^4)");
    check("Series(Sin(x), {x, Infinity, 3})", //
        "Sin(x+O(1/x)^4)");
  }

  @Test
  public void testSeriesArithmeticAtInfinity() {
    // terms depending on x are absorbed into a series at infinity
    check("Series(ArcTan(x), {x, Infinity, 3}) + 1/x^2", //
        "Pi/2-1/x+1/x^2+1/(3*x^3)+O(1/x)^4");
    check("Series(ArcTan(x), {x, Infinity, 3}) * x", //
        "1/2*Pi*x-1+1/(3*x^2)+O(1/x)^3");
    check("Series(ArcTan(x), {x, Infinity, 3}) * Sin(1/x)", //
        "Pi/(2*x)-1/x^2-Pi/(12*x^3)+1/(2*x^4)+O(1/x)^5");
  }

  @Test
  public void testSeriesStirling() {
    // WMA: SeriesData(x,Infinity,{-1+Log(x),(Log(2*Pi)-Log(x))/2,1/12,0,-1/360},-1,4,1)
    check("Series(LogGamma(x), {x, Infinity, 3})", //
        "(-1+Log(x))*x+1/2*(Log(2*Pi)-Log(x))+1/(12*x)-1/(360*x^3)+O(1/x)^4");
    // WMA: E^SeriesData(x,Infinity,{-1+Log(x)},-1,4,1) *
    // SeriesData(x,Infinity,{Sqrt(2*Pi),0,Sqrt(Pi/2)/6,0,Sqrt(Pi/2)/144},1,7,2)
    check("Series(Gamma(x), {x, Infinity, 3}) // InputForm", //
        "SeriesData(x,Infinity,{Sqrt(2*Pi),0,Sqrt(Pi/2)/6,0,Sqrt(Pi/2)/144},1,7,2)*E^SeriesDa"
            + "ta(x,Infinity,{-1+Log(x)},-1,4,1)");
    // WMA: the same series times x, from (1/x)^(-1/2) to O(1/x)^(5/2)
    check("Series(x!, {x, Infinity, 2}) // InputForm", //
        "SeriesData(x,Infinity,{Sqrt(2*Pi),0,Sqrt(Pi/2)/6,0,Sqrt(Pi/2)/144},-1,5,2)*E^SeriesD"
            + "ata(x,Infinity,{-1+Log(x)},-1,3,1)");
    // WMA: SeriesData(x,Infinity,{1},-2,8,2)
    check("Series(Gamma(x + 1)/Gamma(x), {x, Infinity, 3})", //
        "x+O(1/x)^4");
    check("Series(Gamma(x + 2)/Gamma(x), {x, Infinity, 3})", //
        "x^2+x+O(1/x)^4");
    // order 0 keeps the leading term
    check("Series(Gamma(x), {x, Infinity, 0}) // InputForm", //
        "SeriesData(x,Infinity,{Sqrt(2*Pi)},1,3,2)*E^SeriesData(x,Infinity,{-1+Log(x)},-1,1,1)");
    // a rational shift of the argument: DLMF 5.11.8 with BernoulliB(k+1,1/2)
    check("Series(LogGamma(x+1/2), {x, Infinity, 3})", //
        "(-1+Log(x))*x+Log(2*Pi)/2-1/(24*x)+7/(2880*x^3)+O(1/x)^4");
    check("Series(Gamma(x+1/2), {x, Infinity, 2}) // InputForm", //
        "SeriesData(x,Infinity,{Sqrt(2*Pi),0,-Sqrt(Pi/2)/12,0,Sqrt(Pi/2)/576},0,5,2)*E^Series"
            + "Data(x,Infinity,{-1+Log(x)},-1,3,1)");
  }

  /**
   * Functions with roots, whose expansion depends on the side of the point, and the option
   * <code>Assumptions</code> with its default <code>$Assumptions</code>.
   */
  @Test
  public void testSeriesBranchAndAssumptions() {
    // an even root takes its branch from the sign of the variable
    check("Series(Sqrt(t^2+5*t), {t,-Infinity,1})", //
        "-t-5/2+25/(8*t)+O(1/t)^2");
    check("Series(Sqrt(t^2+5*t), {t,Infinity,1})", //
        "t+5/2-25/(8*t)+O(1/t)^2");
    check("Series(Sqrt(t^2+b*t), {t,-Infinity,1})", //
        "-t-b/2+b^2/(8*t)+O(1/t)^2");
    check("Series(1/Sqrt(t^2+4), {t,-Infinity,3})", //
        "-1/t+2/t^3+O(1/t)^4");
    // an odd root does not
    check("Series((t^3+2*t^2)^(1/3), {t,-Infinity,1})", //
        "t+2/3-4/(9*t)+O(1/t)^2");
    // no root: unchanged
    check("Series(Exp(2/t), {t,-Infinity,2})", //
        "1+2/t+2/t^2+O(1/t)^3");
    // the assumptions decide the coefficients
    check("Series(Sqrt(b^2*t^2+c*t), {t,-Infinity,1}, Assumptions->b>0)", //
        "-b*t-c/(2*b)+c^2/(8*b^3*t)+O(1/t)^2");
    check("Series(Sqrt(b^2*t^2+c*t), {t,Infinity,1}, Assumptions->b>0)", //
        "b*t+c/(2*b)-c^2/(8*b^3*t)+O(1/t)^2");
    // without them Sqrt(b^2) stays
    check("Series(Sqrt(b^2*t^2+c*t), {t,Infinity,1})", //
        "Sqrt(b^2)*t+(Sqrt(b^2)*c)/(2*b^2)+(-Sqrt(b^2)*c^2)/(8*b^4*t)+O(1/t)^2");
    check("Series(Sqrt(b-t), {t,0,1}, Assumptions->b<0)", //
        "I*Sqrt(-b)+(-I*1/2*Sqrt(-b)*t)/b+O(t)^2");
    check("Limit(Sqrt(t^2+5*t)+t, t->-Infinity)", //
        "-5/2");
    // at 0 the two sides differ by the factor Sqrt(t^2)/t
    check("Series(Sqrt(t^2), {t,0,2})", //
        "(Sqrt(t^2)*t)/t+O(t)^3");
    // the sign of the variable selects the side
    check("Series(Sqrt(t^2), {t,0,2}, Assumptions->t<0)", //
        "-t+O(t)^3");
    check("Series(Sqrt(1-Cos(t)), {t,0,2}, Assumptions->t<0)", //
        "-t/Sqrt(2)+O(t)^3");
    check("Series(Sqrt(1-Cos(t)), {t,0,2}, Assumptions->t>0)", //
        "t/Sqrt(2)+O(t)^3");
    check("Series(Sqrt(t^4+b*t^2), {t,0,3}, Assumptions->b>0&&t<0)", //
        "-Sqrt(b)*t-t^3/(2*Sqrt(b))+O(t)^4");
    // assumptions from the enclosing Assuming, as for Refine
    check("Assuming(t<0, Series(Sqrt(t^2+t^3), {t,0,2}))", //
        "-t-t^2/2+O(t)^3");
    // Abs has no expansion in powers
    check("Series(Abs(t-b), {t,0,2})", //
        "Abs(-b+t)");
    check("Series(Sqrt(1+t), {t,0,2})", //
        "1+t/2-t^2/8+O(t)^3");
    // the option and its default $Assumptions
    check("Options(Series)", //
        "{Assumptions->True}");
    // limits take the branch of their side
    check("Limit(Sqrt(1-Cos(t))/t, t->0, Direction->\"FromBelow\")", //
        "-1/Sqrt(2)");
    check("Limit(Sqrt(1-Cos(t))/t, t->0)", //
        "Indeterminate");
    check("Limit((Sqrt(1+t)-1)/t, t->0)", //
        "1/2");
    // the global assumptions are used when the option is not given
    check("$Assumptions=t<0; Series(Sqrt(t^2), {t,0,2})", //
        "-t+O(t)^3");
    check("$Assumptions=True; Series(Sqrt(t^2), {t,0,2})", //
        "(Sqrt(t^2)*t)/t+O(t)^3");
  }

  /**
   * Expansions at Infinity with a logarithm in the leading term or an exponential factor.
   */
  @Test
  public void testSeriesAsymptoticAtInfinity() {
    check("Series(ArcSinh(x), {x,Infinity,4})", //
        "Log(2*x)+1/(4*x^2)-3/(32*x^4)+O(1/x)^5");
    check("Series(ArcCosh(x), {x,Infinity,2})", //
        "Log(2*x)-1/(4*x^2)+O(1/x)^3");
    check("Series(ArcSinh(b*x), {x,Infinity,1}, Assumptions->b<0)", //
        "-Log(-2*b*x)+O(1/x)^2");
    check("Series(ArcCosh(b*x), {x,Infinity,1}, Assumptions->b<0)", //
        "I*Pi+Log(-2*b*x)+O(1/x)^2");
    check("Series(ArcCosh(-3*x), {x,Infinity,2})", //
        "I*Pi+Log(6*x)-1/(36*x^2)+O(1/x)^3");
    // the sign of b is not known
    check("Series(ArcSinh(b*x), {x,Infinity,1})", //
        "ArcSinh(b*x+O(1/x)^2)");
    // the exponential factor is kept in front of the series
    check("Series(ExpIntegralE(1,x), {x,Infinity,2})", //
        "(1/x-1/x^2+O(1/x)^3)*E^(-x+O(1/x)^3)");
    check("Series(ExpIntegralEi(2*x), {x,Infinity,1})", //
        "(1/(2*x)+O(1/x)^2)*E^(2*x+O(1/x)^2)");
    check("Series(Gamma(0,b*x), {x,Infinity,1}, Assumptions->b>0)", //
        "(1/(b*x)+O(1/x)^2)*E^(-b*x+O(1/x)^2)");
    check("Series(x^3*Exp(-2*x), {x,Infinity,2})", //
        "(x^3+O(1/x)^3)*E^(-2*x+O(1/x)^3)");
    check("Limit(ExpIntegralE(1,x)*x*Exp(x), x->Infinity)", //
        "1");
  }

  /**
   * WhittakerM through Hypergeometric1F1, HermiteH at Infinity.
   */
  @Test
  public void testWhittakerMHermiteHSeries() {
    check("Series(WhittakerM(3,1/2,x), {x,0,4})", //
        "x-3/2*x^2+19/24*x^3-11/48*x^4+O(x)^5");
    check("Series(WhittakerM(2,1,x), {x,0,3})", //
        "x^(3/2)-2/3*x^(5/2)+O(x)^(7/2)");
    check("SeriesCoefficient(WhittakerM(3,1/2,x), {x,0,2})", //
        "-3/2");
    check("Series(WhittakerM(3,1/2,x), {x,Infinity,4})", //
        "(x^3/6-x^2+x+O(1/x)^5)*E^(-x/2+O(1/x)^5)");
    // no expansion at Infinity is known
    check("Series(WhittakerM(1/5,1/2,x), {x,Infinity,3})", //
        "Series(WhittakerM(1/5,1/2,x),{x,Infinity,3})");
    // the exponent m+1/2 has to be known
    check("Series(WhittakerM(k,m,x), {x,0,2})", //
        "Series(WhittakerM(k,m,x),{x,0,2})");
    check("Series(HermiteH(v,x), {x,Infinity,2})", //
        "(2^v+((1-v)*v)/(2^(2-v)*x^2)+O(1/x)^3)*x^v");
    check("Series(HermiteH(4,x), {x,Infinity,2})", //
        "16*x^4-48*x^2+12+O(1/x)^3");
  }

  /** WhittakerW through HypergeometricU, which has to be a polynomial. */
  @Test
  public void testWhittakerWSeries() {
    check("Series(WhittakerW(3,3/2,x), {x,0,5})", //
        "-4*x^2+3*x^3-x^4+5/24*x^5+O(x)^6");
    check("Series(WhittakerW(5/2,0,x), {x,0,3})", //
        "2*Sqrt(x)-5*x^(3/2)+13/4*x^(5/2)+O(x)^(7/2)");
    check("Series(WhittakerW(2,1/2,3*x), {x,0,3})", //
        "-6*x+18*x^2-81/4*x^3+O(x)^4");
    check("SeriesCoefficient(WhittakerW(3,3/2,x), {x,0,4})", //
        "-1");
    check("Series(WhittakerW(3,1/2,x), {x,Infinity,3})", //
        "(x^3-6*x^2+6*x+O(1/x)^4)*E^(-x/2+O(1/x)^4)");
    // at 0 HypergeometricU which is no polynomial has a logarithm: no expansion is known
    check("Series(WhittakerW(1/5,1/2,x), {x,0,3})", //
        "Series(WhittakerW(1/5,1/2,x),{x,0,3})");
    // the asymptotic expansion E^(-x/2)*x^k*Sum(Pochhammer(1/2+m-k,j)*Pochhammer(1/2-m-k,j)/j!*(-x)^(-j))
    check("Series(WhittakerW(1/2,1/3,x), {x,Infinity,2})", //
        "(1/Sqrt(1/x)+Sqrt(1/x)/9-4/81*(1/x)^(3/2)+O(1/x)^(5/2))*E^(-x/2+O(1/x)^3)");
    // the exponent k has to be known
    check("Series(WhittakerW(k,1/3,x), {x,Infinity,2})", //
        "Series(WhittakerW(k,1/3,x),{x,Infinity,2})");
    // a large positive k needs more than 100 terms: no expansion
    check("Series(WhittakerW(301/2,1/3,x), {x,Infinity,2})", //
        "Series(WhittakerW(301/2,1/3,x),{x,Infinity,2})");
    // a negative k needs no extra terms
    check("Series(WhittakerW(-7/2,1/3,x), {x,Infinity,2})", //
        "((1/x)^(7/2)+O(1/x)^4)*E^(-x/2+O(1/x)^3)");
  }

  /** The asymptotic series of PolyGamma and HarmonicNumber at infinity. */
  @Test
  public void testSeriesPolyGammaInfinity() {
    check("Series(PolyGamma(0, x+2), {x, Infinity, 3})", //
        "Log(x)+3/(2*x)-13/(12*x^2)+1/x^3+O(1/x)^4");
    check("Series(PolyGamma(1, x), {x, Infinity, 5})", //
        "1/x+1/(2*x^2)+1/(6*x^3)-1/(30*x^5)+O(1/x)^6");
    check("Series(HarmonicNumber(x), {x, Infinity, 2})", //
        "EulerGamma+Log(x)+1/(2*x)-1/(12*x^2)+O(1/x)^3");
  }

  /**
   * A fractional power or logarithm of a vanishing base keeps the phase of its leading term, and
   * the inverse tangents keep the sign of their vanishing argument in the constant.
   */
  @Test
  public void testSeriesBranchPhaseOfLeadingTerm() {
    check("Series(Sqrt(x^5), {x,0,2})", //
        "(Sqrt(x^5)*x^(5/2))/x^(5/2)+O(x)^3");
    check("Series((x^4)^(1/3), {x,0,2})", //
        "((x^4)^(1/3)*x^(4/3))/x^(4/3)+O(x)^(7/3)");
    check("Series(Sqrt(x^2+3*x^3), {x,0,2})", //
        "(Sqrt(x^2)*x)/x+3/2*(Sqrt(x^2)*x^2)/x+O(x)^3");
    check("Series(Sqrt(x^5), {x,0,3}, Assumptions->x<0)", //
        "x^(5/2)+O(x)^(7/2)");
    check("Series(Log(1/x^3), {x,0,2})", //
        "Log(1/x^3)+O(x)^3");
    check("Series(Log(x^4+x^5), {x,0,2})", //
        "Log(x^4)+x-x^2/2+O(x)^3");
    check("Series(Log(x^4+x^5), {x,0,2}, Assumptions->x>0)", //
        "4*Log(x)+x-x^2/2+O(x)^3");
    check("Series(ArcCot(3*x), {x,0,2})", //
        "1/2*Pi*Sqrt(1/x^2)*x-3*x+O(x)^3");
    check("Series(ArcCot(3*x), {x,0,2}, Assumptions->x<0)", //
        "-Pi/2-3*x+O(x)^3");
    check("Series(ArcCoth(2*x), {x,0,2})", //
        "-1/2*Pi*Sqrt(-1/x^2)*x+2*x+O(x)^3");
    check("Series(ArcTanh(1/x^3), {x,0,2})", //
        "-1/2*Pi*Sqrt(-1/x^6)*x^3+O(x)^3");
    // an even power of x is negative on the imaginary axis
    check("Series(ArcTan(1/x^4), {x,0,2})", //
        "1/2*Pi*Sqrt(1/x^8)*x^4+O(x)^3");
    check("Series(ArcCoth(3*x^2), {x,0,2})", //
        "-1/2*Pi*Sqrt(-1/x^4)*x^2+3*x^2+O(x)^3");
    check("Series(Log(x^5), {x,0,2}, Assumptions->x<0)", //
        "I*Pi+5*Log(-x)+O(x)^3");
    // at -Infinity an odd root is the real one
    check("Series((t^3+3*t^2)^(1/3), {t,-Infinity,1})", //
        "t+1-1/t+O(1/t)^2");
    // Log(1/x) is not -Log(x) for a negative x
    check("Series(Log(1/(x+x^3)), {x,0,2})", //
        "Log(1/x)-x^2+O(x)^3");
    check("Series(Log(5/(x+x^2)), {x,0,1}, Assumptions->x>0)", //
        "Log(5)-Log(x)-x+O(x)^2");
    // on the negative side the logarithms are written with Log(-x) and cancel
    check("Series(Log(x^3)-3*Log(x)+x, {x,0,2}, Assumptions->x<0)", //
        "-I*2*Pi+x+O(x)^3");
  }

  @Test
  public void testSeriesOrderIsNoMachineInteger() {
    // an order which is no machine-sized integer is reported, the series stays as it is
    check("Check(Series(Sin(x), {x, 0, 3.5}), failed, Series::serlim)", //
        "failed");
    check("Check(Series(Tan(x), {x, 0, k}), failed, Series::serlim)", //
        "failed");
    check("Check(Series(E^x, {x, 0, 2}, {y, 0, -0.5}), failed, Series::serlim)", //
        "failed");
    check("Quiet(Series(Sin(x), {x, 0, 3.5}))", //
        "Series(Sin(x),{x,0,3.5})");
    check("Quiet(Series(Cosh(x), {x, 1, !4}))", //
        "Series(Cosh(x),{x,1,!4})");
    check("Check(Series(Sin(x), {x, 0, 3}), failed, Series::serlim)", //
        "x-x^3/6+O(x)^4");
  }

  @Test
  public void testNestedUnevaluatedSeries() {
    // a series in x which stayed unevaluated is expanded as the function it is a series of
    check("Quiet(Series(f(Series(Sin(x), {x, 0, k}), x), {x, 0, 1}))", //
        "f(0,0)+(Derivative(0,1)[f][0,0]+Derivative(1,0)[f][0,0])*x+O(x)^2");
    check("Quiet(Series(Exp(Series(Sin(x), {x, 0, k})), {x, 0, 3}))", //
        "1+x+x^2/2+O(x)^4");
    check("Quiet(Series(Series(Cos(2*x), {x, 0, k}), {x, 0, 2}))", //
        "1-2*x^2+O(x)^3");
    check("Quiet(Series(Cos(x), {x, 0, 2})*g(Series(E^x, {x, 0, k})))", //
        "g(1)+g'(1)*x+(-g(1)/2+1/2*(g'(1)+g''(1)))*x^2+O(x)^3");
    // a series in another variable is no function of x
    check("Quiet(Series(Series(Cos(y), {y, 0, k})*Sin(x), {x, 0, 3}))", //
        "Series(Cos(y),{y,0,k})*x-1/6*Series(Cos(y),{y,0,k})*x^3+O(x)^4");
  }

  @Test
  public void testSeriesFractionalOrderMessage() {
    // a fraction is no machine-sized integer order either
    check("Check(Series(Cos(t), {t, 0, 5/2}), tag, Series::serlim)", //
        "tag");
  }

  @Test
  public void testSeriesInSubexpression() {
    // the function expression Cos(y) is the expansion variable
    check("Series(Exp(Cos(y)), {Cos(y), 0, 3})", //
        "1+Cos(y)+Cos(y)^2/2+Cos(y)^3/6+O(Cos(y))^4");
    check("Normal(Series(1/(1-Cos(y)), {Cos(y), 0, 2}))", //
        "1+Cos(y)+Cos(y)^2");
    // the other functions of y are constants
    check("Series(Sin(y), {Cos(y), 0, 2})", //
        "Sin(y)");
    check("Normal(Series(Sin(y)+1/(1+Cos(y)), {Cos(y), 0, 2}))", //
        "1-Cos(y)+Cos(y)^2+Sin(y)");
    // a number is no variable
    check("Check(Series(y^2, {3, 0, 2}), tag, Series::ivar)", //
        "tag");
    check("Check(Series(y^2, {Sqrt(2), 0, 2}), tag, Series::ivar)", //
        "tag");
  }

  @Test
  public void testSeriesLeadingTermOrder() {
    // x -> x0 is the leading term of the expansion to the order 1 (or to the leading term)
    check("FullForm(Series(Cos(2*z), z -> 0))", //
        "SeriesData(z,0,List(1),0,2,1)");
    check("FullForm(Series(1+z^2+z^3, z -> 0))", //
        "SeriesData(z,0,List(1),0,2,1)");
    check("FullForm(Series(1+z+z^2, z -> 0))", //
        "SeriesData(z,0,List(1),0,1,1)");
    check("FullForm(Series(Cosh(z-2), z -> 2))", //
        "SeriesData(z,2,List(1),0,2,1)");
    check("FullForm(Series(z^3+z^5, z -> 0))", //
        "SeriesData(z,0,List(1),3,4,1)");
    check("FullForm(Series(Cos(2*z), {z, 0, 1}))", //
        "SeriesData(z,0,List(1),0,2,1)");
  }

  @Test
  public void testSeriesTimesShorterSeries() {
    // a series with fewer coefficients isn't taken for the other factor, so it isn't squared
    check("(1 + O(z)^5)*(2 + 3*z + z^2 + 5*z^4 + O(z)^5)", //
        "2+3*z+z^2+5*z^4+O(z)^5");
    check("(3 + z^2 + O(z)^5)^0", //
        "1");
    // a machine zero isn't an exact exponent
    check("(3 + z^2 + O(z)^5)^0.0", //
        "1+O(z)^5");
    check("(3 + z^2 + O(z)^5)^0*(1 - z + z^3 + O(z)^5)", //
        "1-z+z^3+O(z)^5");
    check("(1 + O(z)^5)*(1 + O(z)^5)*(1 + 2*z + O(z)^5)", //
        "1+2*z+O(z)^5");
  }
  /** Series at the poles of the trigonometric functions, not only at 0 and Pi/2. */
  @Test
  public void testSeriesAtTrigonometricPoles() {
    check("Series(Tan(z), {z,-Pi/2,1})", //
        "-1/(Pi/2+z)+1/3*(Pi/2+z)+O(Pi/2+z)^2");
    check("Series(Coth(z), {z,I*Pi,1})", //
        "1/(-I*Pi+z)+1/3*(-I*Pi+z)+O(-I*Pi+z)^2");
    check("Series(Csch(z), {z,I*Pi,1})", //
        "-1/(-I*Pi+z)+1/6*(-I*Pi+z)+O(-I*Pi+z)^2");
    check("SeriesCoefficient(Tan(z), {z,3*Pi/2,-1})", //
        "-1");
    check("SeriesCoefficient(Tan(z), {z,-Pi/2,1})", //
        "1/3");
    check("SeriesCoefficient(Coth(z), {z,I*Pi,1})", //
        "1/3");
    check("Residue(Tan(z), {z,-Pi/2})", //
        "-1");
    check("Residue(Tan(2*z), {z,-Pi/4})", //
        "-1/2");
    check("Residue(Coth(z), {z,I*Pi})", //
        "1");
    check("Residue(Tanh(z), {z,-I*Pi/2})", //
        "1");
    check("Residue(Csch(z), {z,I*Pi})", //
        "-1");
    check("Residue(Sech(z), {z,I*Pi/2})", //
        "-I");
  }

  /** The coefficients at a pole come from the Laurent series, not from derivatives. */
  @Test
  public void testSeriesCoefficientAtPole() {
    check("SeriesCoefficient(1/(z^2*(E^z-1)), {z,0,-1})", //
        "1/12");
    check("SeriesCoefficient(1/(z^2*(E^z-1)), {z,0,1})", //
        "-1/720");
    check("SeriesCoefficient(1/(z*(E^z-1)), {z,0,-1})", //
        "-1/2");
    check("SeriesCoefficient(1/(E^z-1), {z,0,-1})", //
        "1");
    check("SeriesCoefficient(E^z/(z-1)^2, {z,1,-2})", //
        "E");
    check("Residue(1/(z^2*(E^z-1)), {z,0})", //
        "1/12");
    check("Residue(1/(z*(E^z-1)^2), {z,0})", //
        "5/12");
    // a removable singularity
    check("SeriesCoefficient(Sin(z)/z, {z,0,2})", //
        "-1/6");
    // an essential singularity: an entire function of 1/z
    check("SeriesCoefficient(E^(1/z), {z,0,0})", //
        "1");
    check("Residue(E^(1/z), {z,0})", //
        "1");
  }

  @Test
  public void testSeriesCoefficientRationalDivision() {
    // one coefficient by power series division: the sparse denominator of high degree isn't
    // factored
    check("SeriesCoefficient(1/(1-3*(x+x^5+x^40)), {x,0,6})", //
        "747");
    check("SeriesCoefficient((2-x^3)/(1-x^2-5*x^100), {x,0,9})", //
        "-1");
    check("SeriesCoefficient(1/(1-7*Sum(x^k^3, {k,1,7})), {x,0,7})", //
        "823543");
    // 2^301 plus the two words of one part 300 and one part 1, of weight 2
    check("SeriesCoefficient(1/(1-2*x-x^300), {x,0,301})-2^301", //
        "4");
    // the order of the quotient is above n: no expansion
    check("SeriesCoefficient((x/(1-x))^500, {x,0,20})", //
        "0");
    check("SeriesCoefficient((x/(1-x))^500, {x,0,503})", //
        "20958500");
    check("SeriesCoefficient(1/(x^3*(1-2*x)), {x,0,-3})", //
        "1");
    check("SeriesCoefficient(1/(x^3*(1-2*x)), {x,0,-4})", //
        "0");
    check("SeriesCoefficient(x^2/(x-x^4), {x,0,7})", //
        "1");
    check("SeriesCoefficient(1/(1-x/3-x^2/5), {x,0,4})", //
        "241/2025");
    check("SeriesCoefficient(1/(1-a*x-x^2), {x,0,4})", //
        "1+3*a^2+a^4");
    // a nested quotient is expanded with truncated sums, products and powers
    check("SeriesCoefficient(1/(2 + x/(1 - x^2)^4 - 3*x^3/(1 + x)^2), {x,0,5})", //
        "67/64");
    // partitions into parts at most 9 at an order above 20000
    check("SeriesCoefficient(Product(1/(1 - x^j), {j, 1, 9}), {x, 0, 20500})", //
        "2150591241047994542500804");
    // a fast-growing coefficient at a high order
    check("IntegerLength(SeriesCoefficient(1/(1 - x - x^2), {x, 0, 60000}))", //
        "12540");
  }

  @Test
  public void testEllipticThetaNomeSeries() {
    check("Series(EllipticTheta(3, z, q), {q,0,4})", //
        "1+2*Cos(2*z)*q+2*Cos(4*z)*q^4+O(q)^5");
    check("Series(EllipticTheta(2, 0, q), {q,0,3})", //
        "2*q^(1/4)+2*q^(9/4)+O(q)^(13/4)");
    check("Series(EllipticTheta(3, 0, 2*x^2+x^3), {x,0,8})", //
        "1+4*x^2+2*x^3+32*x^8+O(x)^9");
    // sums of three squares
    check("Table(SeriesCoefficient(EllipticTheta(3, 0, x^2)^3, {x,0,n}), {n,0,12})", //
        "{1,0,6,0,12,0,8,0,6,0,24,0,24}");
    check("Table(SeriesCoefficient(EllipticTheta(4, 0, x)^2, {x,0,n}), {n,0,10})", //
        "{1,-4,4,0,4,-8,0,0,4,-4,8}");
    check("Table(SeriesCoefficient(QPochhammer(x, x)^2, {x,0,n}), {n,0,10})", //
        "{1,-2,-1,2,1,2,-2,0,-2,-2,1}");
    check("SeriesCoefficient(EllipticTheta(2, 0, x^4)^3, {x,0,3})", //
        "(8*(x^4)^(3/4))/x^3");
    // a nome with a fractional order
    check("Series(EllipticTheta(2, 0, Sqrt(t)), {t,0,4})", //
        "2*t^(1/8)+2*t^(9/8)+2*t^(25/8)+O(t)^(33/8)");
    check("Series(EllipticTheta(4, w, t^(2/3)), {t,0,3})", //
        "1-2*Cos(2*w)*t^(2/3)+2*Cos(4*w)*t^(8/3)+O(t)^(10/3)");
    check("Table(SeriesCoefficient(EllipticTheta(2, 0, Sqrt(t))/(2*t^(1/8))*(1+t), {t,0,n}), {n,0,7})", //
        "{1,2,1,1,1,0,1,1}");
    // a nome which doesn't vanish: the Taylor coefficient
    check("SeriesCoefficient(EllipticTheta(3, 0, 1/2+x), {x,0,1})", //
        "Derivative(0,0,1)[EllipticTheta][3,0,1/2]");
  }

  /** f(c*x) keeps the powers of c as powers, a power of a sum isn't split into a sum. */
  @Test
  public void testSeriesScaledArgumentPowers() {
    check("Series(Sinh(Sqrt(v+2)*x), {x,0,5})", //
        "Sqrt(2+v)*x+1/6*(2+v)^(3/2)*x^3+1/120*(2+v)^(5/2)*x^5+O(x)^6");
    check("Series(Cos(Sqrt(2-v)*x), {x,0,4})", //
        "1+1/2*(-2+v)*x^2+1/24*(2-v)^2*x^4+O(x)^5");
    // the factor of x cancels against the constant in front
    check("Series(Sqrt(Pi/3)*Erfi(Sqrt(v+1)*x/Sqrt(3))/Sqrt(v+1), {x,0,5})", //
        "2/3*x+2/27*(1+v)*x^3+1/135*(1+v)^2*x^5+O(x)^6");
  }

  /** The reciprocal of a series with polynomial coefficients stays polynomial in size. */
  @Test
  public void testSeriesReciprocalPolynomialCoefficients() {
    check("c=SeriesCoefficient(Series(1/(1-x-(v+1)*x^2-(v+1)^2*x^3/2), {x,0,40}), 40);" //
        + "(c/.v->1)-SeriesCoefficient(1/(1-x-2*x^2-2*x^3),{x,0,40})", //
        "0");
    check("c=SeriesCoefficient(Series(1/(1-Sinh(Sqrt(v+2)*x)/Sqrt(v+2)), {x,0,24}), 24)*24!;" //
        + "{c/.v->-1, SeriesCoefficient(Series(1/(1-Sinh(x)),{x,0,24}),24)*24!}", //
        "{10308367338903678098604032,10308367338903678098604032}");
  }

  /** The coefficient of a monomial of a polynomial in several variables. */
  @Test
  public void testSeriesCoefficientPolynomialMonomial() {
    check("SeriesCoefficient((1+x*y+y^2+x^2*z+z)^20, {x,0,10}, {y,0,8}, {z,0,5})", //
        "21471334560");
    check("SeriesCoefficient((c+x*y+y^2)^4, {x,0,2}, {y,0,4})", //
        "12*c");
    check("SeriesCoefficient((2+x-y/3)^5, {y,0,2}, {x,0,1})", //
        "40/3");
    check("SeriesCoefficient((1+x+y)^5, {x,0,-2}, {y,0,1})", //
        "0");
    check("SeriesCoefficient((1+x+y)^5, {x,0,7}, {y,0,1})", //
        "0");
    // only the terms within the orders are kept: a high power stays cheap
    check("SeriesCoefficient((1+x+y)^3000, {x,0,1}, {y,0,1})", //
        "8997000");
    // polynomial coefficients in other symbols
    check("SeriesCoefficient((c+x+y)^300, {x,0,1}, {y,0,1})", //
        "89700*c^298");
    check("SeriesCoefficient((a+b*x+y^2)^6, {x,0,2}, {y,0,4})", //
        "90*a^2*b^2");
    // other coefficients expand the polynomial
    check("SeriesCoefficient((Sin(a)+x+y)^4, {x,0,1}, {y,0,1})", //
        "12*Sin(a)^2");
  }

  @Test
  public void testSeriesCoefficientMultiIndex() {
    check("s=Series((1+x+y)/((1-2*x)*(1-y-y^2)), {x,0,3}, {y,0,3});SeriesCoefficient(s, {2,3})", //
        "26");
    check("s=Series((1+x+y)/((1-2*x)*(1-y-y^2)), {x,0,3}, {y,0,3});SeriesCoefficient(s, {0,0})", //
        "1");
    check("s=Series((1+x+y)/((1-2*x)*(1-y-y^2)), {x,0,3}, {y,0,3});SeriesCoefficient(s, {3,4})", //
        "Indeterminate");
    check("s=Series((1+x+y)/((1-2*x)*(1-y-y^2)), {x,0,3}, {y,0,3});SeriesCoefficient(s, {1})", //
        "3+5*y+8*y^2+13*y^3+O(y)^4");
    check("s=Series((1+x+y)/((1-2*x)*(1-y-y^2)), {x,0,3}, {y,0,3});SeriesCoefficient(s, {-1,2})", //
        "0");
    check("s=Series((1+x+y)/((1-2*x)*(1-y-y^2)), {x,0,3}, {y,0,3});SeriesCoefficient(s, {4,0})", //
        "Indeterminate");
  }

  /** A relation in the expansion variable is no term of the series. */
  @Test
  public void testRelationPlusSeries() {
    check("(Cos(x) + y == 1) + O(x)^3", //
        "O(x)^3+(1+y-x^2/2+O(x)^4==1)");
    check("Normal((Cos(q(s)) + q''(s) == 1) + O(q(s))^3)", //
        "1-q(s)^2/2+q''(s)==1");
    check("(Exp(x) - y < 1) + O(x)^2", //
        "(E^x-y<1)+O(x)^2");
    // a multiple of a relation is no term either
    check("3*(Sin(x) + y == 0) + O(x)^2", //
        "3*(y+Sin(x)==0)+O(x)^2");
    // a relation free of the variable is a coefficient
    check("(c == d) + O(x)^3", //
        "(c==d)+O(x)^3");
    check("((c == d) + O(x)^3) // FullForm", //
        "SeriesData(x,0,List(Equal(c, d)),0,3,1)");
  }

  /**
   * A sum over k whose terms have a growing order in x: only the terms below the expansion order
   * are expanded.
   */
  @Test
  public void testSeriesOfIndexedSum() {
    check("Series(Sum(x^(k^2)/(1-x)^k, {k,0,Infinity}), {x,0,8})", //
        "1+x+x^2+x^3+2*x^4+3*x^5+4*x^6+5*x^7+6*x^8+O(x)^9");
    check("Series(Sum(x^(2*k)/(1+x^k), {k,1,Infinity}), {x,0,9})", //
        "x^2-x^3+2*x^4-x^5+x^6-x^7+3*x^8-2*x^9+O(x)^10");
    // the q-Pochhammer symbol and the product are units
    check("Series(Sum(x^(k*(k+1)/2)/QPochhammer(x,x,k), {k,0,Infinity}), {x,0,8})", //
        "1+x+x^2+2*x^3+2*x^4+3*x^5+4*x^6+5*x^7+6*x^8+O(x)^9");
    check("Series(Sum(x^(k*(k-1))/Product(1-x^j, {j,1,k}), {k,1,Infinity}), {x,0,8})", //
        "1+x+2*x^2+2*x^3+3*x^4+3*x^5+5*x^6+5*x^7+7*x^8+O(x)^9");
    check("SeriesCoefficient(Sum(x^(k^2)/(1-x)^k, {k,0,Infinity}), {x,0,20})", //
        "131");
    // a q-Pochhammer symbol with a negative count has a pole: the terms before k=0 are added one
    // by one, the same as for the finite sum
    check("Series(Sum(x^(k+7)/QPochhammer(3*x,x,k), {k,-3,Infinity}), {x,0,2})", //
        "-18*x+6*x^2+O(x)^3");
    check("Series(Sum(x^(k+7)/QPochhammer(3*x,x,k), {k,-3,12}), {x,0,2})", //
        "-18*x+6*x^2+O(x)^3");
    check("Series(Sum(x^(k+2)/QPochhammer(2*x,x,k-3), {k,0,Infinity}), {x,0,3})", //
        "-4/x+2+2*x+x^2-x^3+O(x)^4");
    check("Series(Sum(x^(k+2)/QPochhammer(2*x,x,k-3), {k,0,14}), {x,0,3})", //
        "-4/x+2+2*x+x^2-x^3+O(x)^4");
    // unknown coefficients
    check("Series(Sum(g(k)*x^(3*k)/(1+x)^k, {k,1,Infinity}), {x,0,7})", //
        "g(1)*x^3-g(1)*x^4+g(1)*x^5+(-g(1)+g(2))*x^6+(g(1)-2*g(2))*x^7+O(x)^8");
    // the order of x^(k*m) isn't bounded for a symbolic m
    check("Series(Sum(x^(k*m)/(1-x^k), {k,1,Infinity}), {x,0,4})", //
        "Series(Sum(x^(k*m)/(1-x^k),{k,1,Infinity}),{x,0,4})");
    check("Series(Sum(x^(2*k)/(1+x^k), {k,1,5}), {x,0,12})", //
        "x^2-x^3+2*x^4-x^5+x^6-x^7+3*x^8-2*x^9+x^10-x^11+2*x^12+O(x)^13");
  }

  /**
   * A power like x^m with an exponent which is no rational number has no power series at a zero
   * or pole of its base: a power of x-x0 is kept like a constant, in front of the series of the
   * other factors.
   */
  @Test
  public void testSeriesIrregularPower() {
    check("Series(x^c*Cos(x), {x,0,4})", //
        "(1-x^2/2+x^4/24+O(x)^5)*x^c");
    check("Series(x^b, {x,0,5})", //
        "x^b");
    // the rational part of the exponent goes into the series
    check("Series(x^(b-1/3)/(1+x), {x,0,2})", //
        "(1/x^(1/3)-x^(2/3)+x^(5/3)+O(x)^(8/3))*x^b");
    check("Series(x^E*Sinh(x), {x,0,3})", //
        "(x+x^3/6+O(x)^4)*x^E");
    check("Series(x^E, {x,0,3})", //
        "x^E");
    check("Series((x-2)^b*Exp(x), {x,2,1})", //
        "(E^2+E^2*(-2+x)+O(-2+x)^2)*(-2+x)^b");
    check("Series(x^b, {x,Infinity,3})", //
        "x^b");
    check("x^b*(1+x+O(x)^3)", //
        "(1+x+O(x)^3)*x^b");
    // a function of x^b alone stays as it is, in a sum the other terms are expanded
    check("Series(1/(1+x^b), {x,0,3})", //
        "1/(1+x^b)");
    check("Series(x^b/(2-x^b), {x,0,3})", //
        "x^b/(2-x^b)");
    check("Series(Sum(x^(j*b), {j,1,Infinity}), {x,0,3})", //
        "x^b/(1-x^b)");
    check("Series(x^b+x^2, {x,0,3})", //
        "x^2+O(x)^4+x^b");
    // f^b = c^b*x^(p*b)*(f/(c*x^p))^b with the leading term c*x^p of f, also for a pole
    check("Series(Tan(x)^b, {x,0,3})", //
        "(1+1/3*b*x^2+O(x)^4)*x^b");
    check("Series(Csc(x)^b, {x,0,2})", //
        "(1+1/6*b*x^2+O(x)^3)*(1/x)^b");
    check("Series((3*x)^b*Cos(x), {x,0,2})", //
        "(3^b-1/2*3^b*x^2+O(x)^3)*x^b");
    check("Series((x+x^3)^b, {x,Infinity,4})", //
        "(1+b/x^2+((-1+b)*b)/(2*x^4)+O(1/x)^5)*x^(3*b)");
    check("Series(Sinh(x)^E, {x,0,3})", //
        "(1+1/6*E*x^2+O(x)^4)*x^E");
    // a negative leading coefficient: the power of the product can't be split
    check("Series((-Tan(x))^b, {x,0,3})", //
        "Series((-Tan(x))^b,{x,0,3})");
    check("Series(x^b*Cos(x*y), {x,0,2}, {y,0,2})", //
        "(1+(-y^2/2+O(y)^3)*x^2+O(x)^3)*x^b");
    // a base which doesn't vanish at the point
    check("Series((1+x)^b, {x,0,2})", //
        "1+b*x+1/2*(-1+b)*b*x^2+O(x)^3");
    check("Series((x*Cot(x))^b, {x,0,4})", //
        "1-1/3*b*x^2+1/90*b*(-7+5*b)*x^4+O(x)^5");
    check("Series(Cos(x)^b, {x,0,4})", //
        "1-1/2*b*x^2+1/24*(2*(-1+b)*b+b^2)*x^4+O(x)^5");
    // a removable singularity: the leading term c*x^p of the base decides
    check("Series(((1-Cos(x))/x)^b, {x,0,3})", //
        "(2^(-b)+(-b*x^2)/(3*2^(2+b))+O(x)^4)*x^b");
    check("Series((Sinh(x)/x-1)^b, {x,0,2})", //
        "(6^(-b)+(b*x^2)/(5*2^(2+b)*3^b)+O(x)^3)*(x^2)^b");
    check("Series((Sin(2*x)/x)^b, {x,0,2})", //
        "2^b-2/3*2^b*b*x^2+O(x)^3");
    // no power series
    check("SeriesCoefficient(x^b, {x,0,4})", //
        "SeriesCoefficient(x^b,{x,0,4})");
    check("SeriesCoefficient(x^b, {x,0,n})", //
        "SeriesCoefficient(x^b,{x,0,n})");
    check("SeriesCoefficient(x^E, {x,0,2})", //
        "SeriesCoefficient(x^E,{x,0,2})");
    check("SeriesCoefficient(1/(1+x^b), {x,0,3})", //
        "SeriesCoefficient(1/(1+x^b),{x,0,3})");
  }

  /** A sum over all integers or from -Infinity is the sum of the reflected summand. */
  @Test
  public void testSeriesOfSumFromNegativeInfinity() {
    check("Series(Sum((-1)^j*x^(j^2), {j,-Infinity,Infinity}), {x,0,9})", //
        "1-2*x+2*x^4-2*x^9+O(x)^10");
    check("Series(Sum(x^(j^2+2*j), {j,-Infinity,2}), {x,0,8})", //
        "1/x+2+2*x^3+2*x^8+O(x)^9");
  }

  /** A high power of x in a product doesn't raise the order of the other factors. */
  @Test
  public void testSeriesShiftedProduct() {
    check("Series(x^300/Product(1-x^j, {j,1,25}), {x,0,10})", //
        "O(x)^300");
    check("Series(x^30/((1-x)*(1-x^2)*(1-x^3)), {x,0,33})", //
        "x^30+x^31+2*x^32+3*x^33+O(x)^34");
  }

  @Test
  public void testSeriesBesselOfComposedArgument() {
    // the power series of BesselJ and BesselI composed with the series of the argument
    check("Normal(Series(BesselJ(0, Sqrt(z)), {z, 0, 3}))", //
        "1-z/4+z^2/64-z^3/2304");
    check("Series(BesselI(2, z), {z, 0, 6})", //
        "z^2/8+z^4/96+z^6/3072+O(z)^7");
    check("Series(BesselJ(-3, z), {z, 0, 7})", //
        "-z^3/48+z^5/768-z^7/30720+O(z)^8");
    check("Series(BesselJ(1, Sin(z)), {z, 0, 5})", //
        "z/2-7/48*z^3+73/1920*z^5+O(z)^6");
    check("Series(1/(5 - BesselI(0, 2*Sqrt(z))), {z, 0, 3})", //
        "1/4+z/16+z^2/32+31/2304*z^3+O(z)^4");
  }

  @Test
  public void testSeriesRationalParameterCoefficients() {
    // the coefficients are put over a common denominator
    check("Series((1 - y)/(1 - y + (y - 1)*z + (y - 1)^2*z^2/3), {z, 0, 3})", //
        "1+z+1/3*(2+y)*z^2+1/3*(1+2*y)*z^3+O(z)^4");
  }

  @Test
  public void testSeriesHighDegreeProduct() {
    // the factors are multiplied truncated at the order
    check("Series(Product(((1 - x^(2*k))/(1 - x^(2*k - 1)))^k, {k, 1, 40}), {x, 0, 12})", //
        "1+x+2*x^3+x^5+3*x^6+3*x^8+6*x^10+x^11+3*x^12+O(x)^13");
  }

  @Test
  public void testSeriesJumpAtPoint() {
    // the value at the point differs from the values next to it: no Taylor series
    check("Series(Floor(-x^2), {x, 0, 2})", //
        "-Ceiling(x^2+O(x)^3)");
    check("Series(Zeta(2, 3*x), {x, 0, 1})", //
        "Zeta(2,3*x+O(x)^2)");
    check("Series(Floor(x), {x, 1/2, 2})", //
        "O(-1/2+x)^3");
    check("Series(Zeta(2, 1 + x), {x, 0, 1})", //
        "Pi^2/6-2*Zeta(3)*x+O(x)^2");
  }

  @Test
  public void testPowerOfSeries() {
    check("(1 + z + O(z)^4)^(1/3)", //
        "1+z/3-z^2/9+5/81*z^3+O(z)^4");
    check("(1 + z + O(z)^4)^m", //
        "1+m*z+1/2*(-1+m)*m*z^2+1/6*(-2+m)*(-1+m)*m*z^3+O(z)^4");
    // Exp(exponent*Log(base))
    check("(1 + z + O(z)^4)^(z + O(z)^4)", //
        "1+z^2-z^3/2+5/6*z^4+O(z)^5");
    check("(3 + z + O(z)^3)^(z + O(z)^3)", //
        "1+Log(3)*z+(1/3+Log(3)^2/2)*z^2+O(z)^3");
    check("(1 + z + O(z)^4)^(1/z + O(z)^2)", //
        "E-1/2*E*z+11/24*E*z^2+O(z)^3");
    // an infinite exponent has no series
    check("(1 + z + O(z)^3)^Infinity", //
        "(1+z+O(z)^3)^Infinity");
    // a base vanishing at the point: powers of Log(z) in the coefficients
    check("(z + z^2 + O(z)^4)^(z + O(z)^4)", //
        "1+Log(z)*z+(1+Log(z)^2/2)*z^2+(-1/2+Log(z)+Log(z)^3/6)*z^3+O(z)^4");
    // z^m with a constant exponent is no series in integer powers
    check("(z + O(z)^4)^m", //
        "(z+O(z)^4)^m");
    check("(1 + 2*z + O(z)^4)^1.5", //
        "1+3.0*z+1.5*z^2-0.5*z^3+O(z)^4");
  }

  @Test
  public void testSeriesQuotientByPuiseuxPower() {
    // the numerator is expanded far enough for the requested order
    check("Series(Sin(Sqrt(z))/Sqrt(z), {z, 0, 2})", //
        "1-z/6+z^2/120+O(z)^3");
    check("Series(Sinh(Sqrt(z))/Sqrt(z), {z, 0, 3})", //
        "1+z/6+z^2/120+z^3/5040+O(z)^4");
  }

  @Test
  public void testSeriesEqualSidesOfEvenRoot() {
    // the two sides of z == 0 agree, even where their coefficients are written differently
    check("Series((3 - y)/(-y + Cosh(2*Sqrt(z))), {z, 0, 3})", //
        "(-3+y)/(-1+y)+(-2*(3-y)*z)/(1-y)^2+2/3*((-5-y)*(3-y)*z^2)/(-1+y)^3+4/45*((3-y)*(-\n"
            + "61-28*y-y^2)*z^3)/(1-y)^4+O(z)^4");
  }

  @Test
  public void testSeriesMonomialArgument() {
    // the series of f(y) with y -> c*z^k, logarithms included
    check("Series(BesselK(1, 3*z), {z, 0, 3})", //
        "1/(3*z)+1/4*(-3+6*EulerGamma-6*Log(2)+6*Log(3)+6*Log(z))*z+1/64*(-135+108*EulerGamma-\n"
            + "108*Log(2)+108*Log(3)+108*Log(z))*z^3+O(z)^4");
    check("Series(BesselK(0, z^3), {z, 0, 6})", //
        "-EulerGamma+Log(2)-Log(z^3)+1/4*(1-EulerGamma+Log(2)-Log(z^3))*z^6+O(z)^7");
  }

  @Test
  public void testResidueInexactRationalFunction() {
    // the point is a machine approximation of the pole I*Sqrt(3.5)
    check("Residue(1/(x^2+3.5), {x, I*Sqrt(3.5)})", //
        "I*(-0.267261)");
    check("Residue((2.0*x+1)/((x-0.5)*(x+1.5)), {x, 0.5})", //
        "1.0");
    // no pole near the point
    check("Residue(1/(x^2+3.5), {x, 2.0})", //
        "0");
  }

  @Test
  public void testResidueInexactPointNearPole() {
    // a pole close to the point, but not at it
    check("{Residue(1/(x-1.0000005), {x, 1}), Residue(1/(x-2.0*10^-7), {x, 0}), Residue(1/((x-2)*(x-2.000003)), {x, 2.000001})}", //
        "{0,0,0}");
    // a small residue keeps its digits
    check("{Residue(3.0*10^-12/(x-2), {x, 2.0}), Residue((3.0*10^-12+5*I)/(x-2), {x, 2})}", //
        "{3.*10^-12,3.*10^-12+I*5.0}");
    // a multiple root of an expanded denominator with machine coefficients
    check("{Residue(1/Expand((x-0.5)^2*(x+1.5)), {x, 0.5}), Residue(1/Expand((x-2.5)^3*(x+0.5)), {x, 2.5}), Residue(x/Expand((x-0.5)^2*(x+1.5)), {x, 0.52})}", //
        "{-0.25,0.037037,0}");
  }

  /** A coefficient which is too large for <code>Together</code> leaves no <code>Collect</code>. */
  @Test
  public void testPadeApproximantLargeCoefficients() {
    check("FreeQ(PadeApproximant(Log(2+Sin(3+x^2-x^3)),{x,0,{1,3}}),Collect)", //
        "True");
  }

  /** The constant term of the inner series cancels although it is a sum of nested radicals. */
  @Test
  @Tag(TestTags.SLOW)
  public void testComposeNestedRadicalConstant() {
    check("N(Normal(Series(Sin((-Sqrt(3)+2*Sqrt(2+x))/Sqrt(-1+Sqrt(5))),{x,0,3})))", //
        "0.833902+0.351022*x-0.212538*x^2+0.0294692*x^3");
    check("N(Coefficient(AsymptoticIntegrate(Sqrt(2+x)*ArcTan(2*x),x,{x,0,2}),x,2))", //
        "1.41421");
  }

  @Test
  public void testSeriesPowerInexactWholeExponent() {
    // a series without a constant term has integer powers, but no power 2.5
    check("Series(Tan(x), {x,0,4})^2.0", //
        "x^2+2/3*x^4+O(x)^6");
    check("Series(Tan(x), {x,0,4})^2.0===Series(Tan(x), {x,0,4})^2", //
        "True");
    check("Series(x-x^2, {x,0,3})^(-1.0)", //
        "1/x+1+x+O(x)^2");
    check("Series(1/x+3, {x,0,2})^2.0", //
        "1/x^2+6/x+9+O(x)^2");
    check("Series(1+3*x, {x,0,3})^2.0", //
        "1+6*x+9*x^2+O(x)^4");
    check("Series(x+x^2, {x,0,2})^2.5", //
        "(x+x^2+O(x)^3)^2.5");
  }
}
