package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.junit.jupiter.api.Test;

public class ApcomplexRiccatiRefinementTest {

  private static Apcomplex[][] matrix(int columns, String... entries) {
    Apcomplex[][] m = new Apcomplex[entries.length / columns][columns];
    for (int i = 0; i < entries.length; i++) {
      m[i / columns][i % columns] = new Apfloat(entries[i], 50);
    }
    return m;
  }

  @Test
  public void testScalarEquation() {
    // x == a^2*x - (a*b*x)^2/(r+b^2*x) + q for a=2, b=q=r=1: x^2-4*x-1 == 0
    ApcomplexRiccatiRefinement.Result result =
        ApcomplexRiccatiRefinement.refine(matrix(1, "2"), matrix(1, "1"), matrix(1, "1"),
            matrix(1, "1"), matrix(1, "0"), matrix(1, "4.23606797749979"), 40, 10, true, () -> {
            });
    assertEquals(40, result.digits);
    Apfloat expected = ApfloatMath.sqrt(new Apfloat(5, 50)).add(new Apfloat(2));
    Apfloat difference = result.x[0][0].real().subtract(expected);
    assertTrue(difference.signum() == 0 || difference.scale() < -38L, difference.toString());
  }

  @Test
  public void testDecoupledSystem() {
    // two copies of the scalar equation, the second one with a=0: x == q
    ApcomplexRiccatiRefinement.Result result = ApcomplexRiccatiRefinement.refine(
        matrix(2, "2", "0", "0", "0"), matrix(1, "1", "0"), matrix(2, "1", "0", "0", "3"),
        matrix(1, "1"), matrix(1, "0", "0"), matrix(2, "4.236067", "1e-7", "1e-7", "3.0000001"),
        40, 10, true, () -> {
        });
    assertEquals(40, result.digits);
    Apfloat expected = ApfloatMath.sqrt(new Apfloat(5, 50)).add(new Apfloat(2));
    Apfloat first = result.x[0][0].real().subtract(expected);
    Apfloat second = result.x[1][1].real().subtract(new Apfloat(3, 50));
    assertTrue(first.signum() == 0 || first.scale() < -38L, first.toString());
    assertTrue(second.signum() == 0 || second.scale() < -38L, second.toString());
  }
}
