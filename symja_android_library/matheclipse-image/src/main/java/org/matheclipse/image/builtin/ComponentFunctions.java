package org.matheclipse.image.builtin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.IntPredicate;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.external.fastutil.ints.IntArrayList;
import org.matheclipse.image.algo.Raster;
import org.matheclipse.image.expression.data.Image3DExpr;
import org.matheclipse.image.expression.data.ImageExpr;

/**
 * The components of an image or of a matrix of labels: <code>ComponentMeasurements</code>,
 * <code>SelectComponents</code>, <code>DeleteSmallComponents</code> and
 * <code>DeleteBorderComponents</code>.
 *
 * <p>
 * The components of an image are its connected pixels greater than <code>0</code>. In a matrix of
 * non-negative integers the elements with the same label above <code>0</code> are a component,
 * whether they are connected or not.
 */
public class ComponentFunctions {

  private static class Initializer {

    private static void init() {
      S.ComponentMeasurements.setEvaluator(new ComponentMeasurements());
      S.DeleteBorderComponents.setEvaluator(new DeleteBorderComponents());
      S.DeleteSmallComponents.setEvaluator(new DeleteSmallComponents());
      S.SelectComponents.setEvaluator(new SelectComponents());
    }
  }

  /** What is measured of the elements with one label. */
  private static final class Component {
    /** The properties of a component of a label matrix. */
    static final List<String> PROPERTIES =
        List.of("Area", "BoundingBox", "Centroid", "Count", "EquivalentDiskRadius", "Label");

    /** The properties which a component of an array of rank 3 has, too. */
    static final List<String> PROPERTIES_3D =
        List.of("Area", "Count", "EquivalentDiskRadius", "Label");

    final int label;
    /** The number of rows of the matrix. */
    final int height;
    int count = 0;
    double sumX = 0.0;
    double sumY = 0.0;
    int left = Integer.MAX_VALUE;
    int right = -1;
    int top = Integer.MAX_VALUE;
    int bottom = -1;

    Component(int label, int height) {
      this.label = label;
      this.height = height;
    }

    void add(int y, int x) {
      count++;
      sumX += x;
      sumY += y;
      left = Math.min(left, x);
      right = Math.max(right, x);
      top = Math.min(top, y);
      bottom = Math.max(bottom, y);
    }

    /**
     * The value of a property. Positions are those of an image: <code>x</code> to the right,
     * <code>y</code> up, and the pixels are squares of the side 1.
     */
    IExpr property(String name) {
      switch (name) {
        case "Area":
          return F.num(count);
        case "BoundingBox":
          return F.list(F.list(F.num(left), F.num(height - bottom - 1)),
              F.list(F.num(right + 1), F.num(height - top)));
        case "Centroid":
          return F.list(F.num(sumX / count + 0.5), F.num(height - sumY / count - 0.5));
        case "Count":
          return F.ZZ(count);
        case "EquivalentDiskRadius":
          return F.num(Math.sqrt(count / Math.PI));
        case "Label":
          return F.ZZ(label);
        default:
          throw new IllegalArgumentException(name);
      }
    }
  }

  /** The components of the labels above 0, ordered by the label. */
  private static Collection<Component> components(int[][][] labels) {
    TreeMap<Integer, Component> components = new TreeMap<Integer, Component>();
    for (int[][] slice : labels) {
      for (int y = 0; y < slice.length; y++) {
        for (int x = 0; x < slice[y].length; x++) {
          if (slice[y][x] > 0) {
            components.computeIfAbsent(slice[y][x], k -> new Component(k, slice.length)).add(y, x);
          }
        }
      }
    }
    return components.values();
  }

