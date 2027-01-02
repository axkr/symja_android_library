package org.matheclipse.core.system;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;

@Isolated("switches the file access of the JVM on")
public class FileFunctionsTest extends ExprEvaluatorTestCase {

  @Override
  public void setUp() {
    super.setUp();
    try {
      F.initSymja();
      F.await();
      // wait especially for Rubi` context to be initialized otherwise
      // java.util.ConcurrentModificationException can occur in saving Global` context in
      // testSaveGlobalContext()
      S.Integrate.getEvaluator().await();
    } catch (InterruptedException e) {
      e.printStackTrace();
    }
  }


  @Test
  public void testSave() {
    Config.FILESYSTEM_ENABLED = true;
    check("g(x_) := x^3;"//
        + "g(x_,y_) := f(x,y);"//
        + "SetAttributes(f, Listable);"//
        + "f(x_) := g(x^2);", //
        "");

    check("temp = FileNameJoin({$TemporaryDirectory, \"saved.txt\"});Print(temp);", //
        "");
    check("Save(temp, f)", //
        "");

    check("ClearAll(f,g)", //
        "");
    check("Attributes(f)", //
        "{}");
    check("{f(2),g(7)}", //
        "{f(2),g(7)}");

    check("Get(temp)", //
        "");
    check("{f(2),g(7)}", //
        "{64,343}");
    check("Attributes(f)", //
        "{Listable}");
  }

  @Test
  public void testGetAfterSyntaxError() throws IOException {
    Config.FILESYSTEM_ENABLED = true;
    // Get reports a syntax error and goes on reading the rest of the file
    Path file = Files.createTempFile("get-syntax-error", ".m");
    try {
      Files.writeString(file, "sxa = 1;\n" //
          + "sxb = 2 +* ;\n" //
          + "sxc = 3;\n" //
          + "{sxa, sxb, sxc}\n");
      check("Get(\"" + file.toString().replace("\\", "\\\\") + "\")", //
          "{1,sxb,3}");

      // the error is in the second line of a definition; reading resumes after that line
      Files.writeString(file, "sxd = 4;\n" //
          + "sxf(x_) := x +\n" //
          + "   * 2;\n" //
          + "sxe = 5;\n" //
          + "{sxd, sxe, sxf(1)}\n");
      check("Get(\"" + file.toString().replace("\\", "\\\\") + "\")", //
          "{4,5,sxf(1)}");

      // an error in the last line
      Files.writeString(file, "sxg = 6;\n" //
          + "sxh = 2 +* ;\n");
      check("Get(\"" + file.toString().replace("\\", "\\\\") + "\")", //
          "");
      check("sxg", //
          "6");
    } finally {
      Files.deleteIfExists(file);
    }
  }

  @Test
  public void testGetIsNotRunWhileReading() throws IOException {
    Config.FILESYSTEM_ENABLED = true;
    // reading Get("file") must not load the file: only evaluating it does
    Path counter = Files.createTempFile("get-counter", ".m");
    Path holder = Files.createTempFile("get-holder", ".m");
    try {
      String counterName = counter.toString().replace("\\", "\\\\");
      Files.writeString(counter, "gnLoads = gnLoads + 1;\n");
      check("gnLoads = 0; gnHeld = Hold(Get(\"" + counterName + "\")); gnLoads", //
          "0");
      check("gnDelayed := Get(\"" + counterName + "\"); gnLoads", //
          "0");
      check("If(False, Get(\"" + counterName + "\")); gnLoads", //
          "0");
      // a package file is read by the package reader, which must not run it either
      Files.writeString(holder, "gnHeld2 = Hold[Get[\"" + counterName + "\"]];\n");
      check("Get(\"" + holder.toString().replace("\\", "\\\\") + "\"); gnLoads", //
          "0");
      check("ReleaseHold(gnHeld); gnDelayed; ReleaseHold(gnHeld2); gnLoads", //
          "3");
      // a load after another statement runs in its turn, not while the input is read
      check("gnLoads = 10; Get(\"" + counterName + "\"); gnLoads", //
          "11");
      // ToExpression with a head reads the input without evaluating it
      check("ToExpression(\"Get(\\\"" + counterName.replace("\\", "\\\\")
          + "\\\"); 1\", InputForm, Hold); gnLoads", //
          "11");
    } finally {
      Files.deleteIfExists(counter);
      Files.deleteIfExists(holder);
    }
  }

