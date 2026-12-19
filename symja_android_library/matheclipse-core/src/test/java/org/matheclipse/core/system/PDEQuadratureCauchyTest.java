package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * First-order partial differential equations whose answer keeps an integral without a closed form
 * inert, characteristics known by a first integral only, data on a curve or a hypersurface, and
 * the zero test of sums of inert integrals which checks such answers.
 */
public class PDEQuadratureCauchyTest extends ExprEvaluatorTestCase {

  @Test
  @Tag(TestTags.SLOW)
  public void testInertQuadratureAlongCharacteristic() {
    check("DSolve(D(w(x, y), x) + 3*D(w(x, y), y) == Cos(x^2*y), w(x, y), {x, y})", //
        "{{w(x,y)->C(1)[-3*x+y]+Inactive(Integrate)[Cos((-3*x+y)*K(1)^2+3*K(1)^3),{K(1),1,x}]}}");
    // the residual is zero by the linearity of the inert integrals
    check("s = DSolve(D(w(x, y), x) + 3*D(w(x, y), y) == Cos(x^2*y), w(x, y), {x, y})[[1, 1, 2]];"
        + "PossibleZeroQ(D(s, x) + 3*D(s, y) - Cos(x^2*y))", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInertQuadratureWithIntegratingFactor() {
    // the closed form of the integral is searched for in vain first
    check("DSolve(2*D(w(x, y), x) - D(w(x, y), y) == w(x, y) + ArcTan(x)^3*Log(y), w(x, y), {x, y})", //
        "{{w(x,y)->E^(x/2)*C(1)[1/2*(x+2*y)]+1/2*E^(x/2)*Inactive(Integrate)[(ArcTan(K(1))^\n"
            + "3*Log(1/2*(x+2*y)-K(1)/2))/E^(K(1)/2),{K(1),1,x}]}}");
  }

  @Test
  public void testInertQuadratureCharacteristic() {
    // y' == 2 + Sin(y^2) has no explicit solution
    check("DSolve(D(w(x, y), x) + (2 + Sin(y^2))*D(w(x, y), y) == 0, w(x, y), {x, y})", //
        "{{w(x,y)->C(1)[-x+Inactive(Integrate)[1/(2+Sin(K(1)^2)),{K(1),1,y}]]}}");
    // the slope is a function of 2*x - y
    check("DSolve(D(w(x, y), x) + g(2*x - y)*D(w(x, y), y) == 0, w(x, y), {x, y})", //
        "{{w(x,y)->C(1)[-x+Inactive(Integrate)[1/(-2+g(-K(1))),{K(1),1,-2*x+y}]]}}");
  }

  @Test
  public void testSingleDerivativeQuadrature() {
    check("DSolve(D(w(x, y), y) == f(x, y), w(x, y), {x, y})", //
        "{{w(x,y)->C(1)[x]+Inactive(Integrate)[f(x,K(1)),{K(1),1,y}]}}");
  }

  @Test
  public void testThreeVariablesQuadrature() {
    check("DSolve(D(w(x, y, z), x) + 2*D(w(x, y, z), y) == Exp(x^2*y), "
        + "w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->C(1)[-2*x+y,z]+Inactive(Integrate)[E^(K(1)^2*(-2*x+y+2*K(1))),{K(1),\n"
            + "1,x}]}}");
    check("DSolve(D(w(x, y, z), z) == h(x, y, z), w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->C(1)[x,y]+Inactive(Integrate)[h(x,y,K(1)),{K(1),1,z}]}}");
  }

  @Test
  public void testNonlinearDerivativesAreNoForcing() {
    // u_x^2 and u_y^2 are not a forcing term along a characteristic
    check("DSolve(u(x, y) == x*D(u(x, y), x) + y*D(u(x, y), y) + 3*D(u(x, y), x)^2 - D(u(x, y), y)^2, "
        + "u(x, y), {x, y})", //
        "{{u(x,y)->x*C(1)+3*C(1)^2+y*C(2)-C(2)^2}}");
  }

  @Test
  public void testDataOnCurve() {
    check("DSolve({D(u(x, y), x) + D(u(x, y), y) == 1, u(x, -2*x) == x^2}, u(x, y), {x, y})", //
        "{{u(x,y)->1/9*(6*x+x^2+3*y-2*x*y+y^2)}}");
    check("DSolve({x*D(u(x, y), x) + y*D(u(x, y), y) == 2*u(x, y), u(x, 1/x) == x}, u(x, y), {x, y})", //
        "{{u(x,y)->x^2*Sqrt(y/x)}}");
    check("DSolve({D(u(x, y), x) + 4*D(u(x, y), y) == u(x, y), u(x, 4*x + Exp(x)) == x}, u(x, y), {x, y})", //
        "{{u(x,y)->(E^x*Log(-4*x+y))/(-4*x+y)}}");
    // data on a characteristic determine nothing
    check("DSolve({D(u(x, y), x) + 2*D(u(x, y), y) == 0, u(x, 2*x) == x}, u(x, y), {x, y})", //
        "DSolve({2*Derivative(0,1)[u][x,y]+Derivative(1,0)[u][x,y]==0,u(x,2*x)==x},u(x,y),{x,y})");
  }

  @Test
  public void testDataOnHypersurface() {
    check("DSolve({D(u(x, y, z), x) - D(u(x, y, z), y) + 2*D(u(x, y, z), z) == 0, "
        + "u(x, y, 0) == x + y^2}, u(x, y, z), {x, y, z})", //
        "{{u(x,y,z)->x-z/2+(2*y+z)^2/4}}");
    check("DSolve({D(u(x, y, z), x) + D(u(x, y, z), y) + D(u(x, y, z), z) == 2*u(x, y, z), "
        + "u(0, y, z) == y*z}, u(x, y, z), {x, y, z})", //
        "{{u(x,y,z)->E^(2*x)*(x-y)*(x-z)}}");
    check("DSolve({D(u(x, y, z, t), t) + D(u(x, y, z, t), x) == 0, u(x, y, z, 0) == x*y*z}, "
        + "u(x, y, z, t), {x, y, z, t})", //
        "{{u(x,y,z,t)->(-t+x)*y*z}}");
  }

  @Test
  public void testPossibleZeroQInertLinearity() {
    check("PossibleZeroQ(3*Inactive(Integrate)[Sin(a*k(1)), {k(1), 1, x}] "
        + "- Inactive(Integrate)[3*Sin(a*k(1)), {k(1), 1, x}])", //
        "True");
    // different variables of integration over the same interval
    check("PossibleZeroQ(Inactive(Integrate)[Exp(k(1)^2)/b, {k(1), 0, x}] "
        + "- Inactive(Integrate)[Exp(k(2)^2), {k(2), 0, x}]/b)", //
        "True");
    check("PossibleZeroQ(Inactive(Integrate)[Exp(k(1)^2), {k(1), 0, x}] "
        + "- Inactive(Integrate)[Exp(k(1)^2), {k(1), 0, y}])", //
        "False");
    check("PossibleZeroQ(Inactive(Integrate)[Sin(k(1)), {k(1), 0, x}] - 1)", //
        "False");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRiccatiConstantWithSymbolicExponent() {
    // the constant of the particular solution k*x^(-1-m) has no trace of a sample point
    check("FreeQ(DSolve(y'(x) == 2*x^m*y(x)^2 + 3*x^(-m - 2), y(x), x), 7^_)", //
        "True");
    check("s = DSolve(y'(x) == 2*x^m*y(x)^2 + 3*x^(-m - 2), y(x), x)[[1, 1, 2]];"
        + "s /. x -> 1 /. C(1) -> 0", //
        "-1/4-m/4+Sqrt(-138+12*m+6*m^2)/(4*Sqrt(6))");
  }

  @Test
  public void testNumericIntegralOverIndexedVariable() {
    check("NIntegrate(Exp(-k(1)^3), {k(1), 0, 2})", //
        "0.892954");
    check("Integrate(Cos(k(2)^2 + 1), {k(2), 0., 1.})", //
        "0.227635");
    check("Activate(Inactive(Integrate)[k(1)*Exp(k(1)), {k(1), 0, 2}])", //
        "1+E^2");
    // N maps over the variable: k(1.0) is still the variable of integration
    check("Activate(N(Inactive(Integrate)[Sin(k(1)^2 + 3), {k(1), 1, 2}]))", //
        "-0.552084");
    check("Integrate(k(1)^2 + a*k(2), k(1))", //
        "k(1)^3/3+a*k(1)*k(2)");
    // an integrand given through a value is evaluated before k(1) becomes a symbol
    check("gg = k(1)^3 - 1;", //
        "");
    check("{Integrate(gg, {k(1), 0, 2}), Integrate(gg, k(1))}", //
        "{2,-k(1)+k(1)^4/4}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testFirstIntegralWithoutAnswerFallsBack() {
    // the first integral of y' == E^Cos(x)*y is found, but u along it isn't; the explicit
    // characteristic gives the answer
    check("DSolve(D(w(x,y),x) + Exp(Cos(x))*y*D(w(x,y),y) == 2*y, w(x,y), {x,y})", //
        "{{w(x,y)->C(1)[y/E^Inactive(Integrate)[E^Cos(K(2)),{K(2),1,x}]]+(2*y*Inactive(Integrate)[E^Inactive(Integrate)[E^Cos(K(\n"
            + "2)),{K(2),1,K(1)}],{K(1),1,x}])/E^Inactive(Integrate)[E^Cos(K(2)),{K(2),1,x}]}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testAutonomousInertQuadrature() {
    check("DSolve(y'(x) == 3 + Cos(y(x)^3), y(x), x)", //
        "{{y(x)->InverseFunction(Inactive(Integrate)[1/(3+Cos(K(1)^3)),{K(1),1,#1}]&)[x+C(\n"
            + "1)]}}");
    // y' == h(3*x + y) through v == 3*x + y
    check("DSolve(y'(x) == h(3*x + y(x)), y(x), x)", //
        "{{y(x)->-3*x+InverseFunction(Inactive(Integrate)[1/(3+h(K(1))),{K(1),1,#1}]&)[x+C(\n"
            + "1)]}}");
  }

  @Test
  public void testLinearInLogarithmArgument() {
    // x*y' == F(y + r*Log(x)) through v == y + r*Log(x)
    check("DSolve(x*y'(x) == 1 + (y(x) - 2*Log(x))^2, y(x), x)", //
        "{{y(x)->2*Log(x)+Tanh(C(1)-Log(x))}}");
    check("DSolve(x*y'(x) == (y(x) + 5*Log(x))^2 + 4, y(x), x)", //
        "{{y(x)->-5*Log(x)-3*Tan(3*C(1)-3*Log(x))}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDataOnCurveWithCubicInverse() {
    // the branch of the inverse of x^3 - 2*x which meets the data for x > Sqrt(2/3)
    check("s = u(x, y) /. DSolve({D(u(x, y), x) + 2*D(u(x, y), y) == 0, u(x, x^3) == x}, "
        + "u(x, y), {x, y})[[1]];" //
        + "Chop(N({D(s, x) + 2*D(s, y) /. {x -> 1/2, y -> 5}, s /. {x -> 3/2, y -> 27/8}}))", //
        "{0,1.5}");
  }

  @Test
  public void testSimplifyLargeMultipleOfLog() {
    // the power (7/3)^n is not taken
    check("Simplify(1234567*Log(7/3))", //
        "1234567*Log(7/3)");
    check("Simplify(2*Log(3/2))", //
        "Log(9/4)");
  }
}
