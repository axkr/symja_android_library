package org.matheclipse.core.preprocessor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.matheclipse.core.convert.AST2Expr;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;

/**
 * Write the index <code>99-function-reference.md</code> of the documentation pages of the Symja
 * functions, for the folder <code>doc</code> and for its copy in the resources of
 * <code>matheclipse-core</code>.
 *
 * <p>
 * Each index lists the pages in the <code>functions</code> folder beside it and the names which it
 * already contains, in alphabetical order. A name without a page is listed without a link. The icon
 * is the one in the section <code>### Implementation status</code> of the page. A page without this
 * section and a name without a page keep the icon which they have in the index.
 *
 * <pre>
 * MarkdownPreprocessor [--root dir] [--dry-run]
 * </pre>
 *
 * <ul>
 * <li><code>--root</code> the Maven reactor root; by default the working directory or the nearest
 * directory above it which contains <code>doc/functions</code>
 * <li><code>--dry-run</code> only print what would be written
 * </ul>
 */
public class MarkdownPreprocessor {

  static final String INDEX_FILE = "99-function-reference.md";

  private static final String PAGE_SUFFIX = ".md";

  private static final String LIST_HEADING = "Functions in alphabetical order:";

  private static final String HEADER = """
      ## Reference of functions and built-in symbols

      Supported features icon:

      * &#x2705; - the symbol / function is supported. Note that this doesn't mean that every possible symbolic evaluation is supported
      * &#x2611; - the symbol / function is partially implemented and might not support most basic features of the function
      * &#x274C; - the symbol / function is currently not supported
      * &#x26A0; - the symbol / function is deprecated and will not be further improved
      * &#x1F9EA; - the symbol / function is an experimental implementation. It may not fully behave as expected
      * &#x2615; - the symbol / function is supported on Java virtual machine
      * &#x229E; - the symbol / function is supported on Windows
      * &#x1F504; - the symbol / function is an alias for another function

      """
      + LIST_HEADING + "\n\n\n";

  /** <code>* icon [Name](functions/Name.md)</code> or <code>* icon Name</code> */
  private static final Pattern ENTRY = Pattern
      .compile("\\*\\s*(?:(&#x\\w+;)\\s*)?(?:\\[([$\\w]+)\\]\\(functions/[^)]+\\)|([$\\w]+))\\s*");

  private static final Pattern STATUS_ICON =
      Pattern.compile("^### Implementation status\\s*\\n.*?(&#x\\w+;)", Pattern.MULTILINE);

  private static final Comparator<String> ALPHABETICAL =
      Comparator.comparing((String name) -> name.toLowerCase(Locale.ROOT))
          .thenComparing(Comparator.naturalOrder());

  private MarkdownPreprocessor() {}

  /**
   * The names in an index with their icons; the icon is an empty string if the name has none.
   *
   * @throws IllegalArgumentException if the list has a line which is no entry: it would be lost
   */
  static Map<String, String> entriesOf(String index) {
    Map<String, String> entries = new HashMap<>();
    int start = index.indexOf(LIST_HEADING);
    if (start < 0) {
      throw new IllegalArgumentException("no line \"" + LIST_HEADING + "\"");
    }
    for (String line : index.substring(start + LIST_HEADING.length()).lines().toList()) {
      if (!line.isBlank()) {
        Matcher entry = ENTRY.matcher(line);
        if (!entry.matches()) {
          throw new IllegalArgumentException("unknown line: " + line);
        }
        entries.put(entry.group(2) != null ? entry.group(2) : entry.group(3),
            entry.group(1) != null ? entry.group(1) : "");
      }
    }
    return entries;
  }

  /**
   * The icon in the status section of a page.
   *
   * @return <code>null</code> if the page has no such section
   */
  static String statusIcon(String page) {
    Matcher icon = STATUS_ICON.matcher(page);
    return icon.find() ? icon.group(1) : null;
  }

