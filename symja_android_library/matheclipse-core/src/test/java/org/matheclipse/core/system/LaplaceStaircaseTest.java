package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * <code>LaplaceTransform</code> of staircase and periodic functions written with <code>Floor</code>,
 * and the operational rules for a function without definitions.
 */
public class LaplaceStaircaseTest extends ExprEvaluatorTestCase {

  @Test
  public void testStaircases() {
    check("LaplaceTransform(Ceiling(2*t),t,s)", //
        "E^(s/2)/((-1+E^(s/2))*s)");
    check("LaplaceTransform(IntegerPart(t),t,s)", //
        "1/((-1+E^s)*s)");
    check("LaplaceTransform(t*Ceiling(t),t,s)", //
        "(-E^s+E^(2*s)+E^s*s)/((1-2*E^s+E^(2*s))*s^2)");
    check("LaplaceTransform(Round(t/2),t,s)", //
        "E^s/((-1+E^(2*s))*s)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPeriodicFunctions() {
    check("LaplaceTransform(Mod(t,3),t,s)", //
        "(-1+E^(3*s)-3*s)/((-1+E^s)*(1+E^s+E^(2*s))*s^2)");
    check("LaplaceTransform(SquareWave(2*t),t,s)", //
        "(-1+E^(s/4))/((1+E^(s/4))*s)");
    check("LaplaceTransform(TriangleWave(t/2),t,s)", //
        "(2*(1-E^(s/2))^2)/((1+E^s)*s^2)");
    check("LaplaceTransform(FractionalPart(3*t),t,s)", //
        "(-3+3*E^(s/3)-s)/((-1+E^(s/3))*s^2)");
    check("LaplaceTransform(SawtoothWave(t),t,s)", //
        "(-1+E^s-s)/((-1+E^s)*s^2)");
    check("LaplaceTransform(Mod(t,c),t,s)", //
        "LaplaceTransform(Mod(t,c),t,s)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testOffsetsAndScales() {
    // an offset below the first jump, evaluated to a Ceiling of negative slope
    check("LaplaceTransform(Floor(t-1/2),t,s)", //
        "(1+E^(s/2)-E^s)/((-1+E^(s/2))*(1+E^(s/2))*s)");
    check("LaplaceTransform(Ceiling(t-2/3),t,s)", //
        "E^(s/3)/((-1+E^(s/3))*(1+E^(s/3)+E^(2/3*s))*s)");
    // an irrational common scale of the floors
    check("LaplaceTransform(Floor(Sqrt(3)*t),t,s)", //
        "1/((-1+E^(s/Sqrt(3)))*s)");
    // the derivative of a function without definitions at a scaled argument
    check("LaplaceTransform(Derivative(1)[h][3*t],t,s)", //
        "1/3*(-h(0)+1/3*s*LaplaceTransform(h(t),t,s/3))");
    // a held derivative differentiated in another variable
    check("D(LaplaceTransform(h(t),t,s),s,z)", //
        "0");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testOperationalRules() {
    check("LaplaceTransform(g(2*t),t,s)", //
        "LaplaceTransform(g(t),t,s/2)/2");
    check("LaplaceTransform(t^3*g(t),t,s)", //
        "-D(LaplaceTransform(g(t),t,s),{s,3})");
    check("LaplaceTransform(g(t)/t,t,s)", //
        "Integrate(LaplaceTransform(g(t),t,u),{u,s,Infinity})");
    check("LaplaceTransform(E^(3*t)*t*g(t),t,s)", //
        "-D(LaplaceTransform(g(t),t,-3+s),s)");
    check("LaplaceTransform(E^(-b*t)*t*g(t),t,s)", //
        "-D(LaplaceTransform(g(t),t,b+s),s)");
    check("LaplaceTransform(g(t-5)*UnitStep(t-5),t,s)", //
        "LaplaceTransform(g(t),t,s)/E^(5*s)");
    check("LaplaceTransform(t*g'(t),t,s)", //
        "-s*D(LaplaceTransform(g(t),t,s),s)-LaplaceTransform(g(t),t,s)");
    check("D(D(LaplaceTransform(g(t),t,s),s),s)", //
        "D(LaplaceTransform(g(t),t,s),{s,2})");
  }

}
