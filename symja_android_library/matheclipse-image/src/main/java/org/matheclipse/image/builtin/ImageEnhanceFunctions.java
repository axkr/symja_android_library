package org.matheclipse.image.builtin;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.builtin.FilterFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.image.algo.Canny;
import org.matheclipse.image.algo.ChromaticAdaptation;
import org.matheclipse.image.algo.ColorClusters;
import org.matheclipse.image.algo.Colors;
import org.matheclipse.image.algo.Pixels;
import org.matheclipse.image.algo.Raster;
import org.matheclipse.image.expression.data.ImageExpr;

/**
 * Images made clearer or summarised: <code>Blur</code>, <code>Sharpen</code>,
 * <code>EdgeDetect</code>, <code>ColorBalance</code>, <code>DominantColors</code> and
 * <code>ImageCollage</code>.
 */
public class ImageEnhanceFunctions {

  private static class Initializer {

    private static void init() {
      S.Blur.setEvaluator(new Blur());
      S.Sharpen.setEvaluator(new Sharpen());
      S.EdgeDetect.setEvaluator(new EdgeDetect());
      S.ColorBalance.setEvaluator(new ColorBalance());
      S.DominantColors.setEvaluator(new DominantColors());
      S.ImageCollage.setEvaluator(new ImageCollage());
    }
  }

  /**
   * The largest smoothing radius; its kernel has <code>2*MAX_RADIUS+1</code> weights, and every
   * pixel is filtered with all of them.
   */
  private static final int MAX_RADIUS = 10000;

  /**
   * The radius in the second argument, <code>defaultRadius</code> if there is none.
   *
   * @return <code>-1</code> if the argument is no integer from <code>0</code> to
   *         {@link #MAX_RADIUS}
   */
  private static int radius(IAST ast, int defaultRadius) {
    if (ast.argSize() < 2) {
      return defaultRadius;
    }
    int radius = ast.arg2().toIntDefault();
    return radius < 0 || radius > MAX_RADIUS ? -1 : radius;
  }

  /** The image of the channels <code>[channel][row][column]</code>, or {@link F#NIL}. */
  private static IExpr image(double[][][] channels, ImageExpr source, String type) {
    return ImageFilterFunctions.toImage(channels, source.getOptions(), type);
  }

  /**
   * The colour channels of the raster smoothed by the Gaussian kernel of radius <code>r</code> and
   * standard deviation <code>r/2</code>, the border pixels repeated beyond the image.
   */
  private static double[][][] gaussian(Raster raster, int radius, EvalEngine engine) {
    double[][][] channels = raster.toChannels();
    double[] kernel = FilterFunctions.gaussianKernel(radius, radius / 2.0, engine);
    for (int c = 0; c < raster.colorChannels(); c++) {
      channels[c] = FilterFunctions.separableFilter(channels[c], kernel);
    }
    return channels;
  }

