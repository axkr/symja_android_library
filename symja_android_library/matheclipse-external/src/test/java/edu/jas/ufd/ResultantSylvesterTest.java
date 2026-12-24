package edu.jas.ufd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import edu.jas.arith.BigInteger;
import edu.jas.arith.ModLong;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.TermOrderByName;

/**
 * Compares the resultant algorithms for integer polynomials in one, two and three variables with
 * the determinant of the Sylvester matrix. All algorithms must give the same value, sign included,
 * because {@link GCDProxy} returns the result of whichever algorithm finishes first.
 */
public class ResultantSylvesterTest {

  private static final String[] NAMES = {"a", "b", "x"};

  private static GenPolynomialRing<BigInteger> ring(int variables) {
    String[] names = new String[variables];
    System.arraycopy(NAMES, NAMES.length - variables, names, 0, variables);
    return new GenPolynomialRing<BigInteger>(BigInteger.ZERO, variables, TermOrderByName.INVLEX,
        names);
  }

  private static List<GreatestCommonDivisorAbstract<BigInteger>> algorithms() {
    List<GreatestCommonDivisorAbstract<BigInteger>> list = new ArrayList<>();
    list.add(new GreatestCommonDivisorSubres<BigInteger>());
    list.add(new GreatestCommonDivisorSimple<BigInteger>());
    list.add(new GreatestCommonDivisorModular<ModLong>());
    list.add(new GreatestCommonDivisorModular<ModLong>(true));
    return list;
  }

  /** The determinant by expansion along the first row. */
  private static GenPolynomial<BigInteger> determinant(List<List<GenPolynomial<BigInteger>>> m,
      GenPolynomialRing<BigInteger> ring) {
    if (m.isEmpty()) {
      return ring.getONE();
    }
    GenPolynomial<BigInteger> sum = ring.getZERO();
    for (int j = 0; j < m.size(); j++) {
      GenPolynomial<BigInteger> c = m.get(0).get(j);
      if (c.isZERO()) {
        continue;
      }
      List<List<GenPolynomial<BigInteger>>> minor = new ArrayList<>();
      for (List<GenPolynomial<BigInteger>> row : m.subList(1, m.size())) {
        List<GenPolynomial<BigInteger>> r = new ArrayList<>(row);
        r.remove(j);
        minor.add(r);
      }
      GenPolynomial<BigInteger> t = c.multiply(determinant(minor, ring));
      sum = j % 2 == 0 ? sum.sum(t) : sum.subtract(t);
    }
    return sum;
  }

  /** The coefficients of the main variable, highest degree first, as polynomials of the ring. */
  private static List<GenPolynomial<BigInteger>> coefficients(GenPolynomial<BigInteger> p) {
    List<GenPolynomial<BigInteger>> list = new ArrayList<>();
    GenPolynomialRing<BigInteger> ring = p.ring;
    for (long d = p.degree(ring.nvar - 1); d >= 0; d--) {
      GenPolynomial<BigInteger> c = ring.getZERO();
      for (var m : p) {
        if (m.e.getVal(0) == d) {
          c = c.sum(m.c, m.e.subst(0, 0L));
        }
      }
      list.add(c);
    }
    return list;
  }

  private static GenPolynomial<BigInteger> sylvester(GenPolynomial<BigInteger> p,
      GenPolynomial<BigInteger> s) {
    List<GenPolynomial<BigInteger>> pc = coefficients(p);
    List<GenPolynomial<BigInteger>> sc = coefficients(s);
    int e = pc.size() - 1;
    int f = sc.size() - 1;
    List<List<GenPolynomial<BigInteger>>> matrix = new ArrayList<>();
    for (int i = 0; i < e + f; i++) {
      List<GenPolynomial<BigInteger>> source = i < f ? pc : sc;
      int shift = i < f ? i : i - f;
      List<GenPolynomial<BigInteger>> row = new ArrayList<>();
      for (int j = 0; j < e + f; j++) {
        row.add(j < shift || j - shift >= source.size() ? p.ring.getZERO() : source.get(j - shift));
      }
      matrix.add(row);
    }
    return determinant(matrix, p.ring);
  }

  private static void check(GenPolynomial<BigInteger> p, GenPolynomial<BigInteger> s) {
    GenPolynomial<BigInteger> expected = sylvester(p, s);
    for (GreatestCommonDivisorAbstract<BigInteger> algorithm : algorithms()) {
      assertEquals(expected, algorithm.resultant(p, s),
          algorithm.getClass().getSimpleName() + ": res(" + p + ", " + s + ")");
    }
  }

  /** A random polynomial of the degree in the main variable. */
  private static GenPolynomial<BigInteger> random(GenPolynomialRing<BigInteger> ring, int degree,
      int bound, Random random) {
    GenPolynomial<BigInteger> p = ring.getZERO();
    for (int d = 0; d <= degree; d++) {
      GenPolynomial<BigInteger> c = ring.getZERO();
      for (int k = 0; k < (ring.nvar == 1 ? 1 : 2); k++) {
        GenPolynomial<BigInteger> t =
            ring.getONE().multiply(new BigInteger(random.nextInt(2 * bound + 1) - bound));
        for (int v = 1; v < ring.nvar; v++) {
          t = t.multiply(ring.univariate(v, random.nextInt(3)));
        }
        c = c.sum(t);
      }
      if (d == degree && c.isZERO()) {
        c = ring.getONE().negate();
      }
      p = p.sum(c.multiply(ring.univariate(0, d)));
    }
    return p;
  }

  @Test
  public void testExchangedOddDegrees() {
    // res(P,S) = (-1)^(deg(P)*deg(S)) * res(S,P)
    GenPolynomialRing<BigInteger> ring = ring(3);
    check(ring.parse("-7 - x"), ring.parse("a*x + b"));
    check(ring.parse("a*x + b"), ring.parse("-7 - x"));
    check(ring.parse("-7 - x"), ring.parse("a*x^3 + b*x - 2"));
    check(ring.parse("a*x^3 + b*x - 2"), ring.parse("-7 - x"));
  }

  @Test
  public void testLargeCoefficients() {
    // the modular algorithm has to combine enough primes
    GenPolynomialRing<BigInteger> ring = ring(1);
    check(ring.parse("-9*x^6 + 6*x^3 + 6*x^2 - 3*x"),
        ring.parse("-54*x^5 + 18*x^2 + 12*x - 3"));
    check(ring.parse("x^5 + 3*x - 1"),
        ring.parse("123456789012345678901234567890*x + 987654321098765432109876543211"));
  }

  @Test
  public void testRandomPolynomials() {
    Random random = new Random(20261221L);
    for (int variables = 1; variables <= 3; variables++) {
      GenPolynomialRing<BigInteger> ring = ring(variables);
      for (int trial = 0; trial < 45 / (variables * variables); trial++) {
        int bound = trial % 3 == 0 ? 100000 : 9;
        int maxDegree = variables == 1 ? 4 : 3;
        check(random(ring, 1 + random.nextInt(maxDegree), bound, random),
            random(ring, 1 + random.nextInt(maxDegree), bound, random));
      }
    }
  }
}
