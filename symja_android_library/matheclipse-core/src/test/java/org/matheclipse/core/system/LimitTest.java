package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.S;
import org.junit.jupiter.api.Tag;

/** Tests for DSolve */
public class LimitTest extends ExprEvaluatorTestCase {

  @Test
  public void testLimitAsymptoticRemainder() {
    // an exponent term beyond the probed order doesn't make the limit 0
    check("Limit(x^2*(Exp(2/x+3/x^4)-1-2/x), x->Infinity)", //
        "2");
    check("Limit(x^3*(Exp(1/x)*Exp(5/x^6)-1-1/x-1/(2*x^2)), x->Infinity)", //
        "1/6");
    // Stirling's series beyond its first term
    check("Limit(x*(Gamma(x+1)/(Sqrt(2*Pi*x)*(x/E)^x)-1), x->Infinity)", //
        "1/12");
    check("Limit(x^2*(x*Gamma(x)/(Sqrt(2*Pi*x)*(x/E)^x)-1-1/(12*x)), x->Infinity)", //
        "1/288");
    // the asymptotic series of Erfc and ExpIntegralE beyond their first terms
    check("Limit(x^4*(Sqrt(Pi)*x*E^(x^2)*Erfc(x)-1+1/(2*x^2)), x->Infinity)", //
        "3/4");
    check("Limit(x^3*(x*E^x*ExpIntegralE(3,x)-1+3/x-12/x^2), x->Infinity)", //
        "-60");
  }

  @Test
  public void testLimitHurwitzZetaAtInfinity() {
    // Zeta(s, x) ~ x^(1-s)/(s-1)
    check("{Limit(x^2*Zeta(3, x), x -> Infinity), Limit(x^(a - 1)*Zeta(a, x), x -> Infinity, Assumptions -> a > 1)}", //
        "{1/2,1/(-1+a)}");
    check("Limit(x^s*Zeta(s, x), x -> Infinity, Assumptions -> s > 1)", //
        "Infinity");
  }

  @Test
  public void testLimitFa() {
    check("Limit(0^x,x->Infinity)", //
        "0");
    check("Limit(f(a)^x,x->-Infinity)", //
        "ConditionalExpression(Infinity,Log(f(a))<0)");
    check("Limit((a+f(b)+2)^x,x->Infinity)", //
        "ConditionalExpression(Infinity,Log(2+a+f(b))>0)");
    check("Limit(f(a)^x,x->Infinity)", //
        "ConditionalExpression(Infinity,Log(f(a))>0)");
  }

  @Test
  public void testLimitIndeterminate() {
    check("Limit((-a^2+x+x^2+a)/(-a+x),x->a)", //
        "Indeterminate");

    // gitlab #107
    check("Limit(x^2-1/x-2, x->0)", //
        "Indeterminate");

    check("Limit(x^(-2/3),x->0)", //
        "Indeterminate");
    check("Limit(x^(-16/7),x->0)", //
        "Indeterminate");
  }

  @Test
  public void testLimitRationalCancel() {
    assertEquals(S.Indeterminate.isNumericFunction(true), false);
    // 0/0 form with symbolic constant must cancel: (x^2-a^2)/(x-a) -> x+a -> 2*a
    check("Limit((-a^2+x^2)/(-a+x),x->a)", //
        "2*a");
    check("Limit((x^2-a^2)/(x-a),x->a)", //
        "2*a");
    check("Limit((x^3-a^3)/(x-a),x->a)", //
        "3*a^2");
  }

  @Test
  public void testLimitExp() {
    check("Limit(1/Exp(-x + Exp(-x)) - Exp(x), x -> Infinity)", //
        "-1");
    // issue #931
    check("Limit((-1/E^x+E^x)/(E^x+E^(-x)),x -> Infinity)", //
        "1");
    check("Limit((-1+Sqrt(x))/Sqrt(-1+x), x -> Infinity)", //
        "1");
  }

  @Test
  public void testLimit() {
    check("Limit(Sin(1/x)^3,x->0)", //
        "Indeterminate");
    check("Limit(Sin(x)/x,x->Infinity)", //
        "0");

    check("Limit(a^(1/n),n->Infinity)", //
        "1");
    check("Limit((1+1/n)^n,n->Infinity)", //
        "E");
    check("Limit(Sin(x)/x,x->0)", //
        "1");


    check("Limit(Log(x+1)/x,x->Infinity)", //
        "0");
    check("Limit((E^x-1)/x,x->0)", //
        "1");
    check("Limit(Log(a,x)/x,x->Infinity)", //
        "0");

    check("Limit(a^x*x^p,x->Infinity)", //
        "ConditionalExpression(Infinity,p>0&&Log(a)>0)");
    check("Limit(x^p,x->Infinity)", //
        "ConditionalExpression(Infinity,p>0)");
    check("Limit(a^x,x->Infinity)", //
        "ConditionalExpression(Infinity,Log(a)>0)");

    check("Limit(SinIntegral(t*(1-w)),t->Infinity, Assumptions->w>1)", //
        "-Pi/2");
    check("Limit(t*(1-w),t->Infinity, Assumptions->w>1)", //
        "-Infinity");
    // check("Limit(-SinIntegral(t*(1-w))/2+SinIntegral(t*(1+w))/2,t->Infinity)", //
    // " ");

    check("Limit(7-2*x+4*x^2,x->Infinity)", //
        "Infinity");
    check("Limit(Sqrt(7-2*x+4*x^2),x->Infinity)", //
        "Infinity");
    check("Limit(1+2*x+Sqrt(7-2*x+4*x^2),x->Infinity)", //
        "Infinity");
    check("Limit((-6+6*x)/(1+2*x+Sqrt(7-2*x+4*x^2)),x->Infinity)", //
        "3/2");
    check("Limit(1-Sqrt(7-2*x+4*x^2)+2*x,x->Infinity)", //
        "3/2");


    check("Limit(x^2*Sin(1/x)^3,x->0)", //
        "0");
    check("Limit(x*Sin(1/x)^3,x->0)", //
        "0");
    check("Limit(Sin(1/x)^3,x->0)", //
        "Indeterminate");
    check("Limit(Abs(Sin(1/x)),x->0)", //
        "Indeterminate");
    check("Limit(x*Sin(1/x),x->0)", //
        "0");

    check("Limit(x^2*Sin(1/x),x->0)", //
        "0");

    check("Limit(Tan(9/7)^x,x->-Infinity)", //
        "0");
    check("Limit(Sin(1/7)^x,x->-Infinity)", //
        "Infinity");
    check("Limit(a^x,x->-Infinity)", //
        "ConditionalExpression(Infinity,Log(a)<0)");

    check("Limit(Tan(9/7)^x,x->Infinity)", //
        "Infinity");
    check("Limit(Sin(1/7)^x,x->Infinity)", //
        "0");
    check("Limit(a^x,x->Infinity)", //
        "ConditionalExpression(Infinity,Log(a)>0)");
    check("Limit((a+b+2)^x,x->Infinity)", //
        "ConditionalExpression(Infinity,Log(2+a+b)>0)");
    check("Limit(Gamma(1/t),t->Infinity)", //
        "Infinity");
    check("Limit(ArcTanh(x/Sqrt(4+3*x^2)) ,x->-Infinity)", //
        "-ArcTanh(1/Sqrt(3))");
    check("Limit(ArcTanh(x/Sqrt(4+3*x^2)) ,x->Infinity)", //
        "ArcTanh(1/Sqrt(3))");
    check("Limit(x/Sqrt(4+3*x^2) ,x->Infinity)", //
        "1/Sqrt(3)");
    check("Limit(x/Sqrt(4+3*x^2) ,x->-Infinity)", //
        "-1/Sqrt(3)");
    check("Limit((-x^2+1)/(x+2),x->Infinity)", //
        "-Infinity");
    check("Limit(Exp(2*x),x->-Infinity)", //
        "0");
    check("Limit((1+1/x)^x,x->Infinity)", //
        "E");
    check("Limit((1+2/x)^x,x->Infinity)", //
        "E^2");
    check("Limit((1+1/x)^(2*x),x->Infinity)", //
        "E^2");
    check("Limit((1+a*(1/x))^(b*x),x->(-Infinity))", //
        "E^(a*b)");
    check("Limit(-2*x,x->Infinity)", //
        "-Infinity");
    check("Limit((x^2+1)/(-x^3+1),x->Infinity)", //
        "0");
    check("Limit(1/x,x->0)", //
        "Indeterminate");
    check("Limit((Sin(x)-Tan(x))/(x^3),x->0)", //
        "-1/2");

    check("Limit((1+x)^(1/x),x->0)", //
        "E");
    check("Limit((x/(k+x))^x,x->Infinity)", //
        "E^(-k)");
    check("Limit(((a+x)/(b+x))^(c+x),x->Infinity)", //
        "E^(a-b)");
    check("Limit(((a+x)/(b+x))^(c+x),x->-Infinity)", //
        "E^(a-b)");
    check("Limit(((a+x)/(x))^(c+x),x->Infinity)", //
        "E^a");
    check("Limit(x^(a/x), x->Infinity)", //
        "ConditionalExpression(1,a∈Reals)");
    check("Limit(x^(4/x), x->Infinity)", //
        "1");

    check("Limit(Erf(x/Sqrt(2)),x->Infinity,Direction->Reals)", //
        "1");
    check("Limit(Erf(x/Sqrt(2)),x->-Infinity,Direction->Reals)", //
        "-1");
    check("Limit((Cosh(t)-1)/t^2,t->0)", //
        "1/2");
    check("Limit(Gamma(z,t),t->Infinity)", //
        "0");
    check("Limit(Gamma(z,t),t->0)", //
        "Gamma(z)");
    check("limit((1 - cos(x))/x^2, x->0)", //
        "1/2");
    check("limit((1 + 1/n)^n, n->infinity)", //
        "E");
    check("Limit((sin(x) - x)/x^3,x->0)", //
        "-1/6");

    check("Limit(Sqrt(x^2 - 1)/x, x->-Infinity)", //
        "-1");
    check("Limit(x/Sqrt(x^2 - 1), x->-Infinity)", //
        "-1");

    check("Limit((x^2) /(3*x), x->Infinity)", //
        "Infinity");

    check("Limit((x^2-1)/(x-1)^2, x->1)", //
        "Indeterminate");
    check("Limit((3*x^2-6)^(-1/3), x->-Infinity)", //
        "0");

    check("Limit(Cosh(x) , x->3)", //
        "Cosh(3)");
    check("Limit(x^3-4*x^2+6, x->-Infinity)", //
        "-Infinity");
    check("Limit(42, x->Infinity)", //
        "42");
    check("Limit(x^2-x^4, x->Infinity)", //
        "-Infinity");
    check("Limit((4*x^3-3*x+2)/(2*x^3+2*x-1), x->Infinity)", //
        "2");
    check("Limit((x^2-3*x+2)/(x^3+2*x-1), x->Infinity)", //
        "0");
    check("Limit(Sqrt(3*x-2), x->-Infinity) // FullForm", //
        "DirectedInfinity(Complex(0,1))");

    check("Limit((x-1)^2/(x^2-1), x->1)", //
        "0");
    check("Limit((x-1)/(x^2-1), x->1)", //
        "1/2");
    check("Limit((x^2-4)/(x-2), x->2)", //
        "4");
    check("Limit((x^3-1)/(x^2-1), x->1)", //
        "3/2");

    // adjust LimitRules.m if these 2 tests fails
    check("FullForm(x*(Sqrt(2*Pi*x)/(x!))^(1/x) )", //
        "Times(Power(Times(2, Pi), Times(Rational(1,2), Power(x, -1))), x, Power(Times(Power(x, Rational(1,2)), Power(Factorial(x), -1)), Power(x, -1)))");
    check("Limit(x*(Sqrt(2*Pi*x)/(x!))^(1/x), x->Infinity)", //
        "E");
    check("Limit(x/((x!)^(1/x)), x->Infinity)", //
        "E");

    check("Limit(x^(13+n),x->0)", //
        "ConditionalExpression(0,n>-13)");
    // check("Limit(x^(13+n)/a,x->0)", //
    // "");

    check("Limit(E^(3*x), x->a)", //
        "E^(3*a)");

    check("Limit((1+k/x)^x, x->Infinity)", //
        "E^k");
    check("Limit((1-1/x)^x, x->Infinity)", //
        "1/E");

    check("Limit(Log(x^y), x->0)", //
        "ConditionalExpression(-Infinity,y>0)");
    check("Limit(Log(y*x, b), x->1)", //
        "Log(b)/Log(y)");
    check("Limit(Log(y*x), x->0)", //
        "-Infinity");
    check("Limit(Log(x), x->Infinity)", //
        "Infinity");
    check("Limit(Log(x), x->-Infinity)", //
        "Infinity");
    check("Limit(Log(x), x -> 0)", //
        "-Infinity");
    check("Limit(x^x, x -> 0)", //
        "1");
    check("Limit(1/x, x -> Infinity, Direction->1)", //
        "0");
    check("Limit(1/x, x -> Infinity, Direction->-1)", //
        "0");
    check("Limit(1/x, x -> 0, Direction->1)", //
        "-Infinity");
    check("Limit(1/x, x -> 0, Direction->-1)", //
        "Infinity");

    // print additional message. Messages are typically suppressed in Limit() steps.
    check("1/0", //
        "ComplexInfinity");

    // check("Limit((4 - x), x -> 4)", "0");
    check("Limit(1/(4 - x), x -> 4)", //
        "Indeterminate");
    check("Limit(1/(x - 4), x -> 4)", //
        "Indeterminate");

    check("Infinity-1", //
        "Infinity");
    check("Limit(a+b+2*x,x->-Infinity)", //
        "-Infinity");
    check("Limit(a+b+2*x,x->Infinity)", //
        "Infinity");
    check("Limit(E^(-x)*Sqrt(x), x -> Infinity)", //
        "0");
    check("Limit(Sin(x)/x,x->0)", //
        "1");
    check("Limit(x*Sin(1/x),x->Infinity)", //
        "1");

    check("Limit(-x,x->Infinity)", //
        "-Infinity");
    check("Limit((1 + x/n)^n, n -> Infinity)", //
        "E^x");
    check("Limit((x^2 - 2*x - 8)/(x - 4), x -> 4)", //
        "6");
    check("Limit((x^3-1)/(2*x^3-3*x),x->Infinity)", //
        "1/2");
    check("Limit((x^3-1)/(2*x^3+3*x),x->Infinity)", //
        "1/2");

    check("Limit((2*x^3-3*x),x->Infinity)", //
        "Infinity");
    check("Limit((2*x^3+3*x),x->Infinity)", //
        "Infinity");

    check("Limit(E^x, x->Infinity)", //
        "Infinity");
    check("Limit(E^x, x->-Infinity)", //
        "0");
    check("Limit(a^x, x->0)", //
        "1");
    check("Limit(c*(x^(-10)), x->Infinity)", //
        "0");
  }

