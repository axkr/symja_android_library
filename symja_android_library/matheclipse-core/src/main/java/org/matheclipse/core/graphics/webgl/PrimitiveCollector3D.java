package org.matheclipse.core.graphics.webgl;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.AxisScaling;
import org.matheclipse.core.graphics.GraphicsOptions;
import org.matheclipse.core.graphics.IntervalMarkerType;
import org.matheclipse.core.graphics.PlotWrapper;
import org.matheclipse.core.graphics.UncertainValue;
import org.matheclipse.core.graphics.svg.ColorUtil;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.manipulate.Dynamics;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Walks a {@code Graphics3D} primitive tree and writes one JSON element per primitive.
 *
 * <p>
 * The walk carries three things that a primitive needs but does not itself contain: the directives
 * in force ({@link Style3D}), the vertex pool of an enclosing {@code GraphicsComplex}, and the
 * transformation an enclosing {@code Rotate}/{@code Translate}/{@code Scale} imposes. Directives
 * are scoped by cloning the style on entry to a list, so a colour set inside a sublist does not
 * leak out of it.
 *
 * <p>
 * Coordinates are written in data space. The renderer is responsible for framing, so anything that
 * depends on the size of the scene ({@code PointSize}, dash lengths, arrowheads) is written as a
 * fraction and resolved there.
 */
public final class PrimitiveCollector3D {

  /** The vertex pool of an enclosing {@code GraphicsComplex}. */
  static final class ComplexContext {
    final IAST points;
    final IAST vertexColors;
    final IAST vertexNormals;
    /**
     * Whether the complex draws a surface. A line in such a complex lies on it - its rim, its
     * mesh, the levels of its mesh functions - which is how Mathematica writes those lines.
     */
    final boolean hasSurface;

    ComplexContext(IAST points, IAST vertexColors, IAST vertexNormals, boolean hasSurface) {
      this.points = points;
      this.vertexColors = vertexColors;
      this.vertexNormals = vertexNormals;
      this.hasSurface = hasSurface;
    }

    /** The coordinate an index refers to, or {@code null} when it is out of range. */
    double[] point(int index) {
      if (points == null || index < 1 || index >= points.size()) {
        return null;
      }
      return GraphicsOptions3D.vector(points.get(index));
    }
  }

  private final ArrayNode elements;
  private final AxisScaling[] scaling;
  /** Total number of vertices written, used to keep a pathological expression from exploding. */
  private int vertexBudget = 4_000_000;

  /** The extent of the data, which the renderer frames the scene and the box against. */
  public final Bounds3D bounds = new Bounds3D();

  /** The opacity an interval band is drawn with, times that of its colour. */
  private static final double BAND_OPACITY = 0.3;

  /** The radius of an interval tube, as a fraction of the scene diagonal. */
  private static final double TUBE_FRACTION = 0.004;

  /** {@code IntervalMarkers}: how uncertain coordinates of points and lines are marked. */
  private IntervalMarkerType intervalMarkers = IntervalMarkerType.BARS;
  /** {@code IntervalMarkersStyle}, or {@code null} for the style of the marked primitive. */
  private IExpr intervalMarkersStyle = null;

  /**
   * While a {@code Point} or {@code Line} is read, per group (a line segment) the points with
   * {centre, lower, upper} per axis; {@code null} otherwise.
   */
  private List<List<double[][]>> markerGroups;

  /** The tubes of {@code IntervalMarkers -> "Tubes"}, sized by {@link #finishIntervalMarkers()}. */
  private final List<ObjectNode> intervalTubes = new ArrayList<>();

  public PrimitiveCollector3D(ArrayNode elements, AxisScaling[] scaling) {
    this.elements = elements;
    this.scaling = scaling;
  }

  /**
   * Apply a {@code BaseStyle} to the style the contents will start from.
   *
   * <p>
   * It is only a starting point: a directive the contents carry themselves is applied afterwards
   * and wins, which is what makes {@code BaseStyle} the default rather than an override.
   */
  public void applyBaseStyle(IExpr expr, Style3D style) {
    applyDirective(expr, style);
  }

  public void collect(IExpr expr, Style3D style) {
    process(expr, style, null, Transform3D.IDENTITY);
  }

  /** Record a corner of a clipped polygon in the data extent: on a limited axis the box ends it. */
  private void trackInBox(double[] point) {
    final double[] p = point.clone();
    for (int axis = 0; axis < 3; axis++) {
      if (clipBox[axis] != null && Double.isFinite(p[axis])) {
        p[axis] = Math.max(clipBox[axis][0], Math.min(clipBox[axis][1], p[axis]));
      }
    }
    bounds.add(p);
  }

  /** Whether a point lies in the box of an explicit <code>PlotRange</code>. */
  private boolean isInBox(double[] p) {
    for (int axis = 0; axis < 3; axis++) {
      if (clipBox[axis] != null
          && !(p[axis] >= clipBox[axis][0] && p[axis] <= clipBox[axis][1])) {
        return false;
      }
    }
    return true;
  }

  /** Record a point in the data extent, after the transformation in force has been applied. */
  private void track(double[] point, Transform3D transform) {
    bounds.add(transform.isIdentity() ? point : transform.apply(point));
  }

  private void trackBall(double[] center, double radius, Transform3D transform) {
    double[] c = transform.isIdentity() ? center : transform.apply(center);
    bounds.addBall(c, radius * transform.maxScale());
  }

  // ---------------------------------------------------------------- tree walk

  private void process(IExpr expr, Style3D style, ComplexContext context, Transform3D transform) {
    if (expr.isBuiltInSymbol()) {
      applySymbolDirective((IBuiltInSymbol) expr, style);
      return;
    }
    if (!expr.isAST()) {
      return;
    }
    IExpr shown = Dynamics.primitivesNow(expr);
    if (shown.isPresent()) {
      // Dynamic[primitives] draws what the primitives are now
      process(shown, style, context, transform);
      return;
    }
    IAST ast = (IAST) expr;
    IExpr headExpr = ast.head();
    if (!headExpr.isBuiltInSymbol()) {
      return;
    }
    int id = ((IBuiltInSymbol) headExpr).ordinal();

    switch (id) {
      case ID.List:
      case ID.GraphicsGroup: {
        // a sublist scopes its directives
        Style3D scoped = style.clone();
        for (int i = 1; i <= ast.argSize(); i++) {
          process(ast.get(i), scoped, context, transform);
        }
        return;
      }
      case ID.Style: {
        Style3D scoped = style.clone();
        for (int i = 2; i <= ast.argSize(); i++) {
          applyDirective(ast.get(i), scoped);
        }
        if (ast.argSize() >= 1) {
          process(ast.arg1(), scoped, context, transform);
        }
        return;
      }
      case ID.Directive: {
        for (int i = 1; i <= ast.argSize(); i++) {
          applyDirective(ast.get(i), style);
        }
        return;
      }
      case ID.Tooltip: {
        if (ast.argSize() >= 1) {
          // the style is cloned rather than shared: a tooltip covers what it wraps and nothing
          // beside it, and passing the style through would leak the label onto later siblings
          Style3D scoped = style.clone();
          // Tooltip(expr) shows the expression itself
          scoped.tooltip =
              PlotWrapper.tooltipLabel(ast.argSize() >= 2 ? ast.arg2() : ast.arg1());
          process(ast.arg1(), scoped, context, transform);
        }
        return;
      }
      case ID.Annotation:
      case ID.Labeled:
      case ID.StatusArea:
      case ID.Mouseover: {
        // wrappers that carry no 3D appearance of their own
        if (ast.argSize() >= 1) {
          process(ast.arg1(), style, context, transform);
        }
        return;
      }
      case ID.BoundaryMeshRegion: {
        // drawn the way Show draws it: the region as a GraphicsComplex in its own scope
        IExpr complex = org.matheclipse.core.builtin.MeshFunctions.meshGraphicsComplex(ast,
            org.matheclipse.core.eval.EvalEngine.get());
        if (complex.isPresent()) {
          process(complex, style.clone(), context, transform);
        }
        return;
      }
      case ID.Raster3D: {
        // drawn as the voxels it stands for, each in its own colour
        IExpr voxels = org.matheclipse.core.graphics.Raster3DPrimitives.voxels(ast,
            org.matheclipse.core.eval.EvalEngine.get());
        if (voxels.isPresent()) {
          process(voxels, style.clone(), context, transform);
        }
        return;
      }
      case ID.GraphicsComplex: {
        if (ast.argSize() >= 2) {
          IAST pts = ast.arg1().isList() ? (IAST) ast.arg1() : null;
          IAST colors = optionList(ast, S.VertexColors);
          IAST normals = optionList(ast, S.VertexNormals);
          process(ast.arg2(), style.clone(),
              new ComplexContext(pts, colors, normals, containsPolygon(ast.arg2())), transform);
        }
        return;
      }
      case ID.Translate: {
        if (ast.argSize() == 0) {
          return;
        }
        double[] v = ast.argSize() >= 2 ? GraphicsOptions3D.vector(ast.arg2()) : null;
        Transform3D t = v == null ? transform : transform.times(Transform3D.translation(v));
        process(ast.arg1(), style.clone(), context, t);
        return;
      }
      case ID.Rotate: {
        if (ast.argSize() == 0) {
          return;
        }
        process(ast.arg1(), style.clone(), context, rotateTransform(ast, transform));
        return;
      }
      case ID.Scale: {
        if (ast.argSize() == 0) {
          return;
        }
        process(ast.arg1(), style.clone(), context, scaleTransform(ast, transform));
        return;
      }
      case ID.GeometricTransformation: {
        if (ast.argSize() == 0) {
          return;
        }
        Transform3D t = transform;
        if (ast.argSize() >= 2) {
          Transform3D parsed = Transform3D.fromExpr(ast.arg2());
          if (parsed != null) {
            t = transform.times(parsed);
          }
        }
        process(ast.arg1(), style.clone(), context, t);
        return;
      }
      default:
        break;
    }

    if (applyDirective(ast, style)) {
      return;
    }
    emitPrimitive(id, ast, style, context, transform);
  }

