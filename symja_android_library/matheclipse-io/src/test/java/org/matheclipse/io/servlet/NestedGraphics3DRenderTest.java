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
import com.fasterxml.jackson.databind.ObjectMapper;

/** The three dimensional graphics inside a list or a layout can be turned in the notebook. */
public class NestedGraphics3DRenderTest {

  @BeforeAll
  public static void beforeAll() {
    F.initSymja();
  }

  /** The markup which the notebook puts on the page for one result. */
  private static String render(String input) throws Exception {
    ExprEvaluator util = new ExprEvaluator(true, (short) -1);
    EvalEngine engine = util.getEvalEngine();
    String[] rendered = AJAXQueryServlet.renderResult(engine, util.eval(input),
        new StringBuilderWriter(), new StringBuilderWriter());
    return new ObjectMapper().readTree(rendered[1]).get("results").get(0).get("result").asText();
  }

  private static int count(String text, String part) {
    return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
  }

  @Test
  public void everyGraphicOfAListIsInteractive() throws Exception {
    for (String input : new String[] {"{Graphics3D(Sphere()),Graphics3D(Cuboid())}",
        "Row({Graphics3D(Sphere()),Graphics3D(Cuboid())})",
        "Column({Graphics3D(Sphere()),Graphics3D(Cuboid())})"}) {
      String html = render(input);
      assertEquals(2, count(html, "data-type=\"webgl\""), input);
      assertEquals(2, count(html, "renderSymjaWebGL("), input);
      assertFalse(html.contains("<svg"), input);
    }
  }

  @Test
  public void otherMathMLKeepsTheStillPicture() {
    ExprEvaluator util = new ExprEvaluator(true, (short) -1);
    String mathml = util.eval("ToString(MathMLForm({Graphics3D(Sphere())}))").toString();
    assertTrue(mathml.contains("<svg") && !mathml.contains("webgl"));
  }
}
