package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * <code>NIntegrate</code>: explicit methods and their sub-options, narrow peaks, the options
 * <code>MaxRecursion</code> and <code>Exclusions</code>, integer jumps of rational arguments,
 * regions <code>{x, y, ...} ∈ region</code>, separable, polynomial and radial integrands in many
 * dimensions, and <code>WorkingPrecision</code> on complex segments and at singular exact ends.
 */
public class NIntegrateMethodsRegionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testExplicitMethods() {
    // the named adaptive rules and strategies reach the default accuracy
    check("Abs(NIntegrate(Exp(x)/Sqrt(x), {x, 0, 1}, Method -> \"GaussKronrodRule\")"
        + " - Sqrt(Pi)*Erfi(1)) < 10^-10", //
        "True");
    check("Abs(NIntegrate(Cos(40*x)/(2 + x), {x, 0, 3}, Method -> \"LevinRule\")"
        + " - NIntegrate(Cos(40*x)/(2 + x), {x, 0, 3})) < 10^-12", //
        "True");
    check("Abs(NIntegrate(Log(x)^2, {x, 0, 1}, Method -> {\"GlobalAdaptive\", "
        + "\"SingularityHandler\" -> \"DoubleExponential\", \"MaxErrorIncreases\" -> 50}) - 2)"
        + " < 10^-10", //
        "True");
    check("Abs(NIntegrate(1/(4 + x^2), {x, 0, 2}, Method -> \"TrapezoidalRule\") - Pi/8)"
        + " < 10^-12", //
        "True");
    // the legacy fixed rule
    check("NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method -> LegendreGauss)", //
        "-0.0208333");
    // NIntegrate: Foo is not a known value of the option Method.
    check("Check(NIntegrate(x, {x, 0, 1}, Method -> \"Foo\"), failed, NIntegrate::badmtd)", //
        "failed");
    check("Check(NIntegrate(x, {x, 0, 1}, Method -> 7), failed, NIntegrate::badmtd)", //
        "failed");
    // NIntegrate: The option Bar of the method LocalAdaptive is not one of {Method,...}.
    check("Check(NIntegrate(x, {x, 0, 1}, Method -> {\"LocalAdaptive\", \"Bar\" -> 1}), "
        + "failed, NIntegrate::moptxn)", //
        "failed");
    // NIntegrate: Value of option OscillatorySelection -> 2 should be True, False or Automatic.
    check("Check(NIntegrate(x, {x, 0, 1}, Method -> {\"SymbolicPreprocessing\", "
        + "\"OscillatorySelection\" -> 2}), failed, NIntegrate::opttfa)", //
        "failed");
    // NIntegrate: Inappropriate parameter: SingularityHandler->Foo.
    check("Check(NIntegrate(x, {x, 0, 1}, Method -> {\"GlobalAdaptive\", "
        + "\"SingularityHandler\" -> \"Foo\"}), failed, NIntegrate::par)", //
        "failed");
    // NIntegrate: Foo is not a valid specification of an integration strategy or rule.
    check("Check(NIntegrate(x, {x, 0, 1}, Method -> {\"GlobalAdaptive\", Method -> \"Foo\"}), "
        + "failed, NIntegrate::nsr)", //
        "failed");
    check("Check(NIntegrate(x, {x, 0, 1}, Method -> {\"GlobalAdaptive\", "
        + "Method -> {\"Foo\", \"Points\" -> 5}}), failed, NIntegrate::nsr)", //
        "failed");
    // the string "Automatic" and a preprocessor name
    check("NIntegrate(x^2, {x, 0, 3}, Method -> \"Automatic\")", //
        "9.0");
    check("NIntegrate(x^2, {x, 0, 3}, Method -> \"EvenOddSubdivision\")", //
        "9.0");
  }

  @Test
  public void testNarrowPeaks() {
    // a Gaussian of width 2*10^-3 on a range of length 9: all the rules' nodes miss it
    check("Abs(NIntegrate(Exp(-10^5*(x - 2.71)^2), {x, -2, 7}) - Sqrt(Pi/10^5)) < 10^-14", //
        "True");
    check("Abs(NIntegrate(Exp(-(x + 60)^2/2), {x, -Infinity, Infinity}) - Sqrt(2*Pi))"
        + " < 10^-12", //
        "True");
    // a flat top: the first Taylor coefficient of the exponent at its maximum is of order 4
    check("Abs(NIntegrate(Exp(-10^4*(x - 1.5)^4), {x, 0, 10}) - Gamma(5/4)/5) < 10^-13", //
        "True");
  }

  @Test
  public void testMaxRecursionExclusions() {
    check("Abs(NIntegrate(x^3, {x, 0, 2}, MaxRecursion -> 0) - 4) < 10^-13", //
        "True");
    check("Abs(NIntegrate(Log(Abs(x - 2/3)), {x, 0, 1}, Exclusions -> {x == 2/3})"
        + " - (2/3*Log(2/3) + 1/3*Log(1/3) - 1)) < 10^-12", //
        "True");
    check("Abs(NIntegrate(1/Sqrt(Abs(x - 0.6)), {x, 0, 1}, Exclusions -> {0.6})"
        + " - 2*(Sqrt(0.6) + Sqrt(0.4))) < 10^-10", //
        "True");
    // NIntegrate: Inappropriate parameter: MaxRecursion->-1.
    check("Check(NIntegrate(x, {x, 0, 1}, MaxRecursion -> -1), failed, NIntegrate::par)", //
        "failed");
    // NIntegrate: Inappropriate parameter: Exclusions->foo.
    check("Check(NIntegrate(x, {x, 0, 1}, Exclusions -> foo), failed, NIntegrate::par)", //
        "failed");
    // also for an odd integrand, which is 0 without integrating
    check("Check(NIntegrate(x^3, {x, -2, 2}, Exclusions -> bar), failed, NIntegrate::par)", //
        "failed");
    // in several variables each level takes the exclusions in its own variable
    check("Abs(NIntegrate(x*y^2, {x, 0, 1}, {y, 0, 2}, Exclusions -> {y == 1, x == 1/4}) - 4/3)"
        + " < 10^-12", //
        "True");
    check("Abs(NIntegrate(Exp(-x)*Exp(-y), {x, 0, 1}, {y, 0, 1}, Exclusions -> {x == 1/2})"
        + " - (1 - Exp(-1))^2) < 10^-12", //
        "True");
    // an equation in the variable excludes its real roots
    check("Abs(NIntegrate(Log(Abs(x^2 - 1/9)), {x, 0, 1}, Exclusions -> {x^2 == 1/9})"
        + " - NIntegrate(Log(Abs(x^2 - 1/9)), {x, 0, 1/3, 1})) < 10^-10", //
        "True");
  }

  @Test
  public void testRationalJumps() {
    // Floor(2/x) is n on (2/(n+1), 2/n]: the integral is the sum of 2/(n+1) for n = 2, ..., 39
    check("Abs(NIntegrate(Floor(2/x), {x, 1/20, 1}) - Sum(2/m, {m, 3, 40})) < 10^-10", //
        "True");
  }

  @Test
  public void testPlaneRegions() {
    check("Abs(NIntegrate(1, {x, y} ∈ Disk({2, -1}, 3)) - 9*Pi) < 10^-12", //
        "True");
    // an ellipse: the integral of x^2 is Pi*a^3*b/4
    check("Abs(NIntegrate(x^2, {x, y} ∈ Disk({0, 0}, {2, 1})) - 2*Pi) < 10^-12", //
        "True");
    // a quarter disk
    check("Abs(NIntegrate(x*y, {x, y} ∈ Disk({0, 0}, 2, {0, Pi/2})) - 2) < 10^-12", //
        "True");
    check("Abs(NIntegrate(1, {x, y} ∈ Annulus({1, 1}, {1, 2})) - 3*Pi) < 10^-12", //
        "True");
    check("Abs(NIntegrate(y, {x, y} ∈ Triangle({{0, 0}, {4, 0}, {0, 3}})) - 6) < 10^-12", //
        "True");
    // an L-shaped, non-convex polygon
    check("Abs(NIntegrate(1, {x, y} ∈ Polygon({{0, 0}, {2, 0}, {2, 1}, {1, 1}, {1, 2}, {0, 2}}))"
        + " - 3) < 10^-12", //
        "True");
    check("Abs(NIntegrate(x + y, {x, y} ∈ Rectangle({0, 1}, {2, 3})) - 12) < 10^-12", //
        "True");
    check("Abs(NIntegrate(1, {u, v} ∈ ImplicitRegion(4 <= u^2 + v^2 <= 9, {u, v})) - 5*Pi)"
        + " < 10^-10", //
        "True");
    // two overlapping unit disks: the lens is 2*Pi/3 - Sqrt(3)/2
    check("Abs(NIntegrate(1, {x, y} ∈ RegionIntersection(Disk({0, 0}), Disk({1, 0})))"
        + " - (2*Pi/3 - Sqrt(3)/2)) < 10^-10", //
        "True");
    check("Abs(NIntegrate(1, {x, y} ∈ RegionUnion(Disk({0, 0}), Disk({1, 0})))"
        + " - (2*Pi - (2*Pi/3 - Sqrt(3)/2))) < 10^-10", //
        "True");
    check("Abs(NIntegrate(1, {x, y} ∈ ParametricRegion({2*r*Cos(t), r*Sin(t)}, "
        + "{{r, 0, 1}, {t, 0, Pi}})) - Pi) < 10^-12", //
        "True");
    // the radii of an annulus and the angles of a sector in either order, as Area takes them
    check("Abs(NIntegrate(1, {x, y} ∈ Annulus({0, 0}, {3, 2})) - 5*Pi) < 10^-12", //
        "True");
    check("Abs(NIntegrate(x*y, {x, y} ∈ Disk({0, 0}, 2, {Pi/2, 0})) - 2) < 10^-12", //
        "True");
    check("Abs(NIntegrate(1, {x, y} ∈ Disk({0, 0}, 1, {0, 5*Pi})) - Pi) < 10^-12", //
        "True");
    // NIntegrate: Invalid integration variable or limit(s) in {x,y}∈Disk({0,0},-1).
    check("Check(NIntegrate(1, {x, y} ∈ Disk({0, 0}, -1)), failed, NIntegrate::ilim)", //
        "failed");
    // NIntegrate: The number of variables 3 should match the region embedding dimension 2.
    check("Check(NIntegrate(1, {x, y, z} ∈ Disk()), failed, NIntegrate::vedim)", //
        "failed");
  }

  @Test
  public void testCurvesAndSolids() {
    // the arc length of a circle of radius 3, and x^2 on it
    check("Abs(NIntegrate(1, {x, y} ∈ Circle({1, 1}, 3)) - 6*Pi) < 10^-12", //
        "True");
    check("Abs(NIntegrate(y^2, {x, y} ∈ Circle({0, 0}, 3)) - 27*Pi) < 10^-11", //
        "True");
    // a broken line of two segments of length 5 and 3
    check("Abs(NIntegrate(1, {x, y} ∈ Line({{0, 0}, {3, 4}, {3, 7}})) - 8) < 10^-12", //
        "True");
    check("Abs(NIntegrate(x*y*z, {x, y, z} ∈ Cuboid({0, 0, 0}, {2, 2, 2})) - 8) < 10^-12", //
        "True");
    // the tetrahedron x, y, z >= 0, x + y + z <= 2
    check("Abs(NIntegrate(1, {x, y, z} ∈ Simplex({{0, 0, 0}, {2, 0, 0}, {0, 2, 0}, {0, 0, 2}}))"
        + " - 4/3) < 10^-12", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testManyDimensions() {
    // separable: a product of seven one-dimensional integrals
    check("Abs(NIntegrate(Exp(-(a + b + c + d + e + f + g)), {a, 0, 2}, {b, 0, 2}, {c, 0, 2}, "
        + "{d, 0, 2}, {e, 0, 2}, {f, 0, 2}, {g, 0, 2}) - (1 - Exp(-2))^7) < 10^-12", //
        "True");
    // the cosine of a sum: the real part of a product
    check("Abs(NIntegrate(Cos(a + b + c + d + e), {a, 0, 1}, {b, 0, 1}, {c, 0, 1}, {d, 0, 1}, "
        + "{e, 0, 1}) - Re(((Exp(I) - 1)/I)^5)) < 10^-12", //
        "True");
    // a polynomial in nine variables: (sum)^2 has the mean 9/3 + 9*8/4
    check("Abs(NIntegrate((a + b + c + d + e + f + g + h + k)^2, {a, 0, 1}, {b, 0, 1}, "
        + "{c, 0, 1}, {d, 0, 1}, {e, 0, 1}, {f, 0, 1}, {g, 0, 1}, {h, 0, 1}, {k, 0, 1}) - 21)"
        + " < 10^-12", //
        "True");
    // radial on the plane: 2*Pi*Integrate(r/(1 + r^2)^3, {r, 0, Infinity})
    check("Abs(NIntegrate(1/(1 + x^2 + y^2)^3, {x, -Infinity, Infinity}, "
        + "{y, -Infinity, Infinity}) - Pi/2) < 10^-12", //
        "True");
    // radial on the octant of space: 1/8 of 4*Pi*Integrate(r^2/(1 + r^2)^3, {r, 0, Infinity}),
    // and the radial integral is Pi/16
    check("Abs(NIntegrate(1/(1 + x^2 + y^2 + z^2)^3, {x, 0, Infinity}, {y, 0, Infinity}, "
        + "{z, 0, Infinity}) - Pi^2/32) < 10^-12", //
        "True");
    // a radial integrand cut off at a ball inside the box: the unit ball in four dimensions has
    // the volume Pi^2/2, and r^2 over the unit ball in space gives 4*Pi/5
    check("Abs(NIntegrate(Boole(a^2 + b^2 + c^2 + d^2 <= 1), {a, -1, 1}, {b, -1, 1}, "
        + "{c, -1, 1}, {d, -1, 1}) - Pi^2/2) < 10^-10", //
        "True");
    check("Abs(NIntegrate((x^2 + y^2 + z^2)*Boole(x^2 + y^2 + z^2 < 1), {x, -3/2, 3/2}, "
        + "{y, -3/2, 3/2}, {z, -3/2, 3/2}) - 4*Pi/5) < 10^-10", //
        "True");
    // cut-offs which are not balls: a triangle and an ellipse
    check("Abs(NIntegrate(Boole(x + y <= 1), {x, 0, 1}, {y, 0, 1}) - 1/2) < 10^-10", //
        "True");
    check("Abs(NIntegrate(Boole(x^2 + 2*y^2 <= 1), {x, -1, 1}, {y, -1, 1}) - Pi/Sqrt(2))"
        + " < 10^-10", //
        "True");
    // cut-offs on one side only are no radial integrands
    check("Abs(NIntegrate(Exp(-(x^2 + y^2))*(1 + Boole(x > 0 && y < 0)), {x, -Infinity, Infinity}, "
        + "{y, -Infinity, Infinity}) - 5*Pi/4) < 10^-10", //
        "True");
    check("Abs(NIntegrate(Boole(x^2 + y^2 <= 1 && x <= 1/2), {x, -1, 1}, {y, -1, 1})"
        + " - (2*Pi/3 + Sqrt(3)/4)) < 10^-8", //
        "True");
    // a cut-off beyond the finite range: over an infinite range the ball is not the support
    check("Abs(NIntegrate(Boole(x^2 + y^2 <= 1) + Boole(x^2 + y^2 >= 4)/(1 + x^2 + y^2)^2, "
        + "{x, -Infinity, Infinity}, {y, -1/2, 1/2}) - (NIntegrate(Boole(x^2 + y^2 <= 1), "
        + "{y, -1/2, 1/2}, {x, -1, 1}) + NIntegrate(Boole(x^2 + y^2 >= 4)/(1 + x^2 + y^2)^2, "
        + "{y, -1/2, 1/2}, {x, -Infinity, Infinity}))) < 10^-8", //
        "True");
    // a polynomial with complex coefficients
    check("NIntegrate((x - I*y)^2, {x, 0, 2}, {y, 0, 1})", //
        "2.0+I*(-2.0)");
    // NIntegrate: Duplicate variable x found in NIntegrate(x^2,{x,0,1},{x,0,3}).
    check("Check(NIntegrate(x^2, {x, 0, 1}, {x, 0, 3}), failed, NIntegrate::dupv)", //
        "failed");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testWorkingPrecision() {
    // a complex segment at 30 digits
    check("v = NIntegrate(z^3, {z, 0, 1 + I}, WorkingPrecision -> 30); "
        + "{Abs(v + 1) < 10^-28, Precision(v) >= 29}", //
        "{True,True}");
    // an exact singular end inside the range's own variable: 2*Sqrt(7)/3
    check("v = NIntegrate(1/Sqrt(x - 2/9), {x, 2/9, 1}, WorkingPrecision -> 35); "
        + "{Abs(v - 2*Sqrt(7)/3) < 10^-32, Precision(v) >= 34}", //
        "{True,True}");
    // separable at 30 digits
    check("v = NIntegrate(Exp(x - y), {x, 0, 1}, {y, 0, 1}, WorkingPrecision -> 30); "
        + "{Abs(v - (E - 1)*(1 - 1/E)) < 10^-28, Precision(v) >= 30}", //
        "{True,True}");
    // a polynomial over a triangle, exactly
    check("v = NIntegrate(x^2*y, {x, 0, 1}, {y, 0, x}, WorkingPrecision -> 30); "
        + "{Abs(v - 1/10) < 10^-29, Precision(v) >= 29}", //
        "{True,True}");
    // jumps at 1/3 and 2/3, split exactly
    check("v = NIntegrate(Floor(3*x)*Exp(x), {x, 0, 1}, WorkingPrecision -> 30); "
        + "{Abs(v - (2*E - E^(2/3) - E^(1/3))) < 10^-28, Precision(v) >= 29}", //
        "{True,True}");
    // a jump close to, but not at, a small rational: no exact split, no digits beyond the precision
    check("v = NIntegrate(Boole(x < 2/7 + 10^-13), {x, 0, 1}, WorkingPrecision -> 30); "
        + "Abs(v - (2/7 + 10^-13)) <= 10^(2 - Precision(v))", //
        "True");
    // an exclusion at a singularity which only the option names
    check("v = NIntegrate(1/Sqrt(Abs(Sin(x - 2/5))), {x, 0, 1}, Exclusions -> {2/5}, "
        + "WorkingPrecision -> 20); Precision(v) >= 19", //
        "True");
    // a peak of width 10^-3 at 0, split at the real part of the poles +-I/1000
    check("v = NIntegrate(1/(10^-6 + x^2), {x, -1, 2}, WorkingPrecision -> 30); "
        + "{Abs(v - 1000*(ArcTan(2000) + ArcTan(1000))) < 10^-25, Precision(v) >= 29}", //
        "{True,True}");
  }

  @Test
  public void testNIntegrateIfIndicator() {
    // If of a relation is the indicator of a region
    check("NIntegrate(If(x + y + z < 1, 6, 0), {x, 0, 1}, {y, 0, 1}, {z, 0, 1})", //
        "1.0");
    check("NIntegrate(If(x + y > 1/2, 2, 0), {x, 0, 1}, {y, 0, 1})", //
        "1.75");
  }

  /** Without a denominator there is no search for poles at each point of the outer integral. */
  @Test
  public void testNIntegrateManyTermsInThreeVariables() {
    check("NIntegrate(x*Exp(y)+x^2*y/E^z+x^3*y*z-Exp(x)*z*Sin(y)-y*Sin(x)*Sin(z),{x,1,3},{y,-1,1},{z,-2,0})", //
        "18.80322");
  }
}
