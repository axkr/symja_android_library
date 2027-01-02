package org.matheclipse.core.system;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;

/**
 * A kernel with the file system disabled, or confined to a sandbox directory, says nothing about the
 * host it runs on: no environment variables, user or machine name, process id, host directories or
 * memory of the process. <code>Environment("DB_PASSWORD")</code> would otherwise read a server's
 * secrets.
 */
@Isolated("switches the file access of the JVM on")
public class SandboxHostInfoTest extends ExprEvaluatorTestCase {

  /** The host facts, each tested for the type of value it has when it is visible. */
  private static final String HOST_FACTS = "{StringQ($HomeDirectory), StringQ($UserName), " //
      + "StringQ($MachineName), IntegerQ($ProcessID), StringQ($TemporaryDirectory), " //
      + "IntegerQ($SystemMemory), StringQ($UserDocumentsDirectory), " //
      + "StringQ($InstallationDirectory), StringQ($BaseDirectory), StringQ($UserBaseDirectory), " //
      + "StringQ($TopDirectory), StringQ($LaunchDirectory), StringQ($InitialDirectory), " //
      + "StringQ($AddOnsDirectory), StringQ($UserAddOnsDirectory), " //
      + "StringQ($BasePacletsDirectory), StringQ($UserBasePacletsDirectory), " //
      + "StringQ($CacheBaseDirectory), " //
      + "IntegerQ(MemoryInUse()), IntegerQ(MaxMemoryUsed()), IntegerQ(MemoryAvailable()), " //
      + "MatchQ(Environment(\"PATH\"), _String|$Failed)}";

  private static final String NONE_VISIBLE =
      "{False,False,False,False,False,False,False,False,False,False,False,False,False,False,False,False,"
          + "False,False,False,False,False,False}";

  private static final String ALL_VISIBLE =
      "{True,True,True,True,True,True,True,True,True,True,True,True,True,True,True,True,True,True,True,"
          + "True,True,True}";

  private final boolean fileSystemEnabled = Config.FILESYSTEM_ENABLED;

  /**
   * The separator as it has to be written inside a Symja string literal: a backslash is doubled,
   * because the parser reads it as an escape.
   */
  private static String sepIn() {
    return File.separatorChar == '\\' ? "\\\\" : "/";
  }

  @AfterEach
  public void restoreFileSystemFlag() {
    Config.FILESYSTEM_ENABLED = fileSystemEnabled;
    evaluator.getEvalEngine().setFileSandboxRoot(null);
  }

  @Test
  public void testFileSystemDisabled() {
    Config.FILESYSTEM_ENABLED = false;
    check(HOST_FACTS, //
        NONE_VISIBLE);
    check("{$Path, Head(Directory())}", //
        "{{},Directory}");
  }

  @Test
  public void testFileSystemEnabled() {
    Config.FILESYSTEM_ENABLED = true;
    check(HOST_FACTS, //
        ALL_VISIBLE);
    check("StringQ(Directory())", //
        "True");
    // the top directory is the installation, the add-on directories are the base directories
    check("{$TopDirectory === $InstallationDirectory, $AddOnsDirectory === $BaseDirectory, "
        + "$UserAddOnsDirectory === $UserBaseDirectory, "
        + "$UserBasePacletsDirectory === FileNameJoin({$UserBaseDirectory, \"Paclets\"}), "
        + "$CacheBaseDirectory === FileNameJoin({$UserBaseDirectory, \"Caches\"})}", //
        "{True,True,True,True,True}");
  }

  @Test
  public void testInsideASandbox(@TempDir Path root) throws IOException {
    Config.FILESYSTEM_ENABLED = true;
    EvalEngine engine = evaluator.getEvalEngine();
    engine.setFileSandboxRoot(root);
    Files.createDirectories(root.resolve("sub"));
    check(HOST_FACTS, //
        NONE_VISIBLE);
    // the session's own directory, not where the host keeps it
    check("{Directory(), SetDirectory(), $Path}", //
        "{.,.,{.}}");
  }

  /**
   * Reflection reaches past any directory a session is confined to, so the Java functions belong
   * to a kernel that is the user's own.
   */
  @Test
  public void testJavaIsNotReachableFromASandbox(@TempDir Path root) {
    String code = "{Head(JavaNew(\"java.io.File\", \"nowhere\")), "
        + "Head(LoadJavaClass(\"java.lang.Math\")), "
        + "Head(InstanceOf(1, \"java.lang.Object\"))}";
    Config.FILESYSTEM_ENABLED = true;
    check(code, //
        "{JavaObject,JavaClass,Symbol}");
    check("jfile = JavaNew(\"java.io.File\", \"nowhere\"); jfile@exists()", //
        "False");

    EvalEngine engine = evaluator.getEvalEngine();
    engine.setFileSandboxRoot(root);
    check(code, //
        "{JavaNew,LoadJavaClass,InstanceOf}");
    // an object made before the session was confined is no way in either
    check("BooleanQ(jfile@exists())", //
        "False");

    engine.setFileSandboxRoot(null);
    Config.FILESYSTEM_ENABLED = false;
    check(code, //
        "{JavaNew,LoadJavaClass,InstanceOf}");
  }

