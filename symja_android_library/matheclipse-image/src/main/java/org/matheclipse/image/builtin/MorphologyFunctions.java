package org.matheclipse.image.builtin;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.image.algo.Raster;
import org.matheclipse.image.expression.data.ImageExpr;

/**
 * Morphological operations on the shape of components: <code>MorphologicalPerimeter</code>,
 * <code>Pruning</code>, which also take a matrix of numbers, and <code>FillingTransform</code>.
 */
public class MorphologyFunctions {

  private static class Initializer {

    private static void init() {
      S.MorphologicalPerimeter.setEvaluator(new MorphologicalPerimeter());
      S.Pruning.setEvaluator(new Pruning());
      S.FillingTransform.setEvaluator(new FillingTransform());
    }
  }

  private static final int[] DX8 = {1, 1, 0, -1, -1, -1, 0, 1};
  private static final int[] DY8 = {0, -1, -1, -1, 0, 1, 1, 1};

  /**
   * The samples of an image or a matrix as <code>[channel][row][column]</code>, or
   * <code>null</code>.
   */
  private static double[][][] channels(IExpr arg, EvalEngine engine) {
    return arg instanceof ImageExpr ? ImageFilterFunctions.channels((ImageExpr) arg, engine)
        : ImageFilterFunctions.channels(arg);
  }

