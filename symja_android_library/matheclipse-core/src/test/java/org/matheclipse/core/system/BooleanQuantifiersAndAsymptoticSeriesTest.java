package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Quantifiers over truth-valued variables in <code>Resolve</code> and <code>Reduce</code>, the
 * constant content of relations in <code>Simplify</code>, machine <code>LerchPhi</code> of a
 * non-positive order outside the unit disk, series at <code>Infinity</code> of logarithms,
 * <code>Erfc</code> products, sums with <code>PolyGamma</code> and <code>HypergeometricU</code>,
 * <code>PolynomialGCD</code> with constants like <code>Pi</code> and assignments to
 * <code>Attributes</code>.
 */
public class BooleanQuantifiersAndAsymptoticSeriesTest extends ExprEvaluatorTestCase {

  @Test
  public void testQuantifiedTruthValues() {
    // each variable is True or False: Exists is the disjunction, ForAll the conjunction of the two
    // cases
    check("Resolve(Exists(b, Xor(a, b)))", //
        "True");
    check("Resolve(ForAll(a, Exists(b, Equivalent(a, !b))))", //
        "True");
    check("Resolve(Exists({a, b}, !a && b))", //
        "True");
    check("Resolve(ForAll({a, b}, Nand(a, b)))", //
        "False");
    check("Resolve(Exists(a, a && c))", //
        "c");
    check("Resolve(ForAll(a, Implies(a, c)))", //
        "c");
    check("Resolve(ForAll({a, b}, Equivalent(Nor(a, b), !a && !b)), Booleans)", //
        "True");
    check("Resolve(Exists(a, Majority(a, c, d)), Booleans)", //
        "c||d");
    check("Reduce(Exists(b, Xnor(a, b)))", //
        "True");
    check("Reduce(ForAll(b, a || b))", //
        "a");
    // a formula which grows too large in the elimination stays unevaluated
    check("Head(Resolve(Exists({p1,p2,p3,p4,p5,p6,p7,p8,p9,p10,p11,p12}, "
        + "Majority(Xor(p1,q1),Xor(p2,q2),Xor(p3,q3),Xor(p4,q4),Xor(p5,q5),Xor(p6,q6),"
        + "Xor(p7,q7),Xor(p8,q8),Xor(p9,q9),Xor(p10,q10),Xor(p11,q11),Xor(p12,q12),r))))", //
        "Resolve");
    // the domain Booleans makes every variable a truth value
    check("Resolve(Exists(y, y > 0 && c), Booleans)", //
        "(True>0&&c)||(False>0&&c)");
  }