  // -------------------------------------------------------------- directives

  /** Apply {@code expr} as a directive; return true when it was one. */
  private boolean applyDirective(IExpr expr, Style3D style) {
    if (expr.isBuiltInSymbol()) {
      return applySymbolDirective((IBuiltInSymbol) expr, style);
    }
    if (!expr.isAST()) {
      return false;
    }
    IAST ast = (IAST) expr;
    if (!ast.head().isBuiltInSymbol()) {
      return false;
    }
    int id = ((IBuiltInSymbol) ast.head()).ordinal();
    if (ast.argSize() == 0) {
      switch (id) {
        case ID.Opacity:
        case ID.Thickness:
        case ID.AbsoluteThickness:
        case ID.PointSize:
        case ID.AbsolutePointSize:
        case ID.Dashing:
        case ID.AbsoluteDashing:
        case ID.Arrowheads:
          // a directive without its value changes nothing
          return true;
        default:
      }
    }
    switch (id) {
      case ID.RGBColor:
      case ID.Hue:
      case ID.GrayLevel:
      case ID.CMYKColor:
      case ID.XYZColor:
      case ID.LABColor:
      case ID.Lighter:
      case ID.Darker:
      case ID.Blend:
      case ID.LightDarkSwitched:
      case ID.ThemeColor:
      case ID.SystemColor: {
        Color c = ColorUtil.parse(ast);
        if (c != null) {
          style.color = c;
          style.colorSet = true;
          style.faceColor = null;
        }
        return true;
      }
      case ID.CapForm:
        // only None changes a solid: the other cap forms shape the ends of a line
        style.openEnded = ast.argSize() == 1 && ast.arg1().isNone();
        return true;
      case ID.ColorDataFunction: {
        Color c = ColorUtil.parse(ast);
        if (c != null) {
          style.color = c;
          style.colorSet = true;
        }
        return true;
      }
      case ID.Opacity: {
        if (ast.argSize() >= 2) {
          // Opacity[o, colour] denotes a colour rather than a directive
          Color c = ColorUtil.parse(ast);
          if (c != null) {
            style.color = c;
            style.colorSet = true;
            return true;
          }
        }
        style.opacity = clamp01(ColorUtil.dbl(ast.arg1(), 1.0));
        return true;
      }
      case ID.Thickness: {
        double points = GraphicsOptions3D.namedThicknessPoints(ast.arg1());
        style.thickness = Double.isNaN(points)
            ? Style3D.Size.ofScaled(ColorUtil.dbl(ast.arg1(), 0.002))
            : Style3D.Size.ofAbsolute(points);
        return true;
      }
      case ID.AbsoluteThickness:
        style.thickness = Style3D.Size.ofAbsolute(ColorUtil.dbl(ast.arg1(), 1.0));
        return true;
      case ID.PointSize:
        // PointSize(Large) takes the same sizes as a bare Large
        style.pointSize = Style3D.Size.ofScaled(namedPointSize(ast.arg1(), 0.01));
        return true;
      case ID.AbsolutePointSize:
        style.pointSize = Style3D.Size.ofAbsolute(ColorUtil.dbl(ast.arg1(), 3.0));
        return true;
      case ID.Dashing:
        style.dashing = dashPattern(ast.arg1(), 0.02);
        style.dashingScaled = true;
        return true;
      case ID.AbsoluteDashing:
        style.dashing = dashPattern(ast.arg1(), 3.0);
        style.dashingScaled = false;
        return true;
      case ID.EdgeForm:
        applyEdgeForm(ast, style);
        return true;
      case ID.FaceForm:
        if (ast.argSize() >= 1) {
          if (ast.arg1().isNone()) {
            style.faceColor = ColorUtil.TRANSPARENT;
          } else {
            Color c = GraphicsOptions3D.firstColor(ast.arg1());
            if (c != null) {
              style.faceColor = c;
            }
          }
          // FaceForm[front, back] gives the two sides of a surface their own colours, which is
          // what makes the inside of an open shape read differently from the outside
          style.backFaceColor =
              ast.argSize() >= 2 ? GraphicsOptions3D.firstColor(ast.arg2()) : null;
        }
        return true;
      case ID.Specularity: {
        IExpr arg = ast.argSize() >= 1 ? ast.arg1() : S.Automatic;
        Color c = ColorUtil.parse(arg);
        if (c != null) {
          // a colour specularity contributes its brightness as the highlight strength
          style.specularity = (c.getRed() + c.getGreen() + c.getBlue()) / (3.0 * 255.0);
        } else {
          style.specularity = clamp01(ColorUtil.dbl(arg, 0.5));
        }
        if (ast.argSize() >= 2) {
          style.specularExponent = Math.max(1.0, ColorUtil.dbl(ast.arg2(), 30.0));
        }
        return true;
      }
      case ID.Glow: {
        if (ast.argSize() == 0 || ast.arg1().isNone()) {
          style.glow = null;
        } else {
          Color c = ColorUtil.parse(ast.arg1());
          style.glow = c;
        }
        return true;
      }
      case ID.Arrowheads: {
        double size = arrowheadSize(ast.arg1());
        if (!Double.isNaN(size)) {
          style.arrowheadSize = size;
        }
        return true;
      }
      case ID.Directive:
      case ID.List: {
        // A directive may hold another one. That happens whenever a plot has a style of its own to
        // apply and the call supplied one too: the plot wraps both together, and the user's arrives
        // as a Directive nested inside the plot's. Falling through to the default here dropped the
        // inner one whole - so ContourStyle -> Directive[FaceForm[...], Specularity[...]] lost its
        // FaceForm and the surface stayed the default white, while the plot's own specularity,
        // sitting at the outer level, was the one that survived.
        boolean applied = false;
        for (int i = 1; i <= ast.argSize(); i++) {
          applied |= applyDirective(ast.get(i), style);
        }
        return applied;
      }
      case ID.Rule:
      case ID.RuleDelayed:
        if (ast.argSize() == 2 && ast.arg1() == S.Lighting) {
          style.lights = Lighting3D.ofSurface(ast.arg2());
          return true;
        }
        return applyFontRule(ast, style);
      default:
        return false;
    }
  }

  /** The font options <code>Style</code> takes as rules, as the 2D pipeline reads them. */
  private static boolean applyFontRule(IAST rule, Style3D style) {
    if (rule.argSize() != 2 || !rule.arg1().isBuiltInSymbol()) {
      return false;
    }
    IExpr value = rule.arg2();
    switch (((IBuiltInSymbol) rule.arg1()).ordinal()) {
      case ID.FontColor: {
        Color c = ColorUtil.parse(value);
        if (c != null) {
          style.textColor = c;
        }
        return true;
      }
      case ID.FontSize:
        style.fontSize = GraphicsOptions.fontSizeOf(value, style.fontSize);
        return true;
      case ID.FontFamily:
        style.fontFamily = unquote(value);
        return true;
      case ID.FontWeight:
        style.fontWeight =
            unquote(value).toLowerCase(Locale.US).contains("bold") ? "bold" : "normal";
        return true;
      case ID.FontSlant: {
        String slant = unquote(value).toLowerCase(Locale.US);
        style.fontStyle =
            slant.contains("italic") || slant.contains("oblique") ? "italic" : "normal";
        return true;
      }
      default:
        return false;
    }
  }

