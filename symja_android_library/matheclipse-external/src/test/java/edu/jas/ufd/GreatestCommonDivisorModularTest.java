package edu.jas.ufd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.Random;
import org.junit.jupiter.api.Test;
import edu.jas.arith.BigInteger;
import edu.jas.arith.ModLong;
import edu.jas.arith.ModLongRing;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.TermOrder;

/**
 * Compares the modular algorithms with a polynomial remainder sequence, for a degree order, where
 * the leading term isn't the one of the main variable, and for the lexicographic order.
 */
public class GreatestCommonDivisorModularTest {

  private static final TermOrder[] ORDERS =
      {new TermOrder(TermOrder.IGRLEX), new TermOrder(TermOrder.INVLEX)};

  @Test
  public void testEqualPolynomials() {
    GenPolynomialRing<BigInteger> ring =
        new GenPolynomialRing<BigInteger>(new BigInteger(), new String[] {"y", "z"});
    GenPolynomial<BigInteger> p = ring.parse("6 y * z - y^2 - 8 z + y");
    assertEquals(p, new GreatestCommonDivisorModular<ModLong>().gcd(p, p));
  }

  @Test
  public void testRandomIntegers() {
    Random random = new Random(1311);
    GreatestCommonDivisorAbstract<BigInteger> modular = new GreatestCommonDivisorModular<ModLong>();
    GreatestCommonDivisorAbstract<BigInteger> reference =
        new GreatestCommonDivisorSubres<BigInteger>();
    for (int i = 0; i < 400; i++) {
      GenPolynomialRing<BigInteger> ring =
          new GenPolynomialRing<BigInteger>(new BigInteger(), 2 + i % 2, ORDERS[i / 200]);
      GenPolynomial<BigInteger> g = ring.random(4, 4, 3, 0.6f, random);
      GenPolynomial<BigInteger> a = g.multiply(ring.random(3, 3, 3, 0.5f, random));
      GenPolynomial<BigInteger> b = g.multiply(ring.random(3, 3, 3, 0.5f, random));
      assertEquals(reference.gcd(a, b).abs(), modular.gcd(a, b).abs(), a + " and " + b);
    }
  }

  @Test
  public void testRandomPrimeField() {
    Random random = new Random(1312);
    ModLongRing field = new ModLongRing(32003, true);
    GreatestCommonDivisorAbstract<ModLong> dense = new GreatestCommonDivisorModEval<ModLong>();
    GreatestCommonDivisorAbstract<ModLong> reference = new GreatestCommonDivisorSubres<ModLong>();
    for (int i = 0; i < 1000; i++) {
      GenPolynomialRing<ModLong> ring =
          new GenPolynomialRing<ModLong>(field, 2 + i % 2, ORDERS[i / 500]);
      GenPolynomial<ModLong> g = ring.random(4, 4, 3, 0.6f, random);
      GenPolynomial<ModLong> a = g.multiply(ring.random(3, 3, 3, 0.5f, random));
      GenPolynomial<ModLong> b = g.multiply(ring.random(3, 3, 3, 0.5f, random));
      assertEquals(reference.gcd(a, b).monic(), dense.gcd(a, b).monic(), a + " and " + b);
    }
  }
}
