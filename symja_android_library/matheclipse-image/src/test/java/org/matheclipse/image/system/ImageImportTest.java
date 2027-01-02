package org.matheclipse.image.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.image.ImageInit;

/** Reading binary files with the <code>Import</code> of <code>matheclipse-core</code>. */
@Isolated("sets Config.FILESYSTEM_ENABLED")
public class ImageImportTest {

  @TempDir
  Path directory;

  @BeforeEach
  public void setUp() throws Exception {
    Config.FILESYSTEM_ENABLED = true;
    F.initSymja();
    ImageInit.init();
    F.await();
  }

  private static String eval(String input) {
    return EvalEngine.get().evaluate(input).toString();
  }

  private String name(String file) {
    return "\"" + directory.resolve(file).toString().replace("\\", "/") + "\"";
  }

  @Test
  public void testImportPicture() {
    String file = name("dots.png");
    eval("Export(" + file + ", Image({{0,1,0},{1,0,1}}))");
    assertEquals("{3,2}", eval("ImageDimensions(Import(" + file + "))"));
    assertEquals("{3,2}", eval("ImageDimensions(Import(" + file + ", \"PNG\"))"));
  }

  @Test
  public void testFileIsNoPicture() throws IOException {
    Files.writeString(directory.resolve("broken.png"), "no picture");
    assertEquals("$Failed", eval("Import(" + name("broken.png") + ")"));
  }

  @Test
  public void testImportWXF() {
    String file = name("data.wxf");
    eval("Export(" + file + ", {1,300,0.5,\"ü\"}, \"WXF\")");
    assertEquals("{1,300,0.5,ü}", eval("Import(" + file + ")"));
  }
}
