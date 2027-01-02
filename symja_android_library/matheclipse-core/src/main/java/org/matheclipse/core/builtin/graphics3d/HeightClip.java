package org.matheclipse.core.builtin.graphics3d;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.GraphicsComplexBuilder;
import org.matheclipse.core.graphics.PlotColorFunction;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Cuts the graph of a function at the heights between which it is shown.
 *
 * <p>
 * The faces which run through the lower or the upper end are cut where the function itself reaches
 * it, not where the straight line between two samples does, so the edge of the cut is smooth. At a
 * pole with two signs the function leaves the range at the top and comes back from the bottom at
 * the same place: there the surface gets an upright wall. What lies beyond the range is projected
 * onto its end: these are the flat caps over the openings, in the style which
 * <code>ClippingStyle</code> gives.
 */
final class HeightClip {

  /** How often the function is looked at on an edge to find where it leaves the range. */
  private static final int ITERATIONS = 13;

  /** An edge is halved as often before the values tell where to look next. */
  private static final int HALVINGS = 2;

  /** How close to the end of the range is close enough, as a part of the range. */
  private static final double ACCURACY = 1.0e-4;

  /** On an edge which goes over a larger part of the visible heights there may be a pole. */
  private static final double STEEP = 0.5;

  /** More changes between two samples are not followed. */
  private static final int MAX_CROSSINGS = 8;

  /** The distance at which the slope is measured, as a part of the distance of two samples. */
  private static final double SLOPE_STEP = 1.0e-2;

  /** How often a triangle is divided in which a wall bends, or two walls cross. */
  private static final int MAX_SPLITS = 4;

  /** How far a wall may lie from a straight one, as a part of its length. */
  private static final double STRAIGHT = 0.03;

  /** A wall is made of this many faces above each other, as long faces are hard to sort by depth. */
  private static final int WALL_FACES = 8;

  /** The edges are looked at a little inside of the face, as the function may jump at an edge. */
  private static final double INWARDS = 1.0e-6;

  /** The colour of a cap under <code>ClippingStyle -> Automatic</code>. */
  private static final IExpr CAP_COLOR = F.GrayLevel(F.num(0.7));

  /**
   * A place where the function gets from one side of an end of the range to the other.
   *
   * @param from <code>-1</code> below, <code>0</code> in and <code>1</code> above the range
   * @param to another one of them; the difference is <code>2</code> at a pole or at a jump
   */
  private record Crossing(double x, double y, int from, int to) {
    boolean isWall() {
      return Math.abs(to - from) == 2;
    }
  }

  private final GraphicsComplexBuilder source;
  private final GraphicsComplexBuilder target;
  private final DoubleBinaryOperator function;
  private final VisibleRange.Heights range;
  private final double xStep;
  private final double yStep;
  private final PlotColorFunction colors;
  private final double steep;

  /** The caps at the lower and at the upper end. */
  private final GraphicsComplexBuilder[] caps = {new GraphicsComplexBuilder(true, false),
      new GraphicsComplexBuilder(true, false)};

  /** The crossings on an edge from the vertex with the smaller number to the other one. */
  private final Map<Long, List<Crossing>> crossings = new HashMap<>();

  /** The vertices at the ends of the range, by their place and the end. */
  private final Map<List<Number>, Integer> edgeVertices = new HashMap<>();

  /** The vertices of the faces which are cut. */
  private final BitSet atCut = new BitSet();

