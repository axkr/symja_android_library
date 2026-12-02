package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;

/**
 * Linear partial differential equations of first order by their characteristics: a characteristic
 * with several branches, the branch which meets a condition, three to five variables, polynomial
 * first integrals of a coupled characteristic system; and the zero test
 * of an expression with unknown functions which checks such answers.
 */
public class PDECharacteristicsTest extends ExprEvaluatorTestCase {

  @Test
  public void testCharacteristicWithTwoBranches() {
    // t(x) of t' == 1/(5*t) has two branches, x(t) one: E^(2*t) for every t, not E^(-2*Sqrt(t^2))
    check("DSolve(D(w(x, t), t) + 5*t*D(w(x, t), x) == 2*w(x, t), w(x, t), {x, t})", //
        "{{w(x,t)->E^(2*t)*C(1)[1/2*(-5*t^2+2*x)]}}");
    check("DSolve({D(w(x, t), t) + 5*t*D(w(x, t), x) == 2*w(x, t), w(x, 0) == g(x)}, w(x, t), {x, t})", //
        "{{w(x,t)->E^(2*t)*g(-5/2*t^2+x)}}");
  }

  @Test
  public void testBranchOfCondition() {
    // both roots are solutions
    check("Length(DSolve(u(x, y)*D(u(x, y), x) - u(x, y)*D(u(x, y), y) == u(x, y)^2 + 4*(x + y)^2, "
        + "u(x, y), {x, y}))", //
        "2");
    // and the condition chooses one
    check("DSolve({u(x, y)*D(u(x, y), x) - u(x, y)*D(u(x, y), y) == u(x, y)^2 + 4*(x + y)^2, "
        + "u(x, 0) == 3}, u(x, y), {x, y})", //
        "{{u(x,y)->Sqrt(-4*(x+y)^2+(9+4*(x+y)^2)/E^(2*y))}}");
    check("DSolve({u(x, y)*D(u(x, y), x) - u(x, y)*D(u(x, y), y) == u(x, y)^2 + 4*(x + y)^2, "
        + "u(x, 0) == -3}, u(x, y), {x, y})", //
        "{{u(x,y)->-Sqrt(-4*(x+y)^2+(9+4*(x+y)^2)/E^(2*y))}}");
  }

  @Test
  public void testDerivativeAsOneElementList() {
    check("DSolve(D(u(x, t), {t}) + 3*D(u(x, t), {x}) == 0, u(x, t), {x, t})", //
        "{{u(x,t)->C(1)[1/3*(3*t-x)]}}");
  }

  @Test
  public void testThreeVariables() {
    check("DSolve(2*D(w(x, y, z), x) + 3*D(w(x, y, z), y) - 5*D(w(x, y, z), z) == 0, w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->C(1)[-3/2*x+y,5/2*x+z]}}");
    check("DSolve(D(w(x, y, z), x) + p*x*D(w(x, y, z), y) + q*y*D(w(x, y, z), z) == 0, w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->C(1)[-1/2*p*x^2+y,1/3*p*q*x^3-q*x*y+z]}}");
    check("DSolve(x*D(w(x, y, z), x) + y*D(w(x, y, z), y) + z*D(w(x, y, z), z) == 0, w, {x, y, z})", //
        "{{w->Function({x,y,z},C(1)[y/x,z/x])}}");
  }

  @Test
  public void testFourAndFiveVariables() {
    check("DSolve(D(w(x, y, z, t), t) + 3*D(w(x, y, z, t), x) - 2*D(w(x, y, z, t), y) "
        + "+ D(w(x, y, z, t), z) == 0, w(x, y, z, t), {x, y, z, t})", //
        "{{w(x,y,z,t)->C(1)[t-x/3,2/3*x+y,-x/3+z]}}");
    // the first integrals follow the canonical order of the variables where it allows
    check("DSolve(D(w(x, y, z, t), x) + 2*x*D(w(x, y, z, t), y) + y*D(w(x, y, z, t), z) "
        + "+ D(w(x, y, z, t), t) == 0, w(x, y, z, t), {x, y, z, t})", //
        "{{w(x,y,z,t)->C(1)[t-x,-x^2+y,2/3*x^3-x*y+z]}}");
    // a cascade: the rate of t depends on z, so the integral of t comes last
    check("DSolve(D(w(x, y, z, t), x) + 3*D(w(x, y, z, t), y) + y*D(w(x, y, z, t), z) "
        + "+ z*D(w(x, y, z, t), t) == 0, w(x, y, z, t), {x, y, z, t})", //
        "{{w(x,y,z,t)->C(1)[-3*x+y,-y^2/6+z,t-x^3/2+1/2*x^2*y-x*z]}}");
    check("DSolve(x*D(w(x, y, z, t), x) + y*D(w(x, y, z, t), y) + z*D(w(x, y, z, t), z) "
        + "+ t*D(w(x, y, z, t), t) == 2*w(x, y, z, t), w(x, y, z, t), {x, y, z, t})", //
        "{{w(x,y,z,t)->x^2*C(1)[t/x,y/x,z/x]}}");
    check("DSolve(D(w(a, b, c, d, e), a) - D(w(a, b, c, d, e), b) + 4*D(w(a, b, c, d, e), c) "
        + "+ D(w(a, b, c, d, e), d) + 2*D(w(a, b, c, d, e), e) == a, w(a, b, c, d, e), {a, b, c, d, e})", //
        "{{w(a,b,c,d,e)->a^2/2+C(1)[a+b,-4*a+c,-a+d,-2*a+e]}}");
  }

