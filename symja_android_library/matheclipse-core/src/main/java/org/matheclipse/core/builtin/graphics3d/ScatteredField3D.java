package org.matheclipse.core.builtin.graphics3d;

import java.util.Arrays;
import java.util.List;
import org.matheclipse.core.graphics.DelaunayTetrahedra;
import org.matheclipse.core.graphics.GraphicsComplexBuilder;

/**
 * A function in space which is known at some points only, and linear on each of the tetrahedra which
 * join them.
 */
final class ScatteredField3D {

  /** The corners of a tetrahedron from each one on, without a change of its orientation. */
  private static final int[][] FROM_CORNER = {{0, 1, 2, 3}, {1, 0, 3, 2}, {2, 0, 1, 3}, {3, 0, 2, 1}};

  /** The corners of a tetrahedron from each edge on, without a change of its orientation. */
  private static final int[][] FROM_EDGE =
      {{0, 1, 2, 3}, {0, 2, 3, 1}, {0, 3, 1, 2}, {1, 2, 0, 3}, {1, 3, 2, 0}, {2, 3, 0, 1}};

  /** <code>{x, y, z, f}</code> for each point. */
  private final double[][] points;

  private final List<int[]> tetrahedra;

  private ScatteredField3D(double[][] points, List<int[]> tetrahedra) {
    this.points = points;
    this.tetrahedra = tetrahedra;
  }

  /**
   * @param points <code>{x, y, z, f}</code> for each point, no point twice
   * @param checkTimeLimit is called from time to time
   * @return <code>null</code> if the points lie in one plane
   */
  static ScatteredField3D of(double[][] points, Runnable checkTimeLimit) {
    final List<int[]> tetrahedra = DelaunayTetrahedra.of(points, checkTimeLimit);
    return tetrahedra.isEmpty() ? null : new ScatteredField3D(points, tetrahedra);
  }

  /** The values at the points. */
  double[] values() {
    return Arrays.stream(points).mapToDouble(p -> p[3]).toArray();
  }

  /**
   * Add the surface on which the function has the value <code>level</code>. Its faces show their
   * front to the side of the smaller values.
   */
  void addSurface(GraphicsComplexBuilder builder, double level) {
    for (int[] t : tetrahedra) {
      int below = 0;
      for (int i = 0; i < 4; i++) {
        if (points[t[i]][3] < level) {
          below |= 1 << i;
        }
      }
      for (int i = 0; i < 4; i++) {
        final int[] c = FROM_CORNER[i];
        if (below == 1 << i) {
          addFace(builder, level, t, new int[][] {{c[0], c[1]}, {c[0], c[3]}, {c[0], c[2]}});
        } else if (below == (15 ^ 1 << i)) {
          addFace(builder, level, t, new int[][] {{c[0], c[1]}, {c[0], c[2]}, {c[0], c[3]}});
        }
      }
      for (int[] c : FROM_EDGE) {
        if (below == (1 << c[0] | 1 << c[1])) {
          addFace(builder, level, t,
              new int[][] {{c[0], c[2]}, {c[1], c[2]}, {c[1], c[3]}, {c[0], c[3]}});
        }
      }
    }
    builder.averageNormals();
  }

  /** Add the polygon through the points at which the function has the value on some edges. */
  private void addFace(GraphicsComplexBuilder builder, double level, int[] tetrahedron,
      int[][] edges) {
    final int[] face = new int[edges.length];
    for (int i = 0; i < face.length; i++) {
      // from the smaller index, so that all tetrahedra round an edge get the same point
      final int a = tetrahedron[edges[i][0]];
      final int b = tetrahedron[edges[i][1]];
      final double[] from = points[Math.min(a, b)];
      final double[] to = points[Math.max(a, b)];
      final double s = (level - from[3]) / (to[3] - from[3]);
      face[i] = builder.addVertex(from[0] + s * (to[0] - from[0]), from[1] + s * (to[1] - from[1]),
          from[2] + s * (to[2] - from[2]), null, null);
    }
    for (int k = 1; k + 1 < face.length; k++) {
      // corners fall together where the function has the value at a point
      if (face[0] != face[k] && face[k] != face[k + 1] && face[0] != face[k + 1]) {
        builder.addPolygon(face[0], face[k], face[k + 1]);
      }
    }
  }
}