  /**
   * @param source the whole surface
   * @param target takes the part in the range
   * @param function gives <code>NaN</code> where it has no value
   * @param xStep the distance of two samples
   * @param colors the colours of the surface, or <code>null</code>
   */
  HeightClip(GraphicsComplexBuilder source, GraphicsComplexBuilder target,
      DoubleBinaryOperator function, VisibleRange.Heights range, double xStep, double yStep,
      PlotColorFunction colors, EvalEngine engine) {
    this.source = source;
    this.target = target;
    this.function = function;
    this.range = range;
    this.xStep = xStep;
    this.yStep = yStep;
    this.colors = colors;
    this.steep = steepFrom(source, range);
    final int count = source.polygonCount();
    for (int p = 1; p <= count; p++) {
      final int[] face = source.polygon(p);
      if (isCut(face)) {
        for (int v : face) {
          atCut.set(v);
        }
      }
    }
    for (int p = 1; p <= count; p++) {
      final int[] face = source.polygon(p);
      if (isCut(face)) {
        engine.checkTimeLimit();
        for (int k = 1; k + 1 < face.length; k++) {
          cut(face[0], face[k], face[k + 1], MAX_SPLITS);
        }
      } else {
        addWhole(face);
      }
    }
    for (IExpr primitive : source.primitives()) {
      if (primitive.isAST(S.Line) && primitive.first().isList()) {
        final IAST line = (IAST) primitive.first();
        final int[] vertices = new int[line.argSize()];
        for (int k = 0; k < vertices.length; k++) {
          vertices[k] = line.get(k + 1).toIntDefault();
        }
        for (IAST run : runs(vertices)) {
          target.addPrimitive(F.Line(run));
        }
      } else {
        target.addPrimitive(primitive);
      }
    }
  }

  /** Whether a part of a surface lies outside the range. */
  static boolean isNeeded(GraphicsComplexBuilder surface, VisibleRange.Heights range) {
    for (int v = 1; v <= surface.vertexCount(); v++) {
      final double z = surface.coordinatesOf(v)[2];
      if (z < range.low() || z > range.high()) {
        return true;
      }
    }
    if (range.cutsLow() || range.cutsHigh()) {
      final double steep = steepFrom(surface, range);
      for (int p = 1; p <= surface.polygonCount(); p++) {
        final int[] face = surface.polygon(p);
        for (int k = 0; k < face.length; k++) {
          if (Math.abs(surface.coordinatesOf(face[(k + 1) % face.length])[2]
              - surface.coordinatesOf(face[k])[2]) > steep) {
            return true;
          }
        }
      }
    }
    return false;
  }

  /** The difference of the heights from which on there may be a pole on an edge. */
  private static double steepFrom(GraphicsComplexBuilder surface, VisibleRange.Heights range) {
    double lowest = range.high();
    double highest = range.low();
    for (int v = 1; v <= surface.vertexCount(); v++) {
      final double z = range.clamp(surface.coordinatesOf(v)[2]);
      lowest = Math.min(lowest, z);
      highest = Math.max(highest, z);
    }
    return STEEP * (highest - lowest);
  }

  private boolean isSteep(double[] p, double[] q) {
    return Math.abs(q[2] - p[2]) > steep;
  }

  private int sideOf(double z) {
    return z < range.low() ? -1 : z > range.high() ? 1 : 0;
  }

  private int side(int vertex) {
    return sideOf(source.coordinatesOf(vertex)[2]);
  }

  private double end(int side) {
    return side < 0 ? range.low() : range.high();
  }

  private boolean isCut(int[] face) {
    for (int v : face) {
      if (side(v) != side(face[0])) {
        return true;
      }
    }
    for (int k = 0; k < face.length; k++) {
      final int v = face[k];
      final int next = face[(k + 1) % face.length];
      if (isSteep(source.coordinatesOf(v), source.coordinatesOf(next))
          && !crossings(v, next, source.coordinatesOf(face[(k + 2) % face.length])).isEmpty()) {
        return true;
      }
    }
    return false;
  }

  private void addWhole(int[] face) {
    final int side = side(face[0]);
    final int[] vertices = new int[face.length];
    for (int k = 0; k < face.length; k++) {
      vertices[k] = side == 0 ? vertex(face[k])
          : capVertex(side, source.coordinatesOf(face[k])[0], source.coordinatesOf(face[k])[1]);
    }
    (side == 0 ? target : cap(side)).addPolygon(vertices);
  }

  private GraphicsComplexBuilder cap(int side) {
    return caps[side < 0 ? 0 : 1];
  }

