package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.MeshFunctions;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <pre>
 * RegionQ(expr)
 * </pre>
 *
 * <blockquote>
 * <p>
 * returns <code>True</code> if <code>expr</code> is a valid geometric region.
 * </p>
 * </blockquote>
 */
public class RegionQ extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr arg1 = RegionPrimitives.unwrapRegion(ast.arg1());
    return isRegion(arg1) ? S.True : S.False;
  }

  /**
   * Test if <code>expr</code> is a mesh region or one of the bounded or unbounded geometric region
   * primitives. This is the one list of region heads; {@link BoundedRegionQ} only separates the
   * unbounded ones.
   *
   * @param expr the expression to test
   * @return <code>true</code> if <code>expr</code> is a region
   */
  public static boolean isRegion(IExpr expr) {
    if (!expr.isAST()) {
      return false;
    }
    if (MeshFunctions.isMeshRegion(expr)) {
      return true;
    }
    IExpr head = expr.head();
    if (head.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) head).ordinal()) {
        case ID.Circle:
        case ID.Disk:
        case ID.Annulus:
        case ID.Ball:
        case ID.Sphere:
          // a negative or non-real radius describes no region
          return expr.argSize() < 2 || org.matheclipse.core.eval.util.RegionPrimitives
              .validRadii(expr.second(), EvalEngine.get()) != null;
        case ID.Point:
        case ID.Line:
        case ID.DiskSegment:
        case ID.Rectangle:
        case ID.Cuboid:
        case ID.Triangle:
        case ID.Polygon:
        case ID.Polyhedron:
        case ID.Ellipsoid:
        case ID.Cylinder:
        case ID.Cone:
        case ID.Simplex:
        case ID.Parallelepiped:
        case ID.Parallelogram:
        case ID.Tetrahedron:
        case ID.Prism:
        case ID.Cube:
        case ID.Octahedron:
        case ID.Dodecahedron:
        case ID.Icosahedron:
        case ID.Torus:
        case ID.FilledTorus:
        case ID.SphericalShell:
        case ID.CapsuleShape:
        case ID.StadiumShape:
        case ID.EmptyRegion:
        case ID.HalfLine:
        case ID.InfiniteLine:
        case ID.HalfPlane:
        case ID.InfinitePlane:
        case ID.HalfSpace:
        case ID.FullRegion:
          return true;
        case ID.BooleanRegion:
          return BooleanRegions.isBooleanRegion(expr) && expr.second().argSize() > 0
              && ((IAST) expr.second()).forAll(RegionQ::isRegion);
        case ID.RegionProduct:
          return expr.argSize() > 0
              && ((IAST) expr).forAll(part -> part.isAST(S.Interval) || isRegion(part));
      }
    }
    return false;
  }

  /**
   * Is <code>expr</code> plainly no region: a number, a string, an array of numbers, a missing value
   * or an expression with an undefined head such as <code>f(x)</code>? A symbol may still stand for
   * a region.
   */
  public static boolean isNoRegion(IExpr expr) {
    if (expr.isNumber() || expr.isString()) {
      return true;
    }
    if (expr.isList()) {
      return ((IAST) expr).forAll(x -> x.isNumber() || (x.isList() && ((IAST) x).forAll(y -> y.isNumber())));
    }
    if (expr.isAST(S.Missing)) {
      return true;
    }
    return expr.isAST() && expr.head().isSymbol() && !expr.head().isBuiltInSymbol()
        && !MeshFunctions.isMeshRegion(expr);
  }

  /**
   * Print the message <code>reg</code> if <code>expr</code> is plainly no region.
   *
   * @return {@link F#NIL}
   */
  @AllowNIL
  public static IExpr checkRegion(ISymbol head, IExpr expr, EvalEngine engine) {
    if (isNoRegion(expr)) {
      // `1` is not a correctly specified region.
      return Errors.printMessage(head, "reg", F.list(expr), engine);
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
