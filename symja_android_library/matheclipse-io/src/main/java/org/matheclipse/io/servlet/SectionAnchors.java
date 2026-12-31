package org.matheclipse.io.servlet;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Code;
import org.commonmark.node.Heading;
import org.commonmark.node.Node;
import org.commonmark.node.Text;
import org.commonmark.renderer.html.AttributeProvider;

/**
 * Gives every heading of a page an <code>id</code>, so that a link <code>[Graph
 * theory](#graph-theory)</code> finds the section <code>## Graph theory</code>. The names are those
 * which GitHub uses: lower case, a hyphen for every space, without punctuation, and
 * <code>-1</code>, <code>-2</code> after a name that the page had before.
 *
 * <p>
 * An instance counts the names of one page, so every rendering needs a new one.
 */
final class SectionAnchors implements AttributeProvider {

  /** Keeps the names apart from the ids of the notebook page around the documentation. */
  static final String ID_PREFIX = "section-";

  private final Map<String, Integer> names = new HashMap<>();

  @Override
  public void setAttributes(Node node, String tagName, Map<String, String> attributes) {
    if (node instanceof Heading) {
      String name = nameOf(textOf(node));
      int count = names.merge(name, 1, Integer::sum) - 1;
      attributes.put("id", ID_PREFIX + (count == 0 ? name : name + "-" + count));
    }
  }

  private static String nameOf(String heading) {
    StringBuilder name = new StringBuilder(heading.length());
    heading.strip().toLowerCase(Locale.ROOT).codePoints().forEach(c -> {
      if (c == ' ') {
        name.append('-');
      } else if (Character.isLetterOrDigit(c) || c == '-' || c == '_') {
        name.appendCodePoint(c);
      }
    });
    return name.toString();
  }

  private static String textOf(Node heading) {
    StringBuilder text = new StringBuilder();
    heading.accept(new AbstractVisitor() {
      @Override
      public void visit(Text node) {
        text.append(node.getLiteral());
      }

      @Override
      public void visit(Code node) {
        text.append(node.getLiteral());
      }
    });
    return text.toString();
  }
}