  /**
   * The three parts of a triangle, and the wall through it.
   *
   * @param splits how often the triangle may be divided, where the wall isn't straight in it
   */
  private void cut(int a, int b, int c, int splits) {
    final int[] corners = {a, b, c};
    final List<List<Crossing>> onEdges = new ArrayList<>(3);
    final List<Crossing> walls = new ArrayList<>(2);
    for (int k = 0; k < 3; k++) {
      final List<Crossing> onEdge =
          crossings(corners[k], corners[(k + 1) % 3], source.coordinatesOf(corners[(k + 2) % 3]));
      onEdges.add(onEdge);
      onEdge.stream().filter(Crossing::isWall).forEach(walls::add);
    }
    final boolean hasWall = walls.size() == 2;
    if (splits > 0 && !walls.isEmpty() && !(hasWall && isStraight(walls.get(0), walls.get(1)))) {
      final int ab = middle(a, b, c);
      final int bc = middle(b, c, a);
      final int ca = middle(c, a, b);
      if (ab > 0 && bc > 0 && ca > 0) {
        cutOrAdd(a, ab, ca, splits - 1);
        cutOrAdd(ab, b, bc, splits - 1);
        cutOrAdd(ca, bc, c, splits - 1);
        cutOrAdd(ab, bc, ca, splits - 1);
        return;
      }
    }
    // the vertices below, in and above the range, on one side of the wall and on the other
    final List<List<List<Integer>>> sides = List.of(
        List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>()),
        List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
    List<List<Integer>> parts = sides.get(0);
    for (int k = 0; k < 3; k++) {
      final int side = side(corners[k]);
      final double[] p = source.coordinatesOf(corners[k]);
      parts.get(side + 1).add(side == 0 ? vertex(corners[k]) : capVertex(side, p[0], p[1]));
      for (Crossing at : onEdges.get(k)) {
        if (at.from != 0) {
          parts.get(at.from + 1).add(capVertex(at.from, at.x, at.y));
        }
        if (!at.isWall()) {
          parts.get(1).add(edgeVertex(at, at.from == 0 ? at.to : at.from));
        } else if (!hasWall) {
          // the pole ends inside the triangle
          parts.get(1).add(edgeVertex(at, at.from));
          parts.get(1).add(edgeVertex(at, at.to));
        }
        if (hasWall && at.isWall()) {
          parts = sides.get(parts == sides.get(0) ? 1 : 0);
        }
        if (at.to != 0) {
          parts.get(at.to + 1).add(capVertex(at.to, at.x, at.y));
        }
      }
    }
    for (List<List<Integer>> side : sides) {
      addPolygon(caps[0], side.get(0));
      addPolygon(target, side.get(1));
      addPolygon(caps[1], side.get(2));
    }
    if (hasWall) {
      addWall(walls.get(0), walls.get(1));
    }
  }

  private void cutOrAdd(int a, int b, int c, int splits) {
    final int[] face = {a, b, c};
    if (isCut(face)) {
      cut(a, b, c, splits);
    } else {
      addWhole(face);
    }
  }

  /**
   * The vertex in the middle of the edge <code>a b</code>, <code>0</code> if the function has no
   * value there. Right on a pole it belongs to the side of <code>c</code>.
   */
  private int middle(int a, int b, int c) {
    final double[] p = source.coordinatesOf(a);
    final double[] q = source.coordinatesOf(b);
    final double x = (p[0] + q[0]) / 2.0;
    final double y = (p[1] + q[1]) / 2.0;
    double value = function.applyAsDouble(x, y);
    if (Double.isNaN(value)) {
      final double[] inside = source.coordinatesOf(c);
      value = function.applyAsDouble(x + INWARDS * (inside[0] - x), y + INWARDS * (inside[1] - y));
      if (Double.isNaN(value)) {
        return 0;
      }
    }
    final double z = range.limit(value);
    final int v = source.addVertex(x, y, z, slopeNormal(x, y, z), color(x, y, range.clamp(z)));
    atCut.set(v);
    return v;
  }

