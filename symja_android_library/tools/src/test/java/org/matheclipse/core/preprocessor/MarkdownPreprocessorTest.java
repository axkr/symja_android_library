package org.matheclipse.core.preprocessor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class MarkdownPreprocessorTest {

  private static final String FULL = "## F\n\n### Implementation status\n\n* &#x2705; - full\n";

  private static final String PARTIAL =
      "## F\n\n### Implementation status\n\n* &#x2611; - partially implemented\n\n### Github\n";

  private static final String NO_STATUS = "## F\n\ntext &#x274C;\n";

  private static String listOf(String index) {
    return index.substring(index.indexOf("order:\n\n\n") + "order:\n\n\n".length());
  }

  @Test
  public void takesTheIconFromTheStatusSection() {
    assertEquals("&#x2705;", MarkdownPreprocessor.statusIcon(FULL));
    assertEquals("&#x2611;", MarkdownPreprocessor.statusIcon(PARTIAL));
    assertNull(MarkdownPreprocessor.statusIcon(NO_STATUS));
  }

  @Test
  public void sortsAndKeepsNamesWithoutPage() {
    String index = MarkdownPreprocessor.createIndex(
        Map.of("Foo", FULL, "bar", PARTIAL, "$Foo", NO_STATUS, "Foo2", NO_STATUS), //
        Map.of("Foo", "&#x274C;", "Foo2", "&#x1F9EA;", "Baz", "&#x2615;", "Zoo", ""));
    assertEquals("""
        * [$Foo](functions/$Foo.md)
        * &#x2611; [bar](functions/bar.md)
        * &#x2615; Baz
        * &#x2705; [Foo](functions/Foo.md)
        * &#x1F9EA; [Foo2](functions/Foo2.md)
        * Zoo
        """, listOf(index));
    // the index is read back without a loss
    assertEquals(Map.of("$Foo", "", "bar", "&#x2611;", "Baz", "&#x2615;", "Foo", "&#x2705;",
        "Foo2", "&#x1F9EA;", "Zoo", ""), MarkdownPreprocessor.entriesOf(index));
  }

  @Test
  public void refusesALineWhichWouldBeLost() {
    String index = MarkdownPreprocessor.createIndex(Map.of("Foo", FULL), Map.of());
    assertThrows(IllegalArgumentException.class,
        () -> MarkdownPreprocessor.entriesOf(index + "a remark\n"));
  }

  @Test
  public void writesTheIndexOfAFolder(@TempDir Path doc) throws IOException {
    Path functions = Files.createDirectory(doc.resolve("functions"));
    Path index = doc.resolve(MarkdownPreprocessor.INDEX_FILE);
    Files.writeString(functions.resolve("Foo.md"), FULL);
    Files.writeString(functions.resolve("Bar.md"), PARTIAL);
    Files.writeString(functions.resolve(MarkdownPreprocessor.INDEX_FILE), "an old copy");

    assertTrue(MarkdownPreprocessor.updateIndex(doc, true));
    assertFalse(Files.exists(index));
    assertTrue(MarkdownPreprocessor.updateIndex(doc, false));
    assertEquals("* &#x2611; [Bar](functions/Bar.md)\n* &#x2705; [Foo](functions/Foo.md)\n",
        listOf(Files.readString(index)));
    assertFalse(MarkdownPreprocessor.updateIndex(doc, false));

    // the name of a deleted page stays without a link
    Files.delete(functions.resolve("Bar.md"));
    assertTrue(MarkdownPreprocessor.updateIndex(doc, false));
    assertEquals("* &#x2611; Bar\n* &#x2705; [Foo](functions/Foo.md)\n",
        listOf(Files.readString(index)));
  }
}
