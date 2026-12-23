package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.junit.jupiter.api.Test;

public class ApcomplexBesselOrderMathTest {

  private static final FixedPrecisionApfloatHelper H = new FixedPrecisionApfloatHelper(40);

  private static Apcomplex derivative(boolean first, boolean bessel, Apcomplex nu, Apcomplex z) {
    return first ? ApcomplexBesselOrderMath.firstKind(nu, z, bessel, H, () -> {
    }) : ApcomplexBesselOrderMath.secondKind(nu, z, bessel, H, () -> {
    });
  }

  private static Apcomplex function(boolean first, boolean bessel, Apcomplex nu, Apcomplex z) {
    if (first) {
      return bessel ? H.besselJ(nu, z) : H.besselI(nu, z);
    }
    return bessel ? H.besselY(nu, z) : H.besselK(nu, z);
  }

  @Test
  public void testAgainstTheDifferenceQuotient() {
    Apcomplex[] orders = {new Apfloat("0.3", 60), new Apfloat("-1.7", 60),
        new Apcomplex(new Apfloat("2.4", 60), new Apfloat("0.6", 60))};
    Apcomplex[] arguments = {new Apfloat("2.2", 60),
        new Apcomplex(new Apfloat("1.1", 60), new Apfloat("-0.9", 60))};
    Apfloat step = new Apfloat("1e-10", 60);
    for (boolean first : new boolean[] {true, false}) {
      for (boolean bessel : new boolean[] {true, false}) {
        for (Apcomplex nu : orders) {
          for (Apcomplex z : arguments) {
            // the central difference has an error of about 10^-20
            Apcomplex quotient = H.divide(
                H.subtract(function(first, bessel, H.add(nu, step), z),
                    function(first, bessel, H.subtract(nu, step), z)),
                H.multiply(step, new Apfloat(2, 60)));
            Apcomplex value = derivative(first, bessel, nu, z);
            assertTrue(H.subtract(value, quotient).scale() < value.scale() - 16L,
                first + " " + bessel + " " + nu + " " + z + ": " + value + " " + quotient);
          }
        }
      }
    }
  }

  @Test
  public void testIntegerOrder() {
    assertNull(derivative(true, true, new Apfloat(-2, 60), new Apfloat(1, 60)));
    assertNull(derivative(false, true, new Apfloat(2, 60), new Apfloat(1, 60)));
  }
}