  @Test
  public void testLimitAbs() {
    check("Limit(x/Abs(x), x->0, Direction->-1)", //
        "1");
    check("Limit(x/Abs(x), x->0, Direction->1)", //
        "-1");
    check("Limit(Abs(x)/x, x->0, Direction->-1)", //
        "1");
    check("Limit(Abs(x)/x, x->0, Direction->1)", //
        "-1");
    check("Limit((y*x)/Abs(x), x->0)", //
        "Indeterminate");
    check("Limit((y*x)/Abs(x), x->0, Direction->1)", //
        "-y");
    check("Limit(x/Abs(x), x->0)", //
        "Indeterminate");

  }

  @Test
  public void testLimitDirectedInfinity() {
    // Approaching 0 from below turns x^n into (-1)^n * t^n, so a non-integer exponent leaves a
    // coefficient off the real axis and the magnitude diverges along that ray rather than towards
    // +/-Infinity. This used to stay unevaluated while the rational exponents below already worked.
    check("Limit(x^(-Pi), x->0, Direction->1)", //
        "DirectedInfinity((-1)^(-Pi))");
    check("Limit(x^(-Pi), x->0, Direction->\"FromBelow\")", //
        "DirectedInfinity((-1)^(-Pi))");
    // from above the coefficient is 1, so the ray is the positive real axis
    check("Limit(x^(-Pi), x->0, Direction->-1)", //
        "Infinity");
    // the two one-sided limits disagree, which is Indeterminate as for 1/x and Sign(x)
    check("Limit(x^(-Pi), x->0)", //
        "Indeterminate");
    // rational exponents keep answering as before
    check("Limit(x^(-2), x->0, Direction->1)", //
        "Infinity");
    check("Limit(x^(-3), x->0, Direction->1)", //
        "-Infinity");
    check("Limit(x^(-1/2), x->0, Direction->1)", //
        "-I*Infinity");
    check("Limit(1/x, x->0, Direction->1)", //
        "-Infinity");

    check("Limit(x^(-37/4),x->0 , Direction->1)", //
        "DirectedInfinity((-1)^(3/4))");
    // check("Limit(x^(-37/4),x->0)", //
    // "Indeterminate");
    check("Limit(x^(-37/4),x->0 , Direction->-1)", //
        "Infinity");

    check("Limit(x^(-2/3),x->0 , Direction->-1)", //
        "Infinity");
    check("Limit(x^(-2/3),x->0 , Direction->1)", //
        "DirectedInfinity(-(-1)^(1/3))");

    check("Limit(x^(-16/7),x->0 , Direction->-1)", //
        "Infinity");
    check("Limit(x^(-16/7),x->0 , Direction->1)", //
        "DirectedInfinity(-(-1)^(5/7))");
  }

  @Test
  public void testIssue230() {
    // github #230
    check("Limit((Sqrt(((t+4)*(t-2)^4))/((3*t)-6)^2),t->2) ", //
        "Sqrt(2/3)/3");
    check("Limit((((t+4)*(t-2)^4) /((3*t)-6)^4),t->2) ", //
        "2/27");
    check("Limit((((t+4)*(t-2)^4) /((3*t)-6) ),t->2) ", //
        "0");
    check("Limit(Sqrt(((t+4)*(t-2)^4)) ,t->2) ", //
        "0");
  }

  @Test
  public void testIssue184() {
    // issue #184
    check("N(Limit(tan(x),x->pi/2))", //
        "Indeterminate");

    check("Limit(Tan(x), x->Pi/2)", //
        "Indeterminate");
    check("Limit(Tan(x), x->Pi/2, Direction->1)", //
        "Infinity");
    check("Limit(Tan(x), x->Pi/2, Direction->-1)", //
        "-Infinity");
    check("Limit(Tan(x+3*Pi), x->Pi/2)", //
        "Indeterminate");
    check("Limit(Tan(x+3*Pi), x->Pi/2, Direction->1)", //
        "Infinity");
    check("Limit(Tan(x+3*Pi), x->Pi/2, Direction->-1)", //
        "-Infinity");
    check("Limit(Cot(x), x->0)", //
        "Indeterminate");
    check("Limit(Cot(x), x->0, Direction->1)", //
        "-Infinity");
    check("Limit(Cot(x), x->0, Direction->-1)", //
        "Infinity");
    check("Limit(Cot(x+Pi), x->0)", //
        "Indeterminate");
    check("Limit(Cot(x+Pi), x->0, Direction->1)", //
        "-Infinity");
    check("Limit(Cot(x+Pi), x->0, Direction->-1)", //
        "Infinity");
  }

  @Test
  public void testIssue115() {
    // github #115
    check("Limit(Sqrt(-4+2*x^2)/(4+3*x),x->Infinity)", //
        "Sqrt(2)/3");
    check("Limit((4+3*x)/Sqrt(-4+2*x^2),x->Infinity)", //
        "3/Sqrt(2)");
    check("Limit((4+3*x)^2/(-4+2*x^2),x->Infinity)", //
        "9/2");
  }

  @Test
  public void testIssue120() {
    // github #120
    check("Limit( x*Log(x) , x->0)", //
        "0");
    check("Limit(Log(x),x->0)", //
        "-Infinity");
    check("Limit(Log(x)^2,x->0)", //
        "Infinity");
    check("Limit(2*x-2*x*Log(x)+x*Log(x)^2, x->0)", //
        "0");
    check("Limit(E^(-x)*Sqrt(x), x -> Infinity)", //
        "0");
  }

  @Test
  public void testLimitIssue1001() {
    // github issue #1001
    check("Simplify(RealAbs(x + 2)/(x+2))", //
        "Piecewise({{-1,x<-2}},1)");
    check("Simplify(RealAbs(x - 2)/(x-2))", //
        "Piecewise({{-1,x<2}},1)");
    check("Limit(RealAbs(x + 2), x -> -2, Direction -> -1)", //
        "0");
    check("Limit(x + 2, x -> -2, Direction -> -1)", //
        "0");
    check("Limit(RealAbs(x + 2)/(x+2), x -> -2, Direction -> -1)", //
        "1");
    check("Limit(RealAbs(x + 2)/(x+2), x -> -2, Direction -> 1)", //
        "-1");
    check("Limit(RealAbs(x + 2)/(x+2), x -> -2)", //
        "Indeterminate");
  }

  @Test
  public void testLimitPiecewise001() {
    check("f(x_):=Piecewise({{2*x+3,x<5},{-x+12,x>5}});", //
        "");
    check("Limit(f[x], x -> 5)", //
        "Indeterminate");
    check("Limit(RealAbs(x + 2)/(x+2), x -> -2)", //
        "Indeterminate");


    check("Limit(f[x], x -> 5, Direction -> -1)", //
        "7");
    check("Limit(f[x], x -> 5, Direction -> 1)", //
        "13");
    check("Limit(f[x], x -> 5, Direction -> \"FromBelow\")", //
        "13");

  }

  @Test
  public void testLimitPiecewise002() {
    // a non-strict condition (x >= -1) is True AT the limit point but False everywhere strictly
    // below it, so it must not contribute to the limit from below
    check("f(x_) := Piecewise({{x, x < -1}, {x^2, x >= -1}}); Limit(f(x), x -> -1, Direction -> 1)", //
        "-1");
    check(
        "f(x_) := Piecewise({{x, x < -1}, {x^2, x >= -1}}); Limit(f(x), x -> -1, Direction -> -1)", //
        "1");
    check("f(x_) := Piecewise({{x, x < -1}, {x^2, x >= -1}}); Limit(f(x), x -> -1)", //
        "Indeterminate");
    check("g(x_) := Piecewise({{x^2, x < 0}, {x, x >= 0}}); Limit(g(x), x -> 0)", //
        "0");

    // the mirrored case: x <= -1 must not contribute to the limit from above
    check("Limit(Piecewise({{x, x <= -1}, {x^2, x > -1}}), x -> -1, Direction -> -1)", //
        "1");
    check("Limit(Piecewise({{x, x <= -1}, {x^2, x > -1}}), x -> -1, Direction -> 1)", //
        "-1");

    // a compound condition -1 <= x < 2 is an Inequality(...), not a plain comparison
    check("Limit(Piecewise({{x, x < -1}, {x^2, -1 <= x < 2}}), x -> -1, Direction -> 1)", //
        "-1");
    check("Limit(Piecewise({{x, x < -1}, {x^2, -1 <= x < 2}}), x -> -1, Direction -> -1)", //
        "1");
  }

  @Test
  public void testLimitIssue175() {
    // github #175
    check("Limit(((a^(1/x)+b^(1/x))/2)^x, x->Infinity)", //
        "Sqrt(a)*Sqrt(b)");
  }

  @Test
  public void testLimitLogOfVanishingPowerOneSided() {
    check("Limit(Log(x^4*Cos(x))-4*Log(x), x->0, Direction->-1)", //
        "0");
    check("Limit(ArcTan(1/(x+x^2))*Sqrt(x^2)/x, x->0, Direction->1)", //
        "Pi/2");
  }

