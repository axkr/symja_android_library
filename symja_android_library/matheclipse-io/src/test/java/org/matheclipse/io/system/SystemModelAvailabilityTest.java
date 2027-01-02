package org.matheclipse.io.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;

/**
 * The functions of <code>matheclipse-model</code> are registered through
 * {@link org.matheclipse.io.IOInit#init()}, and <code>Import</code> and <code>Export</code> read
 * and write <code>.mo</code> files with them.
 */
@Isolated("sets Config.FILESYSTEM_ENABLED")
public class SystemModelAvailabilityTest extends AbstractTestCase {

  @TempDir
  Path directory;

  private boolean isFileSystemEnabled;

  @BeforeEach
  public void enableFileSystem() {
    isFileSystemEnabled = Config.FILESYSTEM_ENABLED;
    Config.FILESYSTEM_ENABLED = true;
  }

  @AfterEach
  public void restoreFileSystem() {
    Config.FILESYSTEM_ENABLED = isFileSystemEnabled;
  }

  private String quoted(String fileName) {
    return '"' + directory.resolve(fileName).toString().replace("\\", "\\\\") + '"';
  }

  @Test
  public void testCreateSystemModelIsRegistered() {
    check("CreateSystemModel(\"Decay\", {x'(t)==-x(t), x(0)==1}, t)", //
        "SystemModel(Decay)");
    check("SystemModel(\"Decay\")[\"InitialEquations\"]", //
        "{x(0)==1}");
  }

  @Test
  public void testExportAndImport() throws Exception {
    // a model without a name is named like its file
    check("m = CreateSystemModel({x'(t)==-x(t), x(0)==1}, t); Export(" + quoted("Decay.mo")
        + ", m) === " + quoted("Decay.mo"), //
        "True");
    assertEquals("""
        model Decay
          Real x(start = 1, fixed = true);
        equation
          der(x) = -x;
        end Decay;
        """, Files.readString(directory.resolve("Decay.mo")));
    check("Import(" + quoted("Decay.mo") + ")", //
        "SystemModel(Decay)");
    check("Import(" + quoted("Decay.mo") + ", \"MO\")[\"SystemEquations\"]", //
        "{x'(t)==-x(t)}");
  }

  @Test
  public void testFailedExportAndImport() throws Exception {
    check("Export(" + quoted("Sum.mo") + ", x+y)", //
        "$Failed");
    assertFalse(Files.exists(directory.resolve("Sum.mo")));
    Files.writeString(directory.resolve("Text.mo"), "no model");
    check("Import(" + quoted("Text.mo") + ")", //
        "$Failed");
  }

  @Test
  public void testExportOfSourceCode() throws Exception {
    check("Export(" + quoted("Source.mo") + ", \"model S Real y; equation y = time; end S;\") === "
        + quoted("Source.mo"), //
        "True");
    assertEquals("model S Real y; equation y = time; end S;",
        Files.readString(directory.resolve("Source.mo")));
    check("Import(" + quoted("Source.mo") + ")", //
        "SystemModel(S)");
  }

  /** The file <code>package.mo</code> stands for its folder. */
  @Test
  public void testImportOfAFolder() throws Exception {
    Files.createDirectories(directory.resolve("Lib/Parts"));
    Files.createDirectories(directory.resolve("Lib/Resources"));
    Files.writeString(directory.resolve("Lib/package.mo"),
        "within ; package Lib constant Real k = 2; end Lib;");
    Files.writeString(directory.resolve("Lib/Use.mo"),
        "within Lib; model Use Lib.Parts.Decay d(rate = Lib.k); end Use;");
    Files.writeString(directory.resolve("Lib/Parts/package.mo"),
        "within Lib; package Parts end Parts;");
    Files.writeString(directory.resolve("Lib/Parts/Decay.mo"),
        "within Lib.Parts; model Decay parameter Real rate = 1; Real x(start = 1, fixed = true); "
            + "equation der(x) = -rate*x; end Decay;");
    // no part of the package
    Files.writeString(directory.resolve("Lib/Resources/Text.mo"), "no model");
    check("Import(" + quoted("Lib/package.mo") + ")", //
        "SystemModel(Lib)");
    check("SystemModels(\"Lib.*\")", //
        "{SystemModel(Lib.Parts),SystemModel(Lib.Parts.Decay),SystemModel(Lib.Use)}");
    check("Abs(SystemModelSimulate(\"Lib.Use\", 1)[\"d.x\", 1]-Exp(-2.0)) < 10^(-6)", //
        "True");
  }

  /** Nothing is loaded if a file of the package can't be read. */
  @Test
  public void testImportOfAFolderWithAnUnreadableFile() throws Exception {
    Files.createDirectories(directory.resolve("Torn"));
    Files.writeString(directory.resolve("Torn/package.mo"), "package Torn end Torn;");
    Files.writeString(directory.resolve("Torn/A.mo"), "within Torn; model A");
    check("Head(Import(" + quoted("Torn/package.mo") + "))===SystemModel", //
        "False");
    check("SystemModels(\"Torn*\")", //
        "{}");
  }

  private void write(String fileName, String text) throws Exception {
    Path file = directory.resolve(fileName);
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
  }

