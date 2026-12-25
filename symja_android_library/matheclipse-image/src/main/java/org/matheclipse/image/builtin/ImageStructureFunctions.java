package org.matheclipse.image.builtin;

import java.awt.image.BufferedImage;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.image.algo.Boof;
import org.matheclipse.image.algo.Kernels;
import org.matheclipse.image.algo.Masks;
import org.matheclipse.image.algo.Pixels;
import org.matheclipse.image.algo.Raster;
import org.matheclipse.image.expression.data.ImageExpr;

/**
 * Rewriting an image through a Symja function, and cutting it up: <code>ImageApply</code>,
 * <code>ImageFilter</code>, <code>ImageScan</code>, <code>ImagePartition</code> and
 * <code>ImageAssemble</code>.
 *
 * <p>
 * The function is handed samples on the <code>0.0 ... 1.0</code> scale - one number for a greyscale
 * image, a list of channel values for a colour one - and is expected to return the same shape. As
 * with the arithmetic functions the alpha channel is carried through rather than passed in.
 */
public class ImageStructureFunctions {

  private static class Initializer {

    private static void init() {
      S.ImageApply.setEvaluator(new ImageApply());
      S.ImageAssemble.setEvaluator(new ImageAssemble());
      S.ImageFilter.setEvaluator(new ImageFilter());
      S.ImagePartition.setEvaluator(new ImagePartition());
      S.ImageScan.setEvaluator(new ImageScan());
    }
  }

  /**
   * <code>ImageApply(f, image)</code> - replace every sample by <code>f</code> of it.
   *
   * <p>
   * <code>Masking -&gt; mask</code> applies <code>f</code> only where the mask is positive and passes
   * every other pixel through unchanged: an image or a matrix of the same size, or a smaller one
   * centred on the image, or a <code>Graphics</code> drawn at the image's size, whose drawn pixels
   * are the ones included. <code>All</code> and <code>None</code> apply <code>f</code> everywhere.
   * <code>Interleaving -&gt; False</code> hands <code>f</code> every channel value of a colour image
   * on its own instead of the list of channel values of a pixel.
   */
  private static class ImageApply extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr rasterized = ImagePropertyFunctions.withRasterizedGraphics(ast, 2, engine);
      if (rasterized.isPresent()) {
        return rasterized;
      }
      if (!(ast.arg2() instanceof ImageExpr)) {
        return F.NIL;
      }
      ImageExpr source = (ImageExpr) ast.arg2();
      Raster image = source.raster();
      if (image == null) {
        return F.NIL;
      }
      IExpr maskSpec = S.All;
      boolean interleaving = true;
      for (int i = 3; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        if (option.isRuleAST() && option.first() == S.Masking) {
          maskSpec = option.second();
          continue;
        }
        if (option.isRuleAST() && option.first() == S.Interleaving && option.second().isTrue()) {
          continue;
        }
        if (option.isRuleAST() && option.first() == S.Interleaving && option.second().isFalse()) {
          interleaving = false;
          continue;
        }
        // Unknown option `1` in `2`.
        return Errors.printMessage(S.ImageApply, "optx", F.list(option, ast), engine);
      }
      IExpr function = ast.arg1();
      int channels = image.channels;
      int colorChannels = colorChannels(source, image);
      int width = image.width;
      int height = image.height;
      boolean[][] mask = Masks.of(maskSpec, width, height);
      if (mask == Masks.UNREADABLE) {
        return F.NIL;
      }
      if (!interleaving && colorChannels > 1) {
        return applyToEachChannel(function, source, image, colorChannels, mask, engine);
      }