  /**
   * <code>Blur(image)</code>, <code>Blur(image, r)</code> - every colour channel smoothed by the
   * Gaussian kernel of radius <code>r</code> (<code>2</code> by default) and standard deviation
   * <code>r/2</code>, the border pixels repeated beyond the image. The image keeps its type.
   */
  private static class Blur extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof ImageExpr)) {
        return F.NIL;
      }
      ImageExpr image = (ImageExpr) ast.arg1();
      int radius = radius(ast, 2);
      Raster raster = image.raster();
      if (radius < 0 || raster == null) {
        return F.NIL;
      }
      return image(gaussian(raster, radius, engine), image, image.sampleType());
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
   * <code>Sharpen(image)</code>, <code>Sharpen(image, r)</code> - unsharp masking: every colour
   * channel plus twice its difference to its <code>Blur</code> of radius <code>r</code>
   * (<code>2</code> by default). The image keeps its type.
   */
  private static class Sharpen extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof ImageExpr)) {
        return F.NIL;
      }
      ImageExpr image = (ImageExpr) ast.arg1();
      int radius = radius(ast, 2);
      Raster raster = image.raster();
      if (radius < 0 || raster == null) {
        return F.NIL;
      }
      double[][][] channels = gaussian(raster, radius, engine);
      for (int c = 0; c < raster.colorChannels(); c++) {
        for (int y = 0; y < raster.height; y++) {
          for (int x = 0; x < raster.width; x++) {
            channels[c][y][x] = 3.0 * raster.get(x, y, c) - 2.0 * channels[c][y][x];
          }
        }
      }
      return image(channels, image, image.sampleType());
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
   * <code>EdgeDetect(image)</code>, <code>EdgeDetect(image, r)</code>,
   * <code>EdgeDetect(image, r, t)</code> - a binary image of the edges found by the Canny method in
   * the brightness of the image: smoothing of radius <code>r</code> (<code>2</code> by default) and
   * the gradient threshold <code>t</code> (by default Otsu's threshold of the edge strengths), with
   * <code>t/2</code> for the continuation of an edge.
   */
  private static class EdgeDetect extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof ImageExpr)) {
        return F.NIL;
      }
      ImageExpr image = (ImageExpr) ast.arg1();
      int radius = radius(ast, 2);
      double threshold = Double.NaN;
      if (ast.argSize() == 3) {
        threshold = ast.arg3().evalfNaN();
        if (Double.isNaN(threshold) || threshold < 0.0) {
          return F.NIL;
        }
      }
      Raster raster = image.raster();
      if (radius < 0 || raster == null) {
        return F.NIL;
      }
      double[][] brightness = brightness(raster);
      boolean[][] edges = Canny.edges(brightness, radius, threshold, engine);
      double[][][] result = new double[1][raster.height][raster.width];
      for (int y = 0; y < raster.height; y++) {
        for (int x = 0; x < raster.width; x++) {
          result[0][y][x] = edges[y][x] ? 1.0 : 0.0;
        }
      }
      return ImageFilterFunctions.toImage(result,
          image.getOptions().withColorSpace(S.Automatic), Pixels.BIT);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /** The brightness of every pixel: the grey level of a colour, the sample of a grey pixel. */
  static double[][] brightness(Raster raster) {
    double[][] result = new double[raster.height][raster.width];
    boolean color = raster.colorChannels() >= 3;
    for (int y = 0; y < raster.height; y++) {
      for (int x = 0; x < raster.width; x++) {
        result[y][x] = color
            ? Colors.grayLevel(raster.get(x, y, 0), raster.get(x, y, 1), raster.get(x, y, 2))
            : raster.get(x, y, 0);
      }
    }
    return result;
  }

  /**
   * <code>ColorBalance(image, ref -> target)</code> - the Bradford chromatic adaptation of the
   * linear sRGB values of the pixels which takes the colour <code>ref</code> to <code>target</code>;
   * <code>ColorBalance(image, ref)</code> - the adaptation which takes <code>ref</code> to the grey of
   * its luminance; <code>ColorBalance(image)</code> - the adaptation which takes the mean colour of
   * the pixels to the grey of its luminance. The luminance is that of CIE XYZ relative to D50. The
   * result is a colour image of the type of <code>image</code>; a greyscale image is read as grey
   * colours.
   */
  private static class ColorBalance extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof ImageExpr)) {
        return F.NIL;
      }
      ImageExpr image = (ImageExpr) ast.arg1();
      Raster raster = image.raster();
      if (raster == null) {
        return F.NIL;
      }
      boolean color = raster.colorChannels() >= 3;
      double[] reference;
      double[] target = null;
      if (ast.argSize() == 2) {
        IExpr spec = ast.arg2();
        reference = Colors.toRgbaDouble(spec.isRuleAST() ? spec.first() : spec);
        if (spec.isRuleAST()) {
          target = Colors.toRgbaDouble(spec.second());
          if (target == null) {
            return F.NIL;
          }
        }
        if (reference == null) {
          return F.NIL;
        }
      } else {
        reference = new double[3];
        for (int y = 0; y < raster.height; y++) {
          for (int x = 0; x < raster.width; x++) {
            for (int c = 0; c < 3; c++) {
              reference[c] += raster.get(x, y, color ? c : 0);
            }
          }
        }
        for (int c = 0; c < 3; c++) {
          reference[c] /= (double) raster.width * raster.height;
        }
      }
      double[][] matrix;
      if (target == null) {
        double luminance = ChromaticAdaptation.luminance(reference);
        matrix = ChromaticAdaptation.matrix(reference,
            new double[] {luminance, luminance, luminance}, true);
      } else {
        matrix = ChromaticAdaptation.matrix(reference, target, false);
      }
      if (matrix == null) {
        return F.NIL;
      }
      boolean alpha = raster.channels == 4 || raster.channels == 2;
      Raster result = new Raster(raster.width, raster.height, alpha ? 4 : 3);
      double[] rgb = new double[3];
      for (int y = 0; y < raster.height; y++) {
        for (int x = 0; x < raster.width; x++) {
          for (int c = 0; c < 3; c++) {
            rgb[c] = raster.get(x, y, color ? c : 0);
          }
          double[] adapted = ChromaticAdaptation.adapt(matrix, rgb);
          for (int c = 0; c < 3; c++) {
            result.set(x, y, c, adapted[c]);
          }
          if (alpha) {
            result.set(x, y, 3, raster.get(x, y, raster.channels - 1));
          }
        }
      }
      ImageExpr balanced = ImageExpr.fromRaster(result,
          image.getOptions().withColorSpace(S.Automatic), image.sampleType());
      return balanced == null ? F.NIL : balanced;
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
   * <code>DominantColors(image)</code>, <code>DominantColors(image, n)</code>,
   * <code>DominantColors(image, n, prop)</code> - the prevalent colours of the image, commonest
   * first, found by clustering the pixels in CIE L*a*b*, see {@link ColorClusters}. Without
   * <code>n</code> the number is chosen by merging close clusters and dropping those under one
   * percent of the pixels. <code>prop</code> is <code>"Color"</code>, <code>"Count"</code>,
   * <code>"Coverage"</code> or a list of them.
   */
  private static class DominantColors extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof ImageExpr)) {
        return F.NIL;
      }
      Raster raster = ((ImageExpr) ast.arg1()).raster();
      if (raster == null) {
        return F.NIL;
      }
      int n = -1;
      if (ast.argSize() >= 2 && ast.arg2() != S.Automatic) {
        n = ast.arg2().toIntDefault();
        if (n <= 0) {
          return F.NIL;
        }
      }
      IExpr property = ast.argSize() == 3 ? ast.arg3() : F.stringx("Color");
      List<ColorClusters.Cluster> clusters = ColorClusters.clusters(raster, n, engine);
      long total = (long) raster.width * raster.height;
      if (property.isList()) {
        IASTAppendable result = F.ListAlloc(clusters.size());
        for (ColorClusters.Cluster cluster : clusters) {
          IASTAppendable row = F.ListAlloc(property.argSize());
          for (IExpr p : (IAST) property) {
            IExpr value = property(cluster, p, total);
            if (value.isNIL()) {
              return F.NIL;
            }
            row.append(value);
          }
          result.append(row);
        }
        return result;
      }
      IASTAppendable result = F.ListAlloc(clusters.size());
      for (ColorClusters.Cluster cluster : clusters) {
        IExpr value = property(cluster, property, total);
        if (value.isNIL()) {
          return F.NIL;
        }
        result.append(value);
      }
      return result;
    }

    @org.matheclipse.core.annotation.AllowNIL
    private static IExpr property(ColorClusters.Cluster cluster, IExpr property, long total) {
      if (property.isString("Color")) {
        return F.RGBColor(F.num(cluster.rgb[0]), F.num(cluster.rgb[1]), F.num(cluster.rgb[2]));
      }
      if (property.isString("Count")) {
        return F.ZZ(cluster.count);
      }
      if (property.isString("Coverage")) {
        return F.num((double) cluster.count / total);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>ImageCollage({image1, image2, ...})</code> - the images arranged in rows without gaps:
   * <code>Ceiling(Sqrt(n))</code> images in a row, scaled to the height of the highest image and
   * every row scaled to the width of the widest one. A list of
   * <code>weight -> image</code> rules or an association of them scales the area of each image in
   * proportion to its weight before.
   */
  private static class ImageCollage extends AbstractEvaluator {

    private static final int SPACING = 0;

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isAssociation()) {
        arg1 = ((org.matheclipse.core.interfaces.IAssociation) arg1).normal(false);
      }
      if (!arg1.isList() || arg1.argSize() == 0) {
        return F.NIL;
      }
      List<ImageExpr> images = new ArrayList<ImageExpr>();
      List<Double> weights = new ArrayList<Double>();
      for (IExpr item : (IAST) arg1) {
        double weight = 1.0;
        if (item.isRuleAST()) {
          weight = item.first().evalfNaN();
          item = item.second();
          if (!(weight > 0.0)) {
            return F.NIL;
          }
        }
        if (!(item instanceof ImageExpr)) {
          return F.NIL;
        }
        images.add((ImageExpr) item);
        weights.add(weight);
      }
      int n = images.size();
      double maxWeight = 0.0;
      for (double w : weights) {
        maxWeight = Math.max(maxWeight, w);
      }
      List<Raster> rasters = new ArrayList<Raster>();
      boolean color = false;
      int height = 0;
      for (int i = 0; i < n; i++) {
        Raster raster = images.get(i).raster();
        if (raster == null) {
          return F.NIL;
        }
        double factor = Math.sqrt(weights.get(i) / maxWeight);
        if (factor < 1.0) {
          raster = resize(images.get(i), Math.max(1, (int) Math.round(raster.width * factor)),
              Math.max(1, (int) Math.round(raster.height * factor)), engine);
          if (raster == null) {
            return F.NIL;
          }
        }
        rasters.add(raster);
        color |= raster.colorChannels() >= 3;
        height = Math.max(height, raster.height);
      }
      int perRow = (int) Math.ceil(Math.sqrt(n));
      // the widths of the images scaled to the common height, row by row
      List<int[]> rows = new ArrayList<int[]>();
      int width = 0;
      for (int start = 0; start < n; start += perRow) {
        int end = Math.min(n, start + perRow);
        int[] widths = new int[end - start];
        int rowWidth = SPACING * (widths.length - 1);
        for (int i = start; i < end; i++) {
          Raster r = rasters.get(i);
          widths[i - start] = Math.max(1, (int) Math.round((double) r.width * height / r.height));
          rowWidth += widths[i - start];
        }
        rows.add(widths);
        width = Math.max(width, rowWidth);
      }
      // every row scaled to the common width
      int channels = color ? 3 : 1;
      List<Raster> placed = new ArrayList<Raster>();
      List<int[]> offsets = new ArrayList<int[]>();
      int y = 0;
      int index = 0;
      for (int[] widths : rows) {
        int rowWidth = SPACING * (widths.length - 1);
        for (int w : widths) {
          rowWidth += w;
        }
        double factor = (double) (width - SPACING * (widths.length - 1))
            / (rowWidth - SPACING * (widths.length - 1));
        int rowHeight = Math.max(1, (int) Math.round(height * factor));
        int x = 0;
        for (int k = 0; k < widths.length; k++) {
          int w = k == widths.length - 1 ? width - x
              : Math.max(1, (int) Math.round(widths[k] * factor));
          Raster r = resize(images.get(index), w, rowHeight, engine);
          if (r == null) {
            return F.NIL;
          }
          placed.add(r);
          offsets.add(new int[] {x, y});
          x += w + SPACING;
          index++;
        }
        y += rowHeight + SPACING;
      }
      int totalHeight = y - SPACING;
      Raster result = new Raster(width, totalHeight, channels);
      for (int yy = 0; yy < totalHeight; yy++) {
        for (int xx = 0; xx < width; xx++) {
          for (int c = 0; c < channels; c++) {
            result.set(xx, yy, c, 1.0);
          }
        }
      }
      for (int i = 0; i < placed.size(); i++) {
        engine.checkTimeLimit();
        Raster r = placed.get(i);
        int[] offset = offsets.get(i);
        boolean rgb = r.colorChannels() >= 3;
        for (int yy = 0; yy < r.height && offset[1] + yy < totalHeight; yy++) {
          for (int xx = 0; xx < r.width && offset[0] + xx < width; xx++) {
            for (int c = 0; c < channels; c++) {
              result.set(offset[0] + xx, offset[1] + yy, c, r.get(xx, yy, rgb ? c : 0));
            }
          }
        }
      }
      ImageExpr collage = ImageExpr.fromRaster(result,
          images.get(0).getOptions().withColorSpace(S.Automatic), Pixels.REAL32);
      return collage == null ? F.NIL : collage;
    }

    /** The samples of the image resized to <code>width</code> x <code>height</code>. */
    private static Raster resize(ImageExpr image, int width, int height, EvalEngine engine) {
      Raster raster = image.raster();
      if (raster != null && raster.width == width && raster.height == height) {
        return raster;
      }
      IExpr resized =
          engine.evaluate(F.binaryAST2(S.ImageResize, image, F.List(F.ZZ(width), F.ZZ(height))));
      return resized instanceof ImageExpr ? ((ImageExpr) resized).raster() : null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private ImageEnhanceFunctions() {}
}
