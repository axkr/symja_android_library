package org.matheclipse.io.servlet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.PrintStream;
import org.apache.commons.io.output.StringBuilderWriter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.eval.util.WriterOutputStream;
import org.matheclipse.core.expression.F;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * <code>?symbol</code> and <code>??symbol</code> as the last expression of a cell are shown as a
 * box: the usage hint, and a part which opens with the documentation link, the attributes, the
 * definitions and the full name of the symbol.
 */
public class InformationBoxRenderTest {

  @BeforeAll
  public static void beforeAll() {
    F.initSymja();
  }

  /** The result the servlet sends the browser for a cell. */
  private static JsonNode cell(String input) throws Exception {
    return cell(new ExprEvaluator(true, (short) -1).getEvalEngine(), input);
  }

  /** The result the servlet sends the browser for a cell evaluated in the engine. */
  private static JsonNode cell(EvalEngine engine, String input) throws Exception {
    StringBuilderWriter outWriter = new StringBuilderWriter();
    PrintStream out = engine.getOutPrintStream();
    try (PrintStream prints = new PrintStream(new WriterOutputStream(outWriter), true)) {
      // the servlet collects what is printed while a cell is evaluated
      engine.setOutPrintStream(prints);
      String[] rendered = new AJAXQueryServlet().evaluateString(engine, input, "", "",
          outWriter, new StringBuilderWriter());
      return JSONBuilder.JSON_OBJECT_MAPPER.readTree(rendered[1]).path("results").path(0);
    } finally {
      engine.setOutPrintStream(out);
    }
  }

  @Test
  public void onlyTheLastExpressionOfACellIsABox() throws Exception {
    JsonNode result = cell("?Cos\n1+1");
    assertEquals("mathml", result.path("format").asText());
    // the information of the first line is printed
    assertTrue(result.path("out").toString().contains("cosine function"), result.toString());
  }

  @Test
  public void aBoxCellIsInTheHistory() throws Exception {
    EvalEngine engine = new ExprEvaluator(true, (short) -1).getEvalEngine();
    cell(engine, "1+41");
    JsonNode box = cell(engine, "?Cos");
    assertEquals("html", box.path("format").asText());
    assertEquals(0, box.path("out").size(), "the box replaces the printed text: " + box);
    // % is the Null of the ?Cos cell, not 42
    JsonNode last = cell(engine, "%");
    assertFalse(last.toString().contains("42"), last.toString());
  }

  @Test
  public void theShortFormOfABuiltinIsClosed() throws Exception {
    JsonNode result = cell("?Cos");
    assertEquals("html", result.path("format").asText());
    String html = result.path("result").asText();
    assertTrue(html.contains("symja-information"), html);
    assertTrue(html.contains("Cos - cosine function"), html);
    assertTrue(html.contains("<details>"), "closed: " + html);
    assertTrue(html.contains("doc/functions/Cos.md"), html);
    assertTrue(html.contains("System`Cos"), html);
    // nothing printed beside the box
    assertEquals(0, result.path("out").size(), result.toString());
  }

  @Test
  public void theLongFormOfABuiltinIsOpen() throws Exception {
    String html = cell("??Cos").path("result").asText();
    assertTrue(html.contains("<details open>"), html);
    assertTrue(html.contains("Listable"), html);
    // a built-in function's rules aren't listed
    assertFalse(html.contains("Definitions"), html);
  }

  @Test
  public void aUserSymbolShowsItsDefinitions() throws Exception {
    String html = cell("g(y_):=y^3+1; ?g").path("result").asText();
    assertTrue(html.contains("<details open>"), html);
    assertTrue(html.contains("Definitions"), html);
    assertTrue(html.contains("g(y_):=y^3 + 1"), html);
    assertTrue(html.contains("Global`g"), html);
    assertFalse(html.contains("doc/functions"), html);
  }

  @Test
  public void aUsageMessageIsShownEscaped() throws Exception {
    String html = cell("h::usage=\"h(a) is <b>a</b> & more\"; ??h").path("result").asText();
    assertTrue(html.contains("h(a) is &lt;b&gt;a&lt;/b&gt; &amp; more"), html);
  }

  @Test
  public void aVariableOfAUsageHintIsItalic() throws Exception {
    String html = cell("?Hold").path("result").asText();
    assertTrue(html.contains("<i>expr</i>"), html);
  }

  @Test
  public void otherCellsStayTheSame() throws Exception {
    JsonNode result = cell("Information(Cos, \"Attributes\")");
    assertEquals("mathml", result.path("format").asText());
  }
}
