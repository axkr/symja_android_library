package org.matheclipse.image.expression.data;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.parser.DocumentLimits;
import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.view.FloatSize;

public class SVG2BufferedImage {

  /**
   * Marks the shapes of a drawing which touch each other, such as the facets of a surface. The SVG
   * library doesn't read the attribute.
   */
  private static final String TOUCHING_SHAPES = "shape-rendering=\"crispEdges\"";

  /** The samples per pixel in each direction for a drawing with touching shapes. */
  private static final int SAMPLES = 4;

  /** The most samples a picture is drawn with, which bounds the memory it takes. */
  private static final long MAX_SAMPLES = 64_000_000L;

  /** The SVG library keeps the fonts of all drawings in one map without synchronization. */
  private static final Object RENDER_LOCK = new Object();

  /**
   * Converts an SVG string into a BufferedImage.
   *
   * <p>
   * Smoothing the edges of two shapes which share an edge one after the other lets the background
   * shine through along it. A drawing with such shapes is therefore drawn without smoothing in a
   * finer resolution, where the two share the samples between them exactly, and each pixel gets the
   * mean of its samples.
   *
   * @param svgContent The raw SVG XML string.
   * @return A BufferedImage containing the rendered SVG, or null if parsing fails.
   */
  public static BufferedImage createBufferedImage(String svgContent) {
    SVGLoader loader = new SVGLoader();

    DocumentLimits limits = new DocumentLimits(//
        DocumentLimits.DEFAULT_MAX_NESTING_DEPTH, //
        DocumentLimits.DEFAULT_MAX_USE_NESTING_DEPTH, //
        100000);

    LoaderContext context = LoaderContext.builder().documentLimits(limits).build();

    // Load the document using the context
    SVGDocument doc =
        loader.load(new ByteArrayInputStream(svgContent.getBytes(StandardCharsets.UTF_8)), //
            null, context);

    if (doc == null) {
      return null;
    }

    // Get the intrinsic size
    FloatSize size = doc.size();
    int width = (int) Math.ceil(size.width);
    int height = (int) Math.ceil(size.height);

    // Fallback for missing dimensions
    if (width <= 0)
      width = 500;
    if (height <= 0)
      height = 500;

    int samples = svgContent.contains(TOUCHING_SHAPES) ? SAMPLES : 1;
    while (samples > 1 && (long) width * height * samples * samples > MAX_SAMPLES) {
      samples--;
    }
    BufferedImage image =
        new BufferedImage(width * samples, height * samples, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g2d = image.createGraphics();

    try {
      g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
          samples > 1 ? RenderingHints.VALUE_ANTIALIAS_OFF : RenderingHints.VALUE_ANTIALIAS_ON);
      g2d.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      g2d.scale(samples, samples);

      synchronized (RENDER_LOCK) {
        doc.render(null, g2d);
      }
    } finally {
      g2d.dispose();
    }

    return samples > 1 ? mean(image, samples) : image;
  }

  /** The picture whose pixels are the means of the squares of <code>n * n</code> samples. */
  private static BufferedImage mean(BufferedImage samples, int n) {
    int width = samples.getWidth() / n;
    int height = samples.getHeight() / n;
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    int[] rows = new int[width * n * n];
    int[] line = new int[width];
    for (int y = 0; y < height; y++) {
      samples.getRGB(0, y * n, width * n, n, rows, 0, width * n);
      for (int x = 0; x < width; x++) {
        int alpha = 0;
        int red = 0;
        int green = 0;
        int blue = 0;
        for (int row = 0; row < n; row++) {
          for (int k = 0; k < n; k++) {
            int argb = rows[(row * width + x) * n + k];
            // a transparent sample has no colour to add
            int a = argb >>> 24;
            alpha += a;
            red += a * (argb >> 16 & 0xFF);
            green += a * (argb >> 8 & 0xFF);
            blue += a * (argb & 0xFF);
          }
        }
        line[x] = alpha == 0 ? 0
            : rounded(alpha, n * n) << 24 | rounded(red, alpha) << 16 | rounded(green, alpha) << 8
                | rounded(blue, alpha);
      }
      image.setRGB(0, y, width, 1, line, 0, width);
    }
    return image;
  }

  private static int rounded(int sum, int count) {
    return (sum + count / 2) / count;
  }
}