  @Test
  public void testGetBeforeLaterStatements() throws IOException {
    Config.FILESYSTEM_ENABLED = true;
    // a statement which loads a package is evaluated, with the statements before it, before the
    // statements after it are read, so they find the symbols of the package
    Path first = writePackage("gbpkgone`", "gbinc[x_] := x + 1;");
    Path second = writePackage("gbpkgtwo`", "gbtwice[x_] := 2*x;");
    Path third = writePackage("gbpkgthree`", "gbhalf[x_] := x/2;");
    Path fourth = writePackage("gbpkgfour`", "gbsq[x_] := x^2;");
    try {
      check("Get(\"" + escaped(first) + "\"); Get(\"" + escaped(first)
          + "\"); {gbinc(41), Context(gbinc)}", //
          "{42,gbpkgone`}");
      // the statement before the load runs first
      check("gbx = 21; Get(\"" + escaped(second) + "\"); {gbtwice(gbx), Context(gbtwice)}", //
          "{42,gbpkgtwo`}");
      // the load is an argument of the statement
      check("Quiet(Get(\"" + escaped(third) + "\")); {gbhalf(84), Context(gbhalf)}", //
          "{42,gbpkgthree`}");
      // the statement is evaluated early, but its If doesn't load the package
      check("If(False, Get(\"" + escaped(fourth) + "\")); {gbsq(3), Context(gbsq)}", //
          "{gbsq(3),Global`}");
    } finally {
      Files.deleteIfExists(first);
      Files.deleteIfExists(second);
      Files.deleteIfExists(third);
      Files.deleteIfExists(fourth);
    }
  }

  /**
   * A package file which defines <code>definition</code> in the private context of
   * <code>context</code>.
   */
  private static Path writePackage(String context, String definition) throws IOException {
    Path pkg = Files.createTempFile("get-package", ".m");
    String name = definition.substring(0, definition.indexOf('['));
    Files.writeString(pkg, "BeginPackage[\"" + context + "\"];\n" //
        + name + "::usage = \"a function of the package\";\n" //
        + "Begin[\"`Private`\"];\n" //
        + definition + "\n" //
        + "End[];\n" //
        + "EndPackage[];\n");
    return pkg;
  }

  private static String escaped(Path file) {
    return file.toString().replace("\\", "\\\\");
  }

  @Test
  public void testSaveIn() {
    Config.FILESYSTEM_ENABLED = true;
    check("g(x_) := x^3", //
        "");

    check("g(x_,y_) := f(x,y)", //
        "");

    check("SetAttributes(f, Listable)", //
        "");

    check("f(x_) := g(x^2) ", //
        "");

    check("temp = FileNameJoin({$TemporaryDirectory, \"savedin.txt\"});Print(temp);", //
        "");
    check("FullDefinition(In)", //
        "Attributes(In)={Listable,NHoldFirst,Protected}\n" //
            + "\n" //
            + "In(1):=g(x_):=x^3\n" //
            + "\n" //
            + "In(2):=g(x_,y_):=f(x,y)\n" //
            + "\n" //
            + "In(3):=SetAttributes(f,Listable)\n" //
            + "\n" //
            + "In(4):=f(x_):=g(x^2)\n" //
            + "\n" //
            + "In(5):=(temp=FileNameJoin({$TemporaryDirectory,\"savedin.txt\"});Print(temp);Null)");

    check("Save(temp, In)", //
        "");
    //
    // check("ClearAll(f,g)", //
    // "");
    // check("Attributes(f)", //
    // "{}");
    // check("{f(2),g(7)}", //
    // "{f(2),g(7)}");
    //
    // check("Get(temp)", //
    // "");
    // check("{f(2),g(7)}", //
    // "{64,343}");
    // check("Attributes(f)", //
    // "{Listable}");
  }

