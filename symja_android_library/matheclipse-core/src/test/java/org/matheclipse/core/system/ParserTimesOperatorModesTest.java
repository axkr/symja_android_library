package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.parser.client.ParserConfig;

/** The same inputs with each setting of the parser for the operator <code>*</code>. */
@Isolated("changes the parser settings of the JVM")
public class ParserTimesOperatorModesTest extends ExprEvaluatorTestCase {

  @Test
  public void testGithub18() {
    // github issue #18
    boolean old = ParserConfig.EXPLICIT_TIMES_OPERATOR;
    try {
      ParserConfig.EXPLICIT_TIMES_OPERATOR = false;
      if (!ParserConfig.EXPLICIT_TIMES_OPERATOR) {
        ParserConfig.DOMINANT_IMPLICIT_TIMES = true;
        if (ParserConfig.DOMINANT_IMPLICIT_TIMES) {
          check("Hold(1/2Pi) // FullForm", "Hold(Power(Times(2, Pi), -1))");
          check("1/2Pi // FullForm", "Times(Rational(1,2), Power(Pi, -1))");
          check("1/2(a+b) // FullForm", "Times(Rational(1,2), Power(Plus(a, b), -1))");
          check("1/(a+b)2 // FullForm", "Times(Rational(1,2), Power(Plus(a, b), -1))");
          check("a^(b)(c) // FullForm", "Power(a, Times(b, c))");
        }
        ParserConfig.DOMINANT_IMPLICIT_TIMES = false;
        if (!ParserConfig.DOMINANT_IMPLICIT_TIMES) {
          check("Hold(1/2Pi) // FullForm", "Hold(Times(Times(Rational(1,2), 1), Pi))");
          check("1/2Pi // FullForm", "Times(Rational(1,2), Pi)");
          check("1/2(a+b) // FullForm", "Times(Rational(1,2), Plus(a, b))");
          check("1/(a+b)2 // FullForm", "Times(2, Power(Plus(a, b), -1))");
          check("a^(b)(c) // FullForm", "Times(Power(a, b), c)");
        }
        check("0.1758368*0.4112540785271148*0.0*9.986163076795545E-11", //
            "-11.0");
        check("2(b+c) // FullForm", //
            "Times(2, Plus(b, c))");
        check("2(b+c)3 // FullForm", //
            "Times(6, Plus(b, c))");
        check("a(b+c) // FullForm", //
            "a(Plus(b, c))");
        check("a*(b+c) // FullForm", //
            "Times(a, Plus(b, c))");
        check("1E-2 // FullForm", //
            "Plus(-2, E)");
        check("1E+2 // FullForm", //
            "Plus(2, E)");
        checkNumeric("1.0E-2 // FullForm", //
            "0.7182818284590451`");
        checkNumeric("1.0e-2 // FullForm", //
            "Plus(-2, e)");
        checkNumeric("1x-2 // FullForm", //
            "Plus(-2, x)");
        check("N(1E-2)", "0.718282");
        check("0x1  // FullForm", "0");
        check("0xf  // FullForm", "0");
        check("0y1  // FullForm ", "0");
      }
      ParserConfig.EXPLICIT_TIMES_OPERATOR = true;
      if (ParserConfig.EXPLICIT_TIMES_OPERATOR) {
        // the machine zero times numbers is the machine zero
        check("0.1758368*0.4112540785271148*0.0*9.986163076795545E-11", //
            "0.0");
        check("2(b+c)", //
            "Syntax error in line: 1 - End-of-file not reached.\n" + "2(b+c)\n" + " ^");
        check("2(b+c)3 // FullForm", "Syntax error in line: 1 - End-of-file not reached.\n"
            + "2(b+c)3 // FullForm\n" + " ^");
        check("2*(b+c) // FullForm", //
            "Times(2, Plus(b, c))");
        check("2*(b+c)*3 // FullForm", //
            "Times(6, Plus(b, c))");
        check("a(b+c) // FullForm", //
            "a(Plus(b, c))");
        check("a*(b+c) // FullForm", //
            "Times(a, Plus(b, c))");
        check("1E-2 // FullForm", //
            "0.01");
        check("1E+2 // FullForm", //
            "100.0");
        checkNumeric("1.0E-2 // FullForm", //
            "0.01");
        checkNumeric("1x-2 // FullForm", //
            "Syntax error in line: 1 - End-of-file not reached.\n" + //
                "1x-2 // FullForm\n" + //
                " ^");
        check("N(1E-2)", "0.01");
        check("0x1", "1");
        check("0xf", "15");
        check("0y1", //
            "Syntax error in line: 1 - End-of-file not reached.\n" + //
                "0y1\n" + //
                " ^");
        checkNumeric("-3.1434555694057773E-11", //
            "-3.143455569405777E-11");
      }
    } finally {
      ParserConfig.EXPLICIT_TIMES_OPERATOR = old;
    }
  }
}
