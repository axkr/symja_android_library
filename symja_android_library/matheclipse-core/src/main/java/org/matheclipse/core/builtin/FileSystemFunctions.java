package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.FileExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.FileSandbox;

/**
 * Working with files and directories: what a script needs to find its own files and what a package
 * manager needs to install them.
 *
 * <p>
 * <code>Directory[]</code> lives on the evaluation engine rather than in the process, because a
 * Java process cannot change its own working directory. Every relative name resolves against it,
 * through {@link FileSandbox}, so <code>SetDirectory</code> means what it says.
 */
public class FileSystemFunctions {

  private static class Initializer {

    private static void init() {
      if (!Config.FUZZY_PARSER) {
        S.AbsoluteFileName.setEvaluator(new AbsoluteFileName());
        S.CopyDirectory.setEvaluator(new CopyDirectory());
        S.CopyFile.setEvaluator(new CopyFile());
        S.DeleteDirectory.setEvaluator(new DeleteDirectory());
        S.DeleteFile.setEvaluator(new DeleteFile());
        S.Directory.setEvaluator(new Directory());
        S.DirectoryName.setEvaluator(new DirectoryName());
        S.DirectoryQ.setEvaluator(new DirectoryQ());
        S.DynamicLibraryExtension.setEvaluator(new DynamicLibraryExtension());
        S.Environment.setEvaluator(new Environment());
        S.FindFile.setEvaluator(new FindFile());
        S.GetEnvironment.setEvaluator(new GetEnvironment());
        S.RenameDirectory.setEvaluator(new RenameDirectory());
        S.SetEnvironment.setEvaluator(new SetEnvironment());
        S.LibraryFunctionLoad.setEvaluator(new LibraryFunctionLoad());
        S.ExpandFileName.setEvaluator(new ExpandFileName());
        S.FileBaseName.setEvaluator(new FileBaseName());
        S.FileByteCount.setEvaluator(new FileByteCount());
        S.FileDate.setEvaluator(new FileDate());
        S.FileExistsQ.setEvaluator(new FileExistsQ());
        S.FileExtension.setEvaluator(new FileExtension());
        S.FileNameDepth.setEvaluator(new FileNameDepth());
        S.FileNames.setEvaluator(new FileNames());
        S.FileNameSplit.setEvaluator(new FileNameSplit());
        S.FileSize.setEvaluator(new FileSize());
        S.FileType.setEvaluator(new FileType());
        S.ParentDirectory.setEvaluator(new ParentDirectory());
        S.RenameFile.setEvaluator(new RenameFile());
        S.ResetDirectory.setEvaluator(new ResetDirectory());
        S.SetDirectory.setEvaluator(new SetDirectory());
      }
    }
  }

  /** Is <code>name</code> a string or a <code>File</code> object, which can name a file? */
  static boolean isFileName(IExpr name) {
    return name instanceof IStringX || name instanceof FileExpr
        || (name.isAST(S.File, 2) && name.first() instanceof IStringX);
  }

  /** The path a user-supplied name denotes, or <code>null</code> when the sandbox refuses it. */
  private static Path path(ISymbol symbol, IExpr name, EvalEngine engine) {
    String fileName = fileName(name, engine);
    if (fileName == null) {
      return null;
    }
    return FileSandbox.resolveReadPath(symbol, fileName, engine);
  }

  /**
   * The file name of a string or a <code>File("name")</code>. Outside a sandbox a leading
   * <code>~</code> stands for the home directory; a sandbox refuses it as it refuses every name
   * outside its directory.
   *
   * @return <code>null</code> if <code>name</code> is neither
   */
  private static String fileName(IExpr name, EvalEngine engine) {
    if (name instanceof FileExpr) {
      name = F.stringx(((FileExpr) name).toData().getPath());
    } else if (name.isAST(S.File, 2)) {
      name = name.first();
    }
    if (!(name instanceof IStringX)) {
      return null;
    }
    String fileName = name.toString();
    if (engine.getFileSandboxRoot() == null && fileName.startsWith("~")
        && (fileName.length() == 1 || fileName.charAt(1) == '/'
            || fileName.charAt(1) == java.io.File.separatorChar)) {
      String home = System.getProperty("user.home");
      if (home != null) {
        return home + fileName.substring(1);
      }
    }
    return fileName;
  }

  /**
   * The current directory as <code>Directory()</code>, <code>SetDirectory()</code> and
   * <code>ResetDirectory()</code> report it. In a sandbox it is relative to the session's directory
   * - the name that works there, and one that doesn't tell where on the host the sandbox is kept.
   */
  private static IExpr currentDirectoryName(EvalEngine engine) {
    Path current = engine.getCurrentDirectory();
    Path root = engine.getFileSandboxRoot();
    if (root == null) {
      return F.stringx(current.toString());
    }
    Path relative = current.startsWith(root) ? root.relativize(current) : null;
    return F.stringx(relative == null || relative.toString().isEmpty() ? "." : relative.toString());
  }