  @Test
  public void testPolynomialFirstIntegrals() {
    // a rotation about the axis {1,1,1}: no order of the variables decouples the characteristics
    check("DSolve((y - z)*D(w(x, y, z), x) + (z - x)*D(w(x, y, z), y) + (x - y)*D(w(x, y, z), z) == 0, "
        + "w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->C(1)[x+y+z,x^2+y^2+z^2]}}");
    check("DSolve(2*z*D(w(x, y, z), x) - 2*z*D(w(x, y, z), y) + (y - x)*D(w(x, y, z), z) == 0, "
        + "w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->C(1)[x+y,x*y-z^2]}}");
    // cubic first integrals
    check("DSolve((y + z)*D(w(x, y, z), x) + (x + z)*D(w(x, y, z), y) + (x + y)*D(w(x, y, z), z) == 0, "
        + "w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->C(1)[x^2*y-y^3-x^2*z+x*y*z-x*z^2+y*z^2,x^3+y^3-3*x*y*z+z^3]}}");
    // no polynomial first integrals of a low degree
    check("DSolve((y^2 + z)*D(w(x, y, z), x) + (z^2 + x)*D(w(x, y, z), y) + (x^2 + y)*D(w(x, y, z), z) == 0, "
        + "w(x, y, z), {x, y, z})", //
        "DSolve((x^2+y)*Derivative(0,0,1)[w][x,y,z]+(x+z^2)*Derivative(0,1,0)[w][x,y,z]+(y^\n" //
            + "2+z)*Derivative(1,0,0)[w][x,y,z]==0,w(x,y,z),{x,y,z})");
  }

  @Test
  public void testThreeVariablesRightHandSide() {
    check("DSolve(x*D(w(x, y, z), x) + 2*y*D(w(x, y, z), y) + 3*z*D(w(x, y, z), z) == 4*w(x, y, z), "
        + "w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->x^4*C(1)[y/x^2,z/x^3]}}");
    check("DSolve(3*D(w(x, y, z), x) + D(w(x, y, z), y) - 2*D(w(x, y, z), z) == x*y, w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->1/54*x^2*(-x+9*y)+C(1)[-x/3+y,2/3*x+z]}}");
    check("DSolve(D(w(x, y, z), x) + y*D(w(x, y, z), y) + z*D(w(x, y, z), z) == w(x, y, z)^2, "
        + "w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->1/(-x-C(1)[y/E^x,z/E^x])}}");
  }