  /**
   * The labels of the connected components of an image or a 3D image, or the label matrix or label
   * array of rank 3 itself, as <code>[slice][row][column]</code>.
   *
   * @return <code>null</code> if <code>arg</code> is none of these
   */
  private static int[][][] labelsOf(IExpr arg, boolean cornerNeighbors, EvalEngine engine) {
    if (arg instanceof ImageExpr) {
      boolean[][] foreground = ImageFilterFunctions.foreground(arg, 0.0, engine);
      return foreground == null ? null
          : ImageFilterFunctions.labels(new boolean[][][] {foreground}, cornerNeighbors);
    }
    if (arg instanceof Image3DExpr) {
      boolean[][][] foreground = ImageFilterFunctions.foreground3D(arg, 0.0);
      return foreground == null ? null : ImageFilterFunctions.labels(foreground, cornerNeighbors);
    }
    return labelArray(arg);
  }

  /** The labels of an image or a matrix as <code>[row][column]</code>, or <code>null</code>. */
  private static int[][] planeLabels(IExpr arg, boolean cornerNeighbors, EvalEngine engine) {
    if (!(arg instanceof ImageExpr) && arg.isMatrix() == null) {
      return null;
    }
    int[][][] labels = labelsOf(arg, cornerNeighbors, engine);
    return labels == null || labels.length != 1 ? null : labels[0];
  }

  /**
   * A label matrix or a label array of rank 3 of non-negative integers as
   * <code>[slice][row][column]</code>.
   */
  private static int[][][] labelArray(IExpr arg) {
    if (!arg.isList()) {
      return null;
    }
    IntArrayList dims = LinearAlgebraUtil.dimensions((IAST) arg);
    if (dims.size() == 2) {
      arg = F.list(arg);
    } else if (dims.size() != 3) {
      return null;
    }
    IAST array = (IAST) arg;
    int[][][] result = new int[array.argSize()][][];
    for (int z = 0; z < array.argSize(); z++) {
      IAST slice = (IAST) array.get(z + 1);
      result[z] = new int[slice.argSize()][];
      for (int y = 0; y < slice.argSize(); y++) {
        IAST row = (IAST) slice.get(y + 1);
        result[z][y] = new int[row.argSize()];
        for (int x = 0; x < row.argSize(); x++) {
          int label = row.get(x + 1).toIntDefault();
          if (label < 0) {
            return null;
          }
          result[z][y][x] = label;
        }
      }
    }
    return result;
  }

  /**
   * The image or the label matrix <code>arg</code> with the components which aren't kept set to
   * <code>0</code>. An image keeps its type and the pixels of the background, and a matrix the
   * labels of the other components.
   */
  private static @AllowNIL IExpr keep(IExpr arg, int[][] labels, IntPredicate kept) {
    if (!(arg instanceof ImageExpr)) {
      return F.matrix((i, j) -> F.ZZ(kept.test(labels[i][j]) ? labels[i][j] : 0), labels.length,
          labels[0].length);
    }
    ImageExpr image = (ImageExpr) arg;
    Raster result = image.raster().copy();
    for (int y = 0; y < result.height; y++) {
      for (int x = 0; x < result.width; x++) {
        if (labels[y][x] != 0 && !kept.test(labels[y][x])) {
          for (int c = 0; c < result.channels; c++) {
            result.set(x, y, c, 0.0);
          }
        }
      }
    }
    ImageExpr selected = ImageExpr.fromRaster(result, image.getOptions(), image.sampleType());
    return selected == null ? F.NIL : selected;
  }

  /** The number of arguments in front of the options. */
  private static int positional(IAST ast) {
    int n = ast.argSize();
    while (n > 1 && ast.get(n).isRuleAST()) {
      n--;
    }
    return n;
  }

  /**
   * The value of the only option <code>CornerNeighbors</code>, which is <code>True</code> by
   * default.
   *
   * @param from the position of the first option
   * @return <code>null</code> if there is another option
   */
  private static Boolean cornerNeighbors(IAST ast, int from) {
    boolean result = true;
    for (int i = from; i < ast.size(); i++) {
      if (ast.get(i).first() != S.CornerNeighbors) {
        return null;
      }
      result = !ast.get(i).second().isFalse();
    }
    return result;
  }