  /**
   * The path a name spells, without opening anything, or <code>null</code> - with a message - when
   * the file system cannot spell it. For the built-ins that only take a name apart.
   */
  private static Path namePath(ISymbol symbol, String name, EvalEngine engine) {
    Path path = FileSandbox.namePath(name);
    if (path == null) {
      // `1` is not a valid file name.
      Errors.printMessage(symbol, "fname", F.list(F.stringx(name)), engine);
    }
    return path;
  }

  /** Like {@link #path}, for a name that is about to be written to. */
  private static Path writePath(ISymbol symbol, IExpr name, EvalEngine engine) {
    String fileName = fileName(name, engine);
    if (fileName == null) {
      return null;
    }
    return FileSandbox.resolveWritePath(symbol, fileName, engine);
  }

  private static class AbsoluteFileName extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path path = path(S.AbsoluteFileName, ast.arg1(), engine);
      if (path == null) {
        return F.NIL;
      }
      if (!Files.exists(path)) {
        // AbsoluteFileName reports a name that does not exist, unlike ExpandFileName
        return Errors.printMessage(S.AbsoluteFileName, "nffil",
            F.list(F.stringx(ast.arg1().toString())), engine);
      }
      String absolute;
      try {
        absolute = path.toRealPath().toString();
      } catch (IOException ex) {
        absolute = path.toAbsolutePath().normalize().toString();
      }
      // a confined session has no absolute names: its directory is where its names begin
      return F.stringx(FileSandbox.displayName(path, absolute, engine));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class CopyDirectory extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path from = path(S.CopyDirectory, ast.arg1(), engine);
      Path to = writePath(S.CopyDirectory, ast.arg2(), engine);
      if (from == null || to == null) {
        return F.NIL;
      }
      if (!Files.isDirectory(from)) {
        return Errors.printMessage(S.CopyDirectory, "nodir", F.list(ast.arg1()), engine);
      }
      if (Files.exists(to)) {
        return Errors.printMessage(S.CopyDirectory, "filex", F.list(ast.arg2()), engine);
      }
      try (Stream<Path> walk = Files.walk(from)) {
        for (Path source : walk.collect(java.util.stream.Collectors.toList())) {
          Path target = to.resolve(from.relativize(source).toString());
          if (Files.isDirectory(source)) {
            Files.createDirectories(target);
          } else {
            final Path parent = target.getParent();
            if (parent != null) {
              Files.createDirectories(parent);
            }
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
          }
        }
        return F.stringx(to.toString());
      } catch (IOException | RuntimeException ex) {
        Errors.printMessage(S.CopyDirectory, ex, engine);
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  private static class CopyFile extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path from = path(S.CopyFile, ast.arg1(), engine);
      Path to = writePath(S.CopyFile, ast.arg2(), engine);
      if (from == null || to == null) {
        return F.NIL;
      }
      boolean overwrite = optionIsTrue(ast, 3, "OverwriteTarget");
      if (Files.exists(to) && !overwrite) {
        return Errors.printMessage(S.CopyFile, "filex", F.list(ast.arg2()), engine);
      }
      try {
        Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
        return F.stringx(to.toString());
      } catch (IOException | RuntimeException ex) {
        Errors.printMessage(S.CopyFile, ex, engine);
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  private static class DeleteDirectory extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path directory = writePath(S.DeleteDirectory, ast.arg1(), engine);
      if (directory == null) {
        return F.NIL;
      }
      boolean deleteContents = optionIsTrue(ast, 2, "DeleteContents");
      if (!Files.isDirectory(directory)) {
        return Errors.printMessage(S.DeleteDirectory, "nodir", F.list(ast.arg1()), engine);
      }
      try {
        if (deleteContents) {
          try (Stream<Path> walk = Files.walk(directory)) {
            List<Path> paths = walk.sorted(Comparator.reverseOrder())
                .collect(java.util.stream.Collectors.toList());
            for (Path p : paths) {
              Files.deleteIfExists(p);
            }
          }
        } else {
          Files.delete(directory);
        }
        return S.Null;
      } catch (java.nio.file.DirectoryNotEmptyException ex) {
        // Directory `1` is not empty.
        Errors.printMessage(S.DeleteDirectory, "dirne", F.list(ast.arg1()), engine);
        return S.$Failed;
      } catch (IOException | RuntimeException ex) {
        Errors.printMessage(S.DeleteDirectory, ex, engine);
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static class DeleteFile extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        for (int i = 1; i < list.size(); i++) {
          IExpr result = deleteOne(list.get(i), engine);
          if (!result.equals(S.Null)) {
            return result;
          }
        }
        return S.Null;
      }
      return deleteOne(arg1, engine);
    }

    private static @AllowNIL IExpr deleteOne(IExpr name, EvalEngine engine) {
      Path file = writePath(S.DeleteFile, name, engine);
      if (file == null) {
        return F.NIL;
      }
      try {
        if (!Files.exists(file)) {
          return Errors.printMessage(S.DeleteFile, "nffil", F.list(name), engine);
        }
        Files.delete(file);
        return S.Null;
      } catch (IOException | RuntimeException ex) {
        Errors.printMessage(S.DeleteFile, ex, engine);
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class Directory extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      return currentDirectoryName(engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }
  }

  private static class DirectoryName extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr name = ast.arg1().isAST(S.File, 2) ? ast.arg1().first() : ast.arg1();
      if (!(name instanceof IStringX)) {
        return F.NIL;
      }
      int levels = 1;
      int firstOption = 2;
      if (ast.argSize() >= 2 && !ast.arg2().isRuleAST() && !ast.arg2().isListOfRules()) {
        levels = ast.arg2().toIntDefault();
        if (levels < 1) {
          // Positive machine-sized integer expected at position `2` in `1`.
          return Errors.printMessage(ast.topHead(), "intpm", F.list(ast, F.C2), engine);
        }
        firstOption = 3;
      }
      String operatingSystem = null;
      for (int i = firstOption; i < ast.size(); i++) {
        if (!ast.get(i).isRuleAST() && !ast.get(i).isListOfRules()) {
          return F.NIL;
        }
        IAST rules = ast.get(i).isRuleAST() ? F.list(ast.get(i)) : (IAST) ast.get(i);
        for (IExpr rule : rules) {
          // the option is named by a symbol which is no built-in of its own
          if (!rule.first().isSymbol()
              || !"operatingsystem".equalsIgnoreCase(((ISymbol) rule.first()).getSymbolName())
              || !rule.second().isString() || !isOperatingSystem(rule.second().toString())) {
            return F.NIL;
          }
          operatingSystem = rule.second().toString();
        }
      }
      if (operatingSystem != null && isWindows(operatingSystem) != isWindowsHost()) {
        // the name follows the conventions of another system than this one
        return F.stringx(directoryName(name.toString(), levels, isWindows(operatingSystem)));
      }
      Path path = namePath(S.DirectoryName, name.toString(), engine);
      if (path == null) {
        return F.NIL;
      }
      for (int i = 0; i < levels; i++) {
        path = path == null ? null : path.getParent();
      }
      if (path == null) {
        return F.CEmptyString;
      }
      // a directory name ends with the separator: DirectoryName("/a/b/c.m") is "/a/b/"
      String directory = path.toString();
      String separator = path.getFileSystem().getSeparator();
      return F.stringx(directory.endsWith(separator) ? directory : directory + separator);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }
  }

