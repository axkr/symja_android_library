package org.matheclipse.image.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.image.ImageInit;

/** Pictures as byte arrays and strings, the way a notebook sends them between its processes. */
public class ImageBytesTest {

  private static final String DOTS = "Image({{0,1,0},{1,0,1}})";

  @BeforeEach
  public void setUp() throws Exception {
    F.initSymja();
    ImageInit.init();
    F.await();
  }

  private static String eval(String input) {
    return EvalEngine.get().evaluate(input).toString();
  }

  @Test
  public void testByteArray() {
    assertEquals("{137,80,78,71}",
        eval("Take(Normal(ExportByteArray(" + DOTS + ", \"PNG\")), 4)"));
    assertEquals("{{0.0,1.0,0.0},{1.0,0.0,1.0}}",
        eval("ImageData(ImportByteArray(ExportByteArray(" + DOTS + ", \"PNG\"), \"PNG\"))"));
    assertEquals("{3,2}",
        eval("ImageDimensions(ImportByteArray(ExportByteArray(" + DOTS + ", \"GIF\"), \"GIF\"))"));
  }

  @Test
  public void testDamagedPicture() {
    assertEquals("$Failed", eval("ImportByteArray(ByteArray({106,117,110,107}), \"PNG\")"));
    assertEquals("$Failed",
        eval("ImportByteArray(Take(ExportByteArray(" + DOTS + ", \"PNG\"), 20), \"PNG\")"));
    assertEquals("$Failed", eval("ImportString(\"junk\", \"PNG\")"));
  }

  @Test
  public void testString() {
    assertEquals("{137,80,78,71}",
        eval("ToCharacterCode(StringTake(ExportString(" + DOTS + ", \"PNG\"), 4))"));
    assertEquals("{3,2}",
        eval("ImageDimensions(ImportString(ExportString(" + DOTS + ", \"PNG\"), \"PNG\"))"));
  }

  @Test
  public void testBase64() {
    for (String format : new String[] {"PNG", "GIF", "JPEG"}) {
      assertEquals("{3,2}", eval("ImageDimensions(ImportString(BaseEncode(ExportByteArray(" + DOTS
          + ", \"" + format + "\")), \"Base64\"))"), format);
    }
    // everything else is text
    assertEquals("GIFT", eval("ImportString(\"R0lGVA==\", \"Base64\")"));
  }

  @Test
  public void testExpressionWithoutPicture() {
    assertEquals("ExportByteArray(f(1),PNG)", eval("ExportByteArray(f(1), \"PNG\")"));
  }
}