      // the number of channels of the result is the length of what f returns, as in the
      // reference implementation: a color for every gray sample widens the image to RGB, Max of
      // every color narrows it to gray. It is read from the first sample f is applied to.
      int outColorChannels = -1;
      double[][] result = new double[width * height][];
      boolean[] masked = new boolean[width * height];
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          double[] values = pixel(image, x, y);
          if (mask != null && !mask[y][x]) {
            result[y * width + x] = values;
            masked[y * width + x] = true;
            continue;
          }
          // quietly, see PixelCalls
          final IAST call = F.unaryAST1(function, samplesOf(values, colorChannels));
          IExpr applied = PixelCalls.evaluate(call, engine);
          if (outColorChannels < 0) {
            outColorChannels = applied.isList() ? applied.argSize() : 1;
            if (outColorChannels != 1 && outColorChannels != 3 && outColorChannels != 4) {
              return PixelCalls.failed(call, engine);
            }
          }
          double[] replaced = valuesOf(applied, values, colorChannels, outColorChannels);
          if (replaced == null) {
            return PixelCalls.failed(call, engine);
          }
          result[y * width + x] = replaced;
        }
      }
      if (outColorChannels < 0) {
        outColorChannels = colorChannels;
      }
      // an alpha channel is carried along when the colors stay colors
      boolean alpha = channels == 4 && outColorChannels == 3;
      int outChannels = alpha ? 4 : outColorChannels;
      if (outColorChannels != colorChannels) {
        for (int i = 0; i < result.length; i++) {
          if (masked[i]) {
            result[i] = converted(result[i], colorChannels, outChannels);
          }
        }
      }
      return imageOf(result, width, height, outChannels, source);
    }

    /**
     * <code>Interleaving -&gt; False</code>: <code>f</code> maps every colour sample on its own to a
     * number, so the image keeps its channels. The alpha channel is carried through.
     */
    private static IExpr applyToEachChannel(IExpr function, ImageExpr source, Raster image,
        int colorChannels, boolean[][] mask, EvalEngine engine) {
      int width = image.width;
      int height = image.height;
      double[][] result = new double[width * height][];
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          double[] values = pixel(image, x, y);
          if (mask == null || mask[y][x]) {
            for (int c = 0; c < colorChannels; c++) {
              final IAST call = F.unaryAST1(function, F.num(values[c]));
              double value = PixelCalls.evaluate(call, engine).evalfNaN();
              if (Double.isNaN(value)) {
                return PixelCalls.failed(call, engine);
              }
              values[c] = value;
            }
          }
          result[y * width + x] = values;
        }
      }
      return imageOf(result, width, height, image.channels, source);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>ImageFilter(f, image, r)</code> - replace every sample by <code>f</code> of the
   * <code>(2r+1) x (2r+1)</code> block of samples around it.
   *
   * <p>
   * The block is extended past the edge of the image by repeating the edge sample, which is what
   * <code>Padding -&gt; "Fixed"</code> means. Each channel, the alpha channel too, is filtered on
   * its own, the function gets a matrix of numbers; with <code>Interleaving -&gt; True</code> it
   * gets a matrix of whole pixels and returns the list of channel values of the new pixel.
   */
  private static class ImageFilter extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg2() instanceof ImageExpr)) {
        return F.NIL;
      }
      ImageExpr source = (ImageExpr) ast.arg2();
      Raster image = source.raster();
      if (image == null) {
        return F.NIL;
      }
      int[] radii = Kernels.toRadii(ast.arg3());
      if (radii == null) {
        return F.NIL;
      }
      boolean interleaving = false;
      for (int i = 4; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        if (!option.isRuleAST()) {
          // Options expected (instead of `1`) beyond position `2` in `3`. An option must be a rule
          // or a list of rules.
          return Errors.printNonOption(S.ImageFilter, ast, i, i - 1, engine);
        }
        if (option.first() == S.Padding) {
          // an option which isn't supported
          return F.NIL;
        }
        if (option.first() != S.Interleaving) {
          // Unknown option `1` in `2`.
          return Errors.printMessage(S.ImageFilter, "optx", F.list(option, ast), engine);
        }
        if (option.second().isTrue()) {
          interleaving = true;
        } else if (!option.second().isFalse()) {
          // Value of option `1` -> `2` should be True or False.
          return Errors.printOptionValue(S.ImageFilter, "opttf", S.Interleaving, option.second(),
              engine);
        }
      }
      IExpr function = ast.arg1();
      // the alpha channel is filtered like the colors
      int channels = image.channels;
      int width = image.width;
      int height = image.height;

      double[][] result = new double[width * height][];
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          engine.checkTimeLimit();
          double[] original = pixel(image, x, y);
          if (interleaving || channels == 1) {
            IExpr block = neighbourhood(image, x, y, radii[0], radii[1], channels, channels);
            final IAST call = F.unaryAST1(function, block);
            IExpr applied = PixelCalls.evaluate(call, engine);
            double[] replaced = valuesOf(applied, original, channels);
            if (replaced == null) {
              return PixelCalls.failed(call, engine);
            }
            result[y * width + x] = replaced;
          } else {
            // each channel on its own
            double[] replaced = original.clone();
            for (int c = 0; c < channels; c++) {
              final IAST call = F.unaryAST1(function,
                  channelNeighbourhood(image, x, y, radii[0], radii[1], c));
              double value = PixelCalls.evaluate(call, engine).evalfNaN();
              if (Double.isNaN(value)) {
                return PixelCalls.failed(call, engine);
              }
              replaced[c] = value;
            }
            result[y * width + x] = replaced;
          }
        }
      }
      return imageOf(result, width, height, channels, source);
    }

    /** The block of the samples of channel <code>c</code> around one pixel. */
    private static IExpr channelNeighbourhood(Raster image, int x, int y, int radiusX,
        int radiusY, int c) {
      IASTAppendable rows = F.ListAlloc(2 * radiusY + 1);
      for (int dy = -radiusY; dy <= radiusY; dy++) {
        IASTAppendable row = F.ListAlloc(2 * radiusX + 1);
        int sampleY = clamp(y + dy, image.height);
        for (int dx = -radiusX; dx <= radiusX; dx++) {
          row.append(F.num(image.get(clamp(x + dx, image.width), sampleY, c)));
        }
        rows.append(row);
      }
      return rows;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>ImageScan(f, image)</code> - evaluate <code>f</code> for every sample and return
   * <code>Null</code>. Only the side effects of <code>f</code> are of interest.
   *
   * <p>
   * Unlike <code>ImageApply</code>, <code>f</code> is not evaluated quietly: nothing it returns can
   * show that it failed, so its messages are the only report of a failure.
   */
  private static class ImageScan extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg2() instanceof ImageExpr)) {
        return F.NIL;
      }
      Raster image = ((ImageExpr) ast.arg2()).raster();
      if (image == null) {
        return F.NIL;
      }
      IExpr function = ast.arg1();
      int colorChannels = image.colorChannels();
      for (int y = 0; y < image.height; y++) {
        for (int x = 0; x < image.width; x++) {
          double[] values = pixel(image, x, y);
          engine.evaluate(F.unaryAST1(function, samplesOf(values, colorChannels)));
        }
      }
      return S.Null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>ImagePartition(image, {w, h})</code> - a matrix of the <code>w x h</code> blocks of
   * <code>image</code>, left to right and top to bottom. A partial block at the right or bottom edge
   * is dropped, and <code>ImagePartition(image, {w, h}, {dx, dy})</code> gives the offsets between
   * blocks.
   */
  private static class ImagePartition extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      BufferedImage image = ImagePropertyFunctions.bufferedImage(ast.arg1());
      if (image == null) {
        return F.NIL;
      }
      int[] size = sizeOf(ast.arg2());
      if (size == null || size[0] <= 0 || size[1] <= 0) {
        return F.NIL;
      }
      int[] offset = ast.argSize() >= 3 ? sizeOf(ast.arg3()) : size;
      if (offset == null || offset[0] <= 0 || offset[1] <= 0) {
        return F.NIL;
      }

      IASTAppendable rows =
          F.ListAlloc(Math.max(0, (image.getHeight() - size[1]) / offset[1] + 1));
      final int columns = Math.max(0, (image.getWidth() - size[0]) / offset[0] + 1);
      for (int y = 0; y + size[1] <= image.getHeight(); y += offset[1]) {
        IASTAppendable row = F.ListAlloc(columns);
        for (int x = 0; x + size[0] <= image.getWidth(); x += offset[0]) {
          BufferedImage block = image.getSubimage(x, y, size[0], size[1]);
          row.append(new ImageExpr(block, null));
        }
        if (row.argSize() > 0) {
          rows.append(row);
        }
      }
      return rows;
    }

    /** A size given as <code>s</code> or as <code>{w, h}</code>. */
    private static int[] sizeOf(IExpr expr) {
      if (expr.isList()) {
        IAST list = (IAST) expr;
        if (list.argSize() != 2) {
          return null;
        }
        int width = list.arg1().toIntDefault();
        int height = list.arg2().toIntDefault();
        return width == Config.INVALID_INT || height == Config.INVALID_INT //
            ? null
            : new int[] {width, height};
      }
      int side = expr.toIntDefault();
      return side == Config.INVALID_INT ? null : new int[] {side, side};
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>ImageAssemble({{image11, image12}, ...})</code> - one image made of a matrix of images.
   *
   * <p>
   * Every image in a row has to have the same height and every image in a column the same width,
   * which is what makes the result rectangular.
   */
  private static class ImageAssemble extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (!arg1.isList()) {
        return F.NIL;
      }
      IAST rows = (IAST) arg1;
      // a flat list of images is assembled into a single row
      boolean singleRow = rows.argSize() > 0 && rows.arg1() instanceof ImageExpr;
      if (singleRow) {
        rows = F.List(rows);
      }

      BufferedImage[][] blocks = new BufferedImage[rows.argSize()][];
      int[] rowHeights = new int[rows.argSize()];
      int[] columnWidths = null;
      for (int i = 0; i < rows.argSize(); i++) {
        IExpr rowExpr = rows.get(i + 1);
        if (!rowExpr.isList()) {
          return F.NIL;
        }
        IAST row = (IAST) rowExpr;
        blocks[i] = new BufferedImage[row.argSize()];
        if (columnWidths == null) {
          columnWidths = new int[row.argSize()];
        } else if (columnWidths.length != row.argSize()) {
          return F.NIL;
        }
        for (int j = 0; j < row.argSize(); j++) {
          BufferedImage block = ImagePropertyFunctions.bufferedImage(row.get(j + 1));
          if (block == null) {
            return F.NIL;
          }
          blocks[i][j] = block;
          if (j == 0) {
            rowHeights[i] = block.getHeight();
          } else if (rowHeights[i] != block.getHeight()) {
            // Expecting images of the same height in one row.
            return Errors.printMessage(S.ImageAssemble, "row", F.CEmptyList, engine);
          }
          if (i == 0) {
            columnWidths[j] = block.getWidth();
          } else if (columnWidths[j] != block.getWidth()) {
            return F.NIL;
          }
        }
      }
      if (columnWidths == null || columnWidths.length == 0) {
        return F.NIL;
      }

      int totalWidth = 0;
      for (int width : columnWidths) {
        totalWidth += width;
      }
      int totalHeight = 0;
      for (int height : rowHeights) {
        totalHeight += height;
      }

      IExpr exact = assembleMatrices(rows, columnWidths, rowHeights, totalWidth, totalHeight);
      if (exact != null) {
        return exact;
      }

      boolean anyColor = false;
      boolean anyAlpha = false;
      for (BufferedImage[] row : blocks) {
        for (BufferedImage block : row) {
          anyColor |= Boof.isColor(block);
          anyAlpha |= Boof.hasAlpha(block);
        }
      }
      int channels = anyColor ? (anyAlpha ? 4 : 3) : 1;

      final BufferedImage[][] grid = blocks;
      final int[] widths = columnWidths;
      final int[] heights = rowHeights;
      return new ImageExpr(Pixels.fromPixels(totalWidth, totalHeight, channels, (x, y) -> {
        int row = 0;
        int localY = y;
        while (localY >= heights[row]) {
          localY -= heights[row++];
        }
        int column = 0;
        int localX = x;
        while (localX >= widths[column]) {
          localX -= widths[column++];
        }
        BufferedImage block = grid[row][column];
        float[] values = Pixels.pixel(block, localX, localY, Boof.channels(block));
        return spread(values, channels);
      }), null);
    }

    /**
     * The image assembled from the matrices the tiles were built from, which keeps their samples
     * and their type.
     *
     * @return <code>null</code> unless every tile kept a matrix, of one type and one number of
     *         channels
     */
    private static IExpr assembleMatrices(IAST rows, int[] widths, int[] heights, int totalWidth,
        int totalHeight) {
      IAST[][] matrices = new IAST[rows.argSize()][widths.length];
      ImageExpr first = null;
      int channels = 0;
      for (int i = 0; i < rows.argSize(); i++) {
        IAST row = (IAST) rows.get(i + 1);
        for (int j = 0; j < widths.length; j++) {
          IAST matrix = PixelMatrix.of(row.get(j + 1));
          if (matrix == null || PixelMatrix.width(matrix) != widths[j]
              || PixelMatrix.height(matrix) != heights[i]) {
            return null;
          }
          ImageExpr tile = (ImageExpr) row.get(j + 1);
          if (first == null) {
            first = tile;
            channels = PixelMatrix.channels(matrix);
          } else if (!first.sampleType().equals(tile.sampleType())
              || channels != PixelMatrix.channels(matrix)
              || !first.getOptions().equals(tile.getOptions())) {
            return null;
          }
          matrices[i][j] = matrix;
        }
      }
      if (first == null) {
        return null;
      }
      return PixelMatrix.image(first, totalWidth, totalHeight, (x, y) -> {
        int row = 0;
        int localY = y;
        while (localY >= heights[row]) {
          localY -= heights[row++];
        }
        int column = 0;
        int localX = x;
        while (localX >= widths[column]) {
          localX -= widths[column++];
        }
        return PixelMatrix.pixel(matrices[row][column], localX, localY);
      });
    }

    /** Widen a greyscale pixel to the channel count of the assembled image. */
    private static float[] spread(float[] values, int channels) {
      if (values.length == channels) {
        return values;
      }
      float[] result = new float[channels];
      for (int c = 0; c < channels; c++) {
        result[c] = c < values.length ? values[c] : values[values.length - 1];
      }
      if (values.length == 1) {
        java.util.Arrays.fill(result, 0, Math.min(3, channels), values[0]);
        if (channels == 4) {
          result[3] = 255.0f;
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

  // -------------------------------------------------------------------- internals

  /**
   * The channels a function is applied to: all four of a CMYK image, otherwise the channels without
   * the alpha channel.
   */
  private static int colorChannels(ImageExpr source, Raster image) {
    return "CMYK".equals(source.storedColorSpace()) ? image.channels : image.colorChannels();
  }

  /** The samples of one pixel as the argument of the user function. */
  private static IExpr samplesOf(double[] values, int colorChannels) {
    if (colorChannels == 1) {
      return F.num(values[0]);
    }
    IASTAppendable list = F.ListAlloc(colorChannels);
    for (int c = 0; c < colorChannels; c++) {
      list.append(F.num(values[c]));
    }
    return list;
  }

  /**
   * The value the user function returned, with the alpha channel of <code>original</code> carried
   * through.
   *
   * @return <code>null</code> if the function did not return a number or a list of the right length
   */
  private static double[] valuesOf(IExpr applied, double[] original, int colorChannels) {
    return valuesOf(applied, original, colorChannels, colorChannels);
  }

  /**
   * The value the user function returned, as {@code outColorChannels} samples; the alpha channel of
   * <code>original</code> follows the colors when they stay colors.
   *
   * @return <code>null</code> if the function did not return a number or a list of that length
   */
  private static double[] valuesOf(IExpr applied, double[] original, int colorChannels,
      int outColorChannels) {
    double[] result;
    if (outColorChannels != colorChannels) {
      boolean alpha = original.length == 4 && outColorChannels == 3;
      result = new double[alpha ? 4 : outColorChannels];
      if (alpha) {
        result[3] = original[3];
      }
    } else {
      result = original.clone();
    }
    if (outColorChannels == 1) {
      double value = applied.evalfNaN();
      if (Double.isNaN(value)) {
        return null;
      }
      result[0] = value;
      return result;
    }
    if (!applied.isList() || applied.argSize() != outColorChannels) {
      return null;
    }
    for (int c = 0; c < outColorChannels; c++) {
      double value = ((IAST) applied).get(c + 1).evalfNaN();
      if (Double.isNaN(value)) {
        return null;
      }
      result[c] = value;
    }
    return result;
  }

  /**
   * A pixel masked out of <code>ImageApply</code> in the result's channels: a gray sample repeated
   * into r, g and b, or the mean of the colors when the result is gray.
   */
  private static double[] converted(double[] values, int colorChannels, int outChannels) {
    double[] result = new double[outChannels];
    if (colorChannels == 1) {
      for (int c = 0; c < Math.min(outChannels, 3); c++) {
        result[c] = values[0];
      }
    } else {
      double sum = 0.0;
      for (int c = 0; c < colorChannels; c++) {
        sum += values[c];
      }
      for (int c = 0; c < Math.min(outChannels, 3); c++) {
        result[c] = sum / colorChannels;
      }
    }
    if (outChannels == 4) {
      result[3] = values.length == 4 ? values[3] : 1.0;
    }
    return result;
  }

  /** The block of samples around one pixel, with the edge sample repeated past the border. */
  private static IExpr neighbourhood(Raster image, int x, int y, int radiusX, int radiusY,
      int channels, int colorChannels) {
    IASTAppendable rows = F.ListAlloc(2 * radiusY + 1);
    for (int dy = -radiusY; dy <= radiusY; dy++) {
      IASTAppendable row = F.ListAlloc(2 * radiusX + 1);
      int sampleY = clamp(y + dy, image.height);
      for (int dx = -radiusX; dx <= radiusX; dx++) {
        int sampleX = clamp(x + dx, image.width);
        row.append(samplesOf(pixel(image, sampleX, sampleY), colorChannels));
      }
      rows.append(row);
    }
    return rows;
  }

  /** The samples of one pixel as they are, not clipped. */
  private static double[] pixel(Raster raster, int x, int y) {
    double[] values = new double[raster.channels];
    for (int c = 0; c < raster.channels; c++) {
      values[c] = raster.get(x, y, c);
    }
    return values;
  }

  /**
   * The image of the pixels <code>result</code>, in the type and with the options of
   * <code>source</code>.
   */
  private static IExpr imageOf(double[][] result, int width, int height, int channels,
      ImageExpr source) {
    Raster raster = new Raster(width, height, channels);
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        double[] values = result[y * width + x];
        for (int c = 0; c < channels; c++) {
          raster.set(x, y, c, values[c]);
        }
      }
    }
    ImageExpr image = ImageExpr.fromRaster(raster, source.getOptions(), source.sampleType());
    return image == null ? F.NIL : image;
  }

  private static int clamp(int value, int size) {
    if (value < 0) {
      return 0;
    }
    return value >= size ? size - 1 : value;
  }

  public static void initialize() {
    Initializer.init();
  }

  private ImageStructureFunctions() {}
}