  /** Whether the name is one of <code>"Windows"</code>, <code>"Unix"</code> and <code>"MacOSX"</code>. */
  private static boolean isOperatingSystem(String name) {
    return "Windows".equalsIgnoreCase(name) || "Unix".equalsIgnoreCase(name)
        || "MacOSX".equalsIgnoreCase(name);
  }

  private static boolean isWindows(String operatingSystem) {
    return "Windows".equalsIgnoreCase(operatingSystem);
  }

  private static boolean isWindowsHost() {
    return java.io.File.separatorChar == '\\';
  }

  /**
   * The directory <code>levels</code> levels up from a file name of the given convention, as a
   * string: on Windows both <code>\\</code> and <code>/</code> separate the names and the result is
   * spelled with <code>\\</code>, elsewhere only <code>/</code> separates. Each level drops the
   * separators at the end and the name after the last separator. A run of separators counts as
   * one.
   *
   * @return the directory with a separator at its end, or <code>""</code> if the name has no
   *         directory so many levels up
   */
  private static String directoryName(String name, int levels, boolean windows) {
    final char separator = windows ? '\\' : '/';
    StringBuilder buf = new StringBuilder(name.length());
    for (int i = 0; i < name.length(); i++) {
      char ch = name.charAt(i);
      boolean isSeparator = ch == '/' || (windows && ch == '\\');
      if (isSeparator) {
        if (buf.length() == 0 || buf.charAt(buf.length() - 1) != separator) {
          buf.append(separator);
        }
      } else {
        buf.append(ch);
      }
    }
    String directory = buf.toString();
    for (int level = 0; level < levels; level++) {
      int end = directory.length();
      while (end > 0 && directory.charAt(end - 1) == separator) {
        end--;
      }
      int cut = directory.lastIndexOf(separator, end - 1);
      if (cut < 0 || end == 0) {
        return "";
      }
      directory = directory.substring(0, cut + 1);
    }
    return directory;
  }

