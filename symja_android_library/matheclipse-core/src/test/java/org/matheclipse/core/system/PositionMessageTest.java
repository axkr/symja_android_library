package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;

/**
 * The messages which name a position in a call print the call and the position in the order of
 * their template, and the message for an argument which is no option names the argument.
 */
public class PositionMessageTest extends ExprEvaluatorTestCase {

  /** Evaluate <code>input</code> and return what was printed as messages. */
  private String messagesOf(String input) {
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    PrintStream old = evaluator.getEvalEngine().getErrorPrintStream();
    evaluator.getEvalEngine().setErrorPrintStream(new PrintStream(buffer, true));
    try {
      evaluator.eval(input);
    } finally {
      evaluator.getEvalEngine().setErrorPrintStream(old);
    }
    return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
  }

  @Test
  public void testArgumentOrder() {
    assertEquals("{Sin(Pi),3}", Errors.positionMessageArguments("intpm", F.Sin(S.Pi), 3).toString());
    assertEquals("{Sin(Pi),3}", Errors.positionMessageArguments("intnm", F.Sin(S.Pi), 3).toString());
    assertEquals("{Sin(Pi),3}", Errors.positionMessageArguments("intp", F.Sin(S.Pi), 3).toString());
    for (String tag : new String[] {"normal", "string", "list", "innf", "ilsmn"}) {
      assertEquals("{3,Sin(Pi)}", Errors.positionMessageArguments(tag, F.Sin(S.Pi), 3).toString(), tag);
    }
  }

  @Test
  public void testCallAndPosition() {
    assertEquals(
        "SeedRandom: Non-negative machine-sized integer expected at position 1 in SeedRandom(-3).\n",
        messagesOf("SeedRandom(-3)"));
    assertEquals(
        "ArrayFlatten: Non-negative machine-sized integer expected at position 2 in ArrayFlatten({{1}},-1).\n",
        messagesOf("ArrayFlatten({{1}}, -1)"));
    assertEquals("RandomPrime: Positive integer expected at position 1 in RandomPrime(1).\n",
        messagesOf("RandomPrime(1)"));
    assertEquals("GatherBy: List expected at position 1 in GatherBy(u,f).\n",
        messagesOf("GatherBy(u, f)"));
    assertEquals(
        "SatisfiabilityInstances: Positive machine-sized integer expected at position 3 in SatisfiabilityInstances(u||v,{u,v},w).\n",
        messagesOf("SatisfiabilityInstances(u || v, {u, v}, w)"));
  }

  @Test
  public void testNonOption() {
    String tail = " An option must be a rule or a list of rules.\n";
    assertEquals(
        "SeedRandom: Options expected (instead of 3) beyond position 1 in SeedRandom(7,3)." + tail,
        messagesOf("SeedRandom(7, 3)"));
    assertEquals(
        "SequenceAlignment: Options expected (instead of 3) beyond position 2 in SequenceAlignment(abcd,abed,3)."
            + tail,
        messagesOf("SequenceAlignment(\"abcd\", \"abed\", 3)"));
    assertEquals(
        "InterpolatingPolynomial: Options expected (instead of 5) beyond position 2 in InterpolatingPolynomial({3,8,15},u,5)."
            + tail,
        messagesOf("InterpolatingPolynomial({3, 8, 15}, u, 5)"));
    assertEquals(
        "BinarySerialize: Options expected (instead of 3) beyond position 1 in BinarySerialize(5,3)."
            + tail,
        messagesOf("BinarySerialize(5, 3)"));
    assertEquals("", messagesOf("BinarySerialize(5, {PerformanceGoal -> \"Speed\"})"));
  }
}
