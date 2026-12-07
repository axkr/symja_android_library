package org.matheclipse.io.servlet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apache.commons.io.output.StringBuilderWriter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;

/**
 * A <code>ClassifierMeasurementsObject</code> result is shown as a panel: the main measurements
 * with their standard errors and the confusion matrix picture.
 */
public class ClassifierMeasurementsRenderTest {

  @BeforeAll
  public static void beforeAll() {
    F.initSymja();
  }

  private static String render(String input) throws Exception {
    ExprEvaluator evaluator = new ExprEvaluator(true, (short) -1);
    EvalEngine engine = evaluator.getEvalEngine();
    IExpr outExpr = evaluator.eval(input);
    String[] rendered = AJAXQueryServlet.renderResult(engine, outExpr, new StringBuilderWriter(),
        new StringBuilderWriter());
    assertEquals("html", rendered[0]);
    return JSONBuilder.JSON_OBJECT_MAPPER.readTree(rendered[1]).path("results").path(0)
        .path("result").asText();
  }

  @Test
  public void theMeasurementsAreAPanel() throws Exception {
    // 3 of 4 test examples are classified correctly
    String html = render("c = Classify({1 -> \"A\", 2 -> \"A\", 3.5 -> \"B\", 4 -> \"B\", "
        + "5 -> \"B\"}); ClassifierMeasurements(c, {1.2 -> \"A\", 2.9 -> \"A\", 3.1 -> \"B\", "
        + "4.4 -> \"B\"})");
    assertTrue(html.contains(">Classifier Measurements</div>"), html);
    assertTrue(html.contains(">Classifier method</td>"), html);
    assertTrue(html.contains(">LogisticRegression</td>"), html);
    assertTrue(html.contains(">Number of test examples</td><td"), html);
    // Accuracy 3/4 with the standard error Sqrt(3/16/3) = 1/4, baseline 1/2 with Sqrt(1/12)
    assertTrue(html.contains("(75<span"), html);
    assertTrue(html.contains(">25</span>)%"), html);
    assertTrue(html.contains("(50<span"), html);
    assertTrue(html.contains(">29</span>)%"), html);
    assertTrue(html.contains(">Geometric mean of probabilities</td>"), html);
    assertTrue(html.contains(">Mean cross entropy</td>"), html);
    assertTrue(html.contains("/example</span>"), html);
    // the speed per second, millisecond or microsecond, whichever keeps it below 1000
    assertTrue(html.matches("(?s).*>[0-9.]+ examples/(s|ms|µs)</span>.*"), html);
    // the page translates no named character entities
    assertTrue(html.contains("±"), html);
    assertFalse(html.contains("&plusmn;"), html);
    // the confusion matrix: counts, class names and the axis titles
    assertTrue(html.contains("<svg"), html);
    assertTrue(html.contains(">actual class</text>"), html);
    assertTrue(html.contains(">predicted class</text>"), html);
  }

  @Test
  public void aTurnedLabelIsCentredOnItsColumn() throws Exception {
    String html = render("c = Classify({1 -> \"A\", 2 -> \"A\", 3.5 -> \"B\", 4 -> \"B\", "
        + "5 -> \"B\"}); ClassifierMeasurements(c, {1.2 -> \"A\", 2.9 -> \"A\", 3.1 -> \"B\", "
        + "4.4 -> \"B\"})");
    // the class name above a column is turned around its anchor, not around its baseline
    java.util.regex.Matcher m = java.util.regex.Pattern
        .compile("<text x=\"([0-9.]+)\" y=\"([0-9.]+)\"[^>]*rotate\\(-90\\.000 ([0-9.]+) ([0-9.]+)\\)")
        .matcher(html);
    assertTrue(m.find(), html);
    assertEquals(m.group(1), m.group(3));
    assertTrue(Double.parseDouble(m.group(2)) > Double.parseDouble(m.group(4)), html);
  }
}