  private static class DirectoryQ extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path path = path(S.DirectoryQ, ast.arg1(), engine);
      return path == null ? F.False : F.booleSymbol(Files.isDirectory(path));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>Internal`DynamicLibraryExtension[]</code>: what a shared library is called on this
   * platform. A package that loads one builds the file name from it.
   */
  private static class DynamicLibraryExtension extends AbstractEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      String operatingSystem =
          System.getProperty("os.name", "").toLowerCase(java.util.Locale.ENGLISH);
      if (operatingSystem.contains("mac") || operatingSystem.contains("darwin")) {
        return F.stringx("dylib");
      }
      if (operatingSystem.contains("win")) {
        return F.stringx("dll");
      }
      return F.stringx("so");
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }
  }

  /**
   * <code>LibraryFunctionLoad[…]</code>: Symja has no LibraryLink, so no shared library ever loads.
   *
   * <p>
   * Answering <code>$Failed</code> rather than staying unevaluated is what lets a package fall back
   * to a implementation of the same function: the usual shape is
   * <code>If[FailureQ[f = LibraryFunctionLoad[…]], f = Compile[…]]</code>, and an unevaluated
   * <code>LibraryFunctionLoad</code> takes neither branch.
   */
  private static class LibraryFunctionLoad extends AbstractEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr function = ast.size() > 2 ? ast.arg2() : F.CEmptyString;
      // The function `1` was not loaded from the file `2`.
      Errors.printMessage(S.LibraryFunctionLoad, "libload", F.List(function, ast.arg1()), engine);
      return S.$Failed;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }
  }

  private static class Environment extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof IStringX)) {
        return F.NIL;
      }
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel must not read the server's environment - it holds its secrets
        return F.NIL;
      }
      String value = environmentValue(ast.arg1().toString(), engine);
      return value == null ? S.$Failed : F.stringx(value);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** The key of the variables set by <code>SetEnvironment</code> in the engine's remember map. */
  private static final Object ENVIRONMENT_KEY = new Object();

  /**
   * The variables <code>SetEnvironment</code> changed in this session, as an association from name
   * to value or <code>None</code> for a removed variable. A Java process cannot change its own
   * environment, so the changes are kept here and every lookup reads them first.
   */
  private static IAssociation environmentOverlay(EvalEngine engine) {
    IExpr overlay = engine.getRemember(ENVIRONMENT_KEY);
    return overlay == null ? F.assoc() : (IAssociation) overlay;
  }

  /** The value of an environment variable, or <code>null</code> if it is not set. */
  private static String environmentValue(String name, EvalEngine engine) {
    IExpr value = environmentOverlay(engine).getValue(F.stringx(name), () -> F.NIL);
    if (value.isPresent()) {
      return value.isString() ? value.toString() : null;
    }
    return System.getenv(name);
  }

  /**
   * <code>FindFile(name)</code> - the absolute name of the file <code>name</code>: a context name
   * <code>"ctx`"</code> is looked up as <code>Needs</code> does, any other name in the current
   * directory and then in <code>$Path</code>. A file which is not found gives <code>$Failed</code>.
   */
  private static class FindFile extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      String name = fileName(ast.arg1(), engine);
      if (name == null) {
        // String expected at position `1` in `2`.
        return Errors.printMessage(S.FindFile, "string", F.list(F.C1, ast), engine);
      }
      Path found;
      if (name.endsWith("`")) {
        found = org.matheclipse.core.io.paclet.PackageResolver.resolve(name,
            java.util.Collections.emptyList(), engine);
      } else {
        found = findFile(name, engine);
      }
      if (found == null) {
        return S.$Failed;
      }
      Path absolute = found.toAbsolutePath().normalize();
      return F.stringx(FileSandbox.displayName(absolute, absolute.toString(), engine));
    }

    private static Path findFile(String name, EvalEngine engine) {
      Path namePath = FileSandbox.namePath(name);
      if (namePath == null) {
        return null;
      }
      Path root = engine.getFileSandboxRoot();
      List<Path> directories = new ArrayList<Path>();
      if (namePath.isAbsolute()) {
        directories.add(null);
      } else {
        directories.add(engine.getCurrentDirectory());
        directories.addAll(FileSandbox.searchPath(engine));
      }
      for (Path directory : directories) {
        Path candidate;
        if (directory == null) {
          candidate = namePath.normalize();
        } else {
          Path base = directory.isAbsolute() ? directory
              : FileSandbox.workingDirectory(engine).resolve(directory);
          candidate = base.resolve(namePath).normalize();
        }
        if (root != null && !candidate.startsWith(root)) {
          // a confined session finds nothing outside its directory
          continue;
        }
        if (Files.isRegularFile(candidate)) {
          return candidate;
        }
      }
      return null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>GetEnvironment()</code> - every environment variable as a rule <code>"name" -&gt;
   * "value"</code>; <code>GetEnvironment("name")</code> - one variable, <code>"name" -&gt;
   * None</code> if it is not set; <code>GetEnvironment({"name1", ...})</code> - several.
   */
  private static class GetEnvironment extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel must not read the server's environment - it holds its secrets
        return F.NIL;
      }
      if (ast.isAST0()) {
        java.util.TreeMap<String, String> variables =
            new java.util.TreeMap<String, String>(System.getenv());
        IAssociation overlay = environmentOverlay(engine);
        for (int i = 1; i < overlay.size(); i++) {
          IAST rule = overlay.getRule(i);
          if (rule.second().isString()) {
            variables.put(rule.first().toString(), rule.second().toString());
          } else {
            variables.remove(rule.first().toString());
          }
        }
        IASTAppendable result = F.ListAlloc(variables.size());
        for (Map.Entry<String, String> entry : variables.entrySet()) {
          result.append(F.Rule(F.stringx(entry.getKey()), F.stringx(entry.getValue())));
        }
        return result;
      }
      IExpr arg1 = ast.arg1();
      if (arg1.isString()) {
        return variable(arg1, engine);
      }
      if (arg1.isList() && ((IAST) arg1).forAll(x -> x.isString())) {
        return F.mapList((IAST) arg1, name -> variable(name, engine));
      }
      // String or list of strings expected at position `1` in `2`.
      return Errors.printMessage(S.GetEnvironment, "strse", F.list(F.C1, ast), engine);
    }

    private static IExpr variable(IExpr name, EvalEngine engine) {
      String value = environmentValue(name.toString(), engine);
      return F.Rule(name, value == null ? S.None : F.stringx(value));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }
  }

  /**
   * <code>SetEnvironment("name" -&gt; "value")</code> - set an environment variable for this
   * session; the value <code>None</code> removes it. A list of rules sets several.
   */
  private static class SetEnvironment extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        return F.NIL;
      }
      IExpr arg1 = ast.arg1();
      IAST rules = arg1.isList() ? (IAST) arg1 : F.List(arg1);
      for (IExpr rule : rules) {
        if (!rule.isRuleAST() || !rule.first().isString()
            || !(rule.second().isString() || rule.second() == S.None)) {
          // `1` is not a valid environment variable specification.
          return Errors.printMessage(S.SetEnvironment, "nvenv", F.list(rule), engine);
        }
      }
      IAssociation overlay = environmentOverlay(engine).copy();
      for (IExpr rule : rules) {
        overlay.appendRule(F.Rule(rule.first(), rule.second()));
      }
      engine.putRememberMap(ENVIRONMENT_KEY, overlay);
      return S.Null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>RenameDirectory(dir1, dir2)</code> - move the directory <code>dir1</code> with its
   * contents to <code>dir2</code>, which must not exist yet. Returns the new name.
   */
  private static class RenameDirectory extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path from = path(S.RenameDirectory, ast.arg1(), engine);
      Path to = writePath(S.RenameDirectory, ast.arg2(), engine);
      if (from == null || to == null) {
        return F.NIL;
      }
      if (!Files.isDirectory(from)) {
        // Directory or file `1` not found.
        Path absolute = from.toAbsolutePath().normalize();
        Errors.printMessage(S.RenameDirectory, "fdnfnd",
            F.list(F.stringx(FileSandbox.displayName(absolute, absolute.toString(), engine))),
            engine);
        return S.$Failed;
      }
      if (Files.exists(to)) {
        // `1` already exists.
        Errors.printMessage(S.RenameDirectory, "eexist", F.list(ast.arg2()), engine);
        return S.$Failed;
      }
      try {
        Files.move(from, to);
        Path absolute = to.toAbsolutePath().normalize();
        return F.stringx(FileSandbox.displayName(absolute, absolute.toString(), engine));
      } catch (IOException | RuntimeException ex) {
        Errors.printMessage(S.RenameDirectory, ex, engine);
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * A path of a session confined to a directory, named as that session names it: relative to its
   * directory, which is "." - never where the host keeps that directory. A path outside it has no
   * such name and stays unevaluated.
   */
  private static @AllowNIL IExpr insideSandbox(Path root, Path path) {
    if (!path.startsWith(root)) {
      return F.NIL;
    }
    String relative = root.relativize(path).toString();
    return F.stringx(relative.isEmpty() ? "." : relative);
  }

  private static class ExpandFileName extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof IStringX)) {
        if (ast.arg1().isAST(S.File) || ast.arg1() instanceof FileExpr) {
          return F.NIL;
        }
        // The specified argument, `1`, should be a valid string or File object.
        Errors.printMessage(S.ExpandFileName, "badfile", F.list(ast.arg1()), engine);
        return S.$Failed;
      }
      String name = ast.arg1().toString();
      Path path = namePath(S.ExpandFileName, name, engine);
      if (path == null) {
        return F.NIL;
      }
      Path root = engine.getFileSandboxRoot();
      if (root != null) {
        return path.isAbsolute() ? F.NIL : insideSandbox(root, root.resolve(path).normalize());
      }
      if (path.isAbsolute()) {
        return F.stringx(path.normalize().toString());
      }
      return F.stringx(engine.getCurrentDirectory().resolve(path).normalize().toString());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** The name of a file given as a string or as <code>File("name")</code>, else <code>null</code>. */
  private static String fileNameString(IExpr arg) {
    if (arg.isAST(S.File, 2)) {
      arg = arg.first();
    }
    return arg instanceof IStringX ? arg.toString() : null;
  }

  private static class FileBaseName extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      String file = fileNameString(ast.arg1());
      if (file == null) {
        return F.NIL;
      }
      String name = fileName(file);
      int dot = name.lastIndexOf('.');
      return F.stringx(dot <= 0 ? name : name.substring(0, dot));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class FileByteCount extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!isFileName(ast.arg1())) {
        // The specified argument, `1`, should be a valid string or File object.
        return Errors.printMessage(S.FileByteCount, "badfile", F.list(ast.arg1()), engine);
      }
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path path = path(S.FileByteCount, ast.arg1(), engine);
      if (path == null || !Files.isRegularFile(path)) {
        return Errors.printMessage(S.FileByteCount, "nffil", F.list(ast.arg1()), engine);
      }
      try {
        return F.ZZ(Files.size(path));
      } catch (IOException ex) {
        Errors.printMessage(S.FileByteCount, ex, engine);
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>FileSize("file")</code> - the size of a file as a <code>Quantity</code> in bytes.
   */
  private static class FileSize extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr name = ast.arg1();
      if (name.isList()) {
        // the size of each file of a list
        return ((IAST) name).map(x -> F.unaryAST1(S.FileSize, x));
      }
      if (name instanceof FileExpr) {
        // File("name") - the name it was made from, which the sandbox then resolves like any other
        name = F.stringx(((FileExpr) name).toData().getPath());
      } else if (name.isAST(S.File, 2)) {
        name = name.first();
      }
      if (!name.isString()) {
        // The specified argument, `1`, should be a valid string or File object.
        return Errors.printMessage(S.FileSize, "badfile", F.list(ast.arg1()), engine);
      }
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      // in a sandbox a name outside the session's directory is refused for where it is, whether a
      // file of that name exists or not
      Path path = path(S.FileSize, name, engine);
      if (path == null) {
        return F.NIL;
      }
      if (!Files.exists(path)) {
        // Directory or file `1` not found.
        return Errors.printMessage(S.FileSize, "fdnfnd", F.list(name), engine);
      }
      try {
        // WMA's magnitude is a machine real: Quantity(5., "Bytes")
        return F.Quantity(F.num(Files.size(path)), F.stringx("Bytes"));
      } catch (IOException ex) {
        Errors.printMessage(S.FileSize, ex, engine);
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class FileDate extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!isFileName(ast.arg1())) {
        // The specified argument, `1`, should be a valid string or File object.
        return Errors.printMessage(S.FileDate, "badfile", F.list(ast.arg1()), engine);
      }
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path path = path(S.FileDate, ast.arg1(), engine);
      if (path == null || !Files.exists(path)) {
        return Errors.printMessage(S.FileDate, "nffil", F.list(ast.arg1()), engine);
      }
      try {
        java.time.LocalDateTime modified = java.time.LocalDateTime.ofInstant(
            Files.getLastModifiedTime(path).toInstant(), java.time.ZoneId.systemDefault());
        return org.matheclipse.core.expression.data.DateObjectExpr.newInstance(modified);
      } catch (IOException ex) {
        Errors.printMessage(S.FileDate, ex, engine);
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static class FileExistsQ extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!isFileName(ast.arg1())) {
        if (ast.arg1().isAST(S.File, 2)) {
          // The argument `1` in `2` is not a string.
          Errors.printMessage(S.FileExistsQ, "sarg", F.list(ast.arg1().first(), ast.arg1()),
              engine);
        }
        // only a file name or a File object names a file
        return F.False;
      }
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path path = path(S.FileExistsQ, ast.arg1(), engine);
      return path == null ? F.False : F.booleSymbol(Files.exists(path));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class FileExtension extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      String file = fileNameString(ast.arg1());
      if (file == null) {
        return F.NIL;
      }
      String name = fileName(file);
      int dot = name.lastIndexOf('.');
      return F.stringx(dot <= 0 ? "" : name.substring(dot + 1));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class FileNameDepth extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof IStringX)) {
        return F.NIL;
      }
      return F.ZZ(splitFileName(ast.arg1().toString()).size());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class FileNameSplit extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof IStringX)) {
        return F.NIL;
      }
      List<String> parts = splitFileName(ast.arg1().toString());
      IASTAppendable result = F.ListAlloc(parts.size());
      for (String part : parts) {
        result.append(F.stringx(part));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>FileNames[pattern]</code>, <code>FileNames[pattern, directories]</code> and
   * <code>FileNames[pattern, directories, depth]</code>: the names a package manager walks a tree
   * with.
   */
  private static class FileNames extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      IExpr pattern = ast.isAST0() ? F.stringx("*") : ast.arg1();
      List<Path> directories = new ArrayList<Path>();
      if (ast.size() > 2) {
        IExpr arg2 = ast.arg2();
        IAST names = arg2.isList() ? (IAST) arg2 : F.list(arg2);
        for (int i = 1; i < names.size(); i++) {
          Path directory = path(S.FileNames, names.get(i), engine);
          if (directory != null) {
            directories.add(directory);
          }
        }
      } else {
        directories.add(FileSandbox.workingDirectory(engine));
      }
      // n means levels 1 to n, {n} exactly level n, {min, max} that range, Infinity the whole tree
      int minDepth = 1;
      int maxDepth = 1;
      if (ast.size() > 3) {
        IExpr arg3 = ast.arg3();
        if (arg3.isList1()) {
          minDepth = maxDepth = levelOf(arg3.first());
        } else if (arg3.isList2()) {
          minDepth = levelOf(arg3.first());
          maxDepth = levelOf(arg3.second());
        } else {
          maxDepth = levelOf(arg3);
        }
        if (minDepth < 1 || maxDepth < minDepth) {
          return F.NIL;
        }
      }

      java.util.regex.Pattern regex;
      try {
        Map<ISymbol, String> groups = new IdentityHashMap<ISymbol, String>();
        regex = IStringX.toRegexPattern(pattern, true, false, ast, groups, engine);
      } catch (ValidateException ve) {
        return Errors.printMessage(S.FileNames, ve, engine);
      }
      if (regex == null) {
        return F.NIL;
      }

      IASTAppendable result = F.ListAlloc();
      for (Path directory : directories) {
        if (!Files.isDirectory(directory)) {
          continue;
        }
        final int from = minDepth;
        try (Stream<Path> walk = Files.walk(directory, maxDepth, FileVisitOption.FOLLOW_LINKS)) {
          walk.filter(p -> !p.equals(directory)) //
              .filter(p -> directory.relativize(p).getNameCount() >= from) //
              .filter(p -> {
                Path name = p.getFileName();
                return name != null && regex.matcher(name.toString()).matches();
              }) //
              .sorted() //
              .forEach(p -> result.append(F.stringx(p.toString())));
        } catch (IOException | RuntimeException ex) {
          Errors.printMessage(S.FileNames, ex, engine);
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_3;
    }
  }

  /** One level specification of <code>FileNames</code>, with <code>Infinity</code> for the lot. */
  private static int levelOf(IExpr level) {
    if (level.isInfinity()) {
      return Integer.MAX_VALUE;
    }
    return level.toIntDefault();
  }

  private static class FileType extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!isFileName(ast.arg1())) {
        // The specified argument, `1`, should be a valid string or File object.
        return Errors.printMessage(S.FileType, "badfile", F.list(ast.arg1()), engine);
      }
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path path = path(S.FileType, ast.arg1(), engine);
      if (path == null || !Files.exists(path)) {
        return S.None;
      }
      return Files.isDirectory(path) ? S.Directory : S.File;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static class ParentDirectory extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() >= 1 && ast.arg1().isAST(S.File, 2)
          && ast.arg1().first() instanceof IStringX) {
        // the parent of File(name) is the name of the parent directory
        return evaluate(ast.setAtCopy(1, ast.arg1().first()), engine);
      }
      Path path;
      int levels = 1;
      if (ast.isAST0()) {
        path = engine.getCurrentDirectory();
      } else if (ast.arg1() instanceof IStringX) {
        path = namePath(S.ParentDirectory, ast.arg1().toString(), engine);
        if (path == null) {
          return F.NIL;
        }
        if (ast.isAST2()) {
          levels = ast.arg2().toIntDefault();
          if (levels < 1) {
            return F.NIL;
          }
        }
      } else {
        return F.NIL;
      }
      Path root = engine.getFileSandboxRoot();
      if (root != null) {
        if (ast.isAST0()) {
          // the session's directory has no parent the session may know
          return F.NIL;
        }
        if (path.isAbsolute()) {
          return F.NIL;
        }
        path = root.resolve(path).normalize();
        for (int i = 0; i < levels && path != null; i++) {
          path = path.getParent();
        }
        return path == null ? F.NIL : insideSandbox(root, path);
      }
      // a relative name has no parent of its own to name, so it is read where it is used
      if (!path.isAbsolute()) {
        path = engine.getCurrentDirectory().resolve(path);
      }
      path = path.normalize();
      for (int i = 0; i < levels; i++) {
        // the root is its own parent
        Path parent = path.getParent();
        if (parent == null) {
          break;
        }
        path = parent;
      }
      return F.stringx(path.toString());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  private static class RenameFile extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path from = path(S.RenameFile, ast.arg1(), engine);
      Path to = writePath(S.RenameFile, ast.arg2(), engine);
      if (from == null || to == null) {
        return F.NIL;
      }
      try {
        Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        return F.stringx(to.toString());
      } catch (IOException | RuntimeException ex) {
        Errors.printMessage(S.RenameFile, ex, engine);
        return S.$Failed;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  private static class ResetDirectory extends AbstractEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      java.util.ArrayDeque<Path> stack = engine.getDirectoryStack();
      if (stack.isEmpty()) {
        // ResetDirectory::dtop: Directory stack is empty.
        return Errors.printMessage(S.ResetDirectory, "dtop", F.CEmptyList, engine);
      }
      Path previous = stack.pop();
      engine.setCurrentDirectory(previous);
      return currentDirectoryName(engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }
  }

  private static class SetDirectory extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }
      Path directory;
      if (ast.isAST0()) {
        Path root = engine.getFileSandboxRoot();
        if (root != null) {
          // the session's own directory stands in for the home directory
          directory = root;
        } else {
          String home = System.getProperty("user.home");
          directory = home == null ? engine.getCurrentDirectory() : Path.of(home);
        }
      } else {
        directory = path(S.SetDirectory, ast.arg1(), engine);
      }
      if (directory == null) {
        return F.NIL;
      }
      if (!Files.isDirectory(directory)) {
        // SetDirectory::cdir: Cannot set current directory to `1`.
        IExpr name = engine.getFileSandboxRoot() == null || ast.isAST0()
            ? F.stringx(directory.toString())
            : ast.arg1();
        return Errors.printMessage(S.SetDirectory, "cdir", F.list(name), engine);
      }
      engine.getDirectoryStack().push(engine.getCurrentDirectory());
      engine.setCurrentDirectory(directory);
      return currentDirectoryName(engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }
  }

  /**
   * Is the named option set to <code>True</code> in the arguments from <code>position</code> on?
   *
   * <p>
   * The option is matched by name rather than through {@link OptionArgs}, because
   * <code>DeleteContents</code> and <code>OverwriteTarget</code> are names a caller writes and not
   * symbols the system defines.
   */
  private static boolean optionIsTrue(IAST ast, int position, String name) {
    for (int i = position; i < ast.size(); i++) {
      IExpr argument = ast.get(i);
      if (argument.isRuleAST() && argument.first().toString().equalsIgnoreCase(name)) {
        return argument.second().isTrue();
      }
      if (argument.isList()) {
        IAST list = (IAST) argument;
        for (int j = 1; j < list.size(); j++) {
          IExpr rule = list.get(j);
          if (rule.isRuleAST() && rule.first().toString().equalsIgnoreCase(name)) {
            return rule.second().isTrue();
          }
        }
      }
    }
    return false;
  }

  /** The last segment of a file name, whichever separator was written. */
  private static String fileName(String name) {
    List<String> parts = splitFileName(name);
    return parts.isEmpty() ? "" : parts.get(parts.size() - 1);
  }

  /** A file name split at both separators, so that a Windows name reads on a Unix host too. */
  private static List<String> splitFileName(String name) {
    List<String> parts = new ArrayList<String>();
    StringBuilder part = new StringBuilder();
    for (int i = 0; i < name.length(); i++) {
      char ch = name.charAt(i);
      if (ch == '/' || ch == '\\') {
        if (part.length() > 0 || parts.isEmpty()) {
          parts.add(part.toString());
        }
        part.setLength(0);
      } else {
        part.append(ch);
      }
    }
    if (part.length() > 0) {
      parts.add(part.toString());
    }
    return parts;
  }

  public static void initialize() {
    Initializer.init();
  }

  private FileSystemFunctions() {}
}
