package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Residues, series coefficients and limits at a point like <code>1+Sqrt(1+c)</code>, where a
 * polynomial in the parameter vanishes only after the root is squared, and <code>Expand</code> of
 * powers whose radicals collapse to sums.
 */
public class RadicalPointSeriesTest extends ExprEvaluatorTestCase {

  @Test
  @Tag(TestTags.SLOW)
  public void testResidue() {
    check("Residue(1/(x^2-2*x-c)^2, {x,1+Sqrt(1+c)})", //
        "-1/(4*(1+c)^(3/2))");
    check("Residue(1/(x^2-2*x-c)^2, {x,1-Sqrt(1+c)})", //
        "1/(4*(1+c)^(3/2))");
    check("Residue(1/(x^2+x-c), {x,(-1+Sqrt(1+4*c))/2})", //
        "1/Sqrt(1+4*c)");
    check("Residue(x/(x^2+x-c)^2, {x,(-1+Sqrt(1+4*c))/2})", //
        "1/(1+4*c)^(3/2)");
  }

  @Test
  public void testSeriesCoefficient() {
    check("SeriesCoefficient(1/(x^2-3*x+c), {x,(3+Sqrt(9-4*c))/2,-1})", //
        "1/Sqrt(9-4*c)");
    check("SeriesCoefficient(x/(x^2+x-c)^2, {x,(-1+Sqrt(1+4*c))/2,-1})", //
        "1/(1+4*c)^(3/2)");
    check("Series(x/(x^2+x-c)^2, {x,(-1+Sqrt(1+4*c))/2,-1})", //
        "(-1+Sqrt(1+4*c))/(2*(1+4*c)*(1/2*(1-Sqrt(1+4*c))+x)^2)+1/((1+4*c)^(3/2)*(1/2*(1-Sqrt(\n"
            + "1+4*c))+x))+O(-(-1+Sqrt(1+4*c))/2+x)^0");
  }

  @Test
  public void testLimit() {
    check("Limit(x^2-2*x-c, x->1+Sqrt(1+c))", //
        "0");
    // a pole, not a finite value
    check("Limit(1/(x^2-2*x-c), x->1+Sqrt(1+c))", //
        "Indeterminate");
    check("Limit((x-1-Sqrt(1+c))/(x^2-2*x-c), x->1+Sqrt(1+c))", //
        "1/(2*Sqrt(1+c))");
  }

  @Test
  public void testExpandCollapsedRadical() {
    check("Expand((2+Sqrt(1+c))^3)", //
        "14+6*c+13*Sqrt(1+c)+c*Sqrt(1+c)");
    check("Expand((Sqrt(c-1)-z)^4)", //
        "1-2*c+c^2+4*Sqrt(-1+c)*z-4*Sqrt(-1+c)*c*z-6*z^2+6*c*z^2-4*Sqrt(-1+c)*z^3+z^4");
    check("Expand((z+Sqrt((c+1)^2-c^2))^2)", //
        "1+2*c+2*Sqrt(-c^2+(1+c)^2)*z+z^2");
    check("Expand((x+Sqrt(y))^3)", //
        "x^3+3*x^2*Sqrt(y)+3*x*y+y^(3/2)");
    check("Expand((1+Sqrt(1-4*a)+b)^2)", //
        "2+2*Sqrt(1-4*a)-4*a+2*b+2*Sqrt(1-4*a)*b+b^2");
  }

  @Test
  public void testUndecidedLimitsOfParts() {
    // the limits of the parts don't combine: Infinity*h-Infinity*h and 0*Infinity aren't values
    check("Limit((h(x)-h(c))/(x-c), x->c)", //
        "Limit((-h(c)+h(x))/(-c+x),x->c)");
    check("Limit((h(x)-h(1+Sqrt(1+c)))/(x-1-Sqrt(1+c)), x->1+Sqrt(1+c))", //
        "Limit((-h(1+Sqrt(1+c))+h(x))/(-1-Sqrt(1+c)+x),x->1+Sqrt(1+c))");
    // the sign of a is unknown
    check("Limit(x/E^(a*x^2), x->Infinity)", //
        "Limit(x/E^(a*x^2),x->Infinity)");
    check("Limit(x/E^(a*x^2), x->Infinity, Assumptions->a>0)", //
        "0");
    check("Integrate(x^2/E^(a*x^2), {x,0,Infinity}, Assumptions->a>0)", //
        "Sqrt(Pi)/(4*a^(3/2))");
    // a high power at a radical point isn't expanded
    check("Limit(x^75, x->2+Sqrt(3+c))", //
        "(2+Sqrt(3+c))^75");
  }
}
