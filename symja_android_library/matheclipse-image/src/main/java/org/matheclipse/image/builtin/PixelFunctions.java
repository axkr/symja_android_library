package org.matheclipse.image.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.image.algo.Pixels;
import org.matheclipse.image.algo.Raster;
import org.matheclipse.image.expression.data.ImageExpr;

/**
 * Pixels counted in whole numbers and the distribution of the samples: <code>PixelValue</code>,
 * <code>PixelValuePositions</code>, <code>BinaryImageQ</code>, <code>ImageLevels</code> and
 * <code>ImageHistogram</code>.
 *
 * <p>
 * A pixel position <code>{x, y}</code> counts the columns from <code>1</code> at the left and the
 * rows from <code>1</code> at the bottom.
 */
public class PixelFunctions {

  private static class Initializer {

    private static void init() {
      S.PixelValue.setEvaluator(new PixelValue());
      S.PixelValuePositions.setEvaluator(new PixelValuePositions());
      S.BinaryImageQ.setEvaluator(new BinaryImageQ());
      S.ImageLevels.setEvaluator(new ImageLevels());
      S.ImageHistogram.setEvaluator(new ImageHistogram());
    }
  }

  /**
   * <code>PixelValue(image, {x, y})</code> - the sample of the pixel in column <code>x</code> and
   * row <code>y</code>, counted from the bottom left; <code>PixelValue(image, {{x1, y1}, ...})
   * </code> - the samples of several pixels; <code>PixelValue(image, pos, "type")</code> - the
   * samples as an image of that type stores them. A pixel outside of the image is <code>0</code>.
   */
  private static class PixelValue extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof ImageExpr) || !ast.arg2().isList()) {
        return F.NIL;
      }
      Raster raster = ((ImageExpr) ast.arg1()).raster();
      if (raster == null) {
        return F.NIL;
      }
      String type = Pixels.REAL32;
      if (ast.argSize() == 3) {
        if (!ast.arg3().isString() || !Pixels.isImageType(ast.arg3().toString())) {
          return F.NIL;
        }
        type = Pixels.imageType(ast.arg3().toString());
      }
      IAST position = (IAST) ast.arg2();
      if (position.argSize() > 0 && position.forAll(x -> x.isList())) {
        IASTAppendable result = F.ListAlloc(position.argSize());
        for (IExpr pos : position) {
          IExpr value = value(raster, pos, type);
          if (value.isNIL()) {
            return F.NIL;
          }
          result.append(value);
        }
        return result;
      }
      return value(raster, position, type);
    }

    /** The sample at the pixel position <code>pos</code>, {@link F#NIL} if it is none. */
    @AllowNIL
    private static IExpr value(Raster raster, IExpr pos, String type) {
      if (!pos.isList2()) {
        return F.NIL;
      }
      int x = pos.first().toIntDefault();
      int y = pos.second().toIntDefault();
      if (x == Integer.MIN_VALUE || y == Integer.MIN_VALUE) {
        return F.NIL;
      }
      int column = x - 1;
      int row = raster.height - y;
      Raster one = new Raster(1, 1, raster.channels);
      if (column >= 0 && column < raster.width && row >= 0 && row < raster.height) {
        for (int c = 0; c < raster.channels; c++) {
          one.set(0, 0, c, raster.get(column, row, c));
        }
      }
      return ((IAST) one.toMatrix(type).arg1()).arg1();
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
   * <code>PixelValuePositions(image, val)</code>, <code>PixelValuePositions(image, val, d)</code> -
   * the pixel positions <code>{x, y}</code> of the pixels with the value <code>val</code>, or within
   * <code>d</code> of it; the values are those <code>ImageValuePositions</code> accepts.
   */
  private static class PixelValuePositions extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof ImageExpr)) {
        return F.NIL;
      }
      IExpr positions = engine.evaluate(ast.setAtCopy(0, S.ImageValuePositions));
      if (!positions.isList()) {
        return F.NIL;
      }
      IASTAppendable result = F.ListAlloc(positions.argSize());
      for (IExpr pos : (IAST) positions) {
        if (!pos.isList2()) {
          return F.NIL;
        }
        // the centre of a pixel lies half a pixel inside its cell
        result.append(F.List(F.ZZ(Math.round(pos.first().evalf() + 0.5)),
            F.ZZ(Math.round(pos.second().evalf() + 0.5))));
      }
      return result;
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
   * <code>BinaryImageQ(expr)</code> - whether <code>expr</code> is a single channel image of the
   * type <code>"Bit"</code>.
   */
  private static class BinaryImageQ extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.booleSymbol(ast.arg1() instanceof ImageExpr
          && Pixels.BIT.equals(((ImageExpr) ast.arg1()).sampleType())
          && ((ImageExpr) ast.arg1()).channels() == 1);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }
  }

  /**
   * The bins of the samples of every colour channel.
   *
   * @param lower the lower end of every bin on the intensity scale; a sample belongs to the last
   *        bin whose lower end it reaches, a sample below the first bin to the first one
   * @return <code>[channel][bin]</code> counts
   */
  private static long[][] binCounts(Raster raster, double[] lower) {
    int channels = raster.colorChannels();
    long[][] counts = new long[channels][lower.length];
    for (int y = 0; y < raster.height; y++) {
      for (int x = 0; x < raster.width; x++) {
        for (int c = 0; c < channels; c++) {
          double value = raster.get(x, y, c);
          int bin = java.util.Arrays.binarySearch(lower, value);
          if (bin < 0) {
            bin = -bin - 2;
          }
          counts[c][Math.max(0, bin)]++;
        }
      }
    }
    return counts;
  }

  /**
   * The bins <code>ImageLevels</code> and <code>ImageHistogram</code> take for the arguments behind
   * the image: their lower ends on the intensity scale, and the values which name them.
   *
   * @return <code>null</code> if the arguments are no bin specification
   */
  private static Object[] bins(ImageExpr image, IAST ast) {
    int n = 256;
    if (ast.argSize() == 1) {
      if (Pixels.BIT.equals(image.sampleType())) {
        return new Object[] {new double[] {Double.NEGATIVE_INFINITY, 0.5},
            new IExpr[] {F.C0, F.C1}};
      }
    } else {
      n = ast.arg2().toIntDefault();
      if (n <= 0 || n > 65536) {
        return null;
      }
    }
    double[] lower = new double[n];
    IExpr[] names = new IExpr[n];
    for (int k = 0; k < n; k++) {
      lower[k] = k == 0 ? Double.NEGATIVE_INFINITY : (double) k / n;
      names[k] = F.num((double) k / n);
    }
    return new Object[] {lower, names};
  }

  /**
   * <code>ImageLevels(image)</code> - the levels of the samples of every channel with their counts,
   * <code>{{level, count}, ...}</code>: 256 bins of the same width in <code>0 ... 1</code>,
   * <code>0</code> and <code>1</code> for a binary image; <code>ImageLevels(image, n)</code> -
   * <code>n</code> bins. A level names the lower end of its bin, samples beyond the ends count in
   * the first and the last bin. An image of several channels gives the levels of every colour
   * channel.
   */
  private static class ImageLevels extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof ImageExpr)) {
        return F.NIL;
      }
      ImageExpr image = (ImageExpr) ast.arg1();
      Raster raster = image.raster();
      Object[] bins = bins(image, ast);
      if (raster == null || bins == null) {
        return F.NIL;
      }
      long[][] counts = binCounts(raster, (double[]) bins[0]);
      IExpr[] names = (IExpr[]) bins[1];
      IASTAppendable result = F.ListAlloc(counts.length);
      for (long[] channel : counts) {
        result.append(F.mapRange(0, channel.length, k -> F.List(names[k], F.ZZ(channel[k]))));
      }
      return counts.length == 1 ? result.arg1() : result;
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
   * <code>ImageHistogram(image)</code>, <code>ImageHistogram(image, n)</code> - a graphic of the
   * counts of <code>ImageLevels</code>, one filled curve for every colour channel: grey for one
   * channel, red, green and blue for three.
   */
  private static class ImageHistogram extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof ImageExpr)) {
        return F.NIL;
      }
      ImageExpr image = (ImageExpr) ast.arg1();
      Raster raster = image.raster();
      Object[] bins = bins(image, ast);
      if (raster == null || bins == null) {
        return F.NIL;
      }
      double[] lower = (double[]) bins[0];
      IExpr[] names = (IExpr[]) bins[1];
      long[][] counts = binCounts(raster, lower);
      int n = lower.length;
      double step = n > 1 ? (names[1].evalf() - names[0].evalf()) : 1.0;
      IASTAppendable primitives = F.ListAlloc();
      for (int c = 0; c < counts.length; c++) {
        IExpr color = counts.length == 1 ? F.GrayLevel(F.num(0.5))
            : c == 0 ? F.RGBColor(1, 0, 0) : c == 1 ? F.RGBColor(0, 1, 0) : F.RGBColor(0, 0, 1);
        IASTAppendable points = F.ListAlloc(2 * n + 2);
        double start = names[0].evalf();
        points.append(F.List(F.num(start), F.C0));
        for (int k = 0; k < n; k++) {
          double left = names[k].evalf();
          IExpr height = F.ZZ(counts[c][k]);
          points.append(F.List(F.num(left), height));
          points.append(F.List(F.num(left + step), height));
        }
        points.append(F.List(F.num(names[n - 1].evalf() + step), F.C0));
        primitives.append(F.List(color, F.Opacity(F.num(counts.length == 1 ? 1.0 : 0.5)),
            F.Polygon(points)));
      }
      IExpr xMax = F.num(names[n - 1].evalf() + step);
      return F.Graphics(primitives, F.Rule(S.AspectRatio, F.QQ(1, 2)),
          F.Rule(S.Axes, F.List(S.True, S.False)),
          F.Rule(S.PlotRange, F.List(F.List(F.num(names[0].evalf()), xMax), S.All)));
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

  private PixelFunctions() {}
}
