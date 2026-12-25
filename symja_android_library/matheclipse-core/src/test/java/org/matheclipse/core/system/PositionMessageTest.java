package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.ISymbol;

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

  @Test
  public void testOrderFromTemplate() {
    IAST call = F.binaryAST2(S.Plus, S.Pi, S.E);
    // Integer expected at position `2` in `1`.
    assertEquals("{Pi+E,2}", Errors.positionMessageArguments("int", call, 2).toString());
    // Polynomial expected at position `1` in `2`.
    assertEquals("{2,Pi+E}", Errors.positionMessageArguments("polynomial", call, 2).toString());
    // Argument `1` at position `2` is not a non-empty square matrix.
    assertEquals("{E,2}", Errors.positionMessageArguments("matsq", call, 2).toString());
    assertTrue(Errors.isPositionMessage("lstpat"));
    // the template takes three arguments
    assertFalse(Errors.isPositionMessage("intg"));
    assertFalse(Errors.isPositionMessage("optx"));
  }

  @Test
  public void testFixedArguments() {
    assertEquals("Surd: Integer expected at position 2 in Surd(8.0,1.5).\n",
        messagesOf("Surd(8, 1.5)"));
    assertEquals("ZetaZero: Nonzero integer expected at position 1 in ZetaZero(0).\n",
        messagesOf("ZetaZero(0)"));
    assertEquals(
        "LUDecomposition: Argument {{1.0,2.0,3.0},{4.0,5.0,6.0}} at position 1 is not a non-empty square matrix.\n",
        // the message prints the matrix with a line break after each row
        messagesOf("LUDecomposition({{1.0, 2.0, 3.0}, {4.0, 5.0, 6.0}})").replace(",\n ", ","));
  }

  @Test
  public void testOptionValue() {
    // the three forms in which the templates show the setting
    assertEquals("{Sort,3}", Errors.optionValueArguments("opttf", S.Sort, F.C3).toString());
    assertEquals("{Modulus->3}", Errors.optionValueArguments("modp", S.Modulus, F.C3).toString());
    assertEquals("{3}", Errors.optionValueArguments("ioppfa", S.MaxIterations, F.C3).toString());
    assertEquals("DownValues: Value of option Sort -> 3 should be True or False.\n",
        messagesOf("DownValues(f, Sort -> 3)"));
    assertEquals(
        "GroebnerBasis: The value of the option Modulus->1/2 should be a prime number or zero.\n",
        messagesOf("GroebnerBasis({u^2 - 1}, {u}, Modulus -> 1/2)"));
  }

  @Test
  public void testHeadOwnTemplate() {
    // Classify defines its own bdmtd text, which shows the whole rule
    assertEquals(
        "Classify: Value of option Method->{NearestNeighbors,NeighborsNumber->-1} is not valid.\n",
        messagesOf(
            "Classify({1 -> \"a\", 2 -> \"b\"}, Method -> {\"NearestNeighbors\", \"NeighborsNumber\" -> -1})"));
  }

  @Test
  public void testDerivativeIterationLimit() {
    // the test engine limits iterations to 500
    assertEquals("Derivative: Iteration limit of 500 exceeded for Derivative(600)[f].\n",
        messagesOf("Derivative(600)[f][x]"));
  }

  /** The shortcut, quoted, after a head and a comma, or as the first argument. */
  private static final Pattern POSITION_CALL = Pattern.compile(
      "(?:printPositionMessage\\(\\s*[^,]+,|positionMessageArguments\\()\\s*\"(\\w+)\"");

  private static final Pattern OPTION_VALUE_CALL =
      Pattern.compile("printOptionValue\\(\\s*([^,]+),\\s*\"(\\w+)\"");

  /** The tags used by the helpers in the feature modules, whose sources this module can't see. */
  private static final String[] MODULE_OPTION_TAGS =
      {"astroframe", "astrocenter", "astrorange", "opttf", "opttfa", "cfco", "cfro", "nresopt"};

  /**
   * Every shortcut which a call site of the core module passes to the helpers has a template they
   * accept, so a change of wording can't turn a message into an exception.
   */
  @Test
  public void testEveryUsedTagHasAcceptedTemplate() throws IOException {
    Path sources = Paths.get("src", "main", "java");
    List<String> failures = new ArrayList<>();
    int positionSites = 0;
    int optionSites = 0;
    try (Stream<Path> files = Files.walk(sources)) {
      for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
        String text = Files.readString(file);
        Matcher m = POSITION_CALL.matcher(text);
        while (m.find()) {
          positionSites++;
          if (!Errors.isPositionMessage(m.group(1))) {
            failures.add(file.getFileName() + ": " + m.group(1));
          }
        }
        m = OPTION_VALUE_CALL.matcher(text);
        while (m.find()) {
          optionSites++;
          String head = m.group(1).trim();
          ISymbol symbol = null;
          if (head.startsWith("S.")) {
            try {
              symbol = (ISymbol) S.class.getField(head.substring(2)).get(null);
            } catch (ReflectiveOperationException e) {
              failures.add(file.getFileName() + ": unknown head " + head);
              continue;
            }
          }
          try {
            Errors.optionValueArguments(symbol, m.group(2), S.Method, F.C1);
          } catch (IllegalArgumentException e) {
            failures.add(file.getFileName() + ": " + m.group(2));
          }
        }
      }
    }
    for (String tag : MODULE_OPTION_TAGS) {
      Errors.optionValueArguments(tag, S.Method, F.C1);
    }
    assertTrue(positionSites > 50, "position sites found: " + positionSites);
    assertTrue(optionSites > 30, "option sites found: " + optionSites);
    assertEquals(List.of(), failures);
  }

  @Test
  public void testInvalidArguments() {
    String[][] messages = { //
        {"RotationMatrix(x,{1,2})", //
            "RotationMatrix: {1,2} is not a vector of length 3."}, //
        {"DayPlus({2024,2,28},x)", //
            "DayPlus: Invalid day increment specification x; value must be an integer."}, //
        {"PermutationCycles({1,3})", //
            "PermutationCycles: Invalid permutation list {1,3}."}, //
        {"ConvexHullMesh({})", //
            "ConvexHullMesh: {} should be a nonempty list of points."}, //
        {"MovingAverage(x,2)", //
            "MovingAverage: Argument x at position 1 is neither a nonempty vector nor a nonempty matrix."}, //
        {"SequenceCases({1,2},x)", //
            "SequenceCases: List or pattern matching a list expected at position 2 in SequenceCases({1,2},x)."}, //
        {"BaseEncode(\"abc\")", //
            "BaseEncode: abc is not a ByteArray object."}, //
        {"HornerForm({1+x})", //
            "HornerForm: {1+x} is not a polynomial."}, //
        {"RotationMatrix(x,{0,0,0})", //
            "RotationMatrix: Direction vector {0,0,0} has zero magnitude."}, //
        {"Circumsphere({{0,0},{1,1},{3,3}})", //
            "Circumsphere: Circumsphere does not exist for {{0,0},{1,1},{3,3}}."}, //
        {"Covariance({3})", //
            "Covariance: The argument {3} should have at least two elements."}, //
        {"SequenceCount({1,1},{1},Overlaps->maybe)", //
            "SequenceCount: The value of the option Overlaps -> maybe must be True, False or All."}, //
        {"SequenceReplace({1,2,3},{1})", //
            "SequenceReplace: {1} is neither a rule nor a list of replacement rules, and so cannot be used for replacing."}, //
        {"LogicalExpand({a&&b,c})", //
            "LogicalExpand: List encountered during logical expansion of {a&&b,c}."}, //
        {"LogicalExpand(a&&(b||c),x)", //
            "LogicalExpand: Options expected (instead of x) beyond position 1 in LogicalExpand(a&&(b||c),x). An option must be a rule or a list of rules."}, //
        {"TautologyQ(p||q,{p})", //
            "TautologyQ: !(p||q) is not Boolean valued at {False}."}, //
    };
    for (String[] message : messages) {
      assertEquals(message[1] + "\n", messagesOf(message[0]), message[0]);
    }
  }
}