  @Test
  public void testSaveOut() {
    Config.FILESYSTEM_ENABLED = true;
    check("g(x_) := x^3", //
        "");

    check("g(x_,y_) := f(x,y)", //
        "");

    check("SetAttributes(f, Listable)", //
        "");

    check("f(x_) := g(x^2) ", //
        "");
    check("hello = \"hello world\" ", //
        "hello world");
    check("temp = FileNameJoin({$TemporaryDirectory, \"savedout.txt\"});Print(temp);", //
        "");
    check("FullDefinition(Out)", //
        "Attributes(Out)={Listable,NHoldFirst,Protected}\n" //
            + "\n" //
            + "Out(1)=Null\n" //
            + "\n" //
            + "Out(2)=Null\n" //
            + "\n" //
            + "Out(3)=Null\n" //
            + "\n" //
            + "Out(4)=Null\n" //
            + "\n" //
            + "Out(5)=\"hello world\"\n" //
            + "\n" //
            + "Out(6)=Null");

    check("Save(temp, Out)", //
        "");
  }

  @Test
  public void testSaveList() {
    Config.FILESYSTEM_ENABLED = true;

    check("g(x_) := x^3;"//
        + "g(x_,y_) := f(x,y);"//
        + "SetAttributes(f, Listable);"//
        + "f(x_) := g(x^2);", //
        "");

    check("temp = FileNameJoin({$TemporaryDirectory, \"savedlist.txt\"});Print(temp);", //
        "");
    check("Save(temp, {f,g})", //
        "");

    check("ClearAll(f,g)", //
        "");
    check("Attributes(f)", //
        "{}");
    check("{f(2),g(7)}", //
        "{f(2),g(7)}");

    check("Get(temp)", //
        "");
    check("{f(2),g(7)}", //
        "{64,343}");
    check("Attributes(f)", //
        "{Listable}");
  }

  @Test
  public void testSaveGlobalContext() {
    Config.FILESYSTEM_ENABLED = true;

    check("g(x_) := x^3;"//
        + "g(x_,y_) := f(x,y);"//
        + "SetAttributes(f, Listable);"//
        + "f(x_) := g(x^2);", //
        "");

    check("temp = FileNameJoin({$TemporaryDirectory, \"savedcntxt.txt\"});Print(temp);", //
        "");
    check("Save(temp, \"Global`*\")", //
        "");

    check("ClearAll(f,g)", //
        "");
    check("Attributes(f)", //
        "{}");
    check("{f(2),g(7)}", //
        "{f(2),g(7)}");
    check("Get(temp)", //
        "");
    check("{f(2),g(7)}", //
        "{64,343}");
    check("Attributes(f)", //
        "{Listable}");
  }


  @Test
  public void testReadListFileSourcesAndSandbox(@org.junit.jupiter.api.io.TempDir Path root)
      throws IOException {
    boolean fileSystemEnabled = Config.FILESYSTEM_ENABLED;
    Config.FILESYSTEM_ENABLED = true;
    Path session = root.resolve("session");
    Files.createDirectories(session);
    Path bytes = session.resolve("rl-bytes.bin");
    Files.write(bytes, new byte[] {9, (byte) 201});
    Path lines = session.resolve("rl-lines.txt");
    Files.writeString(lines, "first row\nsecond row\n");
    Path outside = root.resolve("rl-outside.txt");
    Files.writeString(outside, "hidden\n");
    String bytesName = bytes.toString().replace("\\", "\\\\");
    String linesName = lines.toString().replace("\\", "\\\\");
    String outsideName = outside.toString().replace("\\", "\\\\");
    try {
      // a File reads binary types and the names of the text formats
      check("ReadList(File(\"" + bytesName + "\"), {\"Integer8\", \"UnsignedInteger8\"})", //
          "{9,201}");
      check("ReadList(File(\"" + linesName + "\"), \"String\")", //
          "{first row,second row}");

      evaluator.getEvalEngine().setFileSandboxRoot(session);
      // a relative name is resolved in the session directory
      check("ReadList(\"rl-lines.txt\")===$Failed", //
          "False");
      // an existing file outside of the session directory is refused like a missing one
      check("ReadList(\"" + outsideName + "\")", //
          "$Failed");
      check("ReadList(\"rl-missing.txt\")", //
          "$Failed");
    } finally {
      evaluator.getEvalEngine().setFileSandboxRoot(null);
      Config.FILESYSTEM_ENABLED = fileSystemEnabled;
    }
  }
}
