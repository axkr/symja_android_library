package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.util.OptionTable;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;

/**
 * An option which a built-in function doesn't declare is reported with the message
 * <code>optx</code>, whether the function reads its options from the positional option array or
 * from <code>OptionArgs</code>.
 */
public class UnknownOptionMessageTest extends ExprEvaluatorTestCase {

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
  public void testBareRulePastLastArgument() {
    assertEquals("PrimeQ: Unknown option foo in PrimeQ(17,foo->1).\n",
        messagesOf("PrimeQ(17, foo -> 1)"));
    assertEquals("", messagesOf("PrimeQ(17, GaussianIntegers -> True)"));
  }

  @Test
  public void testRuleInListOfOptions() {
    // the list of options is spliced into the call before it is checked
    assertEquals("PrimeQ: Unknown option foo in PrimeQ(17,foo->1).\n",
        messagesOf("PrimeQ(17, {foo -> 1})"));
    assertEquals(
        "PrimeQ: Unknown option bar in PrimeQ(17,bar->2).\n",
        messagesOf("PrimeQ(17, {GaussianIntegers -> True, bar -> 2})"));
  }

  @Test
  public void testOptionArgsFunction() {
    // one message, not followed by the message for a non-option argument
    assertEquals("ToRadicals: Unknown option foo in ToRadicals(u,foo->1).\n",
        messagesOf("ToRadicals(u, foo -> 1)"));
    assertEquals("", messagesOf("ToRadicals(u, Cubics -> False)"));
    assertEquals("Numerator: Unknown option foo in Numerator(u/v,foo->1).\n",
        messagesOf("Numerator(u/v, foo -> 1)"));
  }

  @Test
  public void testFunctionWithoutOptions() {
    // a rule is an ordinary argument of a function without options
    assertEquals("", messagesOf("Plus(u, v, foo -> 1)"));
    assertEquals("", messagesOf("h(u, foo -> 1)"));
  }

  @Test
  public void testDeclaredOptions() {
    check("Options(FactorInteger)", //
        "{GaussianIntegers->False}");
    check("Options(CoefficientRules)", //
        "{Modulus->0}");
    check("Options(SatisfiableQ)", //
        "{Method->Automatic}");
    check("Options(Contexts)", //
        "{ResolveContextAliases->True}");
    check("Options(FunctionExpand)", //
        "{Assumptions:>$Assumptions}");
    check("Options(FromUnixTime)", //
        "{CalendarType->Automatic,DateFormat->Automatic,DateGranularity->Automatic,TimeSystem->UT,TimeZone->Automatic}");
  }

  @Test
  public void testDeclaredOptionsAreRead() {
    assertEquals("FactorInteger: Unknown option foo in FactorInteger(35,foo->1).\n",
        messagesOf("FactorInteger(35, foo -> 1)"));
    assertEquals("", messagesOf("FactorInteger(13, GaussianIntegers -> True)"));
    check("FactorInteger(13, GaussianIntegers -> True)", //
        "{{-I,1},{2+I*3,1},{3+I*2,1}}");
    check("CoefficientRules(5*u^2+7*u+9, {u}, Modulus -> 4)", //
        "{{2}->1,{1}->3,{0}->1}");
    assertEquals("", messagesOf("CoefficientRules(5*u^2+7*u+9, {u}, Modulus -> 4)"));
    // assumptions as second argument or as option
    assertEquals("", messagesOf("FunctionExpand(Gamma(m), m>0)"));
    assertEquals("", messagesOf("FunctionExpand(Gamma(m), Assumptions -> m>0)"));
    assertEquals("FunctionExpand: Unknown option foo in FunctionExpand(Gamma(m),foo->1).\n",
        messagesOf("FunctionExpand(Gamma(m), foo -> 1)"));
    check("SatisfiableQ(u && !v, {u, v}, Method -> \"SAT\")", //
        "True");
    check("VerificationTest(2+3, 5, TestID -> \"sum\")", //
        "TestResultObject(Outcome->Success,TestID->sum)");
    check("VerificationTest(2+3, 6)", //
        "TestResultObject(Outcome->Failure,ExpectedOutput->6,ActualOutput->5,TestID->None)");
    check("VerificationTest(2.0+3, 5, SameTest -> Equal)", //
        "TestResultObject(Outcome->Success,TestID->None)");
  }