  /** Whether the function jumps between the two places as well as at them. */
  private boolean isStraight(Crossing p, Crossing q) {
    final double x = (p.x + q.x) / 2.0;
    final double y = (p.y + q.y) / 2.0;
    final double dx = STRAIGHT * (q.y - p.y);
    final double dy = -STRAIGHT * (q.x - p.x);
    return sideOf(function.applyAsDouble(x + dx, y + dy))
        * sideOf(function.applyAsDouble(x - dx, y - dy)) < 0;
  }

  private static void addPolygon(GraphicsComplexBuilder builder, List<Integer> vertices) {
    final List<Integer> corners = new ArrayList<>(vertices.size());
    for (Integer v : vertices) {
      // welding makes one vertex of corners which are very close to each other
      if (!corners.contains(v)) {
        corners.add(v);
      }
    }
    if (corners.size() >= 3) {
      builder.addPolygon(corners.stream().mapToInt(Integer::intValue).toArray());
    }
  }

  private void addWall(Crossing p, Crossing q) {
    final double dx = q.x - p.x;
    final double dy = q.y - p.y;
    final double length = Math.hypot(dx, dy);
    if (!(length > 0.0)) {
      return;
    }
    final double[] normal = {dy / length, -dx / length, 0.0};
    // the vertices of walls in different directions keep their own normals
    final int part = 1 + (int) Math.floorMod(Math.round(Math.atan2(dy, dx) * 8.0 / Math.PI), 16L);
    for (int k = 0; k < WALL_FACES; k++) {
      final double bottom = wallHeight(k);
      final double top = wallHeight(k + 1);
      addPolygon(target,
          List.of(wallVertex(part, p, bottom, normal), wallVertex(part, q, bottom, normal),
              wallVertex(part, q, top, normal), wallVertex(part, p, top, normal)));
    }
  }

  private double wallHeight(int k) {
    return k == WALL_FACES ? range.high()
        : range.low() + (range.high() - range.low()) * k / WALL_FACES;
  }

  private int wallVertex(int part, Crossing at, double z, double[] normal) {
    return target.addVertex(part, at.x, at.y, z, normal, color(at.x, at.y, z));
  }

  private IExpr color(double x, double y, double z) {
    return colors == null ? null : colors.color(x, y, z);
  }

  /** A vertex of the surface which lies in the range. */
  private int vertex(int v) {
    final double[] p = source.coordinatesOf(v);
    // the samples next to a pole have their neighbours on the other side of it
    final double[] normal = atCut.get(v) ? slopeNormal(p[0], p[1], p[2]) : null;
    return target.addVertex(p[0], p[1], p[2], normal == null ? source.normalOf(v) : normal,
        source.colorOf(v));
  }

  private int edgeVertex(Crossing at, int side) {
    final double z = end(side);
    return edgeVertices.computeIfAbsent(List.of(at.x, at.y, side), k -> target.addVertex(at.x, at.y, z,
        at.isWall() ? null : slopeNormal(at.x, at.y, z), color(at.x, at.y, z)));
  }

  private int capVertex(int side, double x, double y) {
    return cap(side).addVertex(x, y, end(side), null, null);
  }

  /**
   * The normal of the graph at a point with the height <code>z</code>, or <code>null</code> if the
   * function has no slope there.
   */
  private double[] slopeNormal(double x, double y, double z) {
    final double dx = SLOPE_STEP * xStep;
    final double dy = SLOPE_STEP * yStep;
    final double sx = (function.applyAsDouble(x + dx, y) - z) / dx;
    final double sy = (function.applyAsDouble(x, y + dy) - z) / dy;
    final double length = Math.sqrt(sx * sx + sy * sy + 1.0);
    return Double.isFinite(length) ? new double[] {-sx / length, -sy / length, 1.0 / length}
        : null;
  }

