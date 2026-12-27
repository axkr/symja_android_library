package org.matheclipse.core.builtin.graphics3d;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsComplexBuilder;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The mesh of a space curve: points where a mesh function of <code>x, y, z, u</code> - the parameter
 * <code>u</code> by default - takes one of the levels of <code>Mesh</code>, and with
 * <code>MeshShading</code> the stretches between them in the shades in turn.
 */
final class CurveMesh {

  private final IExpr mesh;
  private final IExpr functions;
  private final IExpr style;
  private final IExpr shading;

  private CurveMesh(IExpr mesh, IExpr functions, IExpr style, IExpr shading) {
    this.mesh = mesh;
    this.functions = functions;
    this.style = style;
    this.shading = shading;
  }

  /** The mesh the options ask for, or <code>null</code>: a curve has none by default. */
  static CurveMesh of(IExpr[] options) {
    final IExpr mesh = options[Plot3DTools.X_MESH];
    if (mesh.isAutomatic() || !Plot3DTools.showMesh(mesh)) {
      return null;
    }
    return new CurveMesh(mesh, options[Plot3DTools.X_MESH_FUNCTIONS],
        options[Plot3DTools.X_MESH_STYLE], options[Plot3DTools.X_MESH_SHADING]);
  }

  boolean shades() {
    return shading.isList() && shading.argSize() > 0;
  }

  /**
   * The mesh points of a sampled curve in the order of the parameter, as
   * <code>{x, y, z, position}</code> with the position counted in samples.
   */
  double[][] marks(double[][] points, double uMin, double step, EvalEngine engine) {
    final List<double[]> marks = new ArrayList<>();
    if (mesh == S.All || mesh == S.Full) {
      for (int i = 0; i < points.length; i++) {
        if (points[i] != null) {
          marks.add(new double[] {points[i][0], points[i][1], points[i][2], i});
        }
      }
      return marks.toArray(new double[0][]);
    }
    final IAST list = functions.isAutomatic() ? F.list(F.Function(F.Slot(F.C4)))
        : functions.makeList();
    for (int k = 0; k < list.argSize(); k++) {
      final double[] values = new double[points.length];
      for (int i = 0; i < points.length; i++) {
        engine.checkTimeLimit();
        values[i] = value(list.get(k + 1), points[i], uMin + i * step, engine);
      }
      for (double level : Plot3DTools.meshLevels(mesh, k, new double[][] {values})) {
        addCrossings(marks, points, values, level);
      }
    }
    marks.sort((a, b) -> Double.compare(a[3], b[3]));
    return marks.toArray(new double[0][]);
  }

  private static double value(IExpr function, double[] point, double u, EvalEngine engine) {
    if (point == null) {
      return Double.NaN;
    }
    final IExpr value = engine.evalN(
        F.quaternary(function, F.num(point[0]), F.num(point[1]), F.num(point[2]), F.num(u)));
    return value.isNumber() ? value.evalfNaN() : Double.NaN;
  }

  /** The points where the values of the samples pass <code>level</code>. */
  private static void addCrossings(List<double[]> marks, double[][] points, double[] values,
      double level) {
    for (int i = 0; i < points.length; i++) {
      if (values[i] == level) {
        marks.add(new double[] {points[i][0], points[i][1], points[i][2], i});
      } else if (i > 0 && (values[i - 1] < level && level < values[i]
          || values[i - 1] > level && level > values[i])) {
        final double t = (level - values[i - 1]) / (values[i] - values[i - 1]);
        final double[] a = points[i - 1];
        final double[] b = points[i];
        marks.add(new double[] {a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1]),
            a[2] + t * (b[2] - a[2]), i - 1 + t});
      }
    }
  }

  void addPoints(GraphicsComplexBuilder builder, double[][] marks) {
    if (marks.length == 0 || style.isNone()) {
      return;
    }
    final IASTAppendable indices = F.ListAlloc(marks.length);
    for (double[] mark : marks) {
      indices.append(F.ZZ(builder.addVertex(mark[0], mark[1], mark[2], null, null)));
    }
    builder.addPrimitive(F.list(directive(style.isAutomatic() ? S.Black : style), F.Point(indices)));
  }

  /** The stretches of the curve between the mesh points, each in the next shade. */
  void addShaded(GraphicsComplexBuilder builder, double[][] points, double[][] marks, double uMin,
      double step) {
    final IAST shades = (IAST) shading;
    int next = 0;
    IASTAppendable line = F.ListAlloc(points.length);
    for (int i = 0; i < points.length; i++) {
      while (next < marks.length && marks[next][3] <= i) {
        final double[] mark = marks[next];
        line.append(F.ZZ(builder.addVertex(mark[0], mark[1], mark[2], null, null)));
        addStretch(builder, line, shades, next);
        line = F.ListAlloc(points.length);
        line.append(F.ZZ(builder.addVertex(mark[0], mark[1], mark[2], null, null)));
        next++;
      }
      if (points[i] == null) {
        addStretch(builder, line, shades, next);
        line = F.ListAlloc(points.length);
      } else if (next == 0 || marks[next - 1][3] != i) {
        line.append(F.ZZ(builder.addVertex(points[i][0], points[i][1], points[i][2], null, null)));
      }
    }
    addStretch(builder, line, shades, next);
  }

  private static void addStretch(GraphicsComplexBuilder builder, IAST line, IAST shades,
      int band) {
    final IExpr shade = shades.get(band % shades.argSize() + 1);
    if (line.argSize() >= 2 && !shade.isNone()) {
      builder.addPrimitive(
          shade.isAutomatic() ? F.Line(line) : F.list(directive(shade), F.Line(line)));
    }
  }

  /** A list of styles as one directive: in a list of its own it would not reach the primitive. */
  private static IExpr directive(IExpr style) {
    return style.isList() ? ((IAST) style).setAtCopy(0, S.Directive) : style;
  }
}
