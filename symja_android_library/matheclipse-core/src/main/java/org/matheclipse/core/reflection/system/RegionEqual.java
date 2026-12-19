package org.matheclipse.core.reflection.system;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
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

    IExpr first = canonical(ast.arg1(), engine);
    if (!first.isPresent()) {
      return F.NIL;
    }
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
        equal = false;
      }
    }
    return equal ? S.True : S.False;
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
        return reg;
      case ID.Disk:
      case ID.Ball:
        return ballForm(reg, S.Disk, S.Ball, engine);
      case ID.Circle:
      case ID.Sphere:
        return ballForm(reg, S.Circle, S.Sphere, engine);
      case ID.Line:
        return lineForm(reg);
      case ID.Rectangle:
        return rectangleForm(reg, engine);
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
  private static IExpr ballForm(IAST reg, IBuiltInSymbol head2D, IBuiltInSymbol headND,
      EvalEngine engine) {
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
    IBuiltInSymbol head = center.argSize() == 2 ? head2D : headND;
    return F.binaryAST2(head, center, radius);
  }

  /** The two end points of a line segment are interchangeable. */
  private static IExpr lineForm(IAST reg) {
    if (reg.argSize() != 1 || !reg.arg1().isListOfLists()) {
      return F.NIL;
    }
    IAST points = (IAST) reg.arg1();
    if (points.argSize() != 2) {
      return F.Line(points);
    }
    if (points.arg2().compareTo(points.arg1()) < 0) {
      return F.Line(F.list(points.arg2(), points.arg1()));
    }
    return F.Line(points);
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
