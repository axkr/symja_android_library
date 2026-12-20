package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;

/**
 * <pre>
 * RegionEqual(reg1, reg2, ...)
 * </pre>
 *
 * <blockquote>
 * <p>
 * returns <code>True</code> if all the regions contain exactly the same points.
 * </p>
 * </blockquote>
 */
public class RegionEqual extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.argSize() <= 1) {
      // a single region, and vacuously the empty case, is equal to itself
      if (ast.argSize() == 0) {
        return S.True;
      }
      return canonical(ast.arg1(), engine).isPresent() ? S.True : F.NIL;
    }

    if (RegionEmbeddingDimension.getEmbeddingDimension(ast.arg1()) > 0
        && ast.forAll(region -> region.equals(ast.arg1()))) {
      return S.True;
    }
    if (ast.exists(BooleanRegions::isBooleanRegion)) {
      return combinationsEqual(ast, engine);
    }
    IExpr first = canonical(ast.arg1(), engine);
    if (!first.isPresent()) {
      return F.NIL;
    }
    IASTAppendable conditions = F.ast(S.And, ast.argSize());
    boolean undecided = false;
    boolean equal = true;
    for (int i = 2; i <= ast.argSize(); i++) {
      IExpr other = canonical(ast.get(i), engine);
      if (!other.isPresent()) {
        return F.NIL;
      }
      if (!first.equals(other)) {
        if (first.isAST(S.BoundaryMeshRegion) || other.isAST(S.BoundaryMeshRegion)) {
          // the faces of a solid in space may be triangulated in other ways
          return F.NIL;
        }
        IExpr same =
            canCoincide(first, other) ? sameNumbers(first, other, engine) : S.False;
        if (same.isNIL()) {
          same = sameBall(first, other, engine);
        }
        if (same.isNIL()) {
          undecided = true;
        } else if (same.isFalse()) {
          equal = false;
        } else if (!same.isTrue()) {
          conditions.append(same);
        }
      }
    }
    if (!equal) {
      return S.False;
    }
    return undecided ? F.NIL : engine.evaluate(conditions);
  }

  /**
   * Whether two normal forms with symbols can be the same region for some values. A polygon with
   * symbols as corners may shrink to a line or a point and a disk to its center, but a circle is
   * never a disk and a disk is never a polygon.
   */
  private static boolean canCoincide(IExpr a, IExpr b) {
    if (a.head().equals(b.head())
        || a.isFree(x -> x.isVariable(), false) && b.isFree(x -> x.isVariable(), false)) {
      return true;
    }
    return isStraight(a) && isStraight(b) || a.isAST(S.Point) && isRound(b)
        || b.isAST(S.Point) && isRound(a);
  }

  private static boolean isStraight(IExpr region) {
    return region.isAST(S.Point) || region.isAST(S.Line) || region.isAST(S.Polygon)
        || region.isAST(S.Interval);
  }

  private static boolean isRound(IExpr region) {
    return region.isAST(S.Disk) || region.isAST(S.Circle) || region.isAST(S.Ball)
        || region.isAST(S.Sphere);
  }

  /**
   * Two disks, circles, balls or spheres are the same if their centers and radii are.
   *
   * @return the condition for the symbols, or {@link F#NIL} for other regions
   */
  private static @AllowNIL IExpr sameBall(IExpr a, IExpr b, EvalEngine engine) {
    if (!a.isAST2() || !b.isAST2() || !a.head().equals(b.head())
        || !(a.isAST(S.Disk) || a.isAST(S.Circle) || a.isAST(S.Ball) || a.isAST(S.Sphere))
        || !a.first().isList() || !b.first().isList()
        || a.first().argSize() != b.first().argSize()) {
      return F.NIL;
    }
    IAST center = (IAST) a.first();
    IASTAppendable and = F.ast(S.And, center.argSize() + 1);
    for (int i = 1; i < center.size(); i++) {
      and.append(F.Equal(center.get(i), ((IAST) b.first()).get(i)));
    }
    and.append(F.Equal(a.second(), b.second()));
    return engine.evaluate(and);
  }

  /**
   * Compare two normal forms number by number, so that the radius <code>1</code> is the radius
   * <code>1.0</code>.
   *
   * @return {@link F#NIL} if a symbol without a value decides
   */
  private static @AllowNIL IExpr sameNumbers(IExpr a, IExpr b, EvalEngine engine) {
    if (a.equals(b)) {
      return S.True;
    }
    if (a.isNumericFunction() && b.isNumericFunction()) {
      IExpr equal = engine.evaluate(F.Equal(a, b));
      return equal.isTrue() || equal.isFalse() ? equal : F.NIL;
    }
    if (!a.isFree(x -> x.isVariable(), false) || !b.isFree(x -> x.isVariable(), false)) {
      return F.NIL;
    }
    if (!a.isAST() || !b.isAST() || !a.head().equals(b.head()) || a.argSize() != b.argSize()) {
      return S.False;
    }
    for (int i = 1; i <= a.argSize(); i++) {
      IExpr equal = sameNumbers(a.getAt(i), b.getAt(i), engine);
      if (!equal.isTrue()) {
        return equal;
      }
    }
    return S.True;
  }

  /**
   * Compare regions of which at least one is a <code>BooleanRegion</code>. They are equal if their
   * functions are the same Boolean function of the same parts. They are not equal if one of the
   * corners, centers and outermost points of the parts, or a point halfway between two of those,
   * belongs to one region and not to the other.
   */
  private static @AllowNIL IExpr combinationsEqual(IAST ast, EvalEngine engine) {
    Map<IExpr, IExpr> variables = new LinkedHashMap<>();
    IExpr[] functions = new IExpr[ast.argSize()];
    for (int i = 0; i < functions.length; i++) {
      IExpr region = ast.get(i + 1);
      if (!BooleanRegions.isBooleanRegion(region)) {
        functions[i] = variable(region, variables, engine);
        continue;
      }
      IAST parts = (IAST) region.second();
      IExpr body = region.first().first();
      functions[i] = body.replaceAll(x -> {
        int slot = x.isAST(S.Slot, 2) ? x.first().toIntDefault() : -1;
        return slot > 0 && slot < parts.size() ? variable(parts.get(slot), variables, engine)
            : F.NIL;
      }).orElse(body);
    }
    IAST names = F.List(variables.values().toArray(new IExpr[0]));
    boolean equal = true;
    for (int i = 1; i < functions.length && equal; i++) {
      equal = engine.evaluate(F.binaryAST2(S.TautologyQ,
          F.binaryAST2(S.Equivalent, functions[0], functions[i]), names)).isTrue();
    }
    if (equal) {
      return S.True;
    }
    for (IExpr point : samplePoints(variables.keySet(), engine)) {
      engine.checkTimeLimit();
      IExpr first = engine.evalQuiet(F.RegionMember(ast.arg1(), point));
      if (!first.isTrue() && !first.isFalse()) {
        continue;
      }
      for (int i = 2; i < ast.size(); i++) {
        IExpr other = engine.evalQuiet(F.RegionMember(ast.get(i), point));
        if (first.isTrue() ? other.isFalse() : other.isTrue()) {
          return S.False;
        }
      }
    }
    return F.NIL;
  }

  /** The Boolean variable which stands for the region. */
  private static IExpr variable(IExpr region, Map<IExpr, IExpr> variables, EvalEngine engine) {
    IExpr key = canonical(region, engine).orElse(region);
    return variables.computeIfAbsent(key, k -> F.Dummy("r" + variables.size()));
  }

  /** The largest number of points of the parts which are combined to points halfway between two. */
  private static final int MAX_SAMPLE_POINTS = 40;

  /** Points with numeric coordinates at which regions combined from the parts may differ. */
  private static Set<IExpr> samplePoints(Set<IExpr> parts, EvalEngine engine) {
    Set<IExpr> points = new LinkedHashSet<>();
    for (IExpr part : parts) {
      if (!part.isAST() || part.argSize() < 1 || !part.first().isList()) {
        continue;
      }
      IAST first = (IAST) part.first();
      if (first.isListOfLists()) {
        first.forEach(points::add);
        continue;
      }
      points.add(first);
      if (part.isAST(S.Cuboid, 3) || part.isAST(S.Rectangle, 3)) {
        points.add(part.second());
      } else if (part.argSize() >= 2 && part.second().isNumericFunction()) {
        for (int i = 1; i < first.size(); i++) {
          points.add(engine.evaluate(first.setAtCopy(i, F.Plus(first.get(i), part.second()))));
          points.add(engine.evaluate(first.setAtCopy(i, F.Subtract(first.get(i), part.second()))));
        }
      }
    }
    points.removeIf(p -> !p.isList() || !((IAST) p).forAll(x -> x.isNumericFunction()));
    List<IExpr> list = new ArrayList<>(points);
    int n = Math.min(list.size(), MAX_SAMPLE_POINTS);
    for (int i = 0; i < n; i++) {
      for (int j = i + 1; j < n; j++) {
        if (list.get(i).argSize() == list.get(j).argSize()) {
          points.add(
              engine.evaluate(F.Times(F.C1D2, F.Plus(list.get(i), list.get(j)))));
        }
      }
    }
    return points;
  }

  /**
   * Rewrite a region into a normal form, so that regions describing the same point set become
   * structurally equal. <code>Rectangle</code> and <code>Triangle</code> become
   * <code>Polygon</code>, a two dimensional <code>Ball</code> becomes a <code>Disk</code> and a two
   * dimensional <code>Sphere</code> becomes a <code>Circle</code>. The boundary of a mesh in the
   * plane becomes the polygon its edges trace. The corner points of a polygon and the end points
   * of a line are brought into a canonical order. A mesh in space becomes the sorted list of its
   * faces, with the head <code>BoundaryMeshRegion</code>: equal lists are the same solid, other
   * lists may be other triangulations of it.
   *
   * @return {@link F#NIL} if <code>region</code> is not a supported region
   */
  private static IExpr canonical(IExpr region, EvalEngine engine) {
    if (!region.isAST()) {
      return F.NIL;
    }
    IAST reg = (IAST) region;
    IExpr head = reg.head();
    if (!head.isBuiltInSymbol()) {
      return F.NIL;
    }
    switch (((IBuiltInSymbol) head).ordinal()) {
      case ID.Point:
        return reg.argSize() == 1 ? F.Point(reg.arg1()) : F.NIL;
      case ID.Interval:
        return reg.isAST1() && reg.arg1().isList2()
            ? segmentForm(reg.arg1().first(), reg.arg1().second(), engine).orElse(reg)
            : reg;
      case ID.EmptyRegion:
      case ID.FullRegion:
        return reg.isAST1() ? reg : F.NIL;
      case ID.Disk:
      case ID.Ball:
        return ballForm(reg, S.Disk, S.Ball, engine);
      case ID.Circle:
      case ID.Sphere:
        return ballForm(reg, S.Circle, S.Sphere, engine);
      case ID.Line:
        return lineForm(reg, engine);
      case ID.Rectangle:
        return rectangleForm(reg, engine);
      case ID.Cuboid:
        return cuboidForm(reg, engine);
      case ID.Triangle:
        if (reg.argSize() == 0) {
          return polygonForm(F.list(F.List(F.C0, F.C0), F.List(F.C1, F.C0), F.List(F.C0, F.C1)));
        }
        return reg.argSize() == 1 && reg.arg1().isListOfLists() ? polygonForm((IAST) reg.arg1())
            : F.NIL;
      case ID.Polygon:
        return reg.argSize() == 1 && reg.arg1().isListOfLists() ? polygonForm((IAST) reg.arg1())
            : F.NIL;
      case ID.BoundaryMeshRegion:
      case ID.MeshRegion:
        return meshForm(reg, engine);
    }
    return F.NIL;
  }

  /**
   * A mesh by its coordinates and cells: in the plane the polygon which its boundary lines or its
   * single polygon cell describe, in space the sorted faces of its boundary.
   *
   * @return {@link F#NIL} if the mesh has another form
   */
  private static IExpr meshForm(IAST reg, EvalEngine engine) {
    if (reg.argSize() < 2 || !reg.arg1().isListOfLists()) {
      return F.NIL;
    }
    IAST coordinates = (IAST) reg.arg1();
    int dimension = coordinates.arg1().argSize();
    IAST cells = reg.arg2().isList() ? (IAST) reg.arg2() : F.list(reg.arg2());
    if (dimension == 2) {
      if (cells.argSize() == 1 && cells.arg1().isAST(S.Polygon, 2)
          && !cells.arg1().first().isListOfLists()) {
        IAST cycle = points(coordinates, cells.arg1().first());
        return cycle.isPresent() ? polygonForm(cycle) : F.NIL;
      }
      // the boundary lines as edges between indices
      java.util.Map<Integer, java.util.List<Integer>> next = new java.util.HashMap<>();
      int edges = 0;
      for (IExpr cell : cells) {
        if (!cell.isAST(S.Line, 2) || !cell.first().isList()) {
          return F.NIL;
        }
        IAST paths = cell.first().isListOfLists() ? (IAST) cell.first() : F.list(cell.first());
        for (IExpr path : paths) {
          for (int i = 1; i < path.argSize(); i++) {
            int a = path.getAt(i).toIntDefault();
            int b = path.getAt(i + 1).toIntDefault();
            if (a <= 0 || b <= 0 || a > coordinates.argSize() || b > coordinates.argSize()) {
              return F.NIL;
            }
            next.computeIfAbsent(a, k -> new java.util.ArrayList<>()).add(b);
            next.computeIfAbsent(b, k -> new java.util.ArrayList<>()).add(a);
            edges++;
          }
        }
      }
      // a single closed polygon: every corner has two neighbours and the walk visits them all
      if (edges < 3 || !next.values().stream().allMatch(l -> l.size() == 2)) {
        return F.NIL;
      }
      int start = next.keySet().iterator().next();
      IASTAppendable cycle = F.ListAlloc(next.size());
      int previous = -1;
      int current = start;
      do {
        cycle.append(coordinates.get(current));
        java.util.List<Integer> neighbours = next.get(current);
        int following = neighbours.get(0) != previous ? neighbours.get(0) : neighbours.get(1);
        previous = current;
        current = following;
      } while (current != start && cycle.argSize() <= next.size());
      if (cycle.argSize() != next.size()) {
        return F.NIL;
      }
      return polygonForm(cycle);
    }
    if (dimension == 3) {
      java.util.List<IExpr> faces = new java.util.ArrayList<>();
      for (IExpr cell : cells) {
        if (!cell.isAST(S.Polygon, 2) || !cell.first().isList()) {
          return F.NIL;
        }
        IAST list = cell.first().isListOfLists() ? (IAST) cell.first() : F.list(cell.first());
        for (IExpr face : list) {
          IAST points = points(coordinates, face);
          if (points.isNIL() || points.argSize() < 3) {
            return F.NIL;
          }
          faces.add(cyclicForm(points));
        }
      }
      faces.sort(IExpr::compareTo);
      return F.unaryAST1(S.BoundaryMeshRegion, F.List(faces.toArray(new IExpr[0])));
    }
    return F.NIL;
  }

  /** The coordinates of the indices, or {@link F#NIL} if an index is out of range. */
  private static IAST points(IAST coordinates, IExpr indices) {
    if (!indices.isList()) {
      return F.NIL;
    }
    IASTAppendable points = F.ListAlloc(indices.argSize());
    for (IExpr index : (IAST) indices) {
      int i = index.toIntDefault();
      if (i <= 0 || i > coordinates.argSize()) {
        return F.NIL;
      }
      points.append(coordinates.get(i));
    }
    return points;
  }

  /**
   * A ball is described by its center and its radius. In two dimensions <code>Ball</code> and
   * <code>Disk</code> - and <code>Sphere</code> and <code>Circle</code> - describe the same region,
   * so the two dimensional head is used for both.
   */
  private static @AllowNIL IExpr ballForm(IAST region, IBuiltInSymbol head2D,
      IBuiltInSymbol headND, EvalEngine engine) {
    IAST reg = RegionPrimitives.roundForm(region, engine);
    if (reg.argSize() > 2) {
      return sectorForm(reg, engine);
    }
    IExpr center;
    if (reg.argSize() == 0) {
      center = (reg.head() == S.Disk || reg.head() == S.Circle) ? F.List(F.C0, F.C0)
          : F.List(F.C0, F.C0, F.C0);
    } else if (reg.arg1().isList() && !reg.arg1().isListOfLists()) {
      center = reg.arg1();
    } else {
      return F.NIL;
    }
    IExpr radius = reg.argSize() >= 2 ? reg.arg2() : F.C1;
    if (radius.isList()) {
      return F.NIL;
    }
    if (headND == S.Ball && center.argSize() == 1) {
      IExpr segment =
          segmentForm(engine.evaluate(F.Subtract(((IAST) center).arg1(), radius)),
              engine.evaluate(F.Plus(((IAST) center).arg1(), radius)), engine);
      if (segment.isPresent()) {
        return segment;
      }
    }
    IBuiltInSymbol head = center.argSize() == 2 ? head2D : headND;
    return F.binaryAST2(head, center, radius);
  }

  /**
   * A sector or an arc whose angles increase and start between <code>0</code> and
   * <code>2*Pi</code>.
   *
   * @return {@link F#NIL} if the angles aren't real numbers or the radius is a list
   */
  private static @AllowNIL IExpr sectorForm(IAST reg, EvalEngine engine) {
    if (reg.argSize() != 3 || !reg.arg1().isList2() || reg.arg2().isList() || !reg.arg3().isList2()
        || !reg.arg3().first().isRealResult() || !reg.arg3().second().isRealResult()) {
      return F.NIL;
    }
    IAST angles = RegionPrimitives.orderedAngles((IAST) reg.arg3(), engine);
    IExpr start = engine.evaluate(F.Mod(angles.arg1(), F.C2Pi));
    if (engine.evaluate(F.Equal(start, F.C2Pi)).isTrue()) {
      start = F.C0;
    }
    IExpr end = engine.evaluate(F.Plus(start, F.Subtract(angles.arg2(), angles.arg1())));
    return F.ternaryAST3(reg.head(), reg.arg1(), reg.arg2(), F.list(start, end));
  }

  /**
   * The segment from <code>lower</code> to <code>upper</code> on the real line: the normal form of
   * an interval, a one dimensional box or ball and a line in one dimension.
   *
   * @return {@link F#NIL} if the ends are no finite numbers in increasing order
   */
  private static @AllowNIL IExpr segmentForm(IExpr lower, IExpr upper, EvalEngine engine) {
    return lower.isRealResult() && upper.isRealResult() && Double.isFinite(lower.evalfNaN())
        && Double.isFinite(upper.evalfNaN()) && engine.evaluate(F.Less(lower, upper)).isTrue()
            ? F.Line(F.list(F.list(lower), F.list(upper)))
            : F.NIL;
  }

  /** The two end points of a line segment are interchangeable. */
  private static IExpr lineForm(IAST reg, EvalEngine engine) {
    if (reg.argSize() != 1 || !reg.arg1().isListOfLists()) {
      return F.NIL;
    }
    IAST points = (IAST) reg.arg1();
    if (points.forAll(x -> x.argSize() == 1)) {
      // on the real line a polyline covers everything between its outermost points
      IAST numbers = points.map(x -> x.first());
      IExpr segment = segmentForm(engine.evaluate(numbers.apply(S.Min)),
          engine.evaluate(numbers.apply(S.Max)), engine);
      if (segment.isPresent()) {
        return segment;
      }
    }
    if (points.argSize() != 2) {
      return F.Line(points);
    }
    if (points.arg2().compareTo(points.arg1()) < 0) {
      return F.Line(F.list(points.arg2(), points.arg1()));
    }
    return F.Line(points);
  }

  /**
   * A cuboid is described by its lower and its upper corner, in the plane it is a rectangle.
   *
   * @return {@link F#NIL} if the cuboid isn't known to be extended in every direction
   */
  private static @AllowNIL IExpr cuboidForm(IAST reg, EvalEngine engine) {
    IAST corners = RegionPrimitives.boxCorners(reg);
    if (corners.isNIL()) {
      return F.NIL;
    }
    IAST lower = (IAST) engine.evaluate(corners.arg1());
    IAST upper = (IAST) engine.evaluate(corners.arg2());
    if (lower.argSize() == 1) {
      return segmentForm(lower.arg1(), upper.arg1(), engine);
    }
    if (lower.argSize() == 2) {
      return rectangleForm(F.binaryAST2(S.Rectangle, lower, upper), engine);
    }
    return lower.forAll((x, i) -> engine.evaluate(F.Less(x, upper.get(i))).isTrue(), 1)
        ? F.binaryAST2(S.Cuboid, lower, upper)
        : F.NIL;
  }

  /** An axis aligned rectangle is the polygon through its four corner points. */
  private static IExpr rectangleForm(IAST reg, EvalEngine engine) {
    IExpr lower;
    IExpr upper;
    if (reg.argSize() == 0) {
      lower = F.List(F.C0, F.C0);
      upper = F.List(F.C1, F.C1);
    } else if (reg.argSize() == 1 && reg.arg1().isList2()) {
      lower = reg.arg1();
      upper = engine.evaluate(F.Plus(lower, F.List(F.C1, F.C1)));
    } else if (reg.argSize() == 2 && reg.arg1().isList2() && reg.arg2().isList2()) {
      lower = reg.arg1();
      upper = reg.arg2();
    } else {
      return F.NIL;
    }
    IExpr x1 = ((IAST) lower).arg1();
    IExpr y1 = ((IAST) lower).arg2();
    IExpr x2 = ((IAST) upper).arg1();
    IExpr y2 = ((IAST) upper).arg2();
    return polygonForm(F.List(F.List(x1, y1), F.List(x2, y1), F.List(x2, y2), F.List(x1, y2)));
  }

  /**
   * The corner points of a polygon are cyclic and may be traversed in either direction. A corner
   * on the line through its neighbours isn't one. The lexicographically smallest of all those
   * orderings is used as the normal form.
   */
  private static IExpr polygonForm(IAST points) {
    IAST corners = withoutStraightCorners(points);
    if (corners.argSize() < 3) {
      return F.NIL;
    }
    return F.Polygon(cyclicForm(corners));
  }

  /**
   * The points without those, which repeat their predecessor or lie on the line through their
   * neighbours, for points with numeric coordinates in the plane.
   */
  private static IAST withoutStraightCorners(IAST points) {
    if (!points.forAll(p -> p.isList2() && p.first().isRealResult() && p.second().isRealResult())) {
      return points;
    }
    java.util.List<IExpr> list = new java.util.ArrayList<>();
    for (IExpr p : points) {
      list.add(p);
    }
    EvalEngine engine = EvalEngine.get();
    boolean changed = true;
    while (changed && list.size() >= 3) {
      changed = false;
      int n = list.size();
      for (int i = 0; i < n; i++) {
        IAST a = (IAST) list.get((i + n - 1) % n);
        IAST b = (IAST) list.get(i);
        IAST c = (IAST) list.get((i + 1) % n);
        IExpr cross = engine.evaluate(F.Subtract(
            F.Times(F.Subtract(b.arg1(), a.arg1()), F.Subtract(c.arg2(), a.arg2())),
            F.Times(F.Subtract(b.arg2(), a.arg2()), F.Subtract(c.arg1(), a.arg1()))));
        if (b.equals(a) || cross.isZero()) {
          list.remove(i);
          changed = true;
          break;
        }
      }
    }
    return F.List(list.toArray(new IExpr[0]));
  }

  /**
   * The lexicographically smallest ordering of the cyclic points, in either direction.
   */
  private static IAST cyclicForm(IAST points) {
    int n = points.argSize();
    IAST best = null;
    for (int direction = 0; direction < 2; direction++) {
      for (int start = 0; start < n; start++) {
        IASTAppendable rotated = F.ListAlloc(n);
        for (int i = 0; i < n; i++) {
          int index = direction == 0 ? (start + i) % n : (start - i + 2 * n) % n;
          rotated.append(points.get(index + 1));
        }
        if (best == null || rotated.compareTo(best) < 0) {
          best = rotated;
        }
      }
    }
    return best;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_0_INFINITY;
  }
}