  /**
   * What a confined session creates without naming it lands in its own directory, and the paths it
   * is told are relative to that directory.
   */
  @Test
  public void testASandboxKeepsToItself(@TempDir Path root) throws IOException {
    Config.FILESYSTEM_ENABLED = true;
    EvalEngine engine = evaluator.getEvalEngine();
    engine.setFileSandboxRoot(root);
    Files.createDirectories(root.resolve("sub"));

    // the names come back with the platform's separator, sub\note.txt on Windows
    check("{ExpandFileName(\"sub/note.txt\"), ExpandFileName(\"sub/..\"), "
        + "ParentDirectory(\"sub/deeper\")}", //
        "{sub" + File.separator + "note.txt,.,sub}");
    // above the directory there is nothing the session may name
    check("{Head(ExpandFileName(\"../x\")), Head(ParentDirectory()), "
        + "Head(ParentDirectory(\"sub\", 2))}", //
        "{ExpandFileName,ParentDirectory,ParentDirectory}");

    check("tmpdir = CreateDirectory(); {StringQ(tmpdir), StringFreeQ(tmpdir, \"" + sepIn()
        + "\"), DirectoryQ(tmpdir)}", //
        "{True,True,True}");
    check("tmpfile = CreateFile(); {StringFreeQ(tmpfile, \"" + sepIn()
        + "\"), FileExistsQ(tmpfile)}", //
        "{True,True}");
    long before;
    try (java.util.stream.Stream<Path> entries = Files.list(root)) {
      before = entries.count();
    }
    check("Close(OpenWrite()); 0", //
        "0");
    try (java.util.stream.Stream<Path> entries = Files.list(root)) {
      org.junit.jupiter.api.Assertions.assertEquals(before + 1, entries.count(),
          "the unnamed stream is a file of the session's directory");
    }

    // names the session is given never say where the host keeps its directory
    check("{CreateDirectory(\"made\"), AbsoluteFileName(\"sub\")}", //
        "{made,sub}");
    check("strm = OpenWrite(\"sub/out.txt\"); StringFreeQ(ToString(strm), \"" + root.getFileName()
        + "\")", //
        "True");
    check("Close(strm); 0", //
        "0");

    // no tasks: they would run in whichever session next waits
    check("{Head(SessionSubmit(aa = 1)), Head(Tasks())}", //
        "{SessionSubmit,Tasks}");
    check("Pause(0.01)", //
        "");
  }

  @Test
  public void testSessionTimeAndTimeUsed(@TempDir Path root) {
    // WMA: Real, positive, Protected; $TimeUnit is 1/100
    Config.FILESYSTEM_ENABLED = true;
    check("{Head(SessionTime()), Head(TimeUsed()), SessionTime() > 0, TimeUsed() > 0, $TimeUnit}", //
        "{Real,Real,True,True,1/100}");
    check("MemberQ(Attributes(SessionTime), Protected)", //
        "True");
    check("SessionTime(1)", //
        "SessionTime(1)");

    // without JMX (Android) TimeUsed falls back on the wall clock
    boolean disableJMX = Config.DISABLE_JMX;
    Config.DISABLE_JMX = true;
    try {
      check("{Head(TimeUsed()), TimeUsed() > 0}", //
          "{Real,True}");
    } finally {
      Config.DISABLE_JMX = disableJMX;
    }

    // a sandboxed session counts from its own engine, and TimeUsed is its own wall clock -
    // never the uptime or the CPU load of the whole server
    Config.FILESYSTEM_ENABLED = false;
    check("{Head(SessionTime()), Abs(TimeUsed() - SessionTime()) < 1}", //
        "{Real,True}");
    Config.FILESYSTEM_ENABLED = true;
    evaluator.getEvalEngine().setFileSandboxRoot(root);
    check("{Head(SessionTime()), Abs(TimeUsed() - SessionTime()) < 1}", //
        "{Real,True}");
  }

  @Test
  public void testFileSize(@TempDir Path root) throws IOException {
    Path file = root.resolve("hello.txt");
    Files.write(file, "hello".getBytes(StandardCharsets.UTF_8));
    String name = file.toString().replace("\\", "\\\\");

    // the file system is disabled: unevaluated
    Config.FILESYSTEM_ENABLED = false;
    check("FileSize(\"" + name + "\")", //
        "FileSize(" + file + ")");

    Config.FILESYSTEM_ENABLED = true;
    check("{QuantityMagnitude(FileSize(\"" + name + "\")), QuantityUnit(FileSize(\"" + name
        + "\")), QuantityMagnitude(FileSize(File(\"" + name + "\")))}", //
        "{5.0,Bytes,5.0}");
    // WMA: FileSize::fdnfnd and FileSize::badfile, the call stays unevaluated
    check("Head(FileSize(\"" + name + ".missing\"))", //
        "FileSize");
    check("FileSize(1)", //
        "FileSize(1)");

    // in a sandbox a name outside it is refused for where it is: an existing host file and a
    // missing one get the same answer
    EvalEngine engine = evaluator.getEvalEngine();
    engine.setFileSandboxRoot(root);
    check("QuantityMagnitude(FileSize(\"hello.txt\"))", //
        "5.0");
    check("{Head(FileSize(\"" + name + "\")), Head(FileSize(\"/no/such/file\"))}", //
        "{FileSize,FileSize}");
  }
}