  @Test
  public void testCallStaysUnevaluated() {
    check("PrimeQ(17, foo -> 1)", //
        "PrimeQ(17,foo->1)");
    check("MemberQ({u, v}, u, {Heads -> True, foo -> 1})", //
        "MemberQ({u,v},u,{Heads->True,foo->1})");
    check("FactorInteger(35, foo -> 1)", //
        "FactorInteger(35,foo->1)");
    check("Contexts(\"Sys*\", foo -> 1)", //
        "Contexts(Sys*,foo->1)");
  }

  @Test
  public void testFirstUnknownOptionOnly() {
    assertEquals("PrimeQ: Unknown option foo in PrimeQ(17,foo->1,bar->2).\n",
        messagesOf("PrimeQ(17, foo -> 1, bar -> 2)"));
    assertEquals(
        "MemberQ: Unknown option foo in MemberQ({u,v},u,{Heads->True,foo->1,bar->2}).\n",
        messagesOf("MemberQ({u, v}, u, {Heads -> True, foo -> 1, bar -> 2})"));
  }

  @Test
  public void testOptionNameAsString() {
    assertEquals("", messagesOf("PrimeQ(17, \"GaussianIntegers\" -> True)"));
    check("PrimeQ(17, \"GaussianIntegers\" -> True)", //
        "False");
    assertEquals("PrimeQ: Unknown option foo in PrimeQ(17,foo->1).\n",
        messagesOf("PrimeQ(17, \"foo\" -> 1)"));
  }

  @Test
  public void testOptionsOfSymbolName() {
    check("Options(\"PrimeQ\")", //
        "{GaussianIntegers->False}");
    check("Options(\"noSuchSymbolXyz\")", //
        "{}");
  }

  @Test
  public void testOptionTable() {
    OptionTable table = OptionTable.of(S.PrimeQ);
    assertNotNull(table);
    assertEquals(0, table.indexOf(S.GaussianIntegers));
    assertEquals(0, table.indexOf(F.stringx("GaussianIntegers")));
    assertEquals(-1, table.indexOf(S.Modulus));
    assertEquals(-1, table.indexOf(F.symbol("foo")));
    assertNull(OptionTable.of(S.Plus));
    // more names than a linear search takes, in the declared order
    OptionTable plot = OptionTable.of(S.Plot);
    assertNotNull(plot);
    for (int i = 0; i < plot.size(); i++) {
      assertEquals(i, plot.indexOf(plot.name(i)));
    }
  }

  @Test
  public void testValidCallsPrintNoMessage() {
    assertEquals("", messagesOf("Simplify(Sqrt(w^2), w > 0, ComplexityFunction -> LeafCount)"));
    assertEquals("", messagesOf("FactorInteger(35, GaussianIntegers -> True)"));
    assertEquals("", messagesOf("Names(\"Prime*\", IgnoreCase -> True)"));
    assertEquals("", messagesOf("VerificationTest(First({u -> 3}), u -> 3)"));
    assertEquals("", messagesOf("ReplaceRepeated(u, u -> v, MaxIterations -> 5)"));
  }

  @Test
  public void testAssumptionInFrontOfOption() {
    check("Simplify(Sqrt(w^2), w > 0, ComplexityFunction -> LeafCount)", //
        "w");
    check("FullSimplify(Sqrt(w^2), w < 0, ComplexityFunction -> LeafCount)", //
        "-w");
  }

  @Test
  public void testOptionArgsStaysUnevaluated() {
    check("Simplify(u + u, foo -> 1)", //
        "Simplify(2*u,foo->1)");
    check("ReplaceRepeated(u, u -> v, foo -> 1)", //
        "ReplaceRepeated(u,u->v,foo->1)");
    check("Refine(Sqrt(w^2), foo -> 1)", //
        "Refine(Sqrt(w^2),foo->1)");
  }

  @Test
  public void testOptionArgsNameAsString() {
    assertEquals("", messagesOf("FactorInteger(5, \"GaussianIntegers\" -> True)"));
    check("FactorInteger(5, \"GaussianIntegers\" -> True) === FactorInteger(5, GaussianIntegers -> True)", //
        "True");
    assertEquals("FactorInteger: Unknown option foo in FactorInteger(5,foo->1).\n",
        messagesOf("FactorInteger(5, \"foo\" -> 1)"));
  }