  /**
   * The pixels with a sample greater than <code>threshold</code> in any colour channel.
   *
   * @return <code>null</code> if <code>arg</code> is neither an image nor a matrix of numbers
   */
  private static boolean[][] foreground(IExpr arg, double threshold, EvalEngine engine) {
    double[][][] channels = channels(arg, engine);
    if (channels == null) {
      return null;
    }
    int colorChannels = arg instanceof ImageExpr && ((ImageExpr) arg).raster() != null
        ? ((ImageExpr) arg).raster().colorChannels()
        : channels.length;
    int height = channels[0].length;
    int width = channels[0][0].length;
    boolean[][] result = new boolean[height][width];
    for (int c = 0; c < colorChannels; c++) {
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          result[y][x] |= channels[c][y][x] > threshold;
        }
      }
    }
    return result;
  }

  /**
   * A binary image of the pixels, of the type <code>"Bit"</code>, if <code>arg</code> is an image;
   * otherwise a matrix of <code>0</code> and <code>1</code>.
   */
  private static IExpr binaryResult(IExpr arg, boolean[][] pixels) {
    int height = pixels.length;
    int width = pixels[0].length;
    if (arg instanceof ImageExpr) {
      ImageExpr image = (ImageExpr) arg;
      Raster raster = new Raster(width, height, 1);
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          raster.set(x, y, 0, pixels[y][x] ? 1.0 : 0.0);
        }
      }
      ImageExpr result = ImageExpr.fromRaster(raster,
          image.getOptions().withColorSpace(S.Automatic), org.matheclipse.image.algo.Pixels.BIT);
      return result == null ? F.NIL : result;
    }
    return F.matrix((i, j) -> pixels[i][j] ? F.C1 : F.C0, height, width);
  }

  /**
   * <code>MorphologicalPerimeter(image)</code>, <code>MorphologicalPerimeter(image, t)</code> - the
   * pixels of the components which border on the background: a pixel greater than <code>t</code>
   * (<code>0</code> by default) with a pixel not greater than <code>t</code>, or the outside of the
   * image, among its 8 neighbours.
   */
  private static class MorphologicalPerimeter extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      double threshold = 0.0;
      if (ast.argSize() == 2) {
        threshold = ast.arg2().evalfNaN();
        if (Double.isNaN(threshold)) {
          return F.NIL;
        }
      }
      boolean[][] foreground = foreground(ast.arg1(), threshold, engine);
      if (foreground == null) {
        return F.NIL;
      }
      int height = foreground.length;
      int width = foreground[0].length;
      boolean[][] perimeter = new boolean[height][width];
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          if (foreground[y][x]) {
            perimeter[y][x] = setNeighbours(foreground, y, x) < 8;
          }
        }
      }
      return binaryResult(ast.arg1(), perimeter);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static boolean isSet(boolean[][] pixels, int y, int x) {
    return y >= 0 && y < pixels.length && x >= 0 && x < pixels[0].length && pixels[y][x];
  }

  /** The number of the 8 neighbours of a pixel which are set. */
  private static int setNeighbours(boolean[][] pixels, int y, int x) {
    int count = 0;
    for (int d = 0; d < 8; d++) {
      if (isSet(pixels, y + DY8[d], x + DX8[d])) {
        count++;
      }
    }
    return count;
  }

  /**
   * The number of lines which leave a pixel: the runs of set pixels among its 8 neighbours, taken
   * round the pixel. An end pixel has one, a pixel inside a line two, a junction three or more.
   */
  private static int neighbours(boolean[][] pixels, int y, int x) {
    int runs = 0;
    for (int d = 0; d < 8; d++) {
      int previous = (d + 7) % 8;
      if (isSet(pixels, y + DY8[d], x + DX8[d])
          && !isSet(pixels, y + DY8[previous], x + DX8[previous])) {
        runs++;
      }
    }
    return runs;
  }

  /**
   * <code>Pruning(image)</code>, <code>Pruning(image, n)</code> - the lines of a binary image with
   * their end pixels removed <code>n</code> times (until nothing changes by default): in every round
   * all end pixels go at once. An end pixel has a single run of set pixels among its 8 neighbours; a
   * line of two pixels and a single pixel stay. The foreground of an image are the pixels from
   * <code>0.5</code> on; the image keeps its type. A matrix of <code>0</code> and <code>1</code>
   * gives a matrix.
   */
  private static class Pruning extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      int n = Integer.MAX_VALUE;
      if (ast.argSize() == 2) {
        if (ast.arg2().isInfinity()) {
          n = Integer.MAX_VALUE;
        } else {
          n = ast.arg2().toIntDefault();
          if (n < 0) {
            return F.NIL;
          }
        }
      }
      boolean image = ast.arg1() instanceof ImageExpr;
      boolean[][] pixels = foreground(ast.arg1(), image ? 0.5 : 0.0, engine);
      if (pixels == null) {
        return F.NIL;
      }
      int height = pixels.length;
      int width = pixels[0].length;
      for (int round = 0; round < n; round++) {
        engine.checkTimeLimit();
        List<int[]> ends = new ArrayList<int[]>();
        for (int y = 0; y < height; y++) {
          for (int x = 0; x < width; x++) {
            if (pixels[y][x] && isEnd(pixels, y, x)) {
              ends.add(new int[] {y, x});
            }
          }
        }
        if (ends.isEmpty()) {
          break;
        }
        for (int[] p : ends) {
          pixels[p[0]][p[1]] = false;
        }
      }
      if (!image) {
        return binaryResult(ast.arg1(), pixels);
      }
      ImageExpr source = (ImageExpr) ast.arg1();
      Raster raster = source.raster();
      Raster result = raster.copy();
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          for (int c = 0; c < raster.colorChannels(); c++) {
            result.set(x, y, c, pixels[y][x] ? 1.0 : 0.0);
          }
        }
      }
      ImageExpr pruned = ImageExpr.fromRaster(result, source.getOptions(), source.sampleType());
      return pruned == null ? F.NIL : pruned;
    }

    /**
     * Whether the set pixel <code>(y, x)</code> ends a line which goes on: one run of neighbours,
     * and not one of the two pixels of a line of two.
     */
    private static boolean isEnd(boolean[][] pixels, int y, int x) {
      if (neighbours(pixels, y, x) != 1) {
        return false;
      }
      if (setNeighbours(pixels, y, x) == 1) {
        for (int d = 0; d < 8; d++) {
          if (isSet(pixels, y + DY8[d], x + DX8[d])
              && setNeighbours(pixels, y + DY8[d], x + DX8[d]) == 1) {
            return false;
          }
        }
      }
      return true;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>FillingTransform(image)</code> - every channel with its holes filled: a pixel gets the
   * lowest level from which a path of pixels at most that high leads to the border of the image,
   * if that is above its own value. In a binary image this fills the background regions which do
   * not touch the border. Paths go left, right, up and down, and also diagonally with
   * <code>CornerNeighbors -> True</code>. The image keeps its type.
   */
  private static class FillingTransform extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      boolean cornerNeighbors = false;
      for (int i = 2; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        if (!arg.isRuleAST() || arg.first() != S.CornerNeighbors) {
          return F.NIL;
        }
        cornerNeighbors = arg.second().isTrue();
      }
      IExpr arg1 = ast.arg1();
      if (!(arg1 instanceof ImageExpr)) {
        return Errors.printMessage(S.FillingTransform, "imginv", F.list(arg1), engine);
      }
      double[][][] channels = channels(arg1, engine);
      if (channels == null) {
        return F.NIL;
      }
      int colorChannels = ((ImageExpr) arg1).raster().colorChannels();
      for (int c = 0; c < colorChannels; c++) {
        channels[c] = fill(channels[c], cornerNeighbors, engine);
      }
      ImageExpr image = (ImageExpr) arg1;
      return ImageFilterFunctions.toImage(channels, image.getOptions(), image.sampleType());
    }

    /** The channel with its holes filled, by flooding from the border in order of the levels. */
    private static double[][] fill(double[][] channel, boolean corners, EvalEngine engine) {
      int height = channel.length;
      int width = channel[0].length;
      double[][] result = new double[height][width];
      boolean[][] done = new boolean[height][width];
      PriorityQueue<double[]> queue =
          new PriorityQueue<double[]>((a, b) -> Double.compare(a[0], b[0]));
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          if (y == 0 || x == 0 || y == height - 1 || x == width - 1) {
            done[y][x] = true;
            result[y][x] = channel[y][x];
            queue.add(new double[] {channel[y][x], y, x});
          }
        }
      }
      int steps = corners ? 8 : 4;
      int[] dy = corners ? DY8 : new int[] {0, -1, 0, 1};
      int[] dx = corners ? DX8 : new int[] {1, 0, -1, 0};
      long count = 0;
      while (!queue.isEmpty()) {
        if ((++count & 0xFFF) == 0) {
          engine.checkTimeLimit();
        }
        double[] p = queue.poll();
        int y = (int) p[1];
        int x = (int) p[2];
        for (int d = 0; d < steps; d++) {
          int yy = y + dy[d];
          int xx = x + dx[d];
          if (yy >= 0 && yy < height && xx >= 0 && xx < width && !done[yy][xx]) {
            done[yy][xx] = true;
            result[yy][xx] = Math.max(channel[yy][xx], p[0]);
            queue.add(new double[] {result[yy][xx], yy, xx});
          }
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private MorphologyFunctions() {}
}