  /**
   * The point size a size name stands for, as a fraction of the picture width, or the number
   * <code>value</code> itself.
   */
  private static double namedPointSize(IExpr value, double defaultValue) {
    if (value.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) value).ordinal()) {
        case ID.Tiny:
          return 0.005;
        case ID.Small:
          return 0.008;
        case ID.Medium:
          return 0.012;
        case ID.Large:
          return 0.018;
        default:
          return defaultValue;
      }
    }
    return ColorUtil.dbl(value, defaultValue);
  }


  private static String unquote(IExpr value) {
    return value.toString().replace("\"", "");
  }

  private boolean applySymbolDirective(IBuiltInSymbol symbol, Style3D style) {
    Color named = ColorUtil.named(symbol);
    if (named != null) {
      style.color = named;
      style.colorSet = true;
      style.faceColor = null;
      return true;
    }
    switch (symbol.ordinal()) {
      case ID.Thin:
        style.thickness = Style3D.Size.ofAbsolute(1.0);
        return true;
      case ID.Thick:
        style.thickness = Style3D.Size.ofAbsolute(2.0);
        return true;
      case ID.Dashed:
        style.dashing = new double[] {0.02, 0.02};
        style.dashingScaled = true;
        return true;
      case ID.Dotted:
        style.dashing = new double[] {0.002, 0.012};
        style.dashingScaled = true;
        return true;
      case ID.DotDashed:
        style.dashing = new double[] {0.002, 0.012, 0.02, 0.012};
        style.dashingScaled = true;
        return true;
      case ID.Tiny:
      case ID.Small:
      case ID.Medium:
      case ID.Large:
        style.pointSize = Style3D.Size.ofScaled(namedPointSize(symbol, 0.01));
        return true;
      case ID.Bold:
        style.fontWeight = "bold";
        return true;
      case ID.Italic:
        style.fontStyle = "italic";
        return true;
      case ID.Plain:
        style.fontWeight = "normal";
        style.fontStyle = "normal";
        return true;
      default:
        return false;
    }
  }

  private static void applyEdgeForm(IAST ast, Style3D style) {
    if (ast.argSize() == 0) {
      // EdgeForm[] means "no edge", the same as in 2D - it is how a plotted surface asks for a
      // clean skin
      style.showEdges = false;
      return;
    }
    IExpr arg = ast.arg1();
    if (arg.isNone() || arg.isFalse() || (arg.isList() && ((IAST) arg).argSize() == 0)) {
      style.showEdges = false;
      return;
    }
    style.showEdges = true;
    // the user asked for the edges themselves, not just the shape's creases
    style.edgeAngle = Style3D.EXPLICIT_EDGE_ANGLE;
    Color c = GraphicsOptions3D.firstColor(arg);
    if (c != null) {
      style.edgeColor = c;
      style.edgeOpacity = c.getAlpha() / 255.0;
    }
    // an Opacity written inside the EdgeForm fades the outline; one outside it tints the face
    // and leaves the outline alone
    double o = GraphicsOptions3D.firstOpacity(arg);
    if (!Double.isNaN(o)) {
      style.edgeOpacity = clamp01(o);
    }
    double t = GraphicsOptions3D.firstThickness(arg);
    if (!Double.isNaN(t)) {
      style.edgeThickness = t;
    }
  }

  private static double[] dashPattern(IExpr expr, double fallback) {
    if (expr.isList()) {
      IAST list = (IAST) expr;
      if (list.argSize() == 0) {
        return null;
      }
      double[] pattern = new double[list.argSize()];
      for (int i = 0; i < pattern.length; i++) {
        pattern[i] = Math.max(0.0, ColorUtil.dbl(list.get(i + 1), fallback));
      }
      return pattern;
    }
    if (expr.isNone()) {
      return null;
    }
    double d = ColorUtil.dbl(expr, fallback);
    return new double[] {d, d};
  }

  private static double arrowheadSize(IExpr expr) {
    if (expr.isNone()) {
      return 0.0;
    }
    if (expr.isList()) {
      IAST list = (IAST) expr;
      if (list.argSize() >= 1) {
        IExpr first = list.arg1();
        if (first.isList() && ((IAST) first).argSize() >= 1) {
          return Math.abs(ColorUtil.dbl(((IAST) first).arg1(), Double.NaN));
        }
        return Math.abs(ColorUtil.dbl(first, Double.NaN));
      }
      return Double.NaN;
    }
    return Math.abs(ColorUtil.dbl(expr, Double.NaN));
  }

  // -------------------------------------------------------------- primitives

  private void emitPrimitive(int id, IAST ast, Style3D style, ComplexContext context,
      Transform3D transform) {
    switch (id) {
      case ID.Polygon:
      case ID.Triangle:
        emitPolygon(ast, style, context, transform);
        break;
      case ID.Line:
        emitLine(ast, style, context, transform, false);
        break;
      case ID.Arrow:
        emitArrow(ast, style, context, transform);
        break;
      case ID.Point:
        emitPoint(ast, style, context, transform);
        break;
      case ID.Sphere:
      case ID.Ball:
        emitSphere(ast, style, context, transform);
        break;
      case ID.Cylinder:
        emitTwoPointSolid(ast, "Cylinder", style, context, transform, 1.0);
        break;
      case ID.Cone:
        emitTwoPointSolid(ast, "Cone", style, context, transform, 1.0);
        break;
      case ID.Cuboid:
        emitCuboid(ast, style, context, transform);
        break;
      case ID.Cube:
        emitPolyhedron(ast, "Cube", style, context, transform);
        break;
      case ID.Tetrahedron:
        emitPolyhedron(ast, "Tetrahedron", style, context, transform);
        break;
      case ID.Octahedron:
        emitPolyhedron(ast, "Octahedron", style, context, transform);
        break;
      case ID.Dodecahedron:
        emitPolyhedron(ast, "Dodecahedron", style, context, transform);
        break;
      case ID.Icosahedron:
        emitPolyhedron(ast, "Icosahedron", style, context, transform);
        break;
      case ID.Tube:
        emitTube(ast, style, context, transform);
        break;
      case ID.BSplineCurve:
        emitBSpline(ast, style, context, transform);
        break;
      case ID.BezierCurve:
        emitBezier(ast, style, context, transform);
        break;
      case ID.Text:
        emitText(ast, style, context, transform);
        break;
      default:
        break;
    }
  }

  /**
   * A polygon list, emitted as an indexed triangle mesh.
   *
   * <p>
   * When the polygons come from a {@code GraphicsComplex} the original vertex indices are kept, so
   * the {@code VertexNormals} and {@code VertexColors} that go with them stay aligned and shared
   * vertices stay shared. Raw coordinate polygons are welded on their coordinates instead, and the
   * colours and normals given for several of them may be a list for each polygon. Polygons without
   * normals are shaded facet by facet.
   */
  private void emitPolygon(IAST ast, Style3D style, ComplexContext context, Transform3D transform) {
    if (ast.argSize() < 1) {
      return;
    }
    IAST vertexColors = perVertex(optionList(ast, S.VertexColors));
    IAST vertexNormals = perVertex(optionList(ast, S.VertexNormals));

    // VertexColors -> None keeps the colours of the complex away from these faces
    final IExpr colorOption = option(ast, S.VertexColors);
    MeshBuilder mesh = new MeshBuilder(context, vertexColors, vertexNormals,
        colorOption == null || !colorOption.isNone());
    IExpr data = ast.arg1();
    for (IExpr face : faces(data, context)) {
      mesh.addFace(face);
    }
    if (mesh.indices.isEmpty()) {
      return;
    }
    final boolean clipped = clipBox != null && transform.isIdentity();
    if (clipped) {
      for (double[] p : mesh.points) {
        trackInBox(p);
      }
      mesh.clip(clipBox);
      if (mesh.indices.isEmpty()) {
        return;
      }
    }
    vertexBudget -= mesh.indices.size();
    if (vertexBudget < 0) {
      return;
    }

    ObjectNode node = newElement("Polygon", style, transform);
    node.put("color", rgb(style.effectiveFace()));
    node.put("opacity", style.alphaOf(style.effectiveFace()));
    ArrayNode points = node.putArray("points");
    for (double[] p : mesh.points) {
      points.add(p[0]).add(p[1]).add(p[2]);
      if (!clipped) {
        track(p, transform);
      }
    }
    ArrayNode indices = node.putArray("indices");
    for (int index : mesh.indices) {
      indices.add(index);
    }
    if (mesh.hasColors()) {
      node.put("color", 0xFFFFFF);
      ArrayNode colors = node.putArray("vertexColors");
      for (Color c : mesh.colors) {
        Color use = c == null ? style.effectiveFace() : c;
        colors.add(use.getRed() / 255.0).add(use.getGreen() / 255.0).add(use.getBlue() / 255.0);
      }
    }
    if (mesh.hasNormals()) {
      ArrayNode normals = node.putArray("vertexNormals");
      for (double[] n : mesh.normals) {
        if (n == null) {
          normals.add(0.0).add(0.0).add(0.0);
        } else {
          normals.add(n[0]).add(n[1]).add(n[2]);
        }
      }
    }
    writeSurfaceStyle(node, style);
  }

  /**
   * The box of an explicit <code>PlotRange</code>, one <code>{min, max}</code> per axis or
   * <code>null</code> for an axis which is not limited; <code>null</code> if there is none.
   */
  private double[][] clipBox;

  /** Lines, polygons and points are clipped to the explicit ranges of <code>plotRange</code>. */
  public void setClipBox(double[][] plotRange) {
    clipBox = null;
    if (plotRange == null) {
      return;
    }
    double[][] box = new double[3][];
    boolean limited = false;
    for (int i = 0; i < 3 && i < plotRange.length; i++) {
      box[i] = scaledRange(plotRange[i], scaling[i]);
      limited |= box[i] != null;
    }
    if (limited) {
      clipBox = box;
    }
  }

  /**
   * The part of an axis which an explicit <code>PlotRange</code> shows, in the coordinates after the
   * scaling, which are the ones of the elements and of the box.
   *
   * @param range the <code>{min, max}</code> as it was given, or <code>null</code>
   * @param scaling the scaling of the axis
   * @return the lower end first; an end which doesn't exist on the axis, like the one of a
   *         logarithmic axis at 0, is infinite. <code>null</code> if the axis isn't limited, or
   *         neither end exists
   */
  public static double[] scaledRange(double[] range, AxisScaling scaling) {
    if (range == null || range.length != 2 || !(range[0] < range[1])) {
      return null;
    }
    final double a = scaling.apply(range[0]);
    final double b = scaling.apply(range[1]);
    if (Double.isNaN(a) && Double.isNaN(b)) {
      return null;
    }
    if (Double.isNaN(a) || Double.isNaN(b)) {
      // the missing end is the lower one of the axis if the start of an increasing function is
      // missing, or the end of a decreasing one
      final double known = Double.isNaN(a) ? b : a;
      final boolean increasing = !(scaling.slope(Double.isNaN(a) ? range[1] : range[0]) < 0.0);
      return Double.isNaN(a) == increasing ? new double[] {Double.NEGATIVE_INFINITY, known}
          : new double[] {known, Double.POSITIVE_INFINITY};
    }
    return new double[] {Math.min(a, b), Math.max(a, b)};
  }

  /** How far outside a range something still belongs to it, as a part of the range. */
  private static final double RANGE_TOLERANCE = 1e-6;

  /**
   * How far outside a {@link #scaledRange(double[], AxisScaling) scaled range} something still
   * belongs to it: a rounding error must not remove what lies on a side of the box.
   */
  public static double tolerance(double[] range) {
    final double length = range[1] - range[0];
    if (Double.isFinite(length)) {
      return RANGE_TOLERANCE * length;
    }
    final double end = Double.isInfinite(range[0]) ? range[1] : range[0];
    return RANGE_TOLERANCE * (Double.isInfinite(end) ? 1.0 : Math.max(1.0, Math.abs(end)));
  }

  /** The point moved onto the sides of {@link #clipBox} which it misses by a rounding error. */
  private double[] snapped(double[] point) {
    double[] result = point;
    for (int axis = 0; axis < 3; axis++) {
      if (clipBox[axis] != null) {
        final double inside =
            Math.max(clipBox[axis][0], Math.min(clipBox[axis][1], point[axis]));
        if (inside != point[axis] && Math.abs(inside - point[axis]) <= tolerance(clipBox[axis])) {
          result = result == point ? point.clone() : result;
          result[axis] = inside;
        }
      }
    }
    return result;
  }

  /** The parts of the polylines inside {@link #clipBox}; a part which leaves the box ends there. */
  private List<List<double[]>> clipped(List<List<double[]>> polylines) {
    List<List<double[]>> result = new ArrayList<>();
    for (List<double[]> line : polylines) {
      List<double[]> current = new ArrayList<>();
      for (int i = 0; i + 1 < line.size(); i++) {
        double[] p = snapped(line.get(i));
        double[] q = snapped(line.get(i + 1));
        double t0 = 0.0;
        double t1 = 1.0;
        boolean visible = true;
        for (int axis = 0; axis < 3 && visible; axis++) {
          if (clipBox[axis] == null) {
            continue;
          }
          double d = q[axis] - p[axis];
          double lo = clipBox[axis][0] - p[axis];
          double hi = clipBox[axis][1] - p[axis];
          if (d == 0.0) {
            visible = lo <= 0.0 && hi >= 0.0;
          } else {
            double a = lo / d;
            double b = hi / d;
            t0 = Math.max(t0, Math.min(a, b));
            t1 = Math.min(t1, Math.max(a, b));
            visible = t0 <= t1;
          }
        }
        if (!visible || t0 == t1) {
          if (current.size() >= 2) {
            result.add(current);
          }
          current = new ArrayList<>();
          continue;
        }
        double[] from = t0 == 0.0 ? p : along(p, q, t0);
        double[] to = t1 == 1.0 ? q : along(p, q, t1);
        if (current.isEmpty() || t0 > 0.0) {
          if (current.size() >= 2) {
            result.add(current);
          }
          current = new ArrayList<>();
          current.add(from);
        }
        current.add(to);
        if (t1 < 1.0) {
          result.add(current);
          current = new ArrayList<>();
        }
      }
      if (current.size() >= 2) {
        result.add(current);
      }
    }
    return result;
  }

  /** The point between <code>p</code> and <code>q</code> at a part <code>t</code> of the way. */
  public static double[] along(double[] p, double[] q, double t) {
    return new double[] {p[0] + t * (q[0] - p[0]), p[1] + t * (q[1] - p[1]),
        p[2] + t * (q[2] - p[2])};
  }

  private void emitLine(IAST ast, Style3D style, ComplexContext context, Transform3D transform,
      boolean asArrow) {
    if (ast.argSize() < 1) {
      return;
    }
    List<List<double[]>> polylines;
    beginMarkers(ast.arg1());
    try {
      polylines = polylines(ast.arg1(), context);
    } finally {
      endMarkers(style, transform, true);
    }
    if (!asArrow && clipBox != null && transform.isIdentity()
        && optionList(ast, S.VertexColors) == null) {
      // an explicit PlotRange is a box: a line ends where it leaves it
      polylines = clipped(polylines);
    }
    if (polylines.isEmpty()) {
      return;
    }
    ObjectNode node = newElement(asArrow ? "Arrow" : "Line", style, transform);
    node.put("color", rgb(style.effectiveLine()));
    node.put("opacity", style.alphaOf(style.effectiveLine()));
    if (!asArrow && context != null && context.hasSurface) {
      // drawn on the surface of its complex: a renderer has to let it win against those faces
      node.put("onSurface", true);
    }
    writePolylines(node, polylines, transform);
    writeLineStyle(node, style);
    IAST vertexColors = optionList(ast, S.VertexColors);
    if (vertexColors != null) {
      ArrayNode colors = node.putArray("vertexColors");
      int written = 0;
      for (List<double[]> line : polylines) {
        for (int i = 0; i < line.size(); i++) {
          Color c =
              written + 1 < vertexColors.size() ? ColorUtil.parse(vertexColors.get(written + 1))
                  : null;
          Color use = c == null ? style.color : c;
          colors.add(use.getRed() / 255.0).add(use.getGreen() / 255.0).add(use.getBlue() / 255.0);
          written++;
        }
      }
      node.put("color", 0xFFFFFF);
    }
  }

  /** Whether the primitives of a complex hold a polygon anywhere among their groups. */
  private static boolean containsPolygon(IExpr primitives) {
    if (primitives.isAST(S.Polygon)) {
      return true;
    }
    if (primitives.isList() || primitives.isAST(S.Style) || primitives.isAST(S.Annotation)
        || primitives.isAST(S.Tooltip)) {
      IAST ast = (IAST) primitives;
      for (int i = 1; i < ast.size(); i++) {
        if (containsPolygon(ast.get(i))) {
          return true;
        }
      }
    }
    return false;
  }

  private void emitArrow(IAST ast, Style3D style, ComplexContext context, Transform3D transform) {
    if (ast.argSize() < 1) {
      return;
    }
    IExpr data = ast.arg1();
    // Arrow[Line[...]] and Arrow[Tube[...]] wrap the path they follow
    if (data.isAST(S.Line, 2) || data.isAST(S.Tube, 2) || data.isAST(S.Tube, 3)) {
      data = ((IAST) data).arg1();
    }
    List<List<double[]>> polylines = polylines(data, context);
    if (polylines.isEmpty()) {
      return;
    }
    ObjectNode node = newElement("Arrow", style, transform);
    node.put("color", rgb(style.effectiveLine()));
    node.put("opacity", style.alphaOf(style.effectiveLine()));
    writePolylines(node, polylines, transform);
    writeLineStyle(node, style);
    node.put("arrowheadSize", style.arrowheadSize);
    if (ast.argSize() >= 2) {
      double setback = ColorUtil.dbl(ast.arg2(), 0.0);
      if (Double.isFinite(setback) && setback != 0.0) {
        node.put("setback", setback);
      }
    }
  }

  private void emitPoint(IAST ast, Style3D style, ComplexContext context, Transform3D transform) {
    if (ast.argSize() < 1) {
      return;
    }
    List<double[]> points = new ArrayList<>();
    beginMarkers(ast.arg1());
    try {
      startMarkerGroup();
      collectPoints(ast.arg1(), context, points);
    } finally {
      endMarkers(style, transform, false);
    }
    IAST vertexColors = optionList(ast, S.VertexColors);
    if (clipBox != null && transform.isIdentity() && vertexColors == null) {
      points.replaceAll(this::snapped);
      points.removeIf(p -> !isInBox(p));
    }
    if (points.isEmpty()) {
      return;
    }
    ObjectNode node = newElement("Point", style, transform);
    node.put("color", rgb(style.effectiveLine()));
    node.put("opacity", style.alphaOf(style.effectiveLine()));
    ArrayNode array = node.putArray("points");
    for (double[] p : points) {
      array.add(p[0]).add(p[1]).add(p[2]);
      track(p, transform);
    }
    writeSize(node, "pointSize", style.pointSize);
    if (vertexColors != null) {
      ArrayNode colors = node.putArray("vertexColors");
      for (int i = 0; i < points.size(); i++) {
        Color c = i + 1 < vertexColors.size() ? ColorUtil.parse(vertexColors.get(i + 1)) : null;
        Color use = c == null ? style.color : c;
        colors.add(use.getRed() / 255.0).add(use.getGreen() / 255.0).add(use.getBlue() / 255.0);
      }
      node.put("color", 0xFFFFFF);
    }
  }

  private void emitSphere(IAST ast, Style3D style, ComplexContext context, Transform3D transform) {
    List<double[]> centers = new ArrayList<>();
    if (ast.argSize() == 0) {
      centers.add(new double[] {0, 0, 0});
    } else {
      collectPoints(ast.arg1(), context, centers);
    }
    if (centers.isEmpty()) {
      return;
    }
    IExpr radiusArg = ast.argSize() >= 2 ? ast.arg2() : null;
    if (radiusArg != null && radiusArg.isList()
        && ((IAST) radiusArg).argSize() == centers.size()) {
      // Sphere[{p1, p2, ...}, {r1, r2, ...}] gives each centre its own radius; a list whose
      // length does not match the centres is no radius at all, and every sphere is a unit one.
      // Centres sharing a radius stay one element, so a field of equal spheres is still one
      // instanced mesh.
      IAST radii = (IAST) radiusArg;
      Map<Radius, List<double[]>> byRadius = new LinkedHashMap<>();
      for (int i = 0; i < centers.size(); i++) {
        byRadius.computeIfAbsent(Radius.of(radii.get(i + 1)), r -> new ArrayList<>())
            .add(centers.get(i));
      }
      for (Map.Entry<Radius, List<double[]>> entry : byRadius.entrySet()) {
        emitSphereElement(entry.getValue(), entry.getKey(), style, transform);
      }
      return;
    }
    emitSphereElement(centers, Radius.of(radiusArg), style, transform);
  }

  /**
   * How big a sphere is: a length in the data's own units, or - written {@code Scaled[s]} - a
   * fraction of the scene's diagonal, which is only known once every primitive has been collected
   * and is therefore resolved by the renderer.
   */
  private static final class Radius {
    final double value;
    final boolean scaled;

    private Radius(double value, boolean scaled) {
      this.value = value;
      this.scaled = scaled;
    }

    static Radius of(IExpr expr) {
      if (expr != null && expr.isAST(S.Scaled, 2)) {
        return new Radius(ColorUtil.dbl(((IAST) expr).arg1(), 0.01), true);
      }
      return new Radius(expr == null ? 1.0 : ColorUtil.dbl(expr, 1.0), false);
    }

    @Override
    public boolean equals(Object other) {
      if (!(other instanceof Radius)) {
        return false;
      }
      Radius radius = (Radius) other;
      return scaled == radius.scaled
          && Double.doubleToLongBits(value) == Double.doubleToLongBits(radius.value);
    }

    @Override
    public int hashCode() {
      return Double.hashCode(value) * 31 + (scaled ? 1 : 0);
    }
  }

  private void emitSphereElement(List<double[]> centers, Radius radius, Style3D style,
      Transform3D transform) {
    ObjectNode node = newElement("Sphere", style, transform);
    node.put("color", rgb(style.effectiveFace()));
    node.put("opacity", style.alphaOf(style.effectiveFace()));
    node.put(radius.scaled ? "radiusScaled" : "radius", radius.value);
    ArrayNode array = node.putArray("centers");
    for (double[] c : centers) {
      array.add(c[0]).add(c[1]).add(c[2]);
      if (radius.scaled) {
        // a fraction of the diagonal cannot widen the very extent it is measured against, so only
        // the centre counts towards it - the same way a PointSize does
        track(c, transform);
      } else {
        trackBall(c, radius.value, transform);
      }
    }
    writeSurfaceStyle(node, style);
  }

  private void emitTwoPointSolid(IAST ast, String type, Style3D style, ComplexContext context,
      Transform3D transform, double defaultRadius) {
    double radius = ast.argSize() >= 2 ? ColorUtil.dbl(ast.arg2(), defaultRadius) : defaultRadius;
    List<double[]> axis = new ArrayList<>();
    if (ast.argSize() == 0) {
      axis.add(new double[] {0, 0, -1});
      axis.add(new double[] {0, 0, 1});
    } else {
      collectPoints(ast.arg1(), context, axis);
    }
    if (axis.size() < 2) {
      return;
    }
    // a list of more than two points describes a chain of segments
    for (int i = 0; i + 1 < axis.size(); i += 2) {
      ObjectNode node = newElement(type, style, transform);
      node.put("color", rgb(style.effectiveFace()));
      node.put("opacity", style.alphaOf(style.effectiveFace()));
      node.put("radius", radius);
      node.set("start", vector(axis.get(i)));
      node.set("end", vector(axis.get(i + 1)));
      if (style.openEnded) {
        node.put("openEnded", true);
      }
      trackBall(axis.get(i), radius, transform);
      trackBall(axis.get(i + 1), radius, transform);
      writeSurfaceStyle(node, style);
    }
  }

  private void emitCuboid(IAST ast, Style3D style, ComplexContext context, Transform3D transform) {
    double[] min;
    double[] max;
    if (ast.argSize() == 0) {
      min = new double[] {0, 0, 0};
      max = new double[] {1, 1, 1};
    } else {
      min = resolvePoint(ast.arg1(), context);
      if (min == null) {
        return;
      }
      if (ast.argSize() >= 2) {
        max = resolvePoint(ast.arg2(), context);
        if (max == null) {
          return;
        }
      } else {
        max = new double[] {min[0] + 1, min[1] + 1, min[2] + 1};
      }
    }
    ObjectNode node = newElement("Cuboid", style, transform);
    node.put("color", rgb(style.effectiveFace()));
    node.put("opacity", style.alphaOf(style.effectiveFace()));
    double[] lo = {Math.min(min[0], max[0]), Math.min(min[1], max[1]), Math.min(min[2], max[2])};
    double[] hi = {Math.max(min[0], max[0]), Math.max(min[1], max[1]), Math.max(min[2], max[2])};
    node.set("min", vector(lo));
    node.set("max", vector(hi));
    track(lo, transform);
    track(hi, transform);
    writeSurfaceStyle(node, style);
  }

  private void emitPolyhedron(IAST ast, String kind, Style3D style, ComplexContext context,
      Transform3D transform) {
    double[] center = {0, 0, 0};
    double scale = 1.0;
    if (ast.argSize() >= 1) {
      double[] c = resolvePoint(ast.arg1(), context);
      if (c != null) {
        center = c;
      } else {
        double s = ColorUtil.dbl(ast.arg1(), Double.NaN);
        if (!Double.isNaN(s)) {
          scale = s;
        }
      }
    }
    if (ast.argSize() >= 2) {
      double s = ColorUtil.dbl(ast.arg2(), Double.NaN);
      if (!Double.isNaN(s)) {
        scale = s;
      }
    }
    ObjectNode node = newElement("Polyhedron", style, transform);
    node.put("kind", kind);
    node.put("color", rgb(style.effectiveFace()));
    node.put("opacity", style.alphaOf(style.effectiveFace()));
    node.set("center", vector(center));
    node.put("scale", scale);
    trackBall(center, scale, transform);
    writeSurfaceStyle(node, style);
  }

  private void emitTube(IAST ast, Style3D style, ComplexContext context, Transform3D transform) {
    if (ast.argSize() < 1) {
      return;
    }
    double radius = ast.argSize() >= 2 ? ColorUtil.dbl(ast.arg2(), 0.02) : 0.02;
    IExpr geometry = ast.arg1();
    if (geometry.isAST(S.BSplineCurve) && geometry.argSize() == 0) {
      // a curve without control points has no tube
      return;
    }
    ObjectNode node = newElement("Tube", style, transform);
    node.put("color", rgb(style.effectiveFace()));
    node.put("opacity", style.alphaOf(style.effectiveFace()));
    node.put("radius", radius);
    writeSurfaceStyle(node, style);

    if (geometry.isAST(S.BSplineCurve)) {
      node.put("pathType", "BSpline");
      writeBSplineData(node, (IAST) geometry, context, transform, radius);
      return;
    }
    node.put("pathType", "CatmullRom");
    IExpr pointData = geometry.isAST(S.Line, 2) ? ((IAST) geometry).arg1() : geometry;
    List<List<double[]>> lines = polylines(pointData, context);
    if (lines.isEmpty()) {
      return;
    }
    if (lines.size() == 1 && isClosed(lines.get(0))) {
      // a path that returns to where it started is one closed tube, not a tube whose two ends
      // happen to touch: those ends would show as a seam across it
      List<double[]> loop = new ArrayList<>(lines.get(0));
      loop.remove(loop.size() - 1);
      lines = List.of(loop);
      node.put("closed", true);
    }
    writePolylines(node, lines, transform);
  }

  /** Whether a path of at least three distinct points ends where it starts. */
  private static boolean isClosed(List<double[]> path) {
    if (path.size() < 4) {
      return false;
    }
    double[] first = path.get(0);
    double[] last = path.get(path.size() - 1);
    double span = 0;
    for (double[] p : path) {
      for (int k = 0; k < 3; k++) {
        span = Math.max(span, Math.abs(p[k] - first[k]));
      }
    }
    for (int k = 0; k < 3; k++) {
      if (Math.abs(first[k] - last[k]) > 1e-9 * Math.max(1, span)) {
        return false;
      }
    }
    return true;
  }

  private void emitBSpline(IAST ast, Style3D style, ComplexContext context, Transform3D transform) {
    if (ast.argSize() < 1) {
      return;
    }
    ObjectNode node = newElement("BSplineCurve", style, transform);
    node.put("color", rgb(style.effectiveLine()));
    node.put("opacity", style.alphaOf(style.effectiveLine()));
    writeLineStyle(node, style);
    writeBSplineData(node, ast, context, transform, 0.0);
  }

  private void emitBezier(IAST ast, Style3D style, ComplexContext context, Transform3D transform) {
    if (ast.argSize() < 1) {
      return;
    }
    List<double[]> points = new ArrayList<>();
    collectPoints(ast.arg1(), context, points);
    if (points.size() < 2) {
      return;
    }
    ObjectNode node = newElement("BezierCurve", style, transform);
    node.put("color", rgb(style.effectiveLine()));
    node.put("opacity", style.alphaOf(style.effectiveLine()));
    writeLineStyle(node, style);
    ArrayNode array = node.putArray("points");
    for (double[] p : points) {
      array.add(p[0]).add(p[1]).add(p[2]);
      track(p, transform);
    }
  }

  private void emitText(IAST ast, Style3D style, ComplexContext context, Transform3D transform) {
    if (ast.argSize() < 2) {
      return;
    }
    double[] position = resolvePoint(ast.arg2(), context);
    if (position == null) {
      return;
    }
    ObjectNode node = newElement("Text", style, transform);
    node.put("text", GraphicsOptions3D.text(ast.arg1()));
    node.set("position", vector(position));
    track(position, transform);
    Color c = style.effectiveText();
    node.put("color", rgb(c));
    node.put("opacity", style.alphaOf(c));
    node.put("fontSize", style.fontSize);
    node.put("fontFamily", style.fontFamily);
    node.put("fontWeight", style.fontWeight);
    node.put("fontStyle", style.fontStyle);
    if (ast.argSize() >= 3 && ast.arg3().isList() && ((IAST) ast.arg3()).argSize() >= 2) {
      IAST offset = (IAST) ast.arg3();
      ArrayNode array = node.putArray("offset");
      array.add(ColorUtil.dbl(offset.arg1(), 0.0)).add(ColorUtil.dbl(offset.arg2(), 0.0));
    }
  }

  // ------------------------------------------------------------ shared parts

  private ObjectNode newElement(String type, Style3D style, Transform3D transform) {
    ObjectNode node = elements.addObject();
    node.put("type", type);
    if (style.tooltip != null && !style.tooltip.isEmpty()) {
      // one key here gives every element type a tooltip, the flat renderer included
      node.put("tooltip", style.tooltip);
    }
    if (!transform.isIdentity()) {
      ArrayNode matrix = node.putArray("matrix");
      for (double v : transform.columnMajor()) {
        matrix.add(v);
      }
    }
    return node;
  }

  private static void writeSurfaceStyle(ObjectNode node, Style3D style) {
    node.put("showMesh", style.showEdges);
    if (style.showEdges) {
      if (style.edgeColor != null) {
        node.put("edgeColor", rgb(style.edgeColor));
      }
      node.put("edgeOpacity", style.edgeOpacity);
      node.put("edgeThickness", style.edgeThickness);
      node.put("edgeAngle", style.edgeAngle);
    }
    if (style.backFaceColor != null) {
      node.put("backColor", rgb(style.backFaceColor));
    }
    if (!Double.isNaN(style.specularity)) {
      node.put("specularity", style.specularity);
      node.put("specularExponent", style.specularExponent);
    }
    if (style.lights != null) {
      Lighting3D.write(node.putArray("lights"), style.lights);
    }
    if (style.glow != null) {
      node.put("glow", rgb(style.glow));
    }
  }

  private static void writeLineStyle(ObjectNode node, Style3D style) {
    writeSize(node, "thickness", style.thickness);
    if (style.dashing != null && style.dashing.length > 0) {
      ArrayNode dash = node.putArray("dashing");
      for (double d : style.dashing) {
        dash.add(d);
      }
      node.put("dashingScaled", style.dashingScaled);
    }
    if (style.glow != null) {
      node.put("glow", rgb(style.glow));
    }
  }

  private static void writeSize(ObjectNode node, String name, Style3D.Size size) {
    if (size == null) {
      return;
    }
    if (size.isScaled()) {
      node.put(name + "Scaled", size.scaled);
    } else {
      node.put(name, size.absolute);
    }
  }

  private void writePolylines(ObjectNode node, List<List<double[]>> polylines,
      Transform3D transform) {
    ArrayNode array = node.putArray("polylines");
    for (List<double[]> line : polylines) {
      ArrayNode flat = array.addArray();
      for (double[] p : line) {
        flat.add(p[0]).add(p[1]).add(p[2]);
        track(p, transform);
      }
      vertexBudget -= line.size();
    }
  }

  private void writeBSplineData(ObjectNode node, IAST bspline, ComplexContext context,
      Transform3D transform, double radius) {
    List<double[]> points = new ArrayList<>();
    collectPoints(bspline.arg1(), context, points);
    for (double[] p : points) {
      // the curve stays inside the convex hull of its control points, so they bound it
      trackBall(p, radius, transform);
    }
    int degree = 3;
    IExpr optDegree = option(bspline, S.SplineDegree);
    if (optDegree != null) {
      degree = Math.max(1, optDegree.toIntDefault(3));
    }
    boolean closed = false;
    IExpr optClosed = option(bspline, S.SplineClosed);
    if (optClosed != null && optClosed.isTrue()) {
      closed = true;
    }
    if (closed && !points.isEmpty()) {
      for (int i = 0; i < degree && i < points.size(); i++) {
        points.add(points.get(i));
      }
    }
    degree = Math.min(degree, Math.max(1, points.size() - 1));

    ArrayNode array = node.putArray("points");
    for (double[] p : points) {
      array.add(p[0]).add(p[1]).add(p[2]);
    }
    node.put("degree", degree);
    node.put("closed", closed);

    double[] knots = null;
    IExpr optKnots = option(bspline, S.SplineKnots);
    if (optKnots != null && optKnots.isList()) {
      IAST list = (IAST) optKnots;
      knots = new double[list.argSize()];
      for (int i = 0; i < knots.length; i++) {
        knots[i] = ColorUtil.dbl(list.get(i + 1), i);
      }
    }
    if (knots == null) {
      knots = clampedKnots(points.size(), degree, closed);
    }
    ArrayNode knotArray = node.putArray("knots");
    for (double k : knots) {
      knotArray.add(k);
    }
    IExpr optWeights = option(bspline, S.SplineWeights);
    if (optWeights != null && optWeights.isList()) {
      IAST list = (IAST) optWeights;
      ArrayNode weights = node.putArray("weights");
      for (int i = 0; i < points.size(); i++) {
        weights.add(i + 1 < list.size() ? ColorUtil.dbl(list.get(i + 1), 1.0) : 1.0);
      }
    }
  }

  /** A uniform knot vector, clamped at both ends so the curve meets its first and last point. */
  private static double[] clampedKnots(int pointCount, int degree, boolean closed) {
    int n = Math.max(pointCount, degree + 1);
    double[] knots = new double[n + degree + 1];
    if (closed) {
      for (int i = 0; i < knots.length; i++) {
        knots[i] = i;
      }
      return knots;
    }
    int interior = n - degree;
    for (int i = 0; i <= degree; i++) {
      knots[i] = 0.0;
    }
    for (int i = 1; i < interior; i++) {
      knots[degree + i] = (double) i / interior;
    }
    for (int i = n; i < knots.length; i++) {
      knots[i] = 1.0;
    }
    return knots;
  }

  // --------------------------------------------------------- data extraction

  /**
   * The faces of a polygon specification. A single face is a flat list of coordinates or indices; a
   * multi face specification is a list of those.
   */
  private List<IExpr> faces(IExpr data, ComplexContext context) {
    if (!data.isList()) {
      return List.of();
    }
    IAST list = (IAST) data;
    if (list.argSize() == 0) {
      return List.of();
    }
    IExpr first = list.arg1();
    boolean multi;
    if (context != null) {
      // inside a GraphicsComplex a face is a list of integers, so a list of lists is multi face
      multi = first.isList();
    } else {
      multi = first.isList() && ((IAST) first).argSize() > 0 && ((IAST) first).arg1().isList();
    }
    return multi ? list.asArgsList() : List.of(list);
  }

  /** Split a line specification into its polylines. */
  private List<List<double[]>> polylines(IExpr data, ComplexContext context) {
    List<List<double[]>> result = new ArrayList<>();
    for (IExpr face : faces(data, context)) {
      List<double[]> line = new ArrayList<>();
      startMarkerGroup();
      collectPoints(face, context, line);
      if (line.size() >= 2) {
        result.add(line);
      }
    }
    return result;
  }

  /** Append every coordinate in {@code data}, resolving indices against the enclosing complex. */
  private void collectPoints(IExpr data, ComplexContext context, List<double[]> out) {
    if (!data.isList()) {
      double[] single = resolvePoint(data, context);
      if (single != null) {
        out.add(single);
      }
      return;
    }
    IAST list = (IAST) data;
    // A bare coordinate triple rather than a list of them. Inside a GraphicsComplex a list of
    // three integers is three vertex indices, not a point: Line[{1, 2, 3}] traces three vertices
    // of the pool, and reading it as the coordinate (1, 2, 3) collapsed every such line to a
    // single point, which then drew nothing at all.
    boolean ambiguous = context != null && isIndexList(list);
    double[] direct = ambiguous ? null : resolvePoint(list, context);
    if (direct != null) {
      out.add(direct);
      return;
    }
    for (int i = 1; i <= list.argSize(); i++) {
      IExpr entry = list.get(i);
      double[] point = resolvePoint(entry, context);
      if (point != null) {
        out.add(point);
      } else if (entry.isList()) {
        collectPoints(entry, context, out);
      }
    }
  }

  /** Whether every entry is an integer, which inside a complex means they are vertex indices. */
  private static boolean isIndexList(IAST list) {
    if (list.argSize() == 0) {
      return false;
    }
    for (int i = 1; i <= list.argSize(); i++) {
      if (!list.get(i).isInteger()) {
        return false;
      }
    }
    return true;
  }

  /** A single coordinate: a numeric triple, or an index into the enclosing complex. */
  private double[] resolvePoint(IExpr expr, ComplexContext context) {
    if (context != null && expr.isInteger()) {
      double[] point = context.point(expr.toIntDefault(0));
      return point == null ? null : applyScaling(point);
    }
    double[] v = GraphicsOptions3D.vector(expr);
    if (v == null) {
      return null;
    }
    double[] scaled = applyScaling(v);
    if (markerGroups != null && !markerGroups.isEmpty()) {
      recordMarker((IAST) expr, scaled);
    }
    return scaled;
  }

  // -------------------------------------------------------- interval markers

  /**
   * Record the limits of each coordinate of a point about to be drawn, scaled like the point.
   * Every point is recorded, certain ones with limits at the centre, so a band runs through them.
   */
  private void recordMarker(IAST point, double[] centre) {
    if (!Double.isFinite(centre[0]) || !Double.isFinite(centre[1])
        || !Double.isFinite(centre[2])) {
      return;
    }
    double[][] marker = new double[3][];
    for (int i = 0; i < 3; i++) {
      UncertainValue u = UncertainValue.of(point.get(i + 1));
      if (u == null) {
        marker[i] = new double[] {centre[i], centre[i], centre[i]};
      } else {
        double lo = scaling[i].apply(u.lo);
        double hi = scaling[i].apply(u.hi);
        if (!Double.isFinite(lo) || !Double.isFinite(hi)) {
          lo = hi = centre[i];
        }
        marker[i] = new double[] {centre[i], Math.min(lo, hi), Math.max(lo, hi)};
      }
    }
    markerGroups.get(markerGroups.size() - 1).add(marker);
  }

  /** Set the {@code IntervalMarkers} and {@code IntervalMarkersStyle} options. */
  public void setIntervalMarkers(IExpr markers, IExpr style) {
    if (markers != null) {
      intervalMarkers = IntervalMarkerType.of(markers);
    }
    if (style != null) {
      intervalMarkersStyle = style.isAutomatic() || style.isNone() ? null : style;
    }
  }

  /**
   * Start recording the uncertain coordinates of a {@code Point} or {@code Line}. Only data that
   * contains an uncertain form is recorded; an index into a {@code GraphicsComplex} never is.
   */
  private void beginMarkers(IExpr data) {
    markerGroups = null;
    if (intervalMarkers != IntervalMarkerType.NONE
        && data.has(x -> x.isAST() && UncertainValue.isUncertain(x), false)) {
      markerGroups = new ArrayList<>();
    }
  }

  private void startMarkerGroup() {
    if (markerGroups != null) {
      markerGroups.add(new ArrayList<>());
    }
  }

  private static boolean hasExtent(double[] axis) {
    return axis[1] < axis[0] || axis[2] > axis[0];
  }

  /** Emit the markers recorded since {@link #beginMarkers}, as lines, tubes or bands. */
  private void endMarkers(Style3D style, Transform3D transform, boolean connected) {
    List<List<double[][]>> groups = markerGroups;
    markerGroups = null;
    if (groups == null) {
      return;
    }
    Style3D markerStyle = style.clone();
    if (intervalMarkersStyle != null) {
      applyDirective(intervalMarkersStyle, markerStyle);
    }
    List<List<double[]>> bars = new ArrayList<>();
    for (List<double[][]> group : groups) {
      if (intervalMarkers == IntervalMarkerType.BANDS && connected && group.size() >= 2
          && emitBand(group, markerStyle, transform)) {
        continue;
      }
      for (double[][] m : group) {
        for (int axis = 0; axis < 3; axis++) {
          if (hasExtent(m[axis])) {
            double[] lo = new double[] {m[0][0], m[1][0], m[2][0]};
            double[] hi = lo.clone();
            lo[axis] = m[axis][1];
            hi[axis] = m[axis][2];
            List<double[]> bar = new ArrayList<>(2);
            bar.add(lo);
            bar.add(hi);
            bars.add(bar);
          }
        }
      }
    }
    if (bars.isEmpty()) {
      return;
    }
    if (intervalMarkers == IntervalMarkerType.TUBES) {
      // coloured like the points and lines they mark, not with the default face colour
      Color tube = markerStyle.effectiveLine();
      ObjectNode node = newElement("Tube", markerStyle, transform);
      node.put("color", rgb(tube));
      node.put("opacity", markerStyle.alphaOf(tube));
      // sized from the whole scene by finishIntervalMarkers()
      node.put("radius", 0.0);
      node.put("pathType", "CatmullRom");
      writeSurfaceStyle(node, markerStyle);
      writePolylines(node, bars, transform);
      intervalTubes.add(node);
      return;
    }
    ObjectNode node = newElement("Line", markerStyle, transform);
    node.put("color", rgb(markerStyle.effectiveLine()));
    node.put("opacity", markerStyle.alphaOf(markerStyle.effectiveLine()));
    writePolylines(node, bars, transform);
    writeLineStyle(node, markerStyle);
  }

  /**
   * A translucent strip between the lower and the upper z limits along a line; {@code false} when
   * no point of the line is uncertain in z, which leaves it to the bars.
   */
  private boolean emitBand(List<double[][]> group, Style3D style, Transform3D transform) {
    boolean any = false;
    for (double[][] m : group) {
      any |= hasExtent(m[2]);
    }
    if (!any) {
      return false;
    }
    Style3D band = style.clone();
    band.showEdges = false;
    // the colour of the line the band belongs to, as in 2D, not the default face colour
    band.faceColor = style.effectiveLine();
    ObjectNode node = newElement("Polygon", band, transform);
    Color face = band.effectiveFace();
    node.put("color", rgb(face));
    node.put("opacity", BAND_OPACITY * band.alphaOf(face));
    ArrayNode points = node.putArray("points");
    for (double[][] m : group) {
      double[] lower = {m[0][0], m[1][0], m[2][1]};
      double[] upper = {m[0][0], m[1][0], m[2][2]};
      points.add(lower[0]).add(lower[1]).add(lower[2]);
      points.add(upper[0]).add(upper[1]).add(upper[2]);
      track(lower, transform);
      track(upper, transform);
    }
    ArrayNode indices = node.putArray("indices");
    for (int i = 0; i + 1 < group.size(); i++) {
      int l0 = 2 * i;
      int u0 = l0 + 1;
      int l1 = l0 + 2;
      int u1 = l0 + 3;
      indices.add(l0).add(l1).add(u1);
      indices.add(l0).add(u1).add(u0);
    }
    writeSurfaceStyle(node, band);
    return true;
  }

  /**
   * Size the tubes of {@code IntervalMarkers -> "Tubes"} from the extent of the whole scene, which
   * is only known once every primitive has been collected.
   */
  public void finishIntervalMarkers() {
    double radius = TUBE_FRACTION * bounds.diagonal();
    for (ObjectNode tube : intervalTubes) {
      tube.put("radius", radius);
    }
  }

  private double[] applyScaling(double[] v) {
    return new double[] {scaling[0].apply(v[0]), scaling[1].apply(v[1]), scaling[2].apply(v[2])};
  }

  /** Assembles an indexed triangle mesh out of polygon faces. */
  private final class MeshBuilder {
    final List<double[]> points = new ArrayList<>();
    final List<Color> colors = new ArrayList<>();
    final List<double[]> normals = new ArrayList<>();
    final List<Integer> indices = new ArrayList<>();

    private final ComplexContext context;
    private final IAST localColors;
    private final IAST localNormals;
    /** Whether a vertex without a colour of its own takes the one of the complex. */
    private final boolean complexColors;
    /** Complex vertex index to mesh vertex index, so shared vertices stay shared. */
    private final Map<Integer, Integer> byComplexIndex = new HashMap<>();
    /** Rounded coordinate key to mesh vertex index, used when there is no complex to index into. */
    private final Map<String, Integer> byCoordinate = new HashMap<>();
    private boolean anyColor = false;
    private boolean anyNormal = false;
    private int localVertex = 0;
    /** See {@link #isMirrored()}, <code>null</code> before it is known. */
    private Boolean mirrored = null;

    MeshBuilder(ComplexContext context, IAST localColors, IAST localNormals,
        boolean complexColors) {
      this.complexColors = complexColors;
      this.context = context;
      this.localColors = localColors;
      this.localNormals = localNormals;
    }

    boolean hasColors() {
      return anyColor;
    }

    boolean hasNormals() {
      return anyNormal;
    }

    /** Whether the scaling turns the faces round, which have to fit to their normals. */
    private boolean isMirrored() {
      if (mirrored == null && !points.isEmpty()) {
        final double[] p = points.get(0);
        mirrored = !AxisScaling.isIdentity(scaling) && AxisScaling.isMirrored(scaling, new double[] {
            scaling[0].invert(p[0]), scaling[1].invert(p[1]), scaling[2].invert(p[2])});
      }
      return mirrored != null && mirrored;
    }

    void addFace(IExpr face) {
      if (!face.isList()) {
        return;
      }
      IAST list = (IAST) face;
      List<Integer> corners = new ArrayList<>();
      for (int i = 1; i <= list.argSize(); i++) {
        int index = vertexOf(list.get(i));
        if (index >= 0) {
          corners.add(index);
        }
      }
      if (isMirrored()) {
        java.util.Collections.reverse(corners);
      }
      // fan triangulation, which is exact for the convex faces every plot builtin emits
      for (int i = 1; i + 1 < corners.size(); i++) {
        indices.add(corners.get(0));
        indices.add(corners.get(i));
        indices.add(corners.get(i + 1));
      }
    }

    private int vertexOf(IExpr entry) {
      int position = localVertex++;
      if (context != null && entry.isInteger()) {
        int complexIndex = entry.toIntDefault(0);
        Integer existing = byComplexIndex.get(complexIndex);
        if (existing != null) {
          return existing;
        }
        double[] point = context.point(complexIndex);
        if (point == null) {
          return -1;
        }
        int index = add(applyScaling(point));
        byComplexIndex.put(complexIndex, index);
        attach(index, position, complexIndex, point);
        return index;
      }
      double[] point = GraphicsOptions3D.vector(entry);
      if (point == null) {
        return -1;
      }
      double[] scaled = applyScaling(point);
      String key = coordinateKey(scaled);
      Integer existing = byCoordinate.get(key);
      if (existing != null) {
        return existing;
      }
      int index = add(scaled);
      byCoordinate.put(key, index);
      attach(index, position, -1, point);
      return index;
    }

    private int add(double[] point) {
      points.add(point);
      colors.add(null);
      normals.add(null);
      return points.size() - 1;
    }

    /**
     * Cut the triangles at the sides of a box. A cut edge gets a corner with the colour and the
     * normal between those of its ends, which the triangles on both sides of the edge share.
     *
     * @param box one <code>{min, max}</code> per axis, or <code>null</code> for an open axis
     */
    void clip(double[][] box) {
      points.replaceAll(PrimitiveCollector3D.this::snapped);
      for (int axis = 0; axis < 3; axis++) {
        if (box[axis] != null) {
          clip(axis, box[axis][0], 1.0);
          clip(axis, box[axis][1], -1.0);
        }
      }
    }

    /** Keep what has a positive distance <code>side * (p[axis] - limit)</code>. */
    private void clip(int axis, double limit, double side) {
      boolean outside = false;
      for (double[] p : points) {
        outside |= side * (p[axis] - limit) < 0.0;
      }
      if (!outside) {
        return;
      }
      final Map<Long, Integer> cuts = new HashMap<>();
      final List<Integer> kept = new ArrayList<>(indices.size());
      final int[] corners = new int[4];
      for (int t = 0; t + 2 < indices.size(); t += 3) {
        int count = 0;
        for (int k = 0; k < 3; k++) {
          final int a = indices.get(t + k);
          final int b = indices.get(t + (k + 1) % 3);
          final double da = side * (points.get(a)[axis] - limit);
          final double db = side * (points.get(b)[axis] - limit);
          if (da >= 0.0) {
            corners[count++] = a;
          }
          if (da > 0.0 && db < 0.0 || da < 0.0 && db > 0.0) {
            corners[count++] = cuts.computeIfAbsent(((long) Math.min(a, b) << 32) | Math.max(a, b),
                edge -> between((int) (edge >> 32), (int) (edge & 0xFFFFFFFFL), axis, limit));
          }
        }
        for (int k = 1; k + 1 < count; k++) {
          kept.add(corners[0]);
          kept.add(corners[k]);
          kept.add(corners[k + 1]);
        }
      }
      indices.clear();
      indices.addAll(kept);
      removeUnused();
    }

    /** A new vertex where the edge from <code>a</code> to <code>b</code> meets the limit. */
    private int between(int a, int b, int axis, double limit) {
      final double[] p = points.get(a);
      final double[] q = points.get(b);
      final double t = (limit - p[axis]) / (q[axis] - p[axis]);
      final double[] point = along(p, q, t);
      point[axis] = limit;
      final int index = add(point);
      final Color c = colors.get(a);
      final Color d = colors.get(b);
      if (c != null && d != null) {
        colors.set(index, new Color(mix(c.getRed(), d.getRed(), t),
            mix(c.getGreen(), d.getGreen(), t), mix(c.getBlue(), d.getBlue(), t),
            mix(c.getAlpha(), d.getAlpha(), t)));
      } else {
        colors.set(index, c == null ? d : c);
      }
      final double[] m = normals.get(a);
      final double[] n = normals.get(b);
      normals.set(index, m == null ? n : n == null ? m : along(m, n, t));
      return index;
    }

    private int mix(int from, int to, double t) {
      return Math.max(0, Math.min(255, (int) Math.round(from + t * (to - from))));
    }

    /** Drop the vertices which no triangle has. */
    private void removeUnused() {
      final int[] renumbered = new int[points.size()];
      java.util.Arrays.fill(renumbered, -1);
      final List<double[]> usedPoints = new ArrayList<>();
      final List<Color> usedColors = new ArrayList<>();
      final List<double[]> usedNormals = new ArrayList<>();
      for (int k = 0; k < indices.size(); k++) {
        final int index = indices.get(k);
        if (renumbered[index] < 0) {
          renumbered[index] = usedPoints.size();
          usedPoints.add(points.get(index));
          usedColors.add(colors.get(index));
          usedNormals.add(normals.get(index));
        }
        indices.set(k, renumbered[index]);
      }
      points.clear();
      points.addAll(usedPoints);
      colors.clear();
      colors.addAll(usedColors);
      normals.clear();
      normals.addAll(usedNormals);
    }

    /**
     * Attach the colour and normal that belong to a vertex, wherever they were specified.
     *
     * @param point the vertex before the scaling
     */
    private void attach(int index, int position, int complexIndex, double[] point) {
      Color color = null;
      if (localColors != null && position + 1 < localColors.size()) {
        color = ColorUtil.parse(localColors.get(position + 1));
      } else if (complexColors && context != null && context.vertexColors != null && complexIndex > 0
          && complexIndex < context.vertexColors.size()) {
        color = ColorUtil.parse(context.vertexColors.get(complexIndex));
      }
      if (color != null) {
        colors.set(index, color);
        anyColor = true;
      }
      double[] normal = null;
      if (localNormals != null && position + 1 < localNormals.size()) {
        normal = GraphicsOptions3D.vector(localNormals.get(position + 1));
      } else if (context != null && context.vertexNormals != null && complexIndex > 0
          && complexIndex < context.vertexNormals.size()) {
        normal = GraphicsOptions3D.vector(context.vertexNormals.get(complexIndex));
      }
      if (normal != null) {
        normals.set(index, AxisScaling.scaledNormal(scaling, normal, point));
        anyNormal = true;
      }
    }

    /**
     * The identity of a vertex position, so that a corner shared by two faces is stored once and
     * the mesh stays seamless for lighting.
     *
     * <p>
     * The three rounded coordinates are written out in full rather than mixed into a single
     * number. The previous key combined them as
     * {@code (x * 73856093) ^ (y * 19349663) ^ (z * 83492791)}, and an exclusive or of products
     * collides whenever two points differ only by a sign flip that cancels: the corners
     * {@code {-3,-3,-2}} and {@code {3,3,-2}} of a square hash the same, as do {@code {-3,3,-2}}
     * and {@code {3,-3,-2}}. Both far corners were then welded onto the near ones, the fan
     * triangulation collapsed into zero area triangles, and the polygon disappeared from the
     * picture - along with its contribution to the plot range, so the box came out too small as
     * well. Symmetric coordinates are ordinary in hand written graphics, so this was not a rare
     * case. Rounding to a hundred thousandth is kept: welding near identical points is wanted,
     * and only the way they were identified was wrong.
     */
    private String coordinateKey(double[] p) {
      long x = Math.round(p[0] * 1e5);
      long y = Math.round(p[1] * 1e5);
      long z = Math.round(p[2] * 1e5);
      return x + "_" + y + "_" + z;
    }
  }

  // ------------------------------------------------------------------ helpers

  private Transform3D rotateTransform(IAST ast, Transform3D current) {
    if (ast.argSize() < 2) {
      return current;
    }
    double angle = ColorUtil.dbl(ast.arg2(), Double.NaN);
    if (Double.isNaN(angle)) {
      return current;
    }
    double[] axis = ast.argSize() >= 3 ? GraphicsOptions3D.vector(ast.arg3()) : null;
    if (axis == null) {
      axis = new double[] {0, 0, 1};
    }
    double[] center = ast.argSize() >= 4 ? GraphicsOptions3D.vector(ast.arg4()) : null;
    Transform3D rotation = Transform3D.rotation(angle, axis);
    if (center != null) {
      rotation = Transform3D.translation(center).times(rotation)
          .times(Transform3D.translation(new double[] {-center[0], -center[1], -center[2]}));
    }
    return current.times(rotation);
  }

  private Transform3D scaleTransform(IAST ast, Transform3D current) {
    if (ast.argSize() < 2) {
      return current;
    }
    double[] factors = GraphicsOptions3D.vector(ast.arg2());
    if (factors == null) {
      double s = ColorUtil.dbl(ast.arg2(), Double.NaN);
      if (Double.isNaN(s)) {
        return current;
      }
      factors = new double[] {s, s, s};
    }
    double[] center = ast.argSize() >= 3 ? GraphicsOptions3D.vector(ast.arg3()) : null;
    Transform3D scale = Transform3D.scaling(factors);
    if (center != null) {
      scale = Transform3D.translation(center).times(scale)
          .times(Transform3D.translation(new double[] {-center[0], -center[1], -center[2]}));
    }
    return current.times(scale);
  }

  private ArrayNode vector(double[] v) {
    ArrayNode array = elements.arrayNode();
    array.add(v[0]).add(v[1]).add(v[2]);
    return array;
  }

  private static int rgb(Color c) {
    return c == null ? 0 : (c.getRGB() & 0x00FFFFFF);
  }

  private static double clamp01(double v) {
    if (Double.isNaN(v)) {
      return 1.0;
    }
    return Math.max(0.0, Math.min(1.0, v));
  }

  /** The value of an option rule among the arguments of {@code ast}, or {@code null}. */
  static IExpr option(IAST ast, org.matheclipse.core.interfaces.ISymbol name) {
    for (int i = 2; i <= ast.argSize(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isRuleAST() && ((IAST) arg).arg1() == name) {
        return ((IAST) arg).arg2();
      }
    }
    return null;
  }

  /** The values for the vertices in one row, where each polygon has a list of them. */
  private static IAST perVertex(IAST values) {
    if (values == null || !values.first().isNonEmptyList() || !values.first().first().isList()
        && ColorUtil.parse(values.first().first()) == null) {
      return values;
    }
    final IASTAppendable row = F.ListAlloc(values.argSize());
    for (IExpr polygon : values) {
      if (polygon.isList()) {
        row.appendArgs((IAST) polygon);
      }
    }
    return row;
  }

  static IAST optionList(IAST ast, org.matheclipse.core.interfaces.ISymbol name) {
    IExpr value = option(ast, name);
    return value != null && value.isList() ? (IAST) value : null;
  }
}