  /**
   * Where the function leaves the range or comes back to it on the way from vertex <code>a</code>
   * to vertex <code>b</code>.
   *
   * @param inside a point on the side of the edge on which the function is looked at
   */
  private List<Crossing> crossings(int a, int b, double[] inside) {
    if (a > b) {
      final List<Crossing> back = new ArrayList<>();
      for (Crossing at : crossings(b, a, inside)) {
        back.add(new Crossing(at.x, at.y, at.to, at.from));
      }
      Collections.reverse(back);
      return back;
    }
    return crossings.computeIfAbsent(((long) a << 32) | b,
        k -> find(source.coordinatesOf(a), source.coordinatesOf(b), inside));
  }

  private List<Crossing> find(double[] p, double[] q, double[] inside) {
    final double dx = q[0] - p[0];
    final double dy = q[1] - p[1];
    final double shiftX = INWARDS * (inside[0] - p[0]);
    final double shiftY = INWARDS * (inside[1] - p[1]);
    final DoubleUnaryOperator height =
        t -> function.applyAsDouble(p[0] + t * dx + shiftX, p[1] + t * dy + shiftY);
    final List<Crossing> found = new ArrayList<>(2);
    final double[] between =
        sideOf(p[2]) == 0 && sideOf(q[2]) == 0 && isSteep(p, q) ? outside(height, p[2], q[2])
            : null;
    final boolean complete = between == null //
        ? follow(height, p, dx, dy, 0.0, p[2], 1.0, q[2], found)
        : follow(height, p, dx, dy, 0.0, p[2], between[0], between[1], found)
            && follow(height, p, dx, dy, between[0], between[1], 1.0, q[2], found);
    return complete ? found : straight(p, q);
  }

  /**
   * A place on an edge at which the function is outside of the range, looked for where it changes
   * most.
   *
   * @return the place and the height, or <code>null</code>
   */
  private double[] outside(DoubleUnaryOperator height, double zLo, double zHi) {
    double lo = 0.0;
    double hi = 1.0;
    for (int k = 0; k < ITERATIONS; k++) {
      final double mid = (lo + hi) / 2.0;
      final double z = height.applyAsDouble(mid);
      if (Double.isNaN(z)) {
        return null;
      }
      if (sideOf(z) != 0) {
        return new double[] {mid, z};
      }
      if (Math.abs(z - zLo) > Math.abs(zHi - z)) {
        hi = mid;
        zHi = z;
      } else {
        lo = mid;
        zLo = z;
      }
    }
    return null;
  }

  /**
   * Find the crossings between two places of an edge.
   *
   * @param start the first place, where the height is <code>zStart</code>
   * @param end the last place, where the height is <code>zEnd</code>
   * @param found takes the crossings
   * @return <code>false</code> if the function can't be followed
   */
  private boolean follow(DoubleUnaryOperator height, double[] p, double dx, double dy,
      double start, double zStart, double end, double zEnd, List<Crossing> found) {
    final int last = sideOf(zEnd);
    int side = sideOf(zStart);
    while (side != last) {
      if (found.size() == MAX_CROSSINGS) {
        return false;
      }
      double lo = start;
      double hi = end;
      int beyond = last;
      double zBeyond = zEnd;
      // the distances from the end of the range at both ends of the interval
      double below = zStart - end(side == 0 ? beyond : side);
      double above = zBeyond - end(side == 0 ? beyond : side);
      double t = 0.5;
      boolean isClose = false;
      int lastMoved = 0;
      for (int k = 0; k < ITERATIONS && !isClose; k++) {
        final boolean isJump = Math.abs(beyond - side) == 2;
        t = k < HALVINGS || isJump ? (lo + hi) / 2.0
            : lo + (hi - lo) * Math.max(0.02, Math.min(0.98, below / (below - above)));
        final double z = height.applyAsDouble(t);
        if (Double.isNaN(z)) {
          return false;
        }
        final int at = sideOf(z);
        final double level = end(side == 0 ? (at == side ? beyond : at) : side);
        isClose = Math.abs(z - level) <= ACCURACY * (range.high() - range.low())
            && Math.abs((at == side ? beyond : at) - side) == 1;
        if (at == side) {
          lo = t;
          below = z - level;
          // the end which stays for long gets less weight
          above = lastMoved < 0 ? above / 2.0 : zBeyond - level;
          lastMoved = -1;
        } else {
          hi = t;
          beyond = at;
          zBeyond = z;
          above = z - level;
          below = lastMoved > 0 ? below / 2.0 : below;
          lastMoved = 1;
        }
      }
      if (!isClose) {
        t = (lo + hi) / 2.0;
      }
      found.add(new Crossing(p[0] + t * dx, p[1] + t * dy, side, beyond));
      side = beyond;
      start = hi;
      zStart = zBeyond;
    }
    return true;
  }