  @Test
  public void testLimitIssue536() {
    // avoid endless recursion:
    check("Limit(Sqrt((4+x)/(4-x))-Pi/2,x->4)", //
        "Indeterminate");
    // TODO get 4*Pi
    check(
        "Limit((-4+x)*(Sqrt((4+x)/(4-x))-ArcTan(Sqrt((4+x)/(4-x)))+(-(4+x)*ArcTan(Sqrt((4+x)/(4-x))))/(4-x)),x->4)", //
        "4*Pi");

    // Issue 536
    check("Integrate(Sqrt((4+x)/(4-x)), x)", //
        "(-4+x)*Sqrt((4+x)/(4-x))+8*ArcTan(Sqrt((4+x)/(4-x)))");
    // "(-4+x)*(Sqrt(-1+8/(4-x))-ArcTan(Sqrt((4+x)/(4-x)))+(1-8/(4-x))*ArcTan(Sqrt((4+x)/(\n"
    // + "4-x))))");

    check("Limit(ArcTan(Sqrt((4 + x)/(4 - x))),x->4)", //
        "Pi/2");
    check("Limit(Sqrt((4 + x)/(4 - x)),x->4,Direction->1)", //
        "Infinity");
    check("Limit(Sqrt((4 + x)/(4 - x)),x->4,Direction->-1)", //
        "I*Infinity");
    check("Limit(Sqrt((4 + x)/(4 - x)),x->4,Direction->\"FromBelow\")", //
        "Infinity");
    check("Limit(Sqrt((4 + x)/(4 - x)),x->4,Direction->\"FromAbove\")", //
        "I*Infinity");
    check("Limit(ArcTan(Sqrt((4 + x)/(4 - x))),x->4,Direction->1)", //
        "Pi/2");
    check("Limit(ArcTan(Sqrt((4 + x)/(4 - x))),x->4,Direction->-1)", //
        "Pi/2");
  }

  @Test
  public void testLimitGruntzMRV() {
    check("Limit(((1/Abs(n)))^(1/n),n->Infinity)", //
        "1");

    // Classic Gruntz test: Exp(x) grows faster than x, so the inner term approaches -Infinity
    check("Limit(Exp(x - Exp(x)), x -> Infinity)", //
        "0");

    // L'Hopital loop traps (Gruntz handles these via MRV identification)
    check("Limit((Exp(x) + x) / (Exp(x) - x), x -> Infinity)", //
        "1");
    check("Limit((Exp(x) - x) / Exp(x), x -> Infinity)", //
        "1");

    // Extreme growth races (Exp vs Polynomial)
    check("Limit(Exp(x) / x^100, x -> Infinity)", //
        "Infinity");
    check("Limit(x^100 / Exp(x), x -> Infinity)", //
        "0");

    // Nested exponentials
    check("Limit(Exp(Exp(x)) / Exp(Exp(x-1)), x -> Infinity)", //
        "Infinity");
    check("Limit(Exp(Exp(x)) / Exp(Exp(x) + Exp(x)), x -> Infinity)", //
        "0");
    check("Limit(Exp(Exp(x) + x) / Exp(Exp(x)), x -> Infinity)", //
        "Infinity");

    // // Logarithm races (Logs grow slower than any polynomial)
    check("Limit(Log(x + 1) / Log(x), x -> Infinity)", //
        "1");
    check("Limit(Log(Log(x)) / Log(x), x -> Infinity)", //
        "0");
    check("Limit(Log(x)^100 / x, x -> Infinity)", //
        "0");

    // // Mixed growth classes
    check("Limit((Log(x) + Exp(x)) / (x + Exp(x)), x -> Infinity)", //
        "1");

    // // Sub-exponential growth
    check("Limit(Exp(Sqrt(x)) / x, x -> Infinity)", //
        "Infinity");
    check("Limit(Exp(Log(x)^2) / x, x -> Infinity)", //
        "Infinity");
  }

  /**
   * <code>(a1^x + ... + an^x)^(k/x) -> max(ai)^k</code>: a race between exponentials of the same
   * comparability class whose log-ratios are irrational, resolved through the leading w-power
   * rather than the (rational-exponent) series machinery.
   *
   * <p>
   * The two-base races with INTEGER bases; {@link #testLimitGruntzExponentRaceSlow()} carries the
   * wider and the transcendental-base ones.
   */
  @Test
  public void testLimitGruntzExponentRace() {
    check("Limit((3^x + 5^x)^(1/x), x -> Infinity)", //
        "5");
    check("Limit((2^x + 3^x)^(1/x), x -> Infinity)", //
        "3");
    // a constant factor on the slower base must not tip the race
    check("Limit((3*2^x + 5^x)^(1/x), x -> Infinity)", //
        "5");
    // exponent != 1/x: the result E^(3*Log(3)) has no auto-evaluation rule and has to be
    // collapsed to its closed form
    check("Limit((2^x + 3^x)^(3/x), x -> Infinity)", //
        "27");
    check("Limit((2^x + 5^x)^(2/x), x -> Infinity)", //
        "25");
  }

  /**
   * The heavier half of {@link #testLimitGruntzExponentRace()}: more than two bases, or a
   * transcendental base.
   *
   * <p>
   * The work sits in the {@code Cancel} of the mrv rewrite. The rewritten form carries a power
   * <code>w^(1-Log(b2)/Log(b1))</code> per base, {@code Cancel} calls {@code Factor}, and
   * {@code factorWithPolynomialHomogenization} hands the JAS integer factorizer one variable per
   * distinct irrational exponent - so the cost tracks the number of distinct bases, and a
   * transcendental base adds to it by making every log-ratio against an integer base irrational.
   * That {@code Cancel} cannot simply be skipped: dropping it for these shapes speeds the two-base
   * races up ~4x but makes the five-base race stop terminating.
   *
   * <p>
   * These are also the cases that exposed the runaway-cancellation bug in JAS's parallel gcd proxy
   * (see {@code GCDProxy.checkNotInterrupted} and
   * {@code GreatestCommonDivisorAbstract.checkInterrupted} in matheclipse-external): before that
   * fix they cost ~23s here and left ~170 spinning threads plus gigabytes of retained heap behind
   * in the shared surefire JVM, which stalled every test class that ran afterwards.
   */
  @Test
  public void testLimitGruntzExponentRaceSlow() {
    check("Limit((2^x + 3^x + 5^x + 7^x + 11^x)^(1/x), x -> Infinity)", //
        "11");
    check("Limit((E^x + 3^x)^(1/x), x -> Infinity)", //
        "3");
    check("Limit((E^(2*x) + 5^x)^(1/x), x -> Infinity)", //
        "E^2");
    check("Limit((Pi^x + 3^x)^(1/x), x -> Infinity)", //
        "Pi");
  }

  /**
   * Tower differences <code>E^g*(f(u + c*E^-g) - f(u))</code>: the vanishing shift has to survive
   * the cancellation of the two leading terms, which is what the mrv rewrite plus the series
   * expansion in <code>w</code> is for (Gruntz thesis 8.14).
   */
  @Test
  public void testLimitGruntzTowerShift() {
    check("Limit(E^x*(E^(1/x - E^-x) - E^(1/x)), x -> Infinity)", //
        "-1");
    check("Limit(E^x*(E^(1/x - 2*E^-x) - E^(1/x)), x -> Infinity)", //
        "-2");
    check("Limit(E^x*(E^(1/x - E^-x/2) - E^(1/x)), x -> Infinity)", //
        "-1/2");
    check("Limit(E^x*(E^(1/x + E^-x) - E^(1/x)), x -> Infinity)", //
        "1");
    check("Limit(E^(2*x)*(E^(1/x - 2*E^(-2*x)) - E^(1/x)), x -> Infinity)", //
        "-2");
    check("Limit(E^(3*x)*(E^(1/x - 5*E^(-3*x)) - E^(1/x)), x -> Infinity)", //
        "-5");

    // E^(E^(x + shift))/E^(E^x) -> E^(lim shift*E^x)
    check("Limit(E^(E^(x + 2*E^-x))/E^(E^x), x -> Infinity)", //
        "E^2");
    check("Limit(E^(E^(x - E^-x))/E^(E^x), x -> Infinity)", //
        "1/E");
    check("Limit(E^(E^(x + E^-x/3))/E^(E^x), x -> Infinity)", //
        "E^(1/3)");
    // a shift that vanishes FASTER than E^-x leaves nothing behind
    check("Limit(E^(E^(x + E^(-x^2)))/E^(E^x), x -> Infinity)", //
        "1");

    // the same shift through a trig/inverse-trig function: the derivative at the (converging)
    // argument decides, so Cos contributes 0 while Sin/Tan/ArcTan contribute the shift
    check("Limit(E^x*(Sin(1/x + 2*E^-x) - Sin(1/x)), x -> Infinity)", //
        "2");
    check("Limit(E^x*(Tan(1/x + E^-x) - Tan(1/x)), x -> Infinity)", //
        "1");
    check("Limit(E^x*(ArcTan(1/x + E^-x) - ArcTan(1/x)), x -> Infinity)", //
        "1");
    check("Limit(E^x*(Cos(1/x + E^-x) - Cos(1/x)), x -> Infinity)", //
        "0");
    check("Limit(E^(E^x)*(E^Sin(1/x + 2*E^(-E^x)) - E^Sin(1/x)), x -> Infinity)", //
        "2");
  }

  /** Nested Log growth classes, and Exp of a sub-polynomial Log expression against a power. */
  @Test
  public void testLimitGruntzLogNest() {
    check("Limit(Log(x^3 + x)/Log(x), x -> Infinity)", //
        "3");
    check("Limit(Log(Log(x^7))/Log(Log(x)), x -> Infinity)", //
        "1");
    check("Limit(E^(Log(x^2 + x)/Log(x)), x -> Infinity)", //
        "E^2");
    check("Limit(Log(x + Log(x)) - Log(x), x -> Infinity)", //
        "0");
    // the difference above vanishes like Log(x)/x, so this ratio is 1
    check("Limit(x*(Log(x + Log(x)) - Log(x))/Log(x), x -> Infinity)", //
        "1");

    check("Limit(E^(Sqrt(Log(x))*Log(Log(x))^2)/Sqrt(x), x -> Infinity)", //
        "0");
    check("Limit((Log(x))^100/x, x -> Infinity)", //
        "0");
    check("Limit(E^(Log(x)^(2/3))/x, x -> Infinity)", //
        "0");
    check("Limit(x/E^(Sqrt(Log(x))), x -> Infinity)", //
        "Infinity");
  }

  /** Logs of an argument which is negative on one side: -Log(u) is not Log(1/u) there. */
  @Test
  public void testLimitGruntzLogOfNegative() {
    check("Limit(x*Log(-Log(x))-Log(-Log(x)), x->1, Direction->\"FromAbove\")", //
        "0");
    check("Limit(x*Log(-Log(x))-Log(-Log(x)), x->1, Direction->\"FromBelow\")", //
        "0");
    check("Limit(x*Log(-Log(x))-Log(-Log(x)), x->1)", //
        "0");
  }

  /** Root differences at Infinity, and 0/0 root quotients at a finite point. */
  @Test
  public void testLimitGruntzRoots() {
    check("Limit(Sqrt(x^2 + 3*x) - x, x -> Infinity)", //
        "3/2");
    check("Limit((x^3 + x^2)^(1/3) - x, x -> Infinity)", //
        "1/3");
    check("Limit(Sqrt(x)*(Sqrt(x + 1) - Sqrt(x)), x -> Infinity)", //
        "1/2");
    check("Limit(((1 + 2*x)^3 - 1)/x, x -> 0)", //
        "6");
    check("Limit((Sqrt(x) - 1)/(x^(1/3) - 1), x -> 1)", //
        "3/2");
    check("Limit((x^4 - 1)/(x^7 - 1), x -> 1)", //
        "4/7");
  }

