package org.matheclipse.core.reflection.system;

import org.matheclipse.core.builtin.MeshFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;

public class RegionEmbeddingDimension extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    int dim = getEmbeddingDimension(RegionPrimitives.unwrapRegion(ast.arg1()));
    return dim >= 0 ? F.ZZ(dim) : F.NIL;
  }

  public static int getEmbeddingDimension(IExpr reg) {
    if (reg.isAST()) {
      IAST ast = (IAST) reg;
      IExpr head = ast.head();
      if (MeshFunctions.isMeshRegion(reg)) {
        // a mesh region is full dimensional
        return MeshFunctions.embeddingDimension((IAST) reg);
      }
      if (head.isBuiltInSymbol()) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.Point:
          case ID.Line:
          case ID.Triangle:
          case ID.Polygon:
          case ID.HalfLine:
          case ID.InfiniteLine:
            if (ast.argSize() == 0) {
              return 2;
            }
            return firstVectorSize(ast.arg1());
          case ID.Simplex:
            if (ast.argSize() == 0) {
              return 2;
            }
            if (ast.arg1().isInteger()) {
              return ast.arg1().toIntDefault();
            }
            return firstVectorSize(ast.arg1());
          case ID.Interval:
            return 1;
          case ID.RegionProduct:
            return RegionPrimitives.productDimension(ast,
                RegionEmbeddingDimension::getEmbeddingDimension);
          case ID.Parallelepiped:
            if (ast.argSize() == 0) {
              return -1;
            }
            return firstVectorSize(ast.arg1());
          case ID.Disk:
          case ID.Circle:
          case ID.Rectangle:
          case ID.Annulus:
            if (ast.argSize() == 0) {
              return 2;
            }
            if (ast.arg1().isList()) {
              return ast.arg1().argSize();
            }
            return -1;
          case ID.Ball:
          case ID.Sphere:
          case ID.Cuboid:
          case ID.Ellipsoid:
            if (ast.argSize() == 0) {
              return 3;
            }
            if (ast.arg1().isList()) {
              return ast.arg1().argSize();
            }
            return -1;
          case ID.Cylinder:
          case ID.Cone:
            if (ast.argSize() == 0) {
              return 3;
            }
            if (ast.arg1().isList()) {
              return firstVectorSize(ast.arg1());
            }
            return -1;
          case ID.Tetrahedron:
          case ID.Prism:
          case ID.Cube:
          case ID.Octahedron:
          case ID.Dodecahedron:
          case ID.Icosahedron:
          case ID.Torus:
          case ID.FilledTorus:
          case ID.SphericalShell:
            return 3;
          case ID.CapsuleShape:
            if (ast.argSize() == 0) {
              return 3;
            }
            return firstVectorSize(ast.arg1());
          case ID.Parallelogram:
          case ID.HalfPlane:
          case ID.InfinitePlane:
          case ID.StadiumShape:
            if (ast.argSize() == 0) {
              return 2;
            }
            return firstVectorSize(ast.arg1());
          case ID.EmptyRegion:
          case ID.FullRegion:
            // EmptyRegion(n) and FullRegion(n) live in the n-dimensional space
            return ast.argSize() == 1 ? ast.arg1().toIntDefault(-1) : -1;
          case ID.ImplicitRegion:
            // ImplicitRegion(cond, {x,y,...}) has one coordinate per variable
            return ast.argSize() == 2 && ast.arg2().isList() ? ast.arg2().argSize() : -1;
          case ID.ParametricRegion:
          {
            // ParametricRegion({x1,...,xn}, {params}) and ParametricRegion({{x1,...,xn}, cond},
            // {params}) map into n coordinates
            IAST functions = ParametricRegion.coordinateFunctions(ast);
            return ast.argSize() == 2 && functions.isPresent() ? functions.argSize() : -1;
          }
          case ID.BooleanRegion:
            // the parts live in the space, the function only combines them
            return ast.argSize() == 2 && ast.arg2().isList()
                ? combinedEmbeddingDimension((IAST) ast.arg2())
                : -1;
          case ID.RegionUnion:
          case ID.RegionIntersection:
          case ID.RegionDifference:
          case ID.RegionSymmetricDifference:
            return combinedEmbeddingDimension(ast);
          case ID.HalfSpace:
            // HalfSpace(normalVector, c)
            if (ast.argSize() >= 1 && ast.arg1().isList()) {
              return ast.arg1().argSize();
            }
            return -1;
          case ID.DiskSegment:
            if (ast.argSize() == 3 && ast.arg1().isList()) {
              return ast.arg1().argSize();
            }
            return -1;
        }
      }
    }
    return -1;
  }

  /**
   * All the parts of a Boolean combination of regions have to live in the same space, otherwise the
   * combination is not a region.
   *
   * @return <code>-1</code> if the parts disagree or if one of them has no embedding dimension
   */
  private static int combinedEmbeddingDimension(IAST ast) {
    int dimension = -1;
    for (int i = 1; i < ast.size(); i++) {
      int part = getEmbeddingDimension(ast.get(i));
      if (part < 0) {
        return -1;
      }
      if (dimension < 0) {
        dimension = part;
      } else if (dimension != part) {
        return -1;
      }
    }
    return dimension;
  }

  /**
   * Recursively walks into lists until it finds a flat vector (list of non-lists) to determine the
   * mathematical coordinate dimension.
   */
  private static int firstVectorSize(IExpr expr) {
    if (expr.isList()) {
      IAST list = (IAST) expr;
      if (list.argSize() > 0) {
        if (!list.arg1().isList()) {
          return list.argSize();
        } else {
          return firstVectorSize(list.arg1());
        }
      }
    }
    return -1;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
