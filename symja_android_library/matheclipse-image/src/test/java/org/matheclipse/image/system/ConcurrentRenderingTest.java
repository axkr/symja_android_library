package org.matheclipse.image.system;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.awt.image.BufferedImage;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.matheclipse.image.expression.data.SVG2BufferedImage;

/** Several threads render pictures at the same time. */
public class ConcurrentRenderingTest {

  private static int[] pixels(int i) {
    String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"60\" height=\"40\">"
        + "<rect x=\"" + i + "\" y=\"5\" width=\"20\" height=\"20\" fill=\"#3060a0\"/>"
        + "<text x=\"5\" y=\"35\" font-size=\"12\">n" + i + "</text></svg>";
    BufferedImage image = SVG2BufferedImage.createBufferedImage(svg);
    return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
  }

  @Test
  public void testSamePicturesAsOneAfterTheOther() {
    int[][] expected = IntStream.range(0, 32).mapToObj(i -> pixels(i)).toArray(int[][]::new);
    int[][] concurrent =
        IntStream.range(0, 32).parallel().mapToObj(i -> pixels(i)).toArray(int[][]::new);
    assertArrayEquals(expected, concurrent);
  }
}
