package org.matheclipse.core.preprocessor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;

public class MarkdownGithubLinkPreprocessorTest {

  private static final String STATUS = "* status";

  private static final List<String> LINKS = List.of("* [Implementation of Foo](url)");

  private static String replace(String page) {
    return String.join("\n", MarkdownGithubLinkPreprocessor
        .replaceSections(page.lines().toList(), STATUS, LINKS));
  }

  private static final String FOOTER =
      "\n\n### Implementation status\n\n* status\n\n### Github\n\n* [Implementation of Foo](url)";

  @Test
  public void appendsMissingSections() {
    assertEquals("## Foo\n\ntext" + FOOTER, replace("## Foo\n\ntext\n\n\n"));
  }

  @Test
  public void replacesOldSectionsAndIsIdempotent() {
    String page = replace("## Foo\ntext\n### Implementation status\n\n* old\n\n### Github\n\n* old");
    assertEquals("## Foo\ntext" + FOOTER, page);
    assertEquals(page, replace(page));
  }

  @Test
  public void keepsSectionsAfterTheStatus() {
    assertEquals("## Foo\n\n### Related terms\n[Bar](Bar.md)" + FOOTER,
        replace("## Foo\n\n### Implementation status\n\n* old\n\n### Related terms\n[Bar](Bar.md)\n"));
  }

  @Test
  public void ignoresHeadingsInCodeBlocks() {
    assertEquals("## Foo\n```\n### Github\nx\n```" + FOOTER,
        replace("## Foo\n```\n### Github\nx\n```\n"));
  }

  @Test
  public void findsTheDeclarationOfAClass() {
    List<String> source = List.of("/** class Foo in a comment */", "  // class Foo",
        "  private static class FooBar extends Foo {", "  private static final class Foo",
        "      implements X {", "    S.Foo.setEvaluator(new Foo());");
    assertEquals(4, MarkdownGithubLinkPreprocessor.lineOfClass(source, "Foo"));
    assertEquals(3, MarkdownGithubLinkPreprocessor.lineOfClass(source, "FooBar"));
    assertEquals(0, MarkdownGithubLinkPreprocessor.lineOfClass(source, "Bar"));
    assertEquals(6, MarkdownGithubLinkPreprocessor.lineOfRegistration(source, "Foo"));
    assertEquals(0, MarkdownGithubLinkPreprocessor.lineOfRegistration(source, "Bar"));
  }

  @Test
  public void aHeadWithoutEvaluationHasNoEvaluator() {
    F.initSymja();
    assertNull(MarkdownGithubLinkPreprocessor.evaluatorOf(S.FrameBox));
    assertNotNull(MarkdownGithubLinkPreprocessor.evaluatorOf(S.Sum));
  }
}
