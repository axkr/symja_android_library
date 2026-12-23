package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.junit.jupiter.api.Test;

/**
 * Tests of the derivatives of the theta functions. The expected values are sums of the series with
 * 500 to 800 digits.
 */
public class ApcomplexThetaPrimeTest {

  private static void assertClose(String expected, Apfloat actual, long digits) {
    Apfloat e = new Apfloat(expected, 60);
    assertTrue(e.equalDigits(actual) >= digits, expected + " but was " + actual);
  }

  @Test
  public void testCancellation() {
    // the terms of the size 1 cancel 137 and 430 digits
    Apfloat q = new Apfloat("0.999", 20);
    Apfloat one = new Apfloat(1, 20);
    assertClose("2.397231059157408609950089077610892206622e-137",
        ApcomplexThetaMath.ellipticThetaPrime(1, one, q).real(), 18);
    assertClose("-9.375201751043922086044e-430",
        ApcomplexThetaMath.ellipticThetaPrime(3, one, q).real(), 18);
  }

  @Test
  public void testComplexArguments() {
    Apfloat third = new Apfloat(1, 40).divide(new Apfloat(3, 40));
    Apcomplex q = new Apcomplex(new Apfloat("0.25", 40), third);
    Apcomplex z = new Apcomplex(new Apfloat("0.5", 40), new Apfloat(1, 40));
    String[][] expected = {
        {"-7.738268378188362398777588293647967895136", "-5.669127820763876809228940308321953732031"},
        {"3.57545927972960230304190861386706754408", "-5.821546046015582368733624264461295106925"},
        {"5.209761802286887184698266992179362259315", "-5.809931676740485748557222355191691667547"},
        {"7.792975134504795913968188505006832783984", "7.63589906101197219643976668975365927536"}};
    for (int k = 1; k <= 4; k++) {
      Apcomplex value = ApcomplexThetaMath.ellipticThetaPrime(k, z, q);
      assertClose(expected[k - 1][0], value.real(), 37);
      assertClose(expected[k - 1][1], value.imag(), 37);
    }
  }

  @Test
  public void testSpecialValues() {
    Apfloat half = new Apfloat("0.5", 30);
    // theta1'(0) == theta2(0) theta3(0) theta4(0)
    Apcomplex product = ApcomplexThetaMath.ellipticTheta(2, Apcomplex.ZERO, half)
        .multiply(ApcomplexThetaMath.ellipticTheta(3, Apcomplex.ZERO, half))
        .multiply(ApcomplexThetaMath.ellipticTheta(4, Apcomplex.ZERO, half));
    assertTrue(product.equalDigits(ApcomplexThetaMath.ellipticThetaPrime(1, Apcomplex.ZERO, half)) >= 27);
    for (int k = 2; k <= 4; k++) {
      assertTrue(ApcomplexThetaMath.ellipticThetaPrime(k, Apcomplex.ZERO, half).isZero());
    }
    for (int k = 1; k <= 4; k++) {
      assertTrue(ApcomplexThetaMath.ellipticThetaPrime(k, half, Apfloat.ZERO).isZero());
    }
    assertThrows(ArithmeticException.class,
        () -> ApcomplexThetaMath.ellipticThetaPrime(1, half, new Apfloat("1.5", 30)));
  }
}
