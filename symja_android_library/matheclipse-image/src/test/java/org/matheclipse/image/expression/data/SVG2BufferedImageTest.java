package org.matheclipse.image.expression.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.graphics.SVGGraphics;
import org.matheclipse.core.interfaces.IAST;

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

  /** The pixels at the edge of a grid of cells have the colour of the cells there. */
  @Test
  void edgeOfARasterHasItsOwnColour() {
    EvalEngine engine = new EvalEngine(true);
    EvalEngine.set(engine);
    engine.init();
    IAST plot = (IAST) new ExprEvaluator(engine, false, (short) 100)
        .eval("DensityPlot(x+5*y,{x,-3,3},{y,-2,2},Frame->False)");
    // in most sizes the edges of the grid run through pixels
    for (int size = 300; size < 312; size++) {
      BufferedImage picture =
          SVG2BufferedImage.createBufferedImage(new SVGGraphics(size, size).toSVG(plot, true));
      int width = picture.getWidth();
      int height = picture.getHeight();
      for (int i = height / 4; i < 3 * height / 4; i++) {
        sameColourAtTheEdge(picture, i, 0, 0, 1);
        sameColourAtTheEdge(picture, i, height - 1, 0, -1);
        sameColourAtTheEdge(picture, 0, i, 1, 0);
        sameColourAtTheEdge(picture, width - 1, i, -1, 0);
      }
    }
  }

  /** Compare the first painted pixel on the way into the picture with one which is further in. */
  private static void sameColourAtTheEdge(BufferedImage picture, int x, int y, int dx, int dy) {
    while (picture.getRGB(x, y) >>> 24 < 64) {
      x += dx;
      y += dy;
    }
    int edge = picture.getRGB(x, y);
    int inside = picture.getRGB(x + 2 * dx, y + 2 * dy);
    for (int shift = 0; shift <= 16; shift += 8) {
      assertEquals(inside >> shift & 0xFF, edge >> shift & 0xFF, 12, "at " + x + "," + y);
    }
  }
}
