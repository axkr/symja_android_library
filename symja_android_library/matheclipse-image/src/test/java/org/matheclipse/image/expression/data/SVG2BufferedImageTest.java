package org.matheclipse.image.expression.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

/** The picture which is made from an SVG drawing. */
class SVG2BufferedImageTest {

  private static BufferedImage draw(String shapes) {
    return SVG2BufferedImage.createBufferedImage(
        "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"40\" height=\"30\">" + shapes
            + "</svg>");
  }

  private static String triangle(String points, String opacity) {
    return "<polygon points=\"" + points + "\" fill=\"#a00000\" fill-opacity=\"" + opacity
        + "\" stroke=\"none\" shape-rendering=\"crispEdges\"/>";
  }

  /** Two facets which share a slanted edge leave no line of background between them. */
  @Test
  void facetsHaveNoSeam() {
    for (String opacity : new String[] {"1", "0.5"}) {
      BufferedImage picture =
          draw(triangle("2.3,2.1 37.6,3.4 5.2,27.7", opacity) //
              + triangle("37.6,3.4 36.1,26.9 5.2,27.7", opacity));
      assertEquals(40, picture.getWidth());
      assertEquals(30, picture.getHeight());
      int inside = picture.getRGB(12, 10);
      assertTrue(inside >>> 24 > 0);
      for (int y = 5; y < 26; y++) {
        for (int x = 7; x < 34; x++) {
          assertEquals(inside, picture.getRGB(x, y), "opacity " + opacity + " at " + x + "," + y);
        }
      }
    }
  }

  /** The outline of the facets is still smooth, in the colour of the facets. */
  @Test
  void outlineIsSmooth() {
    BufferedImage picture = draw(triangle("2.3,2.1 37.6,3.4 5.2,27.7", "1"));
    int smooth = 0;
    for (int y = 0; y < picture.getHeight(); y++) {
      for (int x = 0; x < picture.getWidth(); x++) {
        int argb = picture.getRGB(x, y);
        int alpha = argb >>> 24;
        if (alpha > 0) {
          assertEquals(0xA00000, argb & 0xFFFFFF);
        }
        if (alpha > 0 && alpha < 255) {
          smooth++;
        }
      }
    }
    assertTrue(smooth > 30, "smoothed pixels: " + smooth);
    assertEquals(0, picture.getRGB(39, 29));
  }
}