  @Test
  public void testSimplifyRelationContent() {
    check("Simplify(5*x == 15*y)", //
        "x==3*y");
    check("Simplify(6*x + 9 == 15*y)", //
        "3+2*x==5*y");
    check("Simplify(x/4 == y)", //
        "x==4*y");
    check("Simplify(Pi*x == Pi^3)", //
        "x==Pi^2");
    check("Simplify(4*x > 10*y)", //
        "2*x>5*y");
    // a negative left-hand side moves to the right
    check("Simplify(-3*x == 6*y)", //
        "x+2*y==0");
    check("Simplify(-4*x >= 6*y + 2)", //
        "2*x+3*y<=-1");
    // both sides negative: both are negated
    check("Simplify(-5*x == -10*y)", //
        "x==2*y");
    check("Simplify(-4*x < -8)", //
        "x>2");
    check("Simplify(7*Cos(x) == 14*y)", //
        "Cos(x)==2*y");
    // a symbolic or inexact content stays
    check("Simplify(c*x == c*y)", //
        "c*x==c*y");
    check("Simplify(0.5*x == y)", //
        "0.5*x==y");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testLerchPhiOutsideTheUnitDiskNonPositiveOrder() {
    // the order is lowered under the integral instead of summing in arbitrary precision
    // the series in arbitrary precision took about 20 seconds for so large a |z|
    check("TimeConstrained(LerchPhi(-5000.0, -1.5, 1.25), 2)", //
        "0.0000248291");
    check("LerchPhi(-4.0, -0.5, 2.5)", //
        "0.26272");
    check("LerchPhi(-6.0, -3, 0.5)", //
        "0.0247293");
    // the exact value
    check("N(LerchPhi(-6, -3, 1/2))", //
        "0.0247293");
    check("LerchPhi(-2.0, -1.5, -0.3)", //
        "0.28475");
    check("N(LerchPhi(-2, -3/2, -3/10), 20)", //
        "0.28474989073726592735");
    check("LerchPhi(3.0*I, -0.5, 1.5)", //
        "0.0288834+I*0.273377");
    check("N(LerchPhi(3*I, -1/2, 3/2), 20)", //
        "0.02888336312475114617+I*0.27337689560693103738");
    // a large order-lowering polynomial cancels: the rounding of its coefficients is bounded, or
    // the value comes from the arbitrary precision series
    check("Abs(LerchPhi(-2.0, -12.5, 0.75)/N(LerchPhi(-2, -25/2, 3/4), 30) - 1) < 10^-14", //
        "True");
  }

  @Test
  public void testSeriesOfLogarithmsAtInfinity() {
    check("Series(Log(1/x), {x, Infinity, 2})", //
        "-Log(x)+O(1/x)^3");
    check("Series(Log(5/x^3), {x, Infinity, 2})", //
        "Log(5)-3*Log(x)+O(1/x)^3");
    check("Series(Log(1/(x+2)), {x, Infinity, 2})", //
        "-Log(x)-2/x+2/x^2+O(1/x)^3");
    check("Series(Log(-1/x), {x, Infinity, 1})", //
        "I*Pi-Log(x)+O(1/x)^2");
    check("Series(Log(1/(x+2)), {x, -Infinity, 1})", //
        "I*Pi-Log(-x)-2/x+O(1/x)^2");
    check("Series(Log(x+3), {x, -Infinity, 1})", //
        "I*Pi+Log(-x)+3/x+O(1/x)^2");
    check("Series(x*Log(2-x), {x, -Infinity, 1})", //
        "Log(-x)*x-2-2/x+O(1/x)^2");
  }

  @Test
  public void testSeriesOfErfcProductsAtInfinity() {
    check("Series(Erfc(2*x), {x, Infinity, 3})", //
        "(1/(2*Sqrt(Pi)*x)-1/(16*Sqrt(Pi)*x^3)+O(1/x)^4)/E^(4*x^2)");
    check("Series(x^3*Erfc(x), {x, Infinity, 1})", //
        "(x^2/Sqrt(Pi)-1/(2*Sqrt(Pi))+O(1/x)^2)/E^x^2");
    check("Series(E^(x^2)*Erfc(x)*x, {x, Infinity, 2})", //
        "1/Sqrt(Pi)-1/(2*Sqrt(Pi)*x^2)+O(1/x)^3");
    // at least the leading term is kept
    check("Series(Erfc(x), {x, Infinity, 0})", //
        "(1/(Sqrt(Pi)*x)+O(1/x)^2)/E^x^2");
    check("Series(ExpIntegralEi(2*x), {x, Infinity, 0})", //
        "(1/(2*x)+O(1/x)^2)*E^(2*x+O(1/x)^1)");
    // a scale of unknown sign, a negative scale and a constant multiple
    check("Series(Erfc(b*x), {x, Infinity, 1})", //
        "1-Sqrt(b^2)/b+O(1/x)^2+(1/(b*Sqrt(Pi)*x)+O(1/x)^2)/E^(b^2*x^2)");
    check("Series(Erfc(-3*x), {x, Infinity, 1})", //
        "2+O(1/x)^2+(-1/(3*Sqrt(Pi)*x)+O(1/x)^2)/E^(9*x^2)");
    check("Series(Erf(-x), {x, Infinity, 1})", //
        "-1+O(1/x)^2+(1/(Sqrt(Pi)*x)+O(1/x)^2)/E^x^2");
    // products with a negative scale or with Erf keep the constant part
    check("Series(x^2*Erfc(-3*x), {x, Infinity, 1})", //
        "2*x^2+O(1/x)^2+(-x/(3*Sqrt(Pi))+1/(54*Sqrt(Pi)*x)+O(1/x)^2)/E^(9*x^2)");
    check("Series(x*Erf(x), {x, Infinity, 1})", //
        "x+O(1/x)^2+(-1/Sqrt(Pi)+O(1/x)^2)/E^x^2");
  }

  @Test
  public void testSeriesOfSumsAndHypergeometricUAtInfinity() {
    check("Series(PolyGamma(x) - Log(x) + 1/(2*x), {x, Infinity, 3})", //
        "-1/(12*x^2)+O(1/x)^4");
    check("Series(HypergeometricU(c, 1/3, x), {x, Infinity, 1})", //
        "(1+(-(2/3+c)*c)/x+O(1/x)^2)/x^c");
    // a rational first parameter: the series is truncated at an absolute order
    check("Series(HypergeometricU(3/2, 4, x), {x, Infinity, 2})", //
        "(1/x)^(3/2)+O(1/x)^(5/2)");
    // the leading term beyond the order is kept
    check("Series(HypergeometricU(13/2, 2/3, x), {x, Infinity, 1})", //
        "(1/x)^(13/2)+O(1/x)^7");
  }

  @Test
  public void testPolynomialGCDOfConstants() {
    // Pi and E are generators like variables
    check("PolynomialGCD(Pi^2*x, Pi*x^3)", //
        "Pi*x");
    check("PolynomialGCD(E*x + E^2, x^2 - E^2)", //
        "E+x");
    check("PolynomialGCD(6*Pi*x, 4*Pi^3)", //
        "2*Pi");
    // the constant doesn't decide the sign
    check("PolynomialGCD(x^2 - E^2, E - x)", //
        "-E+x");
  }

  @Test
  public void testAttributesAssignment() {
    // the list replaces all attributes, Protected included
    check("SetAttributes(protectedf, {Protected, Flat}); Attributes(protectedf) = {Orderless}", //
        "{Orderless}");
    check("Attributes(protectedf)", //
        "{Orderless}");
    check("Attributes(lockedf) = {Locked}; Attributes(lockedf) = {Flat}", //
        "{Flat}");
    check("Attributes(lockedf)", //
        "{Locked,Protected}");
    // an unknown attribute leaves the attributes as they are
    check("Attributes(unknownf) = {Flat}; Attributes(unknownf) = {Orderless, nonattribute}; "
        + "Attributes(unknownf)", //
        "{Flat}");
  }
}
