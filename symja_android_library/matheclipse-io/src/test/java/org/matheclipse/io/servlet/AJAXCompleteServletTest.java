package org.matheclipse.io.servlet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.expression.F;
import com.fasterxml.jackson.databind.JsonNode;

/** The names of built-in symbols which complete the start of a name typed in a cell. */
public class AJAXCompleteServletTest {

  @BeforeAll
  public static void beforeAll() {
    F.initSymja();
  }

  @Test
  public void namesStartWithThePrefixInAnyCase() {
    List<String> names = AJAXCompleteServlet.complete("integr", 25);
    assertTrue(names.contains("Integrate"), names.toString());
    for (String name : names) {
      assertTrue(name.toLowerCase().startsWith("integr"), name);
    }
  }

  @Test
  public void theCaseAsWrittenComesFirst() {
    // "Pi" as written before e.g. "PieChart" too, but "pI..." names only after them
    List<String> names = AJAXCompleteServlet.complete("Pi", 100);
    assertEquals("Pi", names.get(0), names.toString());
    int lastWritten = -1;
    int firstOther = names.size();
    for (int i = 0; i < names.size(); i++) {
      if (names.get(i).startsWith("Pi")) {
        lastWritten = i;
      } else if (firstOther == names.size()) {
        firstOther = i;
      }
    }
    assertTrue(lastWritten < firstOther, names.toString());
  }

  @Test
  public void theListIsLimited() {
    assertEquals(5, AJAXCompleteServlet.complete("S", 5).size());
  }

  @Test
  public void dollarNames() {
    assertTrue(AJAXCompleteServlet.complete("$Vers", 25).contains("$Version"));
  }

  @Test
  public void noNameNoCompletion() {
    assertTrue(AJAXCompleteServlet.complete("", 25).isEmpty());
    assertTrue(AJAXCompleteServlet.complete("1x", 25).isEmpty());
    assertTrue(AJAXCompleteServlet.complete("Sin(", 25).isEmpty());
    assertTrue(AJAXCompleteServlet.complete("Qzxqzx", 25).isEmpty());
  }

  @Test
  public void theAnswerCarriesTheUsageHints() throws Exception {
    JsonNode json = JSONBuilder.JSON_OBJECT_MAPPER.readTree(AJAXCompleteServlet.toJSON("Cos"));
    assertEquals("Cos", json.path("prefix").asText());
    JsonNode first = json.path("completions").path(0);
    assertEquals("Cos", first.path("name").asText());
    assertEquals("cosine function", first.path("usage").asText());
  }
}