  @Test
  public void testCompleteIntegral() {
    // nonlinear in the derivatives: a family of planes, the last derivative which the equation
    // determines solved for
    check("DSolve(D(w(x, y, z), x) + D(w(x, y, z), y)*D(w(x, y, z), z) == 0, w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->x*C(1)+(-z*C(1))/C(2)+y*C(2)+C(3)}}");
    check("DSolve(D(w(x, y, z), x)^2 + D(w(x, y, z), y)^2 + D(w(x, y, z), z)^2 == 4, w(x, y, z), "
        + "{x, y, z})", //
        "{{w(x,y,z)->x*C(1)+y*C(2)-z*Sqrt(4-C(1)^2-C(2)^2)+C(3)},{w(x,y,z)->x*C(1)+y*C(2)+z*Sqrt(\n" //
            + "4-C(1)^2-C(2)^2)+C(3)}}");
    check("DSolve(D(w(x, y, z), x)*D(w(x, y, z), y)*D(w(x, y, z), z) == 5, w, {x, y, z})", //
        "{{w->Function({x,y,z},x*C(1)+(5*z)/(C(1)*C(2))+y*C(2)+C(3))}}");
    // w_z doesn't occur
    check("DSolve(D(w(x, y, z), x)*D(w(x, y, z), y) == 3, w(x, y, z), {x, y, z})", //
        "{{w(x,y,z)->(3*y)/C(1)+x*C(1)+z*C(2)+C(3)}}");
    check("DSolve(D(w(x, y, z, t), x)^2 - D(w(x, y, z, t), y) + D(w(x, y, z, t), z)*D(w(x, y, z, t), t) == 0, "
        + "w(x, y, z, t), {x, y, z, t})", //
        "{{w(x,y,z,t)->x*C(1)+y*C(2)+(-t*C(1)^2)/C(3)+(t*C(2))/C(3)+z*C(3)+C(4)}}");
    // a decoupled system keeps both branches of u
    check("DSolve({D(u(x,y,z),x)^2+D(u(x,y,z),y)^2+D(u(x,y,z),z)^2==4, D(v(x,y,z),x)==0}, "
        + "{u(x,y,z),v(x,y,z)}, {x,y,z})", //
        "{{u(x,y,z)->x*C(1)+y*C(2)-z*Sqrt(4-C(1)^2-C(2)^2)+C(3),v(x,y,z)->C(4)[y,z]},{u(x,y,z)->x*C(\n" //
            + "1)+y*C(2)+z*Sqrt(4-C(1)^2-C(2)^2)+C(3),v(x,y,z)->C(4)[y,z]}}");
    // with the variables or w in the equation
    check("FreeQ(DSolve(D(w(x, y, z), x)^2 + D(w(x, y, z), y) + D(w(x, y, z), z) == y, w(x, y, z), "
        + "{x, y, z}), Rule)", //
        "True");
    check("FreeQ(DSolve(D(w(x, y, z), x)^2 + D(w(x, y, z), y) + D(w(x, y, z), z) == w(x, y, z), "
        + "w(x, y, z), {x, y, z}), Rule)", //
        "True");
  }

  @Test
  public void testPossibleZeroQUnknownFunctions() {
    check("PossibleZeroQ(Csc(h(y))^2 - Cot(h(y))^2 - 1)", //
        "True");
    check("PossibleZeroQ(h(y) - h(z))", //
        "False");
    check("PossibleZeroQ(Sqrt(1 + 2*C(1) + C(1)^2)^2 - (1 + C(1))^2)", //
        "True");
    check("PossibleZeroQ(3*Derivative(1)[C(1)][t + x])", //
        "False");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPossibleZeroQPiecewiseConstant() {
    // the derivative is 0 and the value at 0 is 0, but not the value at -1
    check("Table(PossibleZeroQ(ArcTan(x) + ArcTan(1/x) - Pi/2), {8})//Union", //
        "{False}");
    check("Table(PossibleZeroQ(ArcTan(x) + ArcCot(x) - Pi/2), {8})//Union", //
        "{False}");
    // nor the value at 2
    check("Table(PossibleZeroQ(ArcTan(Tan(x)) - x), {8})//Union", //
        "{False}");
    // nor the value at 17
    check("Table(PossibleZeroQ(ArcTan(Tan(x/10)) - x/10), {8})//Union", //
        "{False}");
    check("{PossibleZeroQ(ArcSin(x) + ArcCos(x) - Pi/2), PossibleZeroQ(Sin(x)^2 + Cos(x)^2 - 1)}", //
        "{True,True}");
  }

  @Test
  public void testPossibleZeroQPreciseSamples() {
    // every variable with the same value is a pole of 1/(a - b)
    check("PossibleZeroQ(E^(a*x + b*x)/(a - b) - E^(a*x)*E^(b*x)/(a - b) + q/(a - b) - q/(a - b))", //
        "True");
    check("PossibleZeroQ(Gamma(x + 1) - x*Gamma(x))", //
        "True");
    // true on a part of the plane only
    check("PossibleZeroQ(Sqrt(x*y) - Sqrt(x)*Sqrt(y))", //
        "False");
    check("PossibleZeroQ(Log(x*y) - Log(x) - Log(y))", //
        "False");
    check("PossibleZeroQ((y^3)^(1/3) - y)", //
        "False");
  }
}