  /** The text of every page in a folder by the name of its function. */
  private static Map<String, String> pagesIn(Path functions) throws IOException {
    List<Path> files;
    try (Stream<Path> list = Files.list(functions)) {
      files = list.toList();
    }
    Map<String, String> pages = new HashMap<>();
    for (Path file : files) {
      String fileName = file.getFileName().toString();
      // an index in the folder of the pages isn't the page of a function
      if (fileName.endsWith(PAGE_SUFFIX) && !fileName.equals(INDEX_FILE)) {
        pages.put(fileName.substring(0, fileName.length() - PAGE_SUFFIX.length()),
            Files.readString(file, StandardCharsets.UTF_8));
      }
    }
    return pages;
  }

  /**
   * The text of an index.
   *
   * @param pages the text of every page by the name of its function
   * @param oldEntries the names in the index until now with their icons
   */
  static String createIndex(Map<String, String> pages, Map<String, String> oldEntries) {
    Map<String, String> icons = new TreeMap<>(ALPHABETICAL);
    icons.putAll(oldEntries);
    pages.forEach((name, page) -> {
      String icon = statusIcon(page);
      if (icon != null) {
        icons.put(name, icon);
      } else if (AST2Expr.PREDEFINED_ALIASES_MAP.containsKey(F.symbolNameNormalized(name))) {
        icons.put(name, ImplementationStatus.STATUS_EMOJIS[ImplementationStatus.ALIAS].strip());
      } else {
        icons.putIfAbsent(name, "");
      }
    });
    StringBuilder index = new StringBuilder(HEADER);
    icons.forEach((name, icon) -> {
      index.append("* ");
      if (!icon.isEmpty()) {
        index.append(icon).append(' ');
      }
      if (pages.containsKey(name)) {
        index.append('[').append(name).append("](functions/").append(name).append(PAGE_SUFFIX)
            .append(')');
      } else {
        index.append(name);
      }
      index.append('\n');
    });
    return index.toString();
  }

  /**
   * Write the index of a documentation folder, if it changes.
   *
   * @param doc the folder which contains the index and the folder <code>functions</code>
   * @param dryRun if <code>true</code> no file is written
   * @return <code>true</code> if the index changes
   */
  static boolean updateIndex(Path doc, boolean dryRun) throws IOException {
    Path file = doc.resolve(INDEX_FILE);
    String oldText = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
    Map<String, String> oldEntries = oldText.isEmpty() ? Map.of() : entriesOf(oldText);
    Map<String, String> pages = pagesIn(doc.resolve("functions"));
    String newText = createIndex(pages, oldEntries);

    List<String> withoutPage = new ArrayList<>(oldEntries.keySet());
    withoutPage.removeAll(pages.keySet());
    withoutPage.sort(ALPHABETICAL);
    List<String> added = new ArrayList<>(pages.keySet());
    added.removeAll(oldEntries.keySet());
    added.sort(ALPHABETICAL);
    boolean changed = !newText.equals(oldText);
    System.out.println(file + ": " + (changed ? dryRun ? "would change" : "written" : "unchanged"));
    System.out.println("  pages: " + pages.size());
    System.out.println("  new names: " + added.size() + " " + String.join(" ", added));
    System.out.println(
        "  names without a page: " + withoutPage.size() + " " + String.join(" ", withoutPage));
    if (changed && !dryRun) {
      Files.writeString(file, newText, StandardCharsets.UTF_8);
    }
    return changed;
  }

  private static void usage(String message) {
    System.err.println(message);
    System.err.println("usage: MarkdownPreprocessor [--root dir] [--dry-run]");
    System.exit(1);
  }

  public static void main(final String[] args) throws IOException {
    Path root = null;
    boolean dryRun = false;
    for (int i = 0; i < args.length; i++) {
      if (args[i].equals("--dry-run")) {
        dryRun = true;
      } else if (args[i].equals("--root") && i + 1 < args.length) {
        root = Path.of(args[++i]);
      } else {
        usage("unknown or incomplete argument: " + args[i]);
      }
    }
    if (root == null) {
      root = MarkdownGithubLinkPreprocessor.findRoot();
    }
    if (root == null || !Files.isDirectory(MarkdownGithubLinkPreprocessor.functionPages(root))) {
      usage("directory doc/functions not found");
    }

    F.initSymja();
    updateIndex(root.resolve("doc"), dryRun);
    updateIndex(root.resolve("matheclipse-core/src/main/resources/doc"), dryRun);
  }
}
