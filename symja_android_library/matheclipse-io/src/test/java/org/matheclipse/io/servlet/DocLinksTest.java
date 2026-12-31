package org.matheclipse.io.servlet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Link;
import org.commonmark.parser.Parser;
import org.junit.jupiter.api.Test;

/**
 * Every relative link of the documentation pages has a target: a page, or a section of a page. A
 * function without a page is named in <code>`code`</code>, not linked.
 */
public class DocLinksTest {

  /** An old copy of the index in the folder of the function pages; no page leads to it. */
  private static final String STRAY_INDEX = "functions/99-function-reference.md";

  private static final Parser PARSER =
      Parser.builder().extensions(GitHubMarkdown.extensions(true)).build();

  @Test
  public void documentation() throws IOException {
    checkRelativeLinks("../doc");
  }

  /** The copy of the pages which the notebook shows. */
  @Test
  public void documentationInResources() throws IOException {
    checkRelativeLinks("../matheclipse-core/src/main/resources/doc");
  }

  private static void checkRelativeLinks(String folder) throws IOException {
    Path root = Path.of(folder);
    Set<String> pages = new HashSet<>();
    try (Stream<Path> files = Files.walk(root)) {
      files.filter(file -> file.toString().endsWith(".md"))
          .forEach(file -> pages.add(root.relativize(file).toString().replace('\\', '/')));
    }
    pages.remove(STRAY_INDEX);
    assertTrue(pages.contains("index.md"), folder);

    Set<String> broken = new TreeSet<>();
    int count = 0;
    for (String page : pages) {
      for (String destination : linksOf(Files.readString(root.resolve(page)))) {
        if (destination.contains(":")) {
          continue;
        }
        count++;
        int hash = destination.indexOf('#');
        String path = hash < 0 ? destination : destination.substring(0, hash);
        // a set of names, because the file system may ignore the case of a name
        String target = path.isEmpty() ? page
            : Path.of(page).resolveSibling(URLDecoder.decode(path, StandardCharsets.UTF_8))
                .normalize().toString().replace('\\', '/');
        if (!pages.contains(target)) {
          broken.add(page + ": " + destination);
        } else if (hash >= 0) {
          String id = SectionAnchors.ID_PREFIX + destination.substring(hash + 1);
          String html = AJAXDocServlet.generateHTMLString(Files.readString(root.resolve(target)));
          if (!html.contains(" id=\"" + id + "\"")) {
            broken.add(page + ": " + destination);
          }
        }
      }
    }
    assertEquals(Set.of(), broken);
    assertTrue(count > 5000, "links found: " + count);
  }

  private static List<String> linksOf(String markdown) {
    List<String> destinations = new ArrayList<>();
    PARSER.parse(markdown).accept(new AbstractVisitor() {
      @Override
      public void visit(Link link) {
        destinations.add(link.getDestination());
        visitChildren(link);
      }
    });
    return destinations;
  }
}