  @Test
  public void testUnknownOptionInFrontOfKnown() {
    assertEquals(
        "EditDistance: Unknown option foo in EditDistance(ab,ac,foo->1,IgnoreCase->True).\n",
        messagesOf("EditDistance(\"ab\", \"ac\", foo -> 1, IgnoreCase -> True)"));
  }

  @Test
  public void testVerificationTestExpectedRule() {
    check("VerificationTest(First({u -> 3}), u -> 3)", //
        "TestResultObject(Outcome->Success,TestID->None)");
    check("VerificationTest(1 + 1, 2, {TestID -> \"t1\"})", //
        "TestResultObject(Outcome->Success,TestID->t1)");
    check("VerificationTest(Pause(3), Null, TimeConstraint -> 0.2)", //
        "TestResultObject(Outcome->Failure,ExpectedOutput->Null,ActualOutput->$Aborted,TestID->None)");
    check("VerificationTest(1 + 1, 2, foo -> 1)", //
        "VerificationTest(1+1,2,foo->1)");
  }

  @Test
  public void testOptionsOfQualifiedName() {
    check("Options(\"System`PrimeQ\")", //
        "{GaussianIntegers->False}");
  }

  @Test
  public void testRuleInPositionalSlot() {
    // a rule where the function takes no rule as an argument
    assertEquals("Reduce: Unknown option foo in Reduce(u^2==4,u,foo->1).\n",
        messagesOf("Reduce(u^2 == 4, u, foo -> 1)"));
    // the call is printed as the number form which it is
    assertEquals("NumberForm: Unknown option foo in 2.5.\n",
        messagesOf("NumberForm(2.5, foo -> 1)"));
    assertEquals(
        "Interpolation: Unknown option foo in Interpolation({{1,2},{2,5},{3,7}},foo->1).\n",
        messagesOf("Interpolation({{1, 2}, {2, 5}, {3, 7}}, foo -> 1)"));
    assertEquals(
        "FactorSquareFree: Unknown option GaussianIntegers in FactorSquareFree(1+2*u+u^2,GaussianIntegers->True).\n",
        messagesOf("FactorSquareFree(u^2 + 2*u + 1, GaussianIntegers -> True)"));
    check("FactorSquareFree(u^2 + 2*u + 1)", //
        "(1+u)^2");
    check("Options(FactorSquareFree)", //
        "{Extension->None,Modulus->0,Trig->False}");
  }

  @Test
  public void testHandParsedOptions() {
    assertEquals("SeedRandom: Unknown option foo in SeedRandom(7,foo->1).\n",
        messagesOf("SeedRandom(7, foo -> 1)"));
    assertEquals("", messagesOf("SeedRandom(7, Method -> \"MersenneTwister\")"));
    assertEquals("SequenceAlignment: Unknown option foo in SequenceAlignment(abcd,abed,foo->1).\n",
        messagesOf("SequenceAlignment(\"abcd\", \"abed\", foo -> 1)"));
    assertEquals("", messagesOf("SequenceAlignment(\"abcd\", \"abed\", MergeDifferences -> True)"));
    assertEquals("Trace: Unknown option foo in Trace(1+2,foo->1).\n",
        messagesOf("Trace(1 + 2, foo -> 1)"));
    assertEquals("", messagesOf("Trace(1 + 2, TraceDepth -> 1)"));
    assertEquals(
        "InterpolatingPolynomial: Unknown option foo in InterpolatingPolynomial({3,8,15},u,foo->1).\n",
        messagesOf("InterpolatingPolynomial({3, 8, 15}, u, foo -> 1)"));
    check("InterpolatingPolynomial({3, 8, 15}, u, \"Modulus\" -> 7)", //
        "3+(-1+u)*(3+u)");
    assertEquals("BinarySerialize: Unknown option foo in BinarySerialize(5,foo->1).\n",
        messagesOf("BinarySerialize(5, foo -> 1)"));
    assertEquals("", messagesOf("BinarySerialize(5, PerformanceGoal -> \"Size\")"));
    check("Options(Trace)", //
        "{TraceDepth->Infinity}");
  }

  @Test
  public void testUnknownSetting() {
    // the setting of a known option is shown as a whole
    String message = messagesOf("Interpolation({{1, 2}, {2, 5}, {3, 7}}, Method -> \"foo\")");
    assertEquals(true,
        message.startsWith("Interpolation: Unknown option Method->foo in Interpolation("), message);
  }
}