  /**
   * <code>Max</code>/<code>Min</code> is EQUAL to its dominant argument in a neighbourhood of the
   * limit point, so the limit is that argument's limit. Without the rewrite the direct substitution
   * degenerates (<code>Infinity*0</code>) and the series machinery differentiates <code>Max</code>
   * as an unknown smooth function.
   */
  @Test
  public void testLimitMaxMin() {
    check("Limit(x*Max(1/x, 2/x, 3/x), x -> Infinity)", //
        "3");
    check("Limit(Log(Max(E^x, E^(2*x)))/x, x -> Infinity)", //
        "2");
    check("Limit(x*Min(1/x, 2/x, 3/x), x -> Infinity)", //
        "1");
    check("Limit(Max(E^x, E^(2*x)), x -> Infinity)", //
        "Infinity");
    // arguments of different growth classes, and an x-free argument
    check("Limit(x*Max(1/x, 1/x^2), x -> Infinity)", //
        "1");
    check("Limit(Max(1, 1/x), x -> Infinity)", //
        "1");
    check("Limit(Max(x, Sin(x)), x -> Infinity)", //
        "Infinity");
    // the dominance flips with the approach direction
    check("Limit(x*Max(1/x, 2/x, 3/x), x -> -Infinity)", //
        "1");
    // arguments that cross infinitely often stay unresolved rather than being guessed
    check("Limit(Max(Sin(x), Cos(x)), x -> Infinity)", //
        "Indeterminate");
    check("Limit(Max(0, Sin(x)), x -> Infinity)", //
        "Indeterminate");
    check("Limit(Min(Sin(x), Cos(x))/x, x -> Infinity)", //
        "0");
    check("Limit(Max(3, Sin(x)), x -> Infinity)", //
        "3");
    // a parameter beyond the oscillation
    check("Limit(Max(c, Cos(x)), x -> Infinity)", //
        "ConditionalExpression(c,c>=1)");
    check("Limit(Min(c, 2*Sin(x)), x -> Infinity)", //
        "ConditionalExpression(c,c<=-2)");
    // inside an expression the extremum is its dominating argument, not its limit
    check("Limit(x*(Max(2-1/x, Sin(x))-2), x -> Infinity)", //
        "-1");
    check("Limit(x*(Min(-2+1/x, Sin(x))+2), x -> Infinity)", //
        "1");
    check("Limit(x*(Max(c-1/x, Sin(x))-c), x -> Infinity)", //
        "ConditionalExpression(-1,c>1)");
    // -1 where Sin(x)<1-1/x, near 0 where Sin(x) is near 1
    check("Limit(x*(Max(1-1/x, Sin(x))-1), x -> Infinity)", //
        "Limit(x*(-1+Max(1-1/x,Sin(x))),x->Infinity)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testGruntzSpecialFunctions() {
    check("Limit(Gamma(1/t),t->-Infinity)", //
        "-Infinity");

    check("Limit(x/Abs(x), x->0)", //
        "Indeterminate");
    // --- ID.Factorial ---
    // Standard polynomial reduction
    check("Limit((x+1)! / (x * x!), x -> Infinity)", //
        "1");
    // Factorial growth strictly dominates exponential growth
    // check("Limit(x! / E^x, x -> Infinity)", //
    // "Infinity");
    // Stirling's root extraction test
    check("Limit((x! / (x/E)^x)^(1/x), x -> Infinity)", //
        "1");

    // --- ID.Gamma ---

    check("Limit(Gamma(1/t)*Cos(Sin(1/t)),t->0)", //
        "Indeterminate");
    check("Limit(Gamma(1/t),t->Infinity)", //
        "Infinity");
    check("Limit(Gamma(1/t),t->-Infinity)", //
        "-Infinity");

    // // Gamma reduction with polynomial
    check("Limit(Gamma(x + 2) / (x^2 * Gamma(x)), x -> Infinity)", //
        "1");
    // Gamma fractional shift (requires deep Puiseux series bounding)
    check("Limit(Gamma(x + 1/2) / (Sqrt(x) * Gamma(x)), x -> Infinity)", //
        "1");
    // Gamma exponential competition
    check("Limit(Gamma(x) / E^(x * Log(x)), x -> Infinity)", //
        "0");
    // --- ID.Pochhammer ---
    // Pochhammer polynomial equivalence
    check("Limit(Pochhammer(x, 2) / x^2, x -> Infinity)", //
        "1");
    check("Limit(Pochhammer(x, 3) / x^3, x -> Infinity)", //
        "1");

    // Pochhammer fractional parameter

    check(
        "Limit(-1/2-1/(12*x)+1/(6+12*x)-Log(2*Pi)/2+Log((2*Pi)/(1/2+x))/2+x*Log(1/x)+Log(1/2+x)/2+x*Log(1/2+x), x -> Infinity)", //
        "0");
    check("Limit(Pochhammer(x, 1/2) / Sqrt(x), x -> Infinity)", //
        "1");

    // --- ID.PolyGamma ---
    // psi(x) ~ Log(x) - 1/(2x), so E^psi(x) ~ x
    check("Limit(E^(PolyGamma(0, x))/x, x->Infinity)", //
        "1");
    // psi-in-psi tower: psi(psi(x)) ~ Log(Log(x)) - 1/(2*Log(x)), so
    // E^psi(psi(x)) ~ Log(x) - 1/2 and E^(E^psi(psi(x))) ~ x/Sqrt(E). The vanishing
    // -1/(2x) of the inner expansion must NOT survive into the outer principal Log -
    // it strands the mrv rewrite and the heuristic fallback then overflows the stack.
    check("Limit(E^(E^(PolyGamma(0, PolyGamma(0, x))))/x, x->Infinity)", //
        "1/Sqrt(E)");
    // The 1/z^2 order still has to survive for a non-nested argument
    check("Limit(n^2*(PolyGamma(0, n+1) - Log(n) - 1/(2*n)), n->Infinity)", //
        "-1/12");
    // Log(x + 1/x) = Log(x) + 1/x^2 - ...: a vanishing summand of a non-nested argument
    // does contribute to the principal Log and must be kept
    check("Limit(x^2*(PolyGamma(0, x + 1/x) - Log(x) + 1/(2*x)), x->Infinity)", //
        "11/12");
    // FunctionExpand's reflection formula keys off the argument's CANONICAL sign, so
    // psi(Log(x) - 1/(2x)) - stored as psi(-1/(2x) + Log(x)) - was reflected onto the
    // divergent -Log(x) + 1/(2x) plus a Cot(Pi*divergent) no series can rank, and collapsed
    // to a false 0. A divergent digamma argument must reach Stirling unreflected.
    check("Limit(E^(PolyGamma(0, Log(x) - 1/(2*x)))/Log(x), x->Infinity)", //
        "1");
    check("Limit(E^(E^(PolyGamma(0, Log(x) - 1/(2*x))))/x, x->Infinity)", //
        "1/Sqrt(E)");

    // --- ID.LogGamma ---
    // LogGamma dominant growth term
    check("Limit(LogGamma(x) / (x * Log(x)), x -> Infinity)", //
        "1");
    // LogGamma structural equivalence
    check("Limit(LogGamma(x + 1) - LogGamma(x) - Log(x), x -> Infinity)", //
        "0");
    // LogGamma vs Log of Gamma
    check("Limit(LogGamma(x) / Log(Gamma(x)), x -> Infinity)", //
        "1");
    check("Limit((1 + Sinh(x))/E^x, x ->Infinity)", //
        "1/2");

    // --- ID.Erfc ---
    // Erfc(z) ~ E^(-z^2)/(z*Sqrt(Pi)) for z -> +Infinity. Neither Series nor Asymptotic supplies
    // that expansion, and x*Erfc(x)*E^(x^2) has no denominator for L'Hospital, so Limit has to
    // substitute the asymptotic form itself.
    check("Limit(x*Erfc(x)*E^(x^2), x -> Infinity)", //
        "1/Sqrt(Pi)");
    check("Limit(Erfc(x + 1/x)/Erfc(x), x -> Infinity)", //
        "1/E^2");
    check("Limit(Erfc(x + 3/x)/Erfc(x), x -> Infinity)", //
        "1/E^6");
    // Erfc(Infinity) used to stay unevaluated (the DirectedInfinity test sat behind an isReal()
    // guard), so Erfc(2*Infinity)/Erfc(Infinity) cancelled structurally to a wrong 1
    check("Limit(Erfc(x), x -> Infinity)", //
        "0");
    check("Limit(Erfc(x), x -> -Infinity)", //
        "2");
    check("Limit(Erfc(2*x)/Erfc(x), x -> Infinity)", //
        "0");

    // --- ID.ExpIntegralEi ---
    // Ei(x) ~ E^x/x
    check("Limit(x*ExpIntegralEi(x)*E^-x, x -> Infinity)", //
        "1");
    check("Limit(ExpIntegralEi(2*x)*E^(-2*x)*x, x -> Infinity)", //
        "1/2");
  }

  @Test
  public void testLimitSin() {
    check("Limit(Sin(1/x)+1/2*Cos(x), x->Infinity)", //
        "Indeterminate");
    check("Limit(2*Sin(1/x)+1/2*Cos(x), x->0)", //
        "Indeterminate");
    check("Limit(Sin(1/x), x->0)", //
        "Indeterminate");
  }

  /**
   * The sine and cosine integrals at infinity. This test was disabled while these were unresolved;
   * the leading-term overhaul resolves all of them except the symbolic-coefficient case noted
   * below.
   */
  @Test
  public void testLimitSinIntegral() {
    // a positive constant coefficient: plain Pi/2
    check("Limit(SinIntegral(3*t), t->Infinity)", //
        "Pi/2");

    // a negative constant coefficient flips the sign
    check("Limit(SinIntegral(-2*t), t->Infinity)", //
        "-Pi/2");

    // approaching from the other end flips it too, SinIntegral being odd
    check("Limit(SinIntegral(t), t->-Infinity)", //
        "-Pi/2");

    check("Limit(CosIntegral(t), t->Infinity)", //
        "0");
    // CosIntegral(t) = Ci(|t|) + I*Pi on the negative axis, and Ci vanishes at infinity
    check("Limit(CosIntegral(t), t->-Infinity)", //
        "I*Pi");

    // STILL UNRESOLVED: a symbolic coefficient needs the answer split on the sign of 1 + w,
    // i.e. ConditionalExpression(Pi/2, w > -1). This one does not terminate in reasonable time.
    // check("Limit(SinIntegral(t*(1+w)), t->Infinity)", //
    // "ConditionalExpression(Pi/2,w>-1)");
  }



  @Test
  public void testLimitBoundedBasePower() {
    /*
     * Bounded base raised to a divergent positive power. The base stays in [-1/2, 1/2] while 1/x^2
     * -> +Infinity, so |f| <= (1/2)^(1/x^2) -> 0.
     */
    check("Limit((Sin(1/x)/2)^(1/x^2), x -> 0)", //
        "0");
    check("Limit((Cos(1/x)/3)^(1/x^2), x -> 0)", //
        "0");
    // /* At Infinity the exponent -> 0, so f -> 1 (envelope must not fire). */
    check("Limit((Sin(1/x)/2)^(1/x^2), x -> Infinity)", //
        "1");
    /*
     * Base magnitude bound >= 1: (2 Sin[1/x])^(1/x^2) is unbounded, so no false 0. The base takes
     * negative values arbitrarily close to 0 while the exponent diverges, so the expression has no
     * limit - Indeterminate is how this engine reports that, as it does for Sin(1/x) at 0 above.
     */
    check("Limit((2 Sin(1/x))^(1/x^2), x -> 0)", //
        "Indeterminate");
    /*
     * Negative divergent exponent: the bound inequality flips and a vanishing base blows up. As
     * above, the limit does not exist and Indeterminate is the report for that.
     */
    check("Limit((Sin(1/x)/2)^(-1/x^2), x -> 0)", //
        "Indeterminate");
  }


  @Test
  public void testLimitIssue1420() {
    // Two-sided limit does not exist: the one-sided limits disagree (from below Pi/8, from above
    // -Pi/8), so with no Direction the result is Indeterminate (Wolfram Alpha: "limit only from
    // the left"). The radical retry must NOT adopt the from-below value here because the opposite
    // side resolves to a different real value - contrast testLimitIssue536 where the opposite side
    // stays unresolved.
    check(
        "Limit(1/4*x^2*(Pi-2*ArcSin(x))+1/4*(-1+x^2)*(x/Sqrt(1-x^2)-ArcTan(x/Sqrt(1-x^2))+(-x^2*ArcTan(x/Sqrt(1-x^2)))/(1-x^2)), x -> 1)", //
        "Indeterminate");
  }

  @Test
  public void testLimitStepFunctionsDirected() {
    check("Limit(Floor(x), x -> 2, Direction -> \"FromAbove\")", //
        "2");
    check("Limit(Floor(x), x -> 2, Direction -> \"FromBelow\")", //
        "1");
    check("Limit(Ceiling(x), x -> 2, Direction -> \"FromAbove\")", //
        "3");
    check("Limit(Sign(x), x -> 0, Direction -> \"FromAbove\")", //
        "1");
    check("Limit(Sign(x), x -> 0, Direction -> \"FromBelow\")", //
        "-1");
    check("Limit(UnitStep(x), x -> 0, Direction -> \"FromBelow\")", //
        "0");
    check("Limit(Abs(x) / x, x -> 0, Direction -> \"FromBelow\")", //
        "-1");
    check("Limit(Floor(x) + Pi, x -> 5 / 2, Direction -> \"FromBelow\")", //
        "2+Pi");
  }

  @Test
  public void testLimitStepFunctionsTwoSided() {
    // the two one-sided limits disagree at a jump
    check("Limit(Floor(x), x -> 2)", //
        "Indeterminate");
    check("Limit(Ceiling(x), x -> 2)", //
        "Indeterminate");
    check("Limit(Sign(x), x -> 0)", //
        "Indeterminate");
    check("Limit(UnitStep(x), x -> 0)", //
        "Indeterminate");
    check("Limit(FractionalPart(x), x -> 2)", //
        "Indeterminate");
    check("Limit(Round(x), x -> 5 / 2)", //
        "Indeterminate");
    check("Limit(Mod(x, 3), x -> 3)", //
        "Indeterminate");

    // continuous at the limit point - no jump there
    check("Limit(Floor(x), x -> 5 / 2)", //
        "2");
    check("Limit(Round(x), x -> 2)", //
        "2");
    // x^2+1 approaches 1 from above for both directions of x
    check("Limit(Floor(x^2 + 1), x -> 0)", //
        "1");
  }

  @Test
  public void testLimitHarmonicNumber() {
    // HarmonicNumber(n) = EulerGamma + PolyGamma(0, n+1); the asymptotic expansion is
    // Log(n) + EulerGamma + 1/(2*n) - 1/(12*n^2) + O(n^-4)
    check("Limit(HarmonicNumber(n) - Log(n), n -> Infinity)", //
        "EulerGamma");
    check("Limit(n * (HarmonicNumber(n) - Log(n) - EulerGamma), n -> Infinity)", //
        "1/2");
    check("Limit(n^2 * (HarmonicNumber(n) - Log(n) - EulerGamma - 1 / (2 * n)), n -> Infinity)", //
        "-1/12");
    check("Limit(HarmonicNumber(n), n -> Infinity)", //
        "Infinity");
    check("Limit(1 / HarmonicNumber(n), n -> Infinity)", //
        "0");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDiscreteLimit() {
    // an unresolvable sequence stays unevaluated. Clear(f) because testLimitPiecewise002 defines a
    // downvalue f(x_):=Piecewise(...) that outlives its test method - without it f(n) is already
    // substituted before DiscreteLimit sees its argument, depending on the test execution order.
    check("Clear(f); DiscreteLimit(f(n), n -> Infinity)", //
        "DiscreteLimit(f(n),n->Infinity)");
    check("DiscreteLimit(n / (n + 1), n -> Infinity)", //
        "1");
    check("DiscreteLimit((n / (n + 2)) * E^(-m / (m + 1)), {m -> Infinity, n -> Infinity})", //
        "1/E");

    // examples from the WMA reference page
    check("DiscreteLimit((3 * n^2) / (n^2 + 5), n -> Infinity)", //
        "3");
    check("DiscreteLimit(E^n, n -> -Infinity)", //
        "0");
    check("DiscreteLimit((-1)^n / n, n -> Infinity)", //
        "0");
    check("DiscreteLimit((1 + 1/n)^n, n -> Infinity)", //
        "E");
    check("DiscreteLimit(Fibonacci(n) / 2^n, n -> Infinity)", //
        "0");
  }

  @Test
  public void testDiscreteLimitInteger() {
    // integer-periodic arguments - the continuous Limit has to answer Indeterminate here
    check("DiscreteLimit(Sin(Pi*n), n -> Infinity)", //
        "0");
    check("DiscreteLimit(Cos(2*Pi*n), n -> Infinity)", //
        "1");
    // bounded oscillating sequences don't converge
    check("DiscreteLimit((-1)^n, n -> Infinity)", //
        "Indeterminate");
    check("DiscreteLimit((-1)^n * n, n -> Infinity)", //
        "Indeterminate");
  }

  @Test
  public void testDiscreteLimitMultivariate() {
    // {k1, ..., kn} -> {p1, ..., pn} form
    check("DiscreteLimit((n / (n + 2)) * E^(-m / (m + 1)), {m, n} -> {Infinity, Infinity})", //
        "1/E");
    // the limit variable doesn't occur in the sequence
    check("DiscreteLimit(a, n -> Infinity)", //
        "a");
  }

  @Test
  public void testDiscreteLimitErrors() {
    // only Infinity and -Infinity are valid limit points
    check("DiscreteLimit(n / (n + 1), n -> 2)", //
        "DiscreteLimit(n/(1+n),n->2)");
    check("DiscreteLimit(n / (n + 1), n)", //
        "DiscreteLimit(n/(1+n),n)");
    check("DiscreteLimit(n / (n + 1), 2 -> Infinity)", //
        "DiscreteLimit(n/(1+n),2->Infinity)");
  }

  @Test
  public void testLimitOscillatingSum() {
    // asymptotically independent phases: the sum reaches the whole interval-arithmetic sum of
    // the summand ranges
    check("Limit(Sin(x) + Sin(x^2), x -> Infinity)", //
        "Interval({-2,2})");
    check("Limit(Cos(x) + Cos(x^2), x -> Infinity)", //
        "Interval({-2,2})");
    check("Limit(Sin(x) + Cos(x^2), x -> Infinity)", //
        "Interval({-2,2})");
    check("Limit(Sin(x) + Sin(x^2) + Sin(x^3), x -> Infinity)", //
        "Interval({-3,3})");
    check("Limit(Sin(x) + Cos(x) + Sin(x^2), x -> Infinity)", //
        "Interval({-3,3})");
    check("Limit(2 * Sin(x) + Sin(x^2), x -> Infinity)", //
        "Interval({-3,3})");
    check("Limit(3 * Sin(x) + Sin(x^2), x -> Infinity)", //
        "Interval({-4,4})");

    // same oscillation rate - the summands stay phase-locked, so no range is reported
    check("Limit(Sin(x) + Cos(x), x -> Infinity)", //
        "Indeterminate");
    check("Limit(Sin(x) + Sin(2 * x), x -> Infinity)", //
        "Indeterminate");

    check("Limit(-((Pi - z) / Sin(z)), z -> Pi)", //
        "-1");
  }

  @Test
  public void testLimitPole() {
    // at a simple pole the one-sided limits are -Infinity and Infinity, so the two-sided limit
    // does not exist - substituting the limit point only reports ComplexInfinity, i.e. that a
    // pole is there, not a limit value
    check("Limit(Zeta(z), z -> 1)", //
        "Indeterminate");
    check("Limit(Gamma(z), z -> 0)", //
        "Indeterminate");
    check("Limit(Gamma(z), z -> -1)", //
        "Indeterminate");
    check("Limit(Csc(z), z -> 0)", //
        "Indeterminate");

    check("Limit(Zeta(z), z -> 1, Direction -> 1)", //
        "-Infinity");
    check("Limit(Zeta(z), z -> 1, Direction -> -1)", //
        "Infinity");
    check("Limit(Gamma(z), z -> 0, Direction -> 1)", //
        "-Infinity");
    check("Limit(Gamma(z), z -> 0, Direction -> -1)", //
        "Infinity");

    // an even-order pole approaches Infinity from both sides and keeps its limit
    check("Limit(1/z^2, z -> 0)", //
        "Infinity");
    check("Limit(1/(z-1)^2, z -> 1)", //
        "Infinity");

    // no pole at the limit point - direct substitution stays valid
    check("Limit(Gamma(z), z -> 1)", //
        "1");
    check("Limit(Zeta(z), z -> 2)", //
        "Pi^2/6");
    check("Limit(z*Gamma(z), z -> 0)", //
        "1");
  }

  @Test
  public void testSqrtOfSquareIsAbs() {
    // Sqrt(f^2) is Abs(f), not f. The series expansion flattens (f^2)^(1/2) to f^(2*1/2), which
    // silently picks the positive branch - these all used to come out as 1.
    check("Limit(Sqrt(x^2)/x, x->0)", //
        "Indeterminate");
    check("Limit(Sqrt(x^2)/x, x->0, Direction->1)", //
        "-1");
    check("Limit(Sqrt(x^2)/x, x->0, Direction->-1)", //
        "1");
    check("Limit(Sqrt(Sin(x)^2)/Sin(x), x->0)", //
        "Indeterminate");
    check("Limit(Sqrt(Sin(x)^2)/Sin(x), x->0, Direction->1)", //
        "-1");
    check("Limit(Sqrt(Sin(x)^2)/Sin(x), x->0, Direction->-1)", //
        "1");
    // the two sided limit of |Sin(x)|*Cot(x) does not exist, the one sided ones are -/+1
    check("Limit(Cot(x)*Sqrt(Sin(x)^2), x->0)", //
        "Indeterminate");
    check("Limit(-Cot(x)*Sqrt(Sin(x)^2), x->0, Direction->-1)", //
        "-1");
    check("Limit(-Cot(x)*Sqrt(Sin(x)^2), x->Pi, Direction->1)", //
        "1");

    // the answers agree with the Abs form, which was always right
    check("Limit(Abs(x)/x, x->0)", //
        "Indeterminate");
    check("Limit(Abs(x)/x, x->0, Direction->1)", //
        "-1");
    check("Limit(Abs(x)/x, x->0, Direction->-1)", //
        "1");

    // a radical which does not change sign at the limit point keeps its value
    check("Limit(Sqrt((x+5)^2)/(x+5), x->2)", //
        "1");
    check("Limit(Sqrt(x^2)/x, x->Infinity)", //
        "1");
    check("Limit(Sqrt(x^2)/x, x->-Infinity)", //
        "-1");
  }

  @Test
  public void testAbsBranchAtNonZeroPoint() {
    // the Abs rewrite is no longer restricted to Abs(x) at the point zero
    check("Limit(Abs(x-2)/(x-2), x->2, Direction->1)", //
        "-1");
    check("Limit(Abs(x-2)/(x-2), x->2, Direction->-1)", //
        "1");
    check("Limit(Abs(x-2)/(x-2), x->2)", //
        "Indeterminate");
    check("Limit(Abs(x^2-4)/(x-2), x->2, Direction->1)", //
        "-4");
    check("Limit(Abs(x^2-4)/(x-2), x->2, Direction->-1)", //
        "4");
    check("Limit(Abs(Sin(x))/x, x->0, Direction->1)", //
        "-1");
    check("Limit(Abs(Sin(x))/x, x->0, Direction->-1)", //
        "1");
    // an Abs whose argument keeps its sign at the point is not in the way
    check("Limit(Abs(x+5)/(x+5), x->2)", //
        "1");
  }

  @Test
  public void testRealAbsBranchMatchesAbs() {
    // RealAbs is the real valued twin of Abs which substAbs() and the derivative of Abs produce.
    // It has to answer exactly like Abs: the one sided rewrite has to reach it, and the two sided
    // limit has to keep the kink. Its derivative rule x/RealAbs(x) makes the Taylor expansion of
    // RealAbs(x) start with x, so RealAbs(x)/x used to come out as 1 both sided and Indeterminate
    // one sided - the opposite of the truth on both counts.
    check("Limit(RealAbs(x)/x, x->0)", //
        "Indeterminate");
    check("Limit(RealAbs(x)/x, x->0, Direction->1)", //
        "-1");
    check("Limit(RealAbs(x)/x, x->0, Direction->-1)", //
        "1");
    check("Limit(RealAbs(Sin(x))/Sin(x), x->0)", //
        "Indeterminate");
    check("Limit(RealAbs(Sin(x))/x, x->0, Direction->1)", //
        "-1");
    check("Limit(RealAbs(x-2)/(x-2), x->2, Direction->1)", //
        "-1");
    check("Limit(RealAbs(x-2)/(x-2), x->2, Direction->-1)", //
        "1");
    check("Limit(RealAbs(x-2)/(x-2), x->2)", //
        "Indeterminate");
    // RealAbs itself is continuous at the kink
    check("Limit(RealAbs(x), x->0)", //
        "0");
  }

  /** The JUnit setup method */
  @Override
  public void setUp() {
    super.setUp();
    Config.SHORTEN_STRING_LENGTH = 1024;
    Config.MAX_AST_SIZE = 1000000;
    EvalEngine.get().setIterationLimit(50000);
  }

  @AfterEach
  public void tearDown() throws Exception {
    // super.tearDown();
    Config.SHORTEN_STRING_LENGTH = 80;
  }

  /**
   * Differences of surds at infinity, where the two terms individually diverge and only their
   * conjugate combination is finite. Previously reached through a dedicated conjugate-multiplication
   * branch in {@code plusLimit}; kept as a regression guard now that the leading-term path resolves
   * them.
   */
  @Test
  public void testConjugateSurdLimits() {
    check("Limit(Sqrt(x^2+x)-x, x->Infinity)", //
        "1/2");
    check("Limit(Sqrt(x^2+3*x)-x, x->Infinity)", //
        "3/2");
    check("Limit(Sqrt(x+1)-Sqrt(x), x->Infinity)", //
        "0");
  }

  /**
   * Rational functions at infinity, decided by the degrees of numerator and denominator. Previously
   * reached through a dedicated polynomial-degree comparison.
   */
  @Test
  public void testRationalDegreeLimits() {
    check("Limit((3*x^2+1)/(2*x^2-5), x->Infinity)", //
        "3/2");
    check("Limit((x^2+1)/(x^3-1), x->Infinity)", //
        "0");
    check("Limit((x^3+1)/(x^2+1), x->Infinity)", //
        "Infinity");
    check("Limit((2*x^5-x)/(7*x^5+3), x->-Infinity)", //
        "2/7");
  }

  /**
   * Differences of two poles at a finite point, where each term diverges and the singular parts
   * cancel. Previously reached through a one-shot {@code Together} retry.
   */
  @Test
  public void testDifferenceOfPolesAtFinitePoint() {
    check("Limit(1/(x-1)-1/Log(x), x->1)", //
        "-1/2");
    check("Limit(1/Log(x)-1/(x-1), x->1)", //
        "1/2");
    check("Limit(1/x-1/Sin(x), x->0)", //
        "0");
  }

  /**
   * Nested Gamma logarithms, which grow like <code>g*Log(g)</code> with <code>g = Gamma(x)</code>.
   * Previously reached through a dedicated leading-Stirling substitution.
   */
  @Test
  public void testNestedGammaLogarithms() {
    check("Limit(Log(Gamma(Gamma(x))), x->Infinity)", //
        "Infinity");
    check("Limit(LogGamma(Gamma(x)), x->Infinity)", //
        "Infinity");
    check("Limit(Log(Gamma(Gamma(x)))/Gamma(x), x->Infinity)", //
        "Infinity");
  }

  /**
   * A negative Gamma-family expression at infinity. The Stirling shortcut evaluates
   * <code>Exp(Limit(Log(f)))</code>, which reconstructs <code>f</code> only for eventually positive
   * <code>f</code>: for a negative one the sign sits in the imaginary part of the logarithm
   * (<code>Log(-a) == Log(a) + I*Pi</code>) and a divergent limit swallows it. These all used to
   * come back with the sign flipped, e.g. <code>-Gamma(x) -&gt; Infinity</code>.
   */
  @Test
  public void testNegativeGammaFamilyAtInfinity() {
    check("Limit(-Gamma(x), x->Infinity)", //
        "-Infinity");
    check("Limit(E^(-Gamma(x)), x->Infinity)", //
        "0");
    check("Limit(1/E^Gamma(x), x->Infinity)", //
        "0");
    check("Limit(E^(-Factorial(x)), x->Infinity)", //
        "0");
    // the positive case must be unaffected
    check("Limit(Gamma(x), x->Infinity)", //
        "Infinity");
    check("Limit(E^(-LogGamma(x)), x->Infinity)", //
        "0");
  }

  /**
   * A constant base raised to a divergent exponent. Substituting Stirling for a Gamma inside an
   * exponent turns it into an exponential of an exponential, which used to grind indefinitely -
   * even though the exponent's own limit is immediate.
   */
  @Test
  public void testConstantBaseWithDivergentExponent() {
    check("Limit(E^Gamma(x)/E^x, x->Infinity)", //
        "Infinity");
    check("Limit(E^Factorial(x)/E^x, x->Infinity)", //
        "Infinity");
    check("Limit(E^(Gamma(x)-x), x->Infinity)", //
        "Infinity");
    // the decaying directions, and a base below one, must be unaffected
    check("Limit(E^(x-Gamma(x)), x->Infinity)", //
        "0");
    check("Limit((1/2)^x, x->Infinity)", //
        "0");
    check("Limit((1/2)^(-x), x->Infinity)", //
        "Infinity");
  }

  /**
   * An odd function that saturates at infinity, applied to a divergent argument whose direction is
   * a free parameter: the answer is the saturation value under the condition that the parameter is
   * positive, the same shape the engine already produced for <code>b^x</code>. ArcTan and Tanh
   * saturate along every direction of the right half plane, so their condition is on the real part.
   */
  @Test
  public void testSaturatingFunctionsWithSymbolicDirection() {
    check("Limit(SinIntegral(t*(1+w)), t->Infinity)", //
        "ConditionalExpression(Pi/2,w>-1)");
    check("Limit(SinIntegral(c*t), t->Infinity)", //
        "ConditionalExpression(Pi/2,c>0)");
    check("Limit(ArcTan(c*t), t->Infinity)", //
        "ConditionalExpression(Pi/2,Re(c)>0)");
    check("Limit(Erf(c*t), t->Infinity)", //
        "ConditionalExpression(1,c>0)");
    check("Limit(Tanh(c*t), t->Infinity)", //
        "ConditionalExpression(1,Re(c)>0)");
    // a known sign still gives a plain answer
    check("Limit(SinIntegral(3*t), t->Infinity)", //
        "Pi/2");
    check("Limit(ArcTan(-t), t->Infinity)", //
        "-Pi/2");
  }

  /**
   * A difference of poles with a SYMBOLIC exponent. Both terms diverge at 1 and their singular
   * parts cancel, leaving n/2. The cancellation is only visible to a series expansion, and the
   * leading coefficients cancel symbolically rather than syntactically.
   */
  @Test
  public void testSymbolicExponentDifferenceOfPoles() {
    check("Limit((n+1)*x^(n+1)/(x^(n+1)-1) - x/(x-1), x->1)", //
        "n/2");
    // the concrete instances it generalizes
    check("Limit(4*x^4/(x^4-1) - x/(x-1), x->1)", //
        "3/2");
    check("Limit(3*x^3/(x^3-1) - x/(x-1), x->1)", //
        "1");
  }

  /**
   * Functions with jump discontinuities. Substituting the limit point reports the value AT the
   * point, which at a jump is not the value approached from either side - these all used to answer
   * with that value. Away from a jump the same functions are continuous and must keep working.
   */
  @Test
  public void testJumpDiscontinuities() {
    // KroneckerDelta and DiscreteDelta are zero except at one point: a removable discontinuity,
    // so the limit exists and is 0 rather than the spike value 1
    check("Limit(KroneckerDelta(x), x->0)", //
        "0");
    check("Limit(DiscreteDelta(x), x->0)", //
        "0");
    // SawtoothWave is the fractional part, so it jumps at every integer
    check("Limit(SawtoothWave(x), x->1)", //
        "Indeterminate");
    // these have no one-sided rewrite, so they stay unevaluated rather than claim a value
    check("Limit(UnitBox(x), x->1/2)", //
        "Limit(UnitBox(x),x->1/2)");
    check("Limit(PrimePi(x), x->2)", //
        "Limit(PrimePi(x),x->2)");
    check("Limit(Boole(x>0), x->0)", //
        "Limit(Boole(x>0),x->0)");

    // AWAY from a jump every one of them is continuous and the limit is the value there
    check("Limit(UnitBox(x), x->0)", //
        "1");
    check("Limit(PrimePi(x), x->5/2)", //
        "1");
    check("Limit(SawtoothWave(x), x->1/2)", //
        "1/2");
    check("Limit(Floor(x), x->3/2)", //
        "1");
    check("Limit(Ceiling(x), x->3/2)", //
        "2");
    check("Limit(Mod(x,2), x->1/2)", //
        "1/2");
    check("Limit(Sign(x), x->3)", //
        "1");
  }

  /**
   * Rational functions carrying a very large exponent. Leaf count says these are tiny - eleven
   * leaves for the first one - so every size-based gate waves them through, and then the work
   * explodes: expanding <code>(1+t)^20000</code> wants 20000!, and decomposing the quotient into
   * partial fractions takes seconds. Both are avoidable; the limit is just the exponent.
   */
  @Test
  @Tag(TestTags.SLOW)
  public void testLargeExponentRationalLimits() {
    check("Limit((x^20000-1)/(x-1), x -> 1)", //
        "20000");
    check("Limit((x^1000-1)/(x-1), x -> 1)", //
        "1000");
    // exactly at the iteration limit that used to abort the whole evaluation
    check("Limit((x^512-1)/(x-1), x -> 1)", //
        "512");
    check("Limit((1-x^5000)/(1-x), x -> 1)", //
        "5000");
    // a higher-degree denominator divides the answer
    check("Limit((x^20000-1)/(x^2-1), x -> 1)", //
        "10000");
    check("Limit((x^1000-1)/(x^10-1), x -> 1)", //
        "100");
    // the small cases this generalizes must be unchanged
    check("Limit((x^3-1)/(x-1), x -> 1)", //
        "3");
    check("Limit((x^100-1)/(x-1), x -> 1)", //
        "100");
  }

  /**
   * Limits which depend on assumptions about the parameters, and limits which came out wrong or
   * with an "Indeterminate expression" message without them.
   */
  @Test
  public void testLimitWithAssumptions() {
    // Abs of a complex valued argument is not the argument
    check("Limit(Abs(t+3*I)-t, t->Infinity)", //
        "0");
    check("Limit(t*(Abs(t+I*b)-t), t->Infinity, Assumptions->Element(b,Reals))", //
        "b^2/2");
    check("Limit(Abs(t+I*b)-t, t->Infinity)", //
        "-Im(b)");
    check("Limit(Abs(3*t+I)/t, t->-Infinity)", //
        "-3");
    // a symbolic point which is assumed to be an integer is a jump
    check("Limit(Floor(t), t->k, Direction->\"FromBelow\", Assumptions->Element(k,Integers))", //
        "-1+k");
    check("Limit(Ceiling(t), t->k, Direction->\"FromAbove\", Assumptions->Element(k,Integers))", //
        "1+k");
    check("Limit(Floor(t)+Ceiling(t), t->k, Direction->\"FromBelow\", Assumptions->Element(k,Integers))", //
        "-1+2*k");
    check("Limit(FractionalPart(t), t->k, Direction->\"FromBelow\", Assumptions->Element(k,Integers)&&k>0)", //
        "1");
    check("Limit(Floor(t), t->4, Direction->\"FromBelow\")", //
        "3");
    // a step function of an argument which runs to infinity lies between two bounds
    check("Limit(Floor(t)/t, t->Infinity)", //
        "1");
    check("Limit(Floor(t/b)*b/t, t->Infinity, Assumptions->b>0)", //
        "1");
    check("Limit(t/Ceiling(3*t+2), t->-Infinity)", //
        "1/3");
    check("Limit(t*Floor(5/t), t->0)", //
        "5");
    // the bounds give different limits
    check("Limit(Floor(t)-t, t->Infinity)", //
        "Indeterminate");
    // an exponent which runs to infinity in a symbolic direction
    check("Limit(Exp(-s*t), t->Infinity, Assumptions->Re(s)>0)", //
        "0");
    check("Limit(Exp(I*s*t), t->Infinity, Assumptions->Im(s)>0)", //
        "0");
    // a symbolic base below 1
    check("Limit(b^t, t->Infinity, Assumptions->0<b<1)", //
        "0");
    check("Limit(b^t, t->-Infinity, Assumptions->0<b<1)", //
        "Infinity");
    check("Limit(t*b^t, t->Infinity, Assumptions->0<b<1)", //
        "0");
    // a Bessel function as a factor: its leading term
    check("Limit(BesselJ(b,t)/t^b, t->0, Direction->\"FromAbove\", Assumptions->b>0)", //
        "1/(2^b*Gamma(1+b))");
    check("Limit(BesselY(b,t)*t^b, t->0, Direction->\"FromAbove\", Assumptions->b>0)", //
        "(-2^b*Gamma(b))/Pi");
    check("Limit(BesselY(3,t)*t^3, t->0, Direction->\"FromAbove\")", //
        "-16/Pi");
    check("Limit(BesselK(2,t)*t^2, t->0, Direction->\"FromAbove\")", //
        "2");
    check("Limit(Sqrt(t)*BesselI(3,t)/Exp(t), t->Infinity)", //
        "1/Sqrt(2*Pi)");
    check("Limit(Sqrt(t)*BesselK(b,t)*Exp(t), t->Infinity, Assumptions->Element(b,Reals))", //
        "Sqrt(Pi/2)");
    check("Limit(BesselI(2,t)/BesselI(1,t), t->Infinity)", //
        "1");
    // a limit which holds under a condition
    check("Limit(t^b*Log(t), t->0, Direction->\"FromAbove\")", //
        "ConditionalExpression(0,b>0)");
    // a factor which is 0 does not remove the condition of the other factor
    check("Limit(t^b*Sin(t), t->0, Direction->\"FromAbove\")", //
        "ConditionalExpression(0,b>0)");
    check("Limit(t^b*Sin(t), t->0, Direction->\"FromAbove\", Assumptions->b>0)", //
        "0");
    // a Bessel function inside of a sum: more than the leading term
    check("Limit(BesselI(0,t)-Exp(t)/Sqrt(2*Pi*t), t->Infinity)", //
        "Infinity");
    check("Limit(t*(Sqrt(2*Pi*t)*BesselI(0,t)/Exp(t)-1), t->Infinity)", //
        "1/8");
    check("Limit(BesselI(1,t)-BesselI(0,t), t->Infinity)", //
        "-Infinity");
    // a power on the way to the step function, with a base which runs to infinity
    check("Limit(Round(t)^2/t^2, t->Infinity)", //
        "1");
    check("Limit(Floor(t)^3/t^3, t->Infinity)", //
        "1");
    check("Limit((Floor(t)-t+1/2)^2, t->Infinity)", //
        "Indeterminate");
    // an integer point of unknown sign
    check("Limit(FractionalPart(t), t->k, Direction->\"FromBelow\", Assumptions->Element(k,Integers))", //
        "Piecewise({{1,k>0}},0)");
    check("Limit(FractionalPart(t), t->k, Direction->\"FromAbove\", Assumptions->Element(k,Integers))", //
        "Piecewise({{-1,k<0}},0)");
    // the generic order
    check("Limit(BesselJ(b,t)/t^b, t->0)", //
        "1/(2^b*Gamma(1+b))");
    check("Limit(t*Floor(b/t), t->0, Assumptions->Element(b,Reals))", //
        "b");
    check("Limit(t^b*Log(t), t->0, Direction->\"FromAbove\", Assumptions->b>0)", //
        "0");
  }

  /**
   * Sums of infinities in complex directions, PolyLog at infinity, the logarithmic branch points
   * of ExpIntegralEi and CosIntegral at 0.
   */
  @Test
  public void testInfinitiesAndBranchPoints() {
    // each PolyLog grows like Log(x)^2, the difference like Log(x)
    check("Limit(PolyLog(2,-4*I*x)-PolyLog(2,-5*I*x), x->Infinity)", //
        "Infinity");
    check("Limit(PolyLog(2,4*x)-PolyLog(2,5*x), x->Infinity)", //
        "Infinity");
    check("PolyLog(2,-3*I*Infinity)", //
        "-Infinity");
    check("PolyLog(3,I*Infinity)", //
        "-Infinity");
    // infinities in different directions
    check("-I*Infinity+I*Infinity", //
        "Indeterminate");
    check("Infinity+I*Infinity", //
        "Indeterminate");
    check("5+I*Infinity", //
        "I*Infinity");
    check("I*Infinity+2*I*Infinity", //
        "I*Infinity");
    check("Infinity+I*Pi", //
        "Infinity");
    check("Limit((I*Pi+Log(5)+Log(x))^2-(I*Pi+Log(4)+Log(x))^2, x->Infinity)", //
        "Infinity");
    // the direction (-1)^(1/4)*Sqrt(c) times -Infinity
    check("Limit(Erf((-1)^(1/4)*Sqrt(c)*x), x->-Infinity, Assumptions->c>0)", //
        "-1");
    check("Limit(ArcTan(c*x), x->-Infinity)", //
        "(-Sqrt(c^2)*Pi)/(2*c)");
    // ExpIntegralEi is real on the real axis, CosIntegral has a branch cut there
    check("Limit(ExpIntegralEi(-e)-ExpIntegralEi(e), e->0, Direction->\"FromAbove\")", //
        "0");
    check("Limit(CosIntegral(-e)-CosIntegral(e), e->0, Direction->\"FromAbove\")", //
        "I*Pi");
    check("Limit(CosIntegral(x)-Log(x), x->0)", //
        "EulerGamma");
  }

  /** A sum whose leading term x^a*Log(x)^b has a negative power a doesn't diverge. */
  @Test
  public void testLimitDecayingLogSum() {
    check("Limit(3/x^2 + Log(x)/x^2, x->Infinity)", //
        "0");
    check("Limit(-1/(5*x^3) - Log(x)^2/(7*x^3), x->Infinity)", //
        "0");
    check("Limit(1/Sqrt(x) - Log(x)^3/x^(3/2), x->Infinity)", //
        "0");
    // the leading term grows: x^0*Log(x)^1, or x^(1/2)/Log(x)^4
    check("Limit(1/x^2 - 2*Log(x), x->Infinity)", //
        "-Infinity");
    check("Limit(Sqrt(x)/Log(x)^4 + Log(x)/x, x->Infinity)", //
        "Infinity");
  }

  @Test
  public void testLimitUnimodularFactor() {
    // |(-1)^x| == 1 on the real line: the other factor decides
    check("Limit((-1)^x/(x^2+1), x->Infinity)", //
        "0");
    check("Limit(E^(I*x)/Log(x), x->Infinity)", //
        "0");
    check("Limit(x^2*(-1)^x, x->Infinity)", //
        "ComplexInfinity");
    check("Limit((x+1)*E^(I*2*x), x->-Infinity)", //
        "ComplexInfinity");
    // the factor alone turns around the unit circle
    check("Limit((-1)^x*(2-1/x), x->Infinity)", //
        "Indeterminate");
  }

  @Test
  public void testLimitComplexConstantBase() {
    check("Limit((-3)^x, x->Infinity)", //
        "ComplexInfinity");
    check("Limit((-3)^x, x->-Infinity)", //
        "0");
    check("Limit((1/3+I/3)^x, x->Infinity)", //
        "0");
    check("Limit((3*I)^x, x->Infinity)", //
        "ComplexInfinity");
    // no message about a comparison with I
    check("Limit(I^x, x->Infinity)", //
        "Indeterminate");    // c^x == (c/|c|)^x*|c|^x: the magnitude decides
    check("Limit((-2/3)^x*x^4, x->Infinity)", //
        "0");
    check("Limit((-3/2)^x/x^2, x->Infinity)", //
        "ComplexInfinity");
    check("Limit((1/2+I/2)^x*Log(x), x->Infinity)", //
        "0");
    check("Limit((-5)^x*x^3, x->-Infinity)", //
        "0");
  }

  @Test
  public void testIncompleteGammaPuiseuxAtZero() {
    check("Limit((Gamma(3/2)-Gamma(3/2,x))/x^(3/2),x->0)", //
        "2/3");
    // the poles cancel, the next term of the Puiseux series is the limit
    check("Limit((Gamma(3/2)-Gamma(3/2,x))/x^(5/2)-2/(3*x),x->0)", //
        "-2/5");
    check("Limit(D(Hypergeometric1F1(1,5/2,x),x),x->0)", //
        "2/5");
  }

  @Test
  public void testNestedLimits() {
    // the inner limit doesn't change the state of the outer one
    check("Limit(Limit((Sin(x*y)-x*y)/(x^3*y^3),x->0),y->1)", //
        "-1/6");
  }

  @Test
  public void testLimitInfinityBasePowers() {
    check("Limit(Infinity^x, x->0, Direction->\"FromAbove\")", //
        "Infinity");
    check("Limit(Infinity^x, x->0, Direction->\"FromBelow\")", //
        "0");
    check("Limit(Infinity^x, x->0)", //
        "Indeterminate");
    // E^(x*Log(0)) == E^(-Infinity*x)
    check("Limit(E^(x*Log(0)), x->0, Direction->\"FromAbove\")", //
        "0");
    check("Limit(E^(x*Log(0)), x->0, Direction->\"FromBelow\")", //
        "Infinity");
    check("Limit(E^(Infinity*(x-2)), x->3)", //
        "Infinity");
  }

  @Test
  public void testTaylorRemainder() {
    // the leading terms cancel, the series expansion runs before the heuristics (took 12 s)
    check("Limit((ArcTan(x)*Exp(-2*x)-Normal(Series(ArcTan(x)*Exp(-2*x),{x,0,6})))/x^6,x->0)", //
        "0");
    // the next series coefficient
    check("Limit((ArcTan(x)*Exp(-2*x)-Normal(Series(ArcTan(x)*Exp(-2*x),{x,0,5})))/x^6,x->0)", //
        "-2/9");
    check("Limit((Sin(2*x)*Exp(x)-Normal(Series(Sin(2*x)*Exp(x),{x,0,3})))/x^4,x->0,"
        + "Direction->\"FromAbove\")", //
        "-1");
    check("Limit((Sin(2*x)*Exp(x)-Normal(Series(Sin(2*x)*Exp(x),{x,0,3})))/x^4,x->0)", //
        "-1");
  }

  @Test
  public void testLogarithmNextToCutWithRoot() {
    // the root is imaginary below 2, so the argument is on one side of the negative axis
    check("Limit(Log(-3-Sqrt(x-2)), x->2, Direction->\"FromBelow\")", //
        "-I*Pi+Log(3)");
    check("Limit(Log(-3+Sqrt(x-2)), x->2, Direction->\"FromBelow\")", //
        "I*Pi+Log(3)");
    check("Limit(Log(-3-Sqrt(x-2)), x->2, Direction->\"FromAbove\")", //
        "I*Pi+Log(3)");
  }

  @Test
  public void testLogarithmPairsWithRoot() {
    // two divergent logarithms, and two whose quotient tends to the negative axis
    String f = "Log(1+x/Sqrt(x^2-3))/2-Log(1-x/Sqrt(x^2-3))/2"
        + "+Log(-3-Sqrt(7)*x+2*Sqrt(x^2-3))/Sqrt(7)-Log(-3+Sqrt(7)*x+2*Sqrt(x^2-3))/Sqrt(7)";
    for (String[] side : new String[][] {{"FromBelow", "-"}, {"FromAbove", "+"}}) {
      check("f=" + f + "; Abs(N(Limit(f, x->Sqrt(3), Direction->\"" + side[0] + "\"))"
          + "-N(f/.x->Sqrt(3)" + side[1] + "10^(-12), 30))<10^(-5)", //
          "True");
    }
  }

  @Test
  public void testZeroTimesInfinity() {
    // 1-Cos(2)-2*Sin(1)^2 is zero: the limit was Infinity times such a constant
    check("N(Limit(((1-Cos(2*(x-1)))/(x-1)^2)*(((x-1)^2+3*(x-1))/((x-1)*((x-1)+3))),x->1))", //
        "2.0");
  }

  @Test
  public void testSaturatedFactors() {
    // Tanh and Coth of an infinite argument are only a sign (ran without an end)
    check("Limit((Sqrt(x^2+3*x)-x)*Tanh(x),x->Infinity)", //
        "3/2");
    check("Limit((Sqrt(x^2+3*x)-x)*Coth(x),x->Infinity)", //
        "3/2");
    check("Limit((Sqrt(x^2-3*x)+x)*Tanh(x)^3,x->-Infinity)", //
        "-3/2");
    check("Limit((x+Sqrt(x^2+1))/x*Tanh(x),x->Infinity)", //
        "2");
    check("Limit(Tanh(x)*Tanh(1/x)*x,x->Infinity)", //
        "1");
    check("Limit(Sin(x)*Tanh(x),x->Infinity)", //
        "Indeterminate");
  }

  @Test
  public void testLimitHiddenZeroConstant() {
    check("Limit((Cos(2)-1+2*Sin(1)^2+3/x)*x,x->Infinity)", //
        "3");
    check("Limit((Cos(2)-1+2*Sin(1)^2)*x,x->Infinity)", //
        "0");
    check("Limit(x*Cos(2)-x+2*x*Sin(1)^2,x->Infinity)", //
        "0");
    check("Limit((Sqrt(2)*Sqrt(3)-Sqrt(5)+1/x)*x,x->Infinity)", //
        "Infinity");
  }

  @Test
  public void testLogarithmWithLargeConstants() {
    // x-3*10^7 is negative for x == 10^6
    check("Limit(Log((x-3*10^7+I)^2)-2*Log(x), x->Infinity)", //
        "0");
    check("Limit(Log((x-3*10^7+I)^3)-3*Log(x), x->Infinity)", //
        "0");
    check("Limit(x*(Log((x-3*10^7+I)^2)-2*Log(x)), x->Infinity)", //
        "-60000000+I*2");
    // above the branch cut for large x, below it before
    check("Limit(Log(-3+I/Log(x)-10^7*I/Log(x)^2)*(1+1/x), x->Infinity)", //
        "I*Pi+Log(3)");
    check("Limit(Log(-3-I/Log(x)+10^7*I/Log(x)^2)*(1+1/x), x->Infinity)", //
        "-I*Pi+Log(3)");
  }

  /** A sine of a polynomial does not oscillate at a finite point. */
  @Test
  public void testTaylorRemainderWithSine() {
    check("Limit((Log(2+Sin(x))-Normal(Series(Log(2+Sin(x)),{x,1,2})))/(x-1)^2,x->1)", //
        "0");
    check("Limit((Sin(x)-Sin(1))/(x-1),x->1)", //
        "Cos(1)");
    check("Limit(Sin(1/x),x->0)", //
        "Indeterminate");
  }

  /** A power with an imaginary exponent which grows oscillates beside a bounded circular function. */
  @Test
  public void testTrigWithOscillatingPower() {
    check("Limit(Sin(x)+E^(I/x),x->0)", //
        "Indeterminate");
    check("Limit(Cos(x)+(-1)^(1/x),x->0)", //
        "Indeterminate");
    check("Limit(Sin(x)*E^(-1/x^2),x->0)", //
        "0");
  }

  /** Leading terms of Bessel functions at 0, also from below and in an argument 1/t. */
  @Test
  public void testBesselLeadingTerms() {
    check("Limit(t*BesselK(1,t),t->0)", //
        "1");
    check("Limit(s^2*BesselK(2,s),s->0,Direction->\"FromBelow\")", //
        "2");
    check("Limit(s*BesselY(1,s),s->0,Direction->\"FromBelow\")", //
        "-2/Pi");
    check("Limit(s^(3/2)*BesselK(3/2,s),s->0,Direction->\"FromBelow\")", //
        "Sqrt(Pi/2)");
    check("Table(Limit(BesselK(n,1/t)/t^n,t->Infinity),{n,0,3})", //
        "{Infinity,1,2,8}");
    check("Limit(1/t-t*BesselK(2,t)/2,t->0,Direction->\"FromAbove\")", //
        "0");
    check("Limit(BesselK(0,t)+Log(t),t->0,Direction->\"FromAbove\")", //
        "-EulerGamma+Log(2)");
    check("Limit(BesselI(3,2*t)/t^3,t->0)", //
        "1/6");
  }

  /** The leading terms of a Bessel function cancel in a sum; the series has a logarithm. */
  @Test
  @Tag(TestTags.SLOW)
  public void testBesselCancellingSums() {
    check("Limit((BesselK(1,t)-1/t)/(t*Log(t)),t->0,Direction->\"FromAbove\")", //
        "1/2");
    // only the logarithm of t is split, Sqrt(a^2) keeps its sign
    check("Limit((BesselK(1,Sqrt(a^2)*t)-1/(Sqrt(a^2)*t))/(t*Log(t)),t->0,Direction->\"FromAbove\")", //
        "Sqrt(a^2)/2");
    check("Table(Limit(D(CharacteristicFunction(StudentTDistribution(k),t)/.Abs(t)->t,t),"
        + "t->0,Direction->\"FromAbove\"),{k,{2,4,6,8}})", //
        "{0,0,0,0}");
    // the derivative of Abs is Sign along the real line
    check("Limit(D(CharacteristicFunction(StudentTDistribution(6),s),s),s->0)", //
        "0");
  }

  @Test
  public void testAbsDerivativeAndSign() {
    // Abs'(u) is Sign(u) along the real line
    check("Limit(D(Abs(t)^3,t)/t^2,t->0)", //
        "Indeterminate");
    check("Limit(D(Abs(t)^3,t)/t,t->0)", //
        "0");
    check("Limit(Sign(t)*t+Abs(t),t->0,Direction->\"FromBelow\")", //
        "0");
    check("Limit(Sign(t-2)*(t-2)^2/Abs(t-2),t->2,Direction->\"FromBelow\")", //
        "0");
    check("Limit(Sign(t-2)/(1+Abs(t-2)),t->2,Direction->\"FromBelow\")", //
        "-1");
    // off the real line Abs' isn't Sign
    check("Limit(Abs'(t),t->I)", //
        "Limit(Abs'(t),t->I)");
    check("Limit(Abs'(t)*t,t->a)", //
        "a*Abs'(a)");
    check("Limit(Abs'(t),t->2)", //
        "1");
  }

  @Test
  public void testOneSidedLimitWithParameter() {
    // the sign of 2-a is unknown: the value at the point, not one of the two branches
    for (String side : new String[] {"FromBelow", "FromAbove"}) {
      check("Limit(Abs(x-a), x->2, Direction->\"" + side + "\")", //
          "Abs(2-a)");
      check("Limit(Sqrt((x+a)^2), x->2, Direction->\"" + side + "\")", //
          "Abs(2+a)");
      check("Limit(Max(x,a), x->2, Direction->\"" + side + "\")", //
          "Max(2,a)");
    }
    check("Limit(Max(a,1/x), x->Infinity)", //
        "Max(0,a)");
    // a known sign
    check("Limit(Abs(x-a), x->2, Direction->\"FromBelow\", Assumptions->a>3)", //
        "-2+a");
    check("Limit(Abs(x-2)/(x-2), x->2, Direction->\"FromBelow\")", //
        "-1");
  }

  @Test
  public void testLimitPiecewiseGoverningPiece() {
    check("Limit(Piecewise({{1,x>0},{2,x>-1}}),x->1)", //
        "1");
    check("Limit(Piecewise({{x,x<5},{x^2,x<9}},7),x->2)", //
        "2");
    check("Limit(Piecewise({{Sin(x)/x,x!=0}},5),x->0)", //
        "1");
    check("Limit(Piecewise({{(x^2-1)/(x-1),x>1}},3),x->1)", //
        "Indeterminate");
    check("Limit(Piecewise({{1,x>Pi}},0),x->Pi,Direction->\"FromAbove\")", //
        "1");
    check("Limit(Piecewise({{0,x<=0}},Sqrt(x^2/(2+x^2))),x->Infinity)", //
        "1");
    check("Limit(Piecewise({{x,x>0}},Sqrt(x^2/(2+x^2))),x->-Infinity)", //
        "1");
    check("Limit(CDF(StudentTDistribution(6),x),x->Infinity)", //
        "1");
    check("Limit(Piecewise({{1,Sin(x)>0}},0),x->Infinity)", //
        "Indeterminate");
  }

  @Test
  public void testLimitSidesInDifferentForm() {
    check("Limit(DifferenceQuotient((5-5*x^2+5*x)/(x^2+1),{x,h}),h->0)", //
        "(5*(1-4*x-x^2))/(1+x^2)^2");
    check("Limit(Abs(x)/x,x->0)", //
        "Indeterminate");
  }

  @Test
  public void testLimitPiecewiseOscillatingCondition() {
    check("Limit(Piecewise({{3,Cos(2*x)<1/2}},5),x->Infinity)", //
        "Indeterminate");
    check("Limit(Piecewise({{1/x,Sin(x)>0}},0),x->Infinity)", //
        "0");
    check("Limit(Piecewise({{3,2*Sin(x^2)>-7}},5),x->-Infinity)", //
        "3");
    check("Limit(Piecewise({{3,Sin(x)>=1}},5),x->Infinity)", //
        "Limit(Piecewise({{3,Sin(x)>=1}},5),x->Infinity)");
  }

  @Test
  public void testLimitPiecewiseConditionZeroAtPoint() {
    check("Limit(Piecewise({{1,Sin(x)>0}},0),x->Pi,Direction->\"FromBelow\")", //
        "1");
    check("Limit(Piecewise({{1,Sin(x)>0}},0),x->Pi,Direction->\"FromAbove\")", //
        "0");
    check("Limit(Piecewise({{1,x^2>2}},0),x->Sqrt(2),Direction->\"FromAbove\")", //
        "1");
    check("{Limit(Piecewise({{1,x^2>0}},0),x->0),Limit(Piecewise({{1,Abs(x)>0}},0),x->0)}", //
        "{1,1}");
    check("Limit(Piecewise({{1,1-Cos(x)>x^2/2}},0),x->0)", //
        "0");
    check("Limit(Piecewise({{1,a*x>0}},0),x->0,Direction->\"FromAbove\")", //
        "Limit(Piecewise({{1,a*x>0}},0),x->0,Direction->FromAbove)");
  }

  @Test
  public void testLimitPiecewiseSeveralOscillatingConditions() {
    check("Limit(Piecewise({{1/x,Sin(x)>0},{-1/x,Sin(x)<=0}},5),x->Infinity)", //
        "0");
    check("Limit(Piecewise({{1,Sin(x)>0},{2,Sin(x)<=0}},5),x->Infinity)", //
        "Indeterminate");
    check("Limit(Piecewise({{1/x,Sin(x)>0},{-1/x,Sin(x)<1/2}},5),x->Infinity)", //
        "Limit(Piecewise({{1/x,Sin(x)>0},{-1/x,Sin(x)<1/2}},5),x->Infinity)");
  }

  @Test
  public void testRegularFunctionsAtInfinity() {
    // all functions have a finite argument at infinity: the series decides if the leading terms cancel
    check("Limit((7-8*x-2*x^2)/(x^3*(E^(1/x)-1)),x->Infinity)", //
        "-2");
    check("Limit(5*x^4/(Sin(1/x)*(5*x^5+9-8*x-8*x^2-6*x^3-6*x^4)),x->Infinity)", //
        "1");
    check("Limit(x^3*(Tan(1/x)-Sin(1/x)),x->Infinity)", //
        "1/2");
    check("Limit(x^2*(E^(1/x)-1-1/x),x->-Infinity)", //
        "1/2");
    check("Limit(x*(ArcTan((x+1)/(x+2))-Pi/4),x->Infinity)", //
        "-1/2");
    check("Limit(x^2*Sin(1/x)*Sin(x),x->Infinity)", //
        "Indeterminate");
  }

  @Test
  public void testLeadingTermsWithCommonFactor() {
    // no 0/0 at a==b
    check("Limit(ArcTan(x/b)/(b*(a^2-b^2))-ArcTan(x/a)/(a*(a^2-b^2)),x->Infinity,Assumptions->a>0&&b>0)", //
        "Pi/(2*a*b*(a+b))");
    check("Limit(ArcTan(x)*a+b,x->Infinity)", //
        "b+1/2*a*Pi");
  }

  @Test
  public void testLeadingTermOfSaturatedFunction() {
    // ArcTan and Erf tend to a constant at infinity
    check("Asymptotic(ArcTan(x)*(-3*x^2+4-9*x),x->Infinity)", //
        "-3/2*Pi*x^2");
    check("Asymptotic(ArcTan(x)*(2*x+1),x->-Infinity)", //
        "-Pi*x");
    check("Asymptotic(Erf(x)*x,x->Infinity)", //
        "x");
    check("Asymptotic(ArcTan(x)-Pi/2,x->Infinity)", //
        "-1/x");
    check("Limit(ArcTan(1/x),x->0)", //
        "Indeterminate");
  }

  @Test
  public void testArgumentBesideBranchCutAtInfinity() {
    // the values grow without bound: Log(-1-I/x) is next to -I*Pi, not to I*Pi
    check("Limit(x*(Log(-1-I/x)-Pi*I),x->Infinity)", //
        "Limit(x*(-I*Pi+Log(-1-I/x)),x->Infinity)");
    check("Limit(x*(Log(-1+I/x)-Pi*I),x->-Infinity)", //
        "Limit(x*(-I*Pi+Log(-1+I/x)),x->-Infinity)");
    // on the cut and beside the other half of the axis
    check("Limit(x*(Log(-1+1/x)-Pi*I),x->Infinity)", //
        "-1");
    check("Limit(x*Log(1-I/x),x->Infinity)", //
        "-I");
  }

  @Test
  public void testAsymptoticOfSaturatedFunctionAtFinitePoint() {
    // ArcTan(1/x) has the values Pi/2 and -Pi/2 on the two sides of 0
    check("Asymptotic(ArcTan(1/x),x->0)", //
        "1/2*Pi*Sqrt(1/x^2)*x");
    check("Asymptotic(Erf(1/x),x->0)", //
        "Erf(1/x)");
    check("Asymptotic(ArcTan(1/x^2),x->0)", //
        "Pi/2");
    check("Limit(ArcTan(1/x),x->0,Direction->\"FromBelow\")", //
        "-Pi/2");
  }
}
