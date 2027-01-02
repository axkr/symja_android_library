package org.matheclipse.core.system;

import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;

/**
 * A file name the file system cannot spell is an answer, not a stack trace.
 *
 * <p>
 * <code>Path.of</code> throws {@link java.nio.file.InvalidPathException} on a NUL character - and
 * on more than that under Windows - so every built-in that turns a user supplied name into a path
 * either goes through <code>FileSandbox</code> or asks it for the name alone. Before that,
 * <code>ExpandFileName("\000")</code> came out of the engine as an exception.
 */
@Isolated("switches the file access of the JVM on")
public class FileNameValidationTest extends ExprEvaluatorTestCase {

  /** A name no file has: <code>Path.of</code> refuses it on every platform. */
  private static final String NUL = String.valueOf((char) 0);

  private final boolean fileSystemEnabled = Config.FILESYSTEM_ENABLED;

  @AfterEach
  public void restoreFileSystemFlag() {
    Config.FILESYSTEM_ENABLED = fileSystemEnabled;
  }

  /** The name is only taken apart here - these three open nothing. */
  @Test
  public void testNameOnlyFunctions() {
    check("ExpandFileName(\"" + NUL + "\")", //
        "ExpandFileName(" + NUL + ")");
    check("DirectoryName(\"a" + NUL + "b/c\")", //
        "DirectoryName(a" + NUL + "b/c)");
    check("ParentDirectory(\"a" + NUL + "b\")", //
        "ParentDirectory(a" + NUL + "b)");
  }

  /** And here the name would be opened, so the sandbox refuses it before anything is. */
  @Test
  public void testFileSystemFunctions() {
    Config.FILESYSTEM_ENABLED = true;
    check("FileExistsQ(\"a" + NUL + "b\")", //
        "False");
    check("DirectoryQ(\"a" + NUL + "b\")", //
        "False");
    check("FileType(\"a" + NUL + "b\")", //
        "None");
    check("Head(PacletDirectoryUnload(\"a" + NUL + "b\"))", //
        "List");
  }

  /** The other branch: with a sandbox root set, the name is refused before it is resolved. */
  @Test
  public void testInsideASandbox(@TempDir Path root) {
    Config.FILESYSTEM_ENABLED = true;
    EvalEngine engine = evaluator.getEvalEngine();
    engine.setFileSandboxRoot(root);
    try {
      check("FileExistsQ(\"a" + NUL + "b\")", //
          "False");
      check("DirectoryQ(\"a" + NUL + "b\")", //
          "False");
    } finally {
      engine.setFileSandboxRoot(null);
    }
  }

  /**
   * A name that is spelled out normally is untouched by any of it. The results themselves are the
   * platform's - a separator and a working directory - so only that there is one is checked here.
   */
  @Test
  public void testValidNames() {
    check("StringQ(ExpandFileName(\"x.txt\"))", //
        "True");
    check("StringQ(DirectoryName(\"/a/b/c.txt\"))", //
        "True");
    check("StringQ(ParentDirectory(\"/a/b\"))", //
        "True");
  }

  /** WMA ends a directory name with the separator. */
  @Test
  public void testDirectoryNameSeparator() {
    if (!"/".equals(java.io.File.separator)) {
      return;
    }
    check("{DirectoryName(\"/a/b/c.m\"), DirectoryName(\"a/b/\"), DirectoryName(\"c.m\"), "
        + "DirectoryName(\"/a/b/c.m\", 2), DirectoryName(\"/a\")}", //
        "{/a/b/,a/,,/a/,/}");
  }

  @Test
  public void testDirectoryNameLevel() {
    // Mathematica: DirectoryName::intpm, unevaluated
    check("DirectoryName(\"/a/b/c.m\", 0)", //
        "DirectoryName(/a/b/c.m,0)");
    check("DirectoryName(\"/a/b/c.m\", -1)", //
        "DirectoryName(/a/b/c.m,-1)");
  }

  @Test
  public void testDirectoryNameOperatingSystem() {
    // the conventions of another system: on Windows both separators split, \\ spells the result
    check("DirectoryName(\"D:\\\\tmp\\\\pkg/init.m\", OperatingSystem -> \"Windows\")", //
        "D:\\tmp\\pkg\\");
    check("DirectoryName(\"D:/tmp/pkg/init.m\", 2, {OperatingSystem -> \"Windows\"})", //
        "D:\\tmp\\");
    check("DirectoryName(\"D:\\\\\", OperatingSystem -> \"Windows\")", //
        "");
    // a backslash is no separator elsewhere
    check("DirectoryName(\"D:\\\\tmp\\\\init.m\", OperatingSystem -> \"Unix\")", //
        "");
    check("DirectoryName(\"u//v/w.m\", OperatingSystem -> \"MacOSX\")", //
        "u/v/");
    // without the option the host's separator spells the result
    check("DirectoryName(File(\"u/v/w.m\"), 2)", //
        "u" + java.io.File.separator);
    // no other option
    check("DirectoryName(\"u/v/w.m\", Method -> 1)", //
        "DirectoryName(u/v/w.m,Method->1)");
    // no other system
    check("DirectoryName(\"u/v/w.m\", OperatingSystem -> \"Windos\")", //
        "DirectoryName(u/v/w.m,operatingsystem->Windos)");
  }
}
