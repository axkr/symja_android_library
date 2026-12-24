package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.InfiniteExpansionException;
import org.junit.jupiter.api.Test;

/** Tests of {@link ApfloatFunctions}. The expected values were calculated with mpmath. */
public class ApfloatFunctionsTest {

  private static void assertClose(Apcomplex expected, Apcomplex actual, long digits) {
    Apcomplex difference = expected.subtract(actual);
    assertTrue(difference.isZero() || difference.scale() <= expected.scale() - digits,
        () -> "expected " + expected + " but was " + actual);
  }

  @Test
  public void testRiemannSiegelZNextToAZero() {
    assertClose(new Apfloat("-4.9548947047139657074974777928035925e-29"),
        ApfloatFunctions.riemannSiegelZ(new Apfloat("14.1347251417346937904572519835", 30)), 29);
    assertClose(new Apfloat("1.1016286683392180525794525116745547e-28"),
        ApfloatFunctions.riemannSiegelZ(new Apfloat("21.0220396387715549926284795938", 30)), 29);
  }

  @Test
  public void testRiemannSiegelZOfAnExactNumber() {
    assertClose(new Apfloat("-1.460354508809586812889499152515298"),
        ApfloatFunctions.riemannSiegelZ(Apfloat.ZERO, 30), 29);
    assertThrows(InfiniteExpansionException.class,
        () -> ApfloatFunctions.riemannSiegelZ(Apfloat.ZERO));
  }

  @Test
  public void testArcCoshNextToTheBranchPoints() {
    Apcomplex value = ApfloatFunctions
        .arcCosh(new Apcomplex(new Apfloat(1, 40), new Apfloat("1e-20", 40)));
    assertEquals(40, value.precision());
    assertClose(new Apcomplex(new Apfloat("0.000000000100000000000000000000083333333333333333333146"),
        new Apfloat("0.0000000000999999999999999999999166666666666666666664792")), value, 39);
    value = ApfloatFunctions
        .arcCosh(new Apcomplex(new Apfloat(-1, 40), new Apfloat("-1e-24", 40)));
    assertClose(new Apfloat("0.00000000000100000000000000000000000008333333333333333333"),
        value.real(), 39);
    assertClose(new Apfloat("-3.14159265358879323846264338327950288428050273"), value.imag(), 39);
    // imaginary between the branch points
    value = ApfloatFunctions.arcCosh(new Apfloat("-0.5", 40));
    assertEquals(0, value.real().signum());
    assertClose(new Apfloat("2.09439510239319549230842892218633525613144627"), value.imag(), 39);
  }

  @Test
  public void testPowerWithALargeExponent() {
    FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(30);
    assertClose(new Apfloat("1.37783837699321636534375295348085921447880388e+536"),
        ApfloatFunctions.pow(new Apfloat("1.0001", 30), new Apfloat("12345678.5", 30), h), 29);
    assertClose(new Apfloat("9.81929213577464521774697953492963843812834017e+443888"),
        ApfloatFunctions.pow(new Apfloat("0.875", 30), new Apfloat("-7654321.25", 30), h), 29);
    assertClose(new Apfloat("9.79180530353492962377736123265077291526753977e+390004"),
        ApfloatFunctions.pow(new Apfloat("3.25e40000", 30), new Apfloat("9.75", 30), h), 29);
  }
}
