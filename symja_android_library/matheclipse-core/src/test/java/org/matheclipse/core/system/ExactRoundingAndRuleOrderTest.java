package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Rounding functions of exact numbers with more digits than a machine number, the order of
 * conditional rules, the argument ranges of <code>NestWhile</code> and zeros in continued fractions.
 */
public class ExactRoundingAndRuleOrderTest extends ExprEvaluatorTestCase {

  @Test
  public void testRoundingAboveTheMachineRange() {
    // the last digits of Floor(10^400*Pi) are digits 381 to 400 of Pi
    check("Mod(Floor(10^400*Pi),10^20)", //
        "13841469519415116094");
    check("Floor(10^400*Pi)==Floor(10^10*(10^390*Pi))", //
        "True");
    check("Floor(-10^400*Pi)+Ceiling(10^400*Pi)", //
        "0");
    check("Ceiling(10^400*E)-Floor(10^400*E)", //
        "1");
    check("Mod(Round(10^400*Sqrt(2)),10^20)==Mod(Round(N(10^400*Sqrt(2),450)),10^20)", //
        "True");
    check("Mod(IntegerPart(2^2000*Pi),10^20)==Mod(Floor(2^2000*Pi),10^20)", //
        "True");
    check("Quotient(10^400*Pi,1)-Floor(10^400*Pi)", //
        "0");
    // a power of the golden ratio is next to a Lucas number
    check("Round(GoldenRatio^2500)-LucasL(2500)", //
        "0");
  }

  @Test
  public void testRoundingOfCancellingDifference() {
    // 100 digits cancel, more than the extra precision allows: no value instead of a wrong one
    check("Floor(10^10*(10^100*Pi-Floor(10^100*Pi)))===0", //
        "False");
    check("Block({$MaxExtraPrecision=1000},Floor(10^10*(10^100*Pi-Floor(10^100*Pi))))", //
        "8214808651");
  }

  @Test
  public void testRoundingOfLongExactNumbers() {
    // the digits of the exact numbers aren't extra precision
    check("Floor(10^9*(10^120*E-Floor(10^120*E)))-Mod(Floor(10^129*E),10^9)", //
        "0");
    check("Table(Floor(10^m*(10^n*Sqrt(7)-Floor(10^n*Sqrt(7))))-Mod(Floor(10^(m+n)*Sqrt(7)),10^m),"
        + "{n,{90,400}},{m,{3,40,150}})", //
        "{{0,0,0},{0,0,0}}");
    check("Round(10^3*(10^300*Pi-Floor(10^300*Pi)))==Round(10^303*Pi)-10^3*Floor(10^300*Pi)", //
        "True");
    // the sum is an integer
    check("Floor((1+Sqrt(2))^60+(1-Sqrt(2))^60)-Last(LinearRecurrence({2,1},{2,2},61))", //
        "0");
  }

  @Test
  public void testComparisonOfLongExactNumbers() {
    // the integer r is 10^m*x rounded down, x the fractional part of 10^n*Sqrt(11)
    check("Table(With({x=10^m*(10^n*Sqrt(11)-Floor(10^n*Sqrt(11))),"
        + "r=Mod(Floor(10^(m+n)*Sqrt(11)),10^m)},"
        + "{x>r,x<r+1,x>=r+1,x==r,x!=r,Sign(x-r),Sign(x-r-1),Positive(x)}),"
        + "{n,{30,200,400}},{m,{0,3}})//Flatten(#,1)&//Union", //
        "{{True,True,False,False,True,1,-1,True}}");
    // the rounding error of the sum is beyond the double range
    check("Table(Positive(10^60*(10^305*Sqrt(p)-Floor(10^305*Sqrt(p)))),{p,{3,7,11,13,17}})", //
        "{True,True,True,True,True}");
    check("Table(10^60*(10^305*Sqrt(p)-Floor(10^305*Sqrt(p)))==1,{p,{3,7,11,13,17}})", //
        "{False,False,False,False,False}");
    check("Sqrt(10^500+1)>10^250", //
        "True");
    check("10^300*Sqrt(5)*Sqrt(7)==10^300*Sqrt(35)", //
        "True");
  }

  @Test
  public void testRoundingOfMachineSizedValues() {
    check("Table(Floor(n*GoldenRatio),{n,1,12})", //
        "{1,3,4,6,8,9,11,12,14,16,17,19}");
    check("Floor(7/3+I*10^20*Pi)", //
        "2+I*314159265358979323846");
    check("Floor((3+Sqrt(5))^40+(3-Sqrt(5))^40)-2^40*LucasL(80)", //
        "0");
  }

  @Test
  public void testFactorialIsNoIteration() {
    // the iteration limit of the test engine is 500
    check("IntegerLength(1200!)", //
        "3176");
  }

  @Test
  public void testSpecificConditionalRuleFirst() {
    check("g(a_,b_):=p/;b>2;g(1,c_):=q/;c>2;{g(1,3),g(5,3),g(1,1)}", //
        "{q,p,g(1,1)}");
    // the condition of the second rule is the one of the first rule for a==5
    // the literal argument in the condition makes it another condition: the order of the definitions
    check("v(a_,b_):=p/;a>b;v(5,b_):=q/;5>b;{v(5,1),v(3,1)}", //
        "{p,p}");
    check("h(a_,b_):=p/;b>2;h(1,c_):=q/;c>3;{h(1,3),h(1,5)}", //
        "{p,p}");
  }

  @Test
  public void testNestWhileArgumentRange() {
    check("NestWhileList(f,x,False&,{3,1})", //
        "{x,f(x),f(f(x))}");
    check("NestWhileList(Mod(5*#+2,23)&,1,Length({##})<5&,{1,4},7)", //
        "{1,7,14,3,17,18,0,2}");
    check("NestWhileList(Mod(5*#+2,23)&,1,UnsameQ,{2,Infinity})===NestWhileList(Mod(5*#+2,23)&,1,UnsameQ,All)", //
        "True");
    check("NestWhile(#/2&,96,IntegerQ,{1,1})", //
        "3/2");
  }

  @Test
  public void testFromContinuedFractionWithZeros() {
    // 2+1/(7+1/(9+1/0))
    check("FromContinuedFraction({2,7,9,0})", //
        "15/7");
    check("FromContinuedFraction({3,0})", //
        "ComplexInfinity");
    check("FromContinuedFraction({0,0,2})", //
        "2");
  }

  @Test
  public void testSplitByWithoutFunction() {
    check("SplitBy({3,3,4})", //
        "SplitBy({3,3,4})");
    check("SplitBy({3,3,4},OddQ)", //
        "{{3,3},{4}}");
  }

  @Test
  public void testEmptyLogicalConnectives() {
    // the poles of the integrand are at complex points for every real t
    check("FreeQ(Integrate(1/(1+(1+x)^4),{x,0,t}),ConditionalExpression)", //
        "True");
  }
}
