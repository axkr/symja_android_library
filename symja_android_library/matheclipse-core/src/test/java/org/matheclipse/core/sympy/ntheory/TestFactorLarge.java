package org.matheclipse.core.sympy.ntheory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IPair;
import org.matheclipse.core.system.ExprEvaluatorTestCase;
import org.matheclipse.core.system.TestTags;

/** Perfect powers above {@link Config#MAX_BIT_LENGTH} of the tests. */
@Isolated("changes a size limit of the JVM")
public class TestFactorLarge extends ExprEvaluatorTestCase {

  @Tag(TestTags.SLOW)
  @Test
  public void testPerfectPowerLarge() {
    // the test case limits the bit length to 200000
    final int maxBitLength = Config.MAX_BIT_LENGTH;
    Config.MAX_BIT_LENGTH = Integer.MAX_VALUE;
    try {
      perfectPowerLarge();
    } finally {
      Config.MAX_BIT_LENGTH = maxBitLength;
    }
  }

  private void perfectPowerLarge() {
    // assert perfect_power(2**10007) == (2, 10007)
    assertEquals(Factor.perfectPower(F.ZZ(2).powerRational(10007)).toString(), //
        "{2,10007}");
    // assert perfect_power(2**10007 + 1) is False
    assertFalse(Factor.perfectPower(F.ZZ(2).powerRational(10007).add(F.C1)).isPresent());
    // assert perfect_power(2**10007 - 1) is False
    assertFalse(Factor.perfectPower(F.ZZ(2).powerRational(10007).subtract(F.C1)).isPresent());
    // assert perfect_power((10**40000)**2, big=False) == (10**40000, 2)
    IInteger ten40000 = F.ZZ(10).powerRational(40000);
    IPair m = Factor.perfectPower(ten40000.powerRational(2), F.NIL, false, true);
    assertTrue(m.isPresent() && m.first().equals(ten40000) && m.second().equals(F.C2));
    // assert perfect_power(10**100000) == (10, 100000)
    assertEquals(Factor.perfectPower(F.ZZ(10).powerRational(100000)).toString(), //
        "{10,100000}");
    // assert perfect_power(10**100001) == (10, 100001)
    assertEquals(Factor.perfectPower(F.ZZ(10).powerRational(100001)).toString(), //
        "{10,100001}");
  }
}
