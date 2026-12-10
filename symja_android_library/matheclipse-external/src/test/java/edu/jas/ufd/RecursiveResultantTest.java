package edu.jas.ufd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import edu.jas.arith.BigInteger;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.PolyUtil;
import edu.jas.poly.TermOrderByName;

/**
 * Tests the resultant of bivariate polynomials, which {@link GreatestCommonDivisorSubres} computes
 * with a subresultant remainder sequence and {@link GreatestCommonDivisorSimple} with a pseudo
 * remainder sequence over the coefficient ring <code>Z[a]</code>. Its value at
 * <code>a==v</code> must be the resultant of the polynomials at <code>a==v</code>, which the
 * univariate {@link GreatestCommonDivisorSubres#baseResultant} computes.
 */
public class RecursiveResultantTest {

  private final GenPolynomialRing<BigInteger> pfac = new GenPolynomialRing<BigInteger>(
      BigInteger.ZERO, 2, TermOrderByName.INVLEX, new String[] {"a", "b"});

  /** The polynomials in <code>b</code> with coefficients in <code>Z[a]</code>. */
  private final GenPolynomialRing<GenPolynomial<BigInteger>> rfac = pfac.recursive(1);

  private final GenPolynomialRing<BigInteger> cfac =
      new GenPolynomialRing<BigInteger>(BigInteger.ZERO, 1, TermOrderByName.INVLEX,
          new String[] {"a"});

  private final GenPolynomialRing<BigInteger> dfac =
      new GenPolynomialRing<BigInteger>(BigInteger.ZERO, 1, TermOrderByName.INVLEX,
          new String[] {"b"});

  private void checkAtPoints(String p, String s) {
    checkAtPoints(p, s, new GreatestCommonDivisorSubres<BigInteger>());
    checkAtPoints(p, s, new GreatestCommonDivisorSimple<BigInteger>());
  }

  private void checkAtPoints(String p, String s, GreatestCommonDivisorAbstract<BigInteger> gcd) {
    GreatestCommonDivisorSubres<BigInteger> subres = new GreatestCommonDivisorSubres<BigInteger>();
    GenPolynomial<GenPolynomial<BigInteger>> pr = PolyUtil.<BigInteger>recursive(rfac, pfac.parse(p));
    GenPolynomial<GenPolynomial<BigInteger>> sr = PolyUtil.<BigInteger>recursive(rfac, pfac.parse(s));
    GenPolynomial<GenPolynomial<BigInteger>> result = gcd.recursiveUnivariateResultant(pr, sr);
    assertEquals(0, result.degree(0), gcd.getClass().getSimpleName());
    GenPolynomial<BigInteger> inA = result.leadingBaseCoefficient();
    for (long v = -3; v <= 3; v++) {
      BigInteger a = new BigInteger(v);
      GenPolynomial<BigInteger> pv = PolyUtil.<BigInteger>evaluateFirstRec(cfac, dfac, pr, a);
      GenPolynomial<BigInteger> sv = PolyUtil.<BigInteger>evaluateFirstRec(cfac, dfac, sr, a);
      if (pv.degree(0) != pr.degree(0) || sv.degree(0) != sr.degree(0)) {
        // a leading coefficient vanishes: the resultant of lower degrees is another one
        continue;
      }
      BigInteger expected = subres.baseResultant(pv, sv).leadingBaseCoefficient();
      BigInteger actual = PolyUtil.<BigInteger>evaluateMain(BigInteger.ZERO, inA, a);
      assertEquals(expected, actual,
          gcd.getClass().getSimpleName() + " a=" + v + " res=" + inA);
    }
  }

  @Test
  public void testCubicDiscriminant() {
    // res(b^3+a*b+1, 3*b^2+a) = 4*a^3+27
    checkAtPoints("b^3 + a*b + 1", "3*b^2 + a");
    GreatestCommonDivisorSubres<BigInteger> subres = new GreatestCommonDivisorSubres<BigInteger>();
    assertEquals(pfac.parse("4*a^3 + 27"),
        subres.resultant(pfac.parse("b^3 + a*b + 1"), pfac.parse("3*b^2 + a")));
  }

  @Test
  public void testLongRemainderSequence() {
    // the last remainder, constant in b, has to be divided by g*h^delta as well
    checkAtPoints("b^6 - 21*a^2*b^4 + 35*a^4*b^2 + b^2 - 7*a^6 - 3*a^2",
        "3*b^5 - 42*a^2*b^3 + 35*a^4*b + b");
    checkAtPoints("b^5 + a*b^3 - 2*b + a^2", "5*b^4 + 3*a*b^2 - 2");
    checkAtPoints("b^4 - 3*a*b^2 + a^3", "b^3 + a*b - 1");
  }

  @Test
  public void testNegativeLeadingCoefficients() {
    // the sign of a leading coefficient is part of the resultant: res(-P,S) = (-1)^deg(S) res(P,S)
    checkAtPoints("-b^2 + a", "b - 1");
    checkAtPoints("b^3 + a*b + 1", "-3*b^2 - a");
    checkAtPoints("-b^3 + a", "-b^2 + 2*a*b + 1");
    checkAtPoints("-a*b^3 + b - 2", "-a^2*b^2 + 3");
  }
}
