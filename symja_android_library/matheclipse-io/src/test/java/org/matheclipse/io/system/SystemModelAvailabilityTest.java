package org.matheclipse.io.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.matheclipse.core.basic.Config;

/**
 * The functions of <code>matheclipse-model</code> are registered through
 * {@link org.matheclipse.io.IOInit#init()}, and <code>Import</code> and <code>Export</code> read
 * and write <code>.mo</code> files with them.
 */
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
}
