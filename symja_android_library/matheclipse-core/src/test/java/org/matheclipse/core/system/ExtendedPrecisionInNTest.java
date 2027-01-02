package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;

/** <code>N</code> with {@link Config#USE_EXTENDED_PRECISION_IN_N}. */
@Isolated("changes settings of the JVM")
public class ExtendedPrecisionInNTest extends ExprEvaluatorTestCase {

  @Test
  public void testNIssue1065() {
    check(
        "(529944115939767556068257065958983640547328-67852391143724744330116623333929624535040*Sqrt(61))/((203833064-26073320*Sqrt(61))*(-650282536985455220412264441675776+83260147110523554988992408780800*Sqrt(61))) // Together", //
        "-2");

    check("m = {{-2,-2,4},{-1,-3,7},{2,4,6}};", //
        "");
    check("s= Transpose(Eigenvectors(m))", //
        "{{1/38*(-29+5*Sqrt(61)),1/38*(-29-5*Sqrt(61)),-2},{1/38*(-33+7*Sqrt(61)),1/38*(-\n"
            + "33-7*Sqrt(61)),1},{1,1,0}}");
    check("j = {{1+Sqrt(61),0,0},{0,1-Sqrt(61),0},{0,0,-1}};", //
        "");
    check("s1 = Inverse(s);", //
        "");
    check("s.j.s1 // Simplify", //
        "{{-2,-2,4},{-1,-3,7},{2,4,6}}");
    check(
        "(529944115939767556068257065958983640547328-67852391143724744330116623333929624535040*Sqrt(61))/((203833064-26073320*Sqrt(61))*(-650282536985455220412264441675776+83260147110523554988992408780800*Sqrt(61))) // Together", //
        "-2");
    try {
      Config.USE_EXTENDED_PRECISION_IN_N = true;
      check("-650282536985455220412264441675776 + 83260147110523554988992408780800 * Sqrt(61) // N", //
          "4.51742*10^20");
      // correct result by using apfloat precision evaluation in N()
      check("s.j.s1 // N", //
          "{{-2.0,-2.0,4.0},{-1.0,-3.0,7.0},{2.0,4.0,6.0}}");
    } finally {
      Config.USE_EXTENDED_PRECISION_IN_N = false;
    }

    check("-650282536985455220412264441675776 + 83260147110523554988992408780800 * Sqrt(61) // N", //
        "4.51657*10^20");
    // returns wrong result because of precision loss:
    check("s.j.s1 // N", //
        "{{-2.0,-2.0,4.0},{-1.0,-3.0,7.0},{2.0,4.0,6.0}}");

  }
}