  private void writeTools() throws Exception {
    write("Tools/package.mo",
        "within ;\npackage Tools \"many files\" // comment\n  constant Real k = 2;\nprotected\n"
            + "  constant Real q = 3;\nend Tools;\n");
    write("Tools/Use.mo", "within Tools;\nmodel Use\n  Parts.Decay d(rate = k);\nend Use; // end");
    write("Tools/Parts/package.mo", "within Tools;\npackage Parts\nend Parts;\n");
    write("Tools/Parts/Decay.mo",
        "within Tools.Parts;\nmodel Decay\n  parameter Real rate = 1;\n"
            + "  Real x(start = 1, fixed = true);\nequation\n  der(x) = -rate*x;\nend Decay;\n");
    check("Import(" + quoted("Tools/package.mo") + ")", //
        "SystemModel(Tools)");
  }

  /** A package which was read from a folder is exported with the classes in all of its files. */
  @Test
  public void testExportOfAFolder() throws Exception {
    writeTools();
    evalString("modelica = ExportString(SystemModel(\"Tools\"), \"MO\")");
    check("modelica", """
        within ;
        package Tools "many files"
          package Parts
          model Decay
          parameter Real rate = 1;
          Real x(start = 1, fixed = true);
        equation
          der(x) = -rate*x;
        end Decay;

        end Parts;
          model Use
          Parts.Decay d(rate = k);
        end Use; // end
         // comment
          constant Real k = 2;
        protected
          constant Real q = 3;
        end Tools;
        """);
    check("DeleteObject(SystemModel(\"Tools\"))", //
        "True");
    check("SystemModels(\"Tools*\")", //
        "{}");
    check("ImportString(modelica, \"MO\")", //
        "SystemModel(Tools)");
    check("SystemModels(\"Tools*\")", //
        "{SystemModel(Tools),SystemModel(Tools.Parts),SystemModel(Tools.Parts.Decay),SystemModel(Tools.Use)}");
    check("Abs(SystemModelSimulate(\"Tools.Use\", 1)[\"d.x\", 1]-Exp(-2.0)) < 10^(-6)", //
        "True");
  }

  /** The classes in the other files are renamed, copied, changed and deleted with their package. */
  @Test
  public void testRenamedFolder() throws Exception {
    writeTools();
    check("SystemModel(SystemModel(\"Tools\"), <|\"ModelName\"->\"Other\"|>)", //
        "SystemModel(Other)");
    check("SystemModels(\"Other.*\")", //
        "{SystemModel(Other.Parts),SystemModel(Other.Parts.Decay),SystemModel(Other.Use)}");
    check("SetSystemModel(\"Tools\", {\"ModelName\"->\"Kit\"})", //
        "SystemModel(Kit)");
    check("SystemModels({\"Tools*\", \"Kit*\"})", //
        "{SystemModel(Kit),SystemModel(Kit.Parts),SystemModel(Kit.Parts.Decay),SystemModel(Kit.Use)}");
    check("SetSystemModel(\"Kit.Parts.Decay\", {\"ModelName\"->\"Kit.Parts.Fall\"})", //
        "SystemModel(Kit.Parts.Fall)");
    check("StringCount(ExportString(SystemModel(\"Kit\"), \"MO\"), {\"Decay\", \"Fall\"})", //
        "3");
    check("Abs(SystemModelSimulate(\"Kit.Use\", 1)[\"d.x\", 1]-Exp(-2.0)) < 10^(-6)", //
        "True");
    check("DeleteObject(SystemModel(\"Kit.Parts.Fall\"))", //
        "True");
    check("StringFreeQ(ExportString(SystemModel(\"Kit\"), \"MO\"), \"Fall\\n\")", //
        "True");
    check("DeleteObject(SystemModel(\"Kit\"))", //
        "True");
    check("SystemModels({\"Tools*\", \"Kit*\"})", //
        "{}");
  }

  /** No part of a library is loaded if a session can't hold all of its classes. */
  @Test
  public void testTooLargeFolder() throws Exception {
    write("Giant/package.mo", "package Giant end Giant;");
    for (int i = 0; i < 3; i++) {
      StringBuilder text = new StringBuilder("within Giant; package P" + i);
      for (int j = 0; j < 4000; j++) {
        text.append(" model M").append(j).append(" end M").append(j).append(';');
      }
      write("Giant/P" + i + ".mo", text.append(" end P").append(i).append(';').toString());
    }
    check("Import(" + quoted("Giant/package.mo") + ")", //
        "$Failed");
    check("SystemModels(\"Giant*\")", //
        "{}");
  }

  private void checkFailed(String fileName, String message) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    EvalEngine engine = EvalEngine.get();
    PrintStream old = engine.getErrorPrintStream();
    engine.setErrorPrintStream(new PrintStream(out, true));
    try {
      assertEquals(S.$Failed, engine.evaluate(
          F.unaryAST1(S.Import, F.stringx(directory.resolve(fileName).toString()))));
    } finally {
      engine.setErrorPrintStream(old);
    }
    assertTrue(out.toString().contains(message), out.toString());
  }

  /** The message names the file which can't be read. */
  @Test
  public void testUnreadableFilesOfAFolder() throws Exception {
    write("Bad/package.mo", "nonsense");
    checkFailed("Bad/package.mo", "package.mo: can't read this Modelica code");
    write("Latin/package.mo", "package Latin end Latin;");
    Files.write(directory.resolve("Latin/B.mo"), "within Latin; model B \"\u00fc\" end B;"
        .getBytes(StandardCharsets.ISO_8859_1));
    checkFailed("Latin/package.mo", "B.mo: the text isn't encoded in UTF-8");
    // the message for a single file
    Files.copy(directory.resolve("Latin/B.mo"), directory.resolve("Alone.mo"));
    checkFailed("Alone.mo", "Alone.mo: the text isn't encoded in UTF-8");
    check("SystemModels(\"Latin*\")", //
        "{}");
  }
}