  /** The crossings of a straight line between two vertices. */
  private List<Crossing> straight(double[] p, double[] q) {
    final List<Crossing> found = new ArrayList<>(2);
    final int last = sideOf(q[2]);
    for (int side = sideOf(p[2]); side != last;) {
      final int next = side + Integer.signum(last - side);
      final double t = (end(side == 0 ? next : side) - p[2]) / (q[2] - p[2]);
      found.add(
          new Crossing(p[0] + t * (q[0] - p[0]), p[1] + t * (q[1] - p[1]), side, next));
      side = next;
    }
    return found;
  }

  /** The parts in the range of a line on the surface, as lists of vertex numbers. */
  private List<IAST> runs(int[] line) {
    final List<IAST> runs = new ArrayList<>();
    IASTAppendable run = F.ListAlloc(line.length);
    for (int k = 0; k < line.length; k++) {
      if (side(line[k]) == 0) {
        run.append(F.ZZ(vertex(line[k])));
      }
      if (k + 1 == line.length) {
        break;
      }
      for (Crossing at : crossings(line[k], line[k + 1], source.coordinatesOf(line[k]))) {
        if (at.isWall()) {
          final IASTAppendable down = F.ListAlloc(WALL_FACES + 1);
          for (int n = 0; n <= WALL_FACES; n++) {
            final double z = wallHeight(n);
            down.append(F.ZZ(target.addVertex(at.x, at.y, z, null, color(at.x, at.y, z))));
          }
          runs.add(down);
          continue;
        }
        run.append(F.ZZ(edgeVertex(at, at.from == 0 ? at.to : at.from)));
        if (at.from == 0) {
          runs.add(run);
          run = F.ListAlloc(line.length);
        }
      }
    }
    runs.add(run);
    runs.removeIf(r -> r.argSize() < 2);
    return runs;
  }

  /** The parts in the range of lines given as pairs of vertex numbers of the whole surface. */
  IAST pairs(IAST pairs) {
    final IASTAppendable result = F.ListAlloc(pairs.argSize());
    for (IExpr pair : pairs) {
      for (IAST run : runs(
          new int[] {pair.first().toIntDefault(), pair.second().toIntDefault()})) {
        for (int k = 1; k < run.argSize(); k++) {
          if (!run.get(k).equals(run.get(k + 1))) {
            result.append(F.List(run.get(k), run.get(k + 1)));
          }
        }
      }
    }
    return result;
  }

  /**
   * The caps which cover the openings.
   *
   * @param clippingStyle <code>Automatic</code>, a style, or a list with the styles at the bottom
   *        and at the top; <code>None</code> leaves the surface open
   * @param ownLight whether the caps are lit by white lights rather than by those of the picture
   */
  List<IExpr> caps(IExpr clippingStyle, boolean ownLight) {
    final List<IExpr> result = new ArrayList<>(2);
    for (int k = 0; k < 2; k++) {
      final IExpr style =
          clippingStyle.isList2() ? ((IAST) clippingStyle).get(k + 1) : clippingStyle;
      if (caps[k].polygonCount() == 0 || style.isNone()) {
        continue;
      }
      final IExpr color = style.isAutomatic() ? CAP_COLOR : style;
      caps[k].setStyle(ownLight
          ? F.Directive(color, F.Rule(S.Lighting, Plot3DTools.PLOT_LIGHTING))
          : F.Directive(color), F.EdgeForm(S.None));
      result.add(caps[k].build());
    }
    return result;
  }
}