  /**
   * <code>ComponentMeasurements(labels, "Count")</code> - the rules <code>k -> n</code> of the
   * labels <code>k > 0</code> of a label matrix or a label array of rank 3 and the number
   * <code>n</code> of their elements, ordered by the label; <code>"Area"</code> is that number as a
   * real and <code>"EquivalentDiskRadius"</code> the radius of the disk of that area. A matrix also
   * has the <code>"Centroid"</code> and the <code>"BoundingBox"</code> of its components. An image
   * (or a 3D image) is labelled by its components first. A list of properties gives the list of
   * their values in each rule.
   */
  private static class ComponentMeasurements extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int[][][] labels = labelsOf(ast.arg1(), true, engine);
      if (labels == null) {
        return F.NIL;
      }
      boolean volume = ast.arg1() instanceof Image3DExpr
          || ast.arg1().isList() && ast.arg1().isMatrix() == null;
      IExpr properties = ast.arg2();
      IAST propertyList = properties.isList() ? (IAST) properties : F.list(properties);
      List<String> known = volume ? Component.PROPERTIES_3D : Component.PROPERTIES;
      if (!propertyList.forAll(p -> p.isString() && known.contains(p.toString()))) {
        return F.NIL;
      }
      Collection<Component> components = components(labels);
      IASTAppendable result = F.ListAlloc(components.size());
      for (Component component : components) {
        IAST values = propertyList.map(p -> component.property(p.toString()));
        result.append(
            F.Rule(F.ZZ(component.label), properties.isList() ? values : values.arg1()));
      }
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <code>SelectComponents(image, crit)</code> - the image with only those components for which
   * <code>crit</code> gives <code>True</code>, where <code>#Count</code> and the other properties
   * of <code>ComponentMeasurements</code> are the slots of the function <code>crit</code>. The
   * first argument may be a matrix of labels, too.
   *
   * <p>
   * <code>SelectComponents(image, property, crit)</code> applies <code>crit</code> to the value of
   * one property, or to the values of a list of them, and
   * <code>SelectComponents(image, property, n)</code> takes the <code>n</code> components with the
   * largest values, for a negative <code>n</code> those with the smallest ones. Of components with
   * equal values the one with the smaller label comes first.
   */
  private static class SelectComponents extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr rasterized = ImagePropertyFunctions.withRasterizedGraphics(ast, 1, engine);
      if (rasterized.isPresent()) {
        return rasterized;
      }
      final int args = positional(ast);
      final Boolean corners = cornerNeighbors(ast, args + 1);
      if (args < 2 || args > 3 || corners == null) {
        return F.NIL;
      }
      final int[][] labels = planeLabels(ast.arg1(), corners, engine);
      if (labels == null) {
        return F.NIL;
      }
      final Collection<Component> components = components(new int[][][] {labels});
      final Set<Integer> selected;
      if (args == 2) {
        selected = new HashSet<Integer>();
        for (Component component : components) {
          IASTAppendable properties = F.ListAlloc(Component.PROPERTIES.size());
          for (String name : Component.PROPERTIES) {
            properties.append(F.Rule(F.stringx(name), component.property(name)));
          }
          if (engine.evalTrue(F.unaryAST1(ast.arg2(), F.assoc(properties)))) {
            selected.add(component.label);
          }
        }
      } else {
        selected = select(components, ast.arg2(), ast.arg3(), engine);
      }
      return selected == null ? F.NIL : keep(ast.arg1(), labels, selected::contains);
    }

    /** @return <code>null</code> if the arguments aren't valid */
    private static Set<Integer> select(Collection<Component> components, IExpr property,
        IExpr criterion, EvalEngine engine) {
      final IAST names = property.isList() ? (IAST) property : F.list(property);
      if (!names.forAll(p -> p.isString() && Component.PROPERTIES.contains(p.toString()))) {
        return null;
      }
      final Set<Integer> selected = new HashSet<Integer>();
      if (!criterion.isNumber()) {
        for (Component component : components) {
          IASTAppendable test = F.ast(criterion, names.argSize());
          names.forEach(p -> test.append(component.property(p.toString())));
          if (engine.evalTrue(test)) {
            selected.add(component.label);
          }
        }
        return selected;
      }
      final int n = criterion.toIntDefault();
      final String name = names.arg1().toString();
      if (F.isNotPresent(n) || names.argSize() != 1 || "BoundingBox".equals(name)
          || "Centroid".equals(name)) {
        return null;
      }
      final List<Component> ordered = new ArrayList<Component>(components);
      Comparator<Component> byValue =
          Comparator.comparingDouble(component -> component.property(name).evalf());
      ordered.sort(n < 0 ? byValue : byValue.reversed());
      for (int i = 0; i < Math.min(ordered.size(), Math.abs((long) n)); i++) {
        selected.add(ordered.get(i).label);
      }
      return selected;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }
  }

  /**
   * <code>DeleteSmallComponents(image)</code> - the image with its small components set to black:
   * those smaller than the mean size of its components, or
   * <code>DeleteSmallComponents(image, n)</code> those of at most <code>n</code> pixels.
   * <code>DeleteSmallComponents(labels, n)</code> sets the small components of a matrix of integer
   * labels to <code>0</code>; without <code>n</code> it stays as it is.
   */
  private static class DeleteSmallComponents extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr rasterized = ImagePropertyFunctions.withRasterizedGraphics(ast, 1, engine);
      if (rasterized.isPresent()) {
        return rasterized;
      }
      double limit = 0.0;
      if (ast.isAST2()) {
        limit = ast.arg2().toIntDefault();
        if (limit < 0) {
          return F.NIL;
        }
      }
      final int[][] labels = planeLabels(ast.arg1(), true, engine);
      if (labels == null) {
        return F.NIL;
      }
      final Collection<Component> components = components(new int[][][] {labels});
      if (ast.isAST1() && ast.arg1() instanceof ImageExpr) {
        double mean = components.stream().mapToInt(c -> c.count).average().orElse(0.0);
        // sizes below the mean
        limit = Math.ceil(mean) - 1.0;
      }
      final Set<Integer> large = new HashSet<Integer>();
      for (Component component : components) {
        if (component.count > limit) {
          large.add(component.label);
        }
      }
      return keep(ast.arg1(), labels, large::contains);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>DeleteBorderComponents(image)</code> - the image with the components which reach its
   * border set to black. <code>DeleteBorderComponents(labels)</code> sets the labels on the border
   * of a matrix to <code>0</code> everywhere. Pixels which only touch at a corner are connected
   * unless <code>CornerNeighbors -> False</code> is given.
   */
  private static class DeleteBorderComponents extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr rasterized = ImagePropertyFunctions.withRasterizedGraphics(ast, 1, engine);
      if (rasterized.isPresent()) {
        return rasterized;
      }
      final Boolean corners = cornerNeighbors(ast, positional(ast) + 1);
      if (positional(ast) != 1 || corners == null) {
        return F.NIL;
      }
      final int[][] labels = planeLabels(ast.arg1(), corners, engine);
      if (labels == null) {
        return F.NIL;
      }
      final int height = labels.length;
      final int width = labels[0].length;
      final Set<Integer> border = new HashSet<Integer>();
      for (int y = 0; y < height; y++) {
        border.add(labels[y][0]);
        border.add(labels[y][width - 1]);
      }
      for (int x = 0; x < width; x++) {
        border.add(labels[0][x]);
        border.add(labels[height - 1][x]);
      }
      return keep(ast.arg1(), labels, label -> !border.contains(label));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private ComponentFunctions() {}
}
