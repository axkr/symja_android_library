package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;

/**
 * <code>Expand</code> of powers of sums with more terms than an expression may have, and with own
 * rules for the arithmetic functions.
 */
@Isolated("changes a size limit and the rules of Plus, Times and Power for all engines")
public class SparsePolynomialIsolatedTest extends ExprEvaluatorTestCase {

  /** The result of <code>input</code> with the heap product on or off. */
  private String eval(String input, boolean heap) {
    boolean saved = Config.EXPAND_HEAP_PRODUCT;
    try {
      Config.EXPAND_HEAP_PRODUCT = heap;
      return evaluator.eval(input).toString();
    } finally {
      Config.EXPAND_HEAP_PRODUCT = saved;
    }
  }

  @Test
  public void testPowerSizeLimits() {
    // more than Integer.MAX_VALUE steps both ways: the term by term expansion gives up at once
    String huge = "Expand(Sum(x^i,{i,0,199})^100000)";
    String expected = eval(huge, false);
    assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertEquals(expected, eval(huge, true)));
    int maxASTSize = Config.MAX_AST_SIZE;
    try {
      // 27001 terms: an intermediate power exceeds the limit long before the last multiplication
      Config.MAX_AST_SIZE = 1000;
      String dense = "Expand(Sum(x^i,{i,0,9})^3000)";
      String limited = eval(dense, false);
      assertTimeoutPreemptively(Duration.ofSeconds(10),
          () -> assertEquals(limited, eval(dense, true)));
      // 181 terms fit, although the multinomial theorem has 10015005 of them
      check("Length(Expand(Sum(x^i,{i,0,9})^20))", //
          "181");
    } finally {
      Config.MAX_AST_SIZE = maxASTSize;
    }
  }

  @Test
  public void testStampedResultMeetsPowerRule() {
    // the result is stamped as evaluated only if no rule of Power, Times or Plus can apply to it
    try {
      evaluator.eval("Unprotect(Power); Power(w,3)=powerrule");
      String input = "Expand((1+w+v+u)^4)";
      String expected = eval(input, false);
      assertTrue(expected.contains("powerrule"), expected);
      assertEquals(expected, eval(input, true));
      String product = "Expand((1+w+v+u+w*u)*(1+w^2+v+u^2+w*v))";
      assertEquals(eval(product, false), eval(product, true));
    } finally {
      evaluator.eval("Power(w,3)=.; Protect(Power)");
    }
    assertEquals("{}", evaluator.eval("Select(DownValues(Power), !FreeQ(#, w)&)").toString());
  }

  @Test
  public void testStampedResultMeetsTimesRule() {
    // no rule of Power: only the rule of Times keeps the result from being stamped
    try {
      evaluator.eval("Unprotect(Times); Times(6,v,w)=timesrule");
      String input = "Expand((1+w+v+u)^3)";
      String expected = eval(input, false);
      assertTrue(expected.contains("timesrule"), expected);
      assertEquals(expected, eval(input, true));
    } finally {
      evaluator.eval("Times(6,v,w)=.; Protect(Times)");
    }
    assertEquals("{}", evaluator.eval("DownValues(Times)").toString());
  }

  @Test
  public void testStampedResultMeetsPlusRule() {
    // no rule of Power or Times: only the rule of Plus keeps the result from being stamped
    try {
      evaluator.eval("Unprotect(Plus); Plus(v^3,w^3,rest___):=plusrule+rest");
      String input = "Expand((1+w+v+u)^3)";
      String expected = eval(input, false);
      assertTrue(expected.contains("plusrule"), expected);
      assertEquals(expected, eval(input, true));
    } finally {
      evaluator.eval("Plus(v^3,w^3,rest___)=.; Protect(Plus)");
    }
    assertEquals("{}", evaluator.eval("DownValues(Plus)").toString());
  }
}
