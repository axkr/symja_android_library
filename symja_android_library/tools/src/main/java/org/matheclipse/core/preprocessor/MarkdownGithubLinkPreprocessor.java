package org.matheclipse.core.preprocessor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.matheclipse.core.eval.interfaces.ICoreFunctionEvaluator;
import org.matheclipse.core.expression.BuiltInSymbol;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.form.Documentation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Write the sections <code>### Implementation status</code> and <code>### Github</code> of the
 * Markdown documentation pages of the Symja functions.
 *
 * <p>
 * The status is {@link IEvaluator#status()} and the link points to the line which declares the
 * evaluator class in the sources of this checkout. The page of a symbol without an evaluator isn't
 * changed.
 *
 * <pre>
 * MarkdownGithubLinkPreprocessor [--root dir] [--dry-run] (--all | --pages file)
 * </pre>
 *
 * <ul>
 * <li><code>--root</code> the Maven reactor root; by default the working directory or the nearest
 * directory above it which contains <code>doc/functions</code>
 * <li><code>--pages</code> a text file with one function name per line; only these pages are
 * written
 * <li><code>--all</code> write every page
 * <li><code>--dry-run</code> only print what would be written
 * </ul>
 */
public class MarkdownGithubLinkPreprocessor {

  private static final String STATUS_HEADING = "### Implementation status";

  private static final String GITHUB_HEADING = "### Github";

  private static final String MODULE_PREFIX = "matheclipse-";

  /** The simple name of the evaluator classes of the heads without an evaluation of their own. */
  private static final String INERT_CLASS = "Inert";

  /** What happened to a page. */
  enum Result {
    WRITTEN, UNCHANGED, NO_PAGE, NO_SYMBOL, NO_EVALUATOR, NO_SOURCE
  }

  private final Path root;

  private final boolean dryRun;

  /** The lines of the source files which were already read. */
  private final Map<Path, List<String>> sources = new HashMap<>();

  /**
   * @param root the Maven reactor root, which contains <code>doc/functions</code>
   * @param dryRun if <code>true</code> no file is written
   */
  public MarkdownGithubLinkPreprocessor(Path root, boolean dryRun) {
    this.root = root;
    this.dryRun = dryRun;
  }

  /**
   * Replace the status and link sections of a page. Every other section is kept, also one that
   * follows them.
   *
   * @param page the lines of the page
   * @param status the text of the status section
   * @param links the lines of the link section
   */
  static List<String> replaceSections(List<String> page, String status, List<String> links) {
    List<String> result = new ArrayList<>(page.size() + 10);
    boolean codeBlock = false;
    boolean skip = false;
    for (String line : page) {
      if (line.startsWith("```")) {
        codeBlock = !codeBlock;
      } else if (!codeBlock && line.matches("#{1,3} .*")) {
        String heading = line.strip();
        skip = heading.equals(STATUS_HEADING) || heading.equals(GITHUB_HEADING);
      }
      if (!skip) {
        result.add(line);
      }
    }
    while (!result.isEmpty() && result.get(result.size() - 1).isBlank()) {
      result.remove(result.size() - 1);
    }
    result.add("");
    result.add(STATUS_HEADING);
    result.add("");
    result.add(status);
    result.add("");
    result.add(GITHUB_HEADING);
    for (String link : links) {
      result.add("");
      result.add(link);
    }
    return result;
  }

  /**
   * The 1-based line of the declaration of a class.
   *
   * @return <code>0</code> if the class isn't declared in <code>source</code>
   */
  static int lineOfClass(List<String> source, String simpleName) {
    return firstLine(source,
        "\\s*(?:@\\w+\\s+)*(?:(?:public|protected|private|abstract|static|final|sealed|non-sealed)\\s+)*"
            + "(?:class|enum|record|interface)\\s+" + Pattern.quote(simpleName) + "\\b");
  }

  /**
   * The 1-based line which sets the evaluator of a symbol.
   *
   * @return <code>0</code> if <code>source</code> has no such line
   */
  static int lineOfRegistration(List<String> source, String symbolName) {
    return firstLine(source,
        "\\s*(?:S\\.)?" + Pattern.quote(symbolName) + "\\s*\\.setEvaluator\\(");
  }

  private static int firstLine(List<String> source, String regex) {
    Pattern pattern = Pattern.compile(regex);
    for (int i = 0; i < source.size(); i++) {
      if (pattern.matcher(source.get(i)).lookingAt()) {
        return i + 1;
      }
    }
    return 0;
  }

  /**
   * The evaluator which implements a symbol. A head without an evaluation of its own, such as
   * <code>FrameBox</code>, has none.
   *
   * @return <code>null</code> if the symbol has no evaluator of its own
   */
  static IEvaluator evaluatorOf(ISymbol symbol) {
    if (symbol instanceof IBuiltInSymbol) {
      IEvaluator evaluator = ((IBuiltInSymbol) symbol).getEvaluator();
      if (evaluator != BuiltInSymbol.DUMMY_EVALUATOR
          && evaluator != ICoreFunctionEvaluator.ARGS_EVALUATOR
          && !evaluator.getClass().getSimpleName().equals(INERT_CLASS)) {
        return evaluator;
      }
    }
    return null;
  }

  /**
   * The GitHub URL of the implementation of a symbol.
   *
   * @return <code>null</code> if this checkout has no source file of the evaluator class
   */
  String implementationURL(String symbolName, IEvaluator evaluator) throws IOException {
    Class<?> clazz = evaluator.getClass();
    // the nest host is the top level class, also for a lambda expression
    Class<?> topLevel = clazz.getNestHost();
    String module = Documentation.moduleOf(topLevel.getPackageName());
    String path =
        module + "/" + Documentation.SRC_PATH + topLevel.getName().replace('.', '/') + ".java";
    Path file = root.resolve(MODULE_PREFIX + path);
    if (!Files.isRegularFile(file)) {
      return null;
    }
    List<String> source = sources.get(file);
    if (source == null) {
      source = Files.readAllLines(file, StandardCharsets.UTF_8);
      sources.put(file, source);
    }
    int line = clazz.isHidden() || clazz.isAnonymousClass() ? 0
        : lineOfClass(source, clazz.getSimpleName());
    if (line == 0) {
      line = lineOfRegistration(source, symbolName);
    }
    String url = Documentation.GITHUB + Documentation.MODULES_PATH + path;
    return line == 0 ? url : url + "#L" + line;
  }

  /**
   * The GitHub URL of the pattern rules of a symbol.
   *
   * @return <code>null</code> if the symbol has no rule file
   */
  String rulesURL(String symbolName) {
    String fileName = symbolName + "Rules.m";
    if (Files.isRegularFile(root.resolve("rules").resolve(fileName))) {
      return Documentation.GITHUB + Documentation.RULES_PATH + fileName;
    }
    if (Files.isRegularFile(root.resolve("rule_sets").resolve(fileName))) {
      return Documentation.GITHUB + Documentation.RULE_SETS_PATH + fileName;
    }
    return null;
  }

  /** Write the status and link sections of the page of one function. */
  Result updatePage(String functionName) throws IOException {
    Path page = functionPages(root).resolve(functionName + ".md");
    if (!Files.isRegularFile(page)) {
      return Result.NO_PAGE;
    }
    ISymbol symbol = Context.SYSTEM.get(F.symbolNameNormalized(functionName));
    if (symbol == null) {
      return Result.NO_SYMBOL;
    }
    IEvaluator evaluator = evaluatorOf(symbol);
    if (evaluator == null) {
      return Result.NO_EVALUATOR;
    }
    String url = implementationURL(functionName, evaluator);
    if (url == null) {
      return Result.NO_SOURCE;
    }
    List<String> links = new ArrayList<>();
    links.add("* [Implementation of " + functionName + "](" + url + ")");
    String rulesURL = rulesURL(functionName);
    if (rulesURL != null) {
      links.add("* [Rule definitions of " + functionName + "](" + rulesURL + ")");
    }

    String oldText = Files.readString(page, StandardCharsets.UTF_8);
    String status = ImplementationStatus.STATUS_STRINGS[evaluator.status()].strip();
    String newText =
        String.join("\n", replaceSections(oldText.lines().toList(), status, links)) + "\n";
    if (newText.equals(oldText)) {
      return Result.UNCHANGED;
    }
    if (!dryRun) {
      Files.writeString(page, newText, StandardCharsets.UTF_8);
    }
    return Result.WRITTEN;
  }

  static Path functionPages(Path root) {
    return root.resolve("doc").resolve("functions");
  }

  /**
   * The working directory or the nearest directory above it which contains
   * <code>doc/functions</code>.
   *
   * @return <code>null</code> if there is no such directory
   */
  static Path findRoot() {
    for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
      if (Files.isDirectory(functionPages(dir))) {
        return dir;
      }
    }
    return null;
  }

  private static Set<String> allPages(Path root) throws IOException {
    Set<String> names = new TreeSet<>();
    try (Stream<Path> files = Files.list(functionPages(root))) {
      files.map(file -> file.getFileName().toString()).filter(name -> name.endsWith(".md"))
          .forEach(name -> names.add(name.substring(0, name.length() - 3)));
    }
    return names;
  }

  private static Set<String> listedPages(String listFile) throws IOException {
    Set<String> names = new TreeSet<>();
    for (String line : Files.readAllLines(Path.of(listFile), StandardCharsets.UTF_8)) {
      if (!line.isBlank()) {
        names.add(line.strip());
      }
    }
    return names;
  }

  private static void usage(String message) {
    System.err.println(message);
    System.err.println(
        "usage: MarkdownGithubLinkPreprocessor [--root dir] [--dry-run] (--all | --pages file)");
    System.exit(1);
  }

  public static void main(final String[] args) throws IOException {
    Path root = null;
    String listFile = null;
    boolean all = false;
    boolean dryRun = false;
    for (int i = 0; i < args.length; i++) {
      if (args[i].equals("--all")) {
        all = true;
      } else if (args[i].equals("--dry-run")) {
        dryRun = true;
      } else if (args[i].equals("--root") && i + 1 < args.length) {
        root = Path.of(args[++i]);
      } else if (args[i].equals("--pages") && i + 1 < args.length) {
        listFile = args[++i];
      } else {
        usage("unknown or incomplete argument: " + args[i]);
      }
    }
    if (all == (listFile != null)) {
      usage("either --all or --pages is needed");
    }
    if (root == null) {
      root = findRoot();
    }
    if (root == null || !Files.isDirectory(functionPages(root))) {
      usage("directory doc/functions not found");
    }

    F.initSymja();
    // the evaluators of the feature modules have to be installed too, otherwise their symbols look
    // as if they had no implementation
    org.matheclipse.io.IOInit.init();

    MarkdownGithubLinkPreprocessor preprocessor = new MarkdownGithubLinkPreprocessor(root, dryRun);
    Map<Result, List<String>> report = new LinkedHashMap<>();
    for (String name : all ? allPages(root) : listedPages(listFile)) {
      report.computeIfAbsent(preprocessor.updatePage(name), r -> new ArrayList<>()).add(name);
    }
    System.out.println(dryRun ? "Dry run, no page is written" : "Pages in " + functionPages(root));
    report.forEach((result, names) -> {
      System.out.println(result + ": " + names.size());
      if (result != Result.WRITTEN && result != Result.UNCHANGED) {
        System.out.println("  " + String.join(" ", names));
      }
    });
  }
}
