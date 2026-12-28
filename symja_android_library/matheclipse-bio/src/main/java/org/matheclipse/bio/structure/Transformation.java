package org.matheclipse.bio.structure;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.bio.structure.Structure.Atom;
import org.matheclipse.bio.structure.Structure.Chain;
import org.matheclipse.bio.structure.Structure.Residue;

/** A rotation followed by a translation: <code>x -&gt; R.x + t</code>. */
public final class Transformation {

  public static final Transformation IDENTITY =
      new Transformation(new double[][] {{1, 0, 0, 0}, {0, 1, 0, 0}, {0, 0, 1, 0}});

  /** The rows of <code>R</code>, each with the element of <code>t</code> at its end. */
  private final double[][] m;

  /** @param rows three rows with four elements each */
  public Transformation(double[][] rows) {
    m = rows;
  }

  public double get(int row, int column) {
    return m[row][column];
  }

  public boolean isIdentity() {
    for (int i = 0; i < 3; i++) {
      for (int j = 0; j < 4; j++) {
        if (m[i][j] != (i == j ? 1.0 : 0.0)) {
          return false;
        }
      }
    }
    return true;
  }

  public double[] apply(double[] p) {
    return new double[] {m[0][0] * p[0] + m[0][1] * p[1] + m[0][2] * p[2] + m[0][3],
        m[1][0] * p[0] + m[1][1] * p[1] + m[1][2] * p[2] + m[1][3],
        m[2][0] * p[0] + m[2][1] * p[1] + m[2][2] * p[2] + m[2][3]};
  }

  /** The chain with its atoms moved and a new id. */
  Chain apply(Chain chain, String id) {
    if (isIdentity()) {
      return id.equals(chain.id) ? chain
          : new Chain(id, chain.authorId, chain.type, chain.sequence, chain.residues);
    }
    List<Residue> residues = new ArrayList<Residue>(chain.residues.size());
    for (Residue residue : chain.residues) {
      List<Atom> atoms = new ArrayList<Atom>(residue.atoms.size());
      for (Atom a : residue.atoms) {
        double[] p = apply(a.coordinates());
        atoms.add(new Atom(a.element, a.label, p[0], p[1], p[2], a.occupancy, a.temperature));
      }
      residues.add(new Residue(residue.name, residue.id, residue.authorId, atoms));
    }
    return new Chain(id, chain.authorId, chain.type, chain.sequence, residues);
  }

  /** This transformation applied to the result of <code>first</code>. */
  public Transformation after(Transformation first) {
    double[][] result = new double[3][4];
    for (int i = 0; i < 3; i++) {
      for (int j = 0; j < 4; j++) {
        result[i][j] = m[i][0] * first.m[0][j] + m[i][1] * first.m[1][j] + m[i][2] * first.m[2][j]
            + (j == 3 ? m[i][3] : 0.0);
      }
    }
    return new Transformation(result);
  }

  /** The inverse, for which the matrix must be a rotation. */
  public Transformation inverse() {
    double[][] result = new double[3][4];
    for (int i = 0; i < 3; i++) {
      for (int j = 0; j < 3; j++) {
        result[i][j] = m[j][i];
        result[i][3] -= m[j][i] * m[j][3];
      }
    }
    return new Transformation(result);
  }

  /**
   * The rotation and translation which move the points <code>x</code> as near as possible to the
   * points <code>y</code>, in the sense of the least sum of the squared distances. The rotation is
   * the unit quaternion which is the eigenvector for the largest eigenvalue of a symmetric matrix
   * (Horn 1987).
   *
   * @param n the number of points, the first ones of <code>x</code> and <code>y</code>
   */
  public static Transformation superposition(double[][] x, double[][] y, int n) {
    double[] cx = new double[3];
    double[] cy = new double[3];
    for (int i = 0; i < n; i++) {
      for (int k = 0; k < 3; k++) {
        cx[k] += x[i][k] / n;
        cy[k] += y[i][k] / n;
      }
    }
    double[][] s = new double[3][3];
    for (int i = 0; i < n; i++) {
      for (int k = 0; k < 3; k++) {
        double d = x[i][k] - cx[k];
        s[k][0] += d * (y[i][0] - cy[0]);
        s[k][1] += d * (y[i][1] - cy[1]);
        s[k][2] += d * (y[i][2] - cy[2]);
      }
    }
    double[] q = largestEigenvector(new double[][] { //
        {s[0][0] + s[1][1] + s[2][2], s[1][2] - s[2][1], s[2][0] - s[0][2], s[0][1] - s[1][0]},
        {s[1][2] - s[2][1], s[0][0] - s[1][1] - s[2][2], s[0][1] + s[1][0], s[2][0] + s[0][2]},
        {s[2][0] - s[0][2], s[0][1] + s[1][0], s[1][1] - s[0][0] - s[2][2], s[1][2] + s[2][1]},
        {s[0][1] - s[1][0], s[2][0] + s[0][2], s[1][2] + s[2][1], s[2][2] - s[0][0] - s[1][1]}});
    double w = q[0];
    double a = q[1];
    double b = q[2];
    double c = q[3];
    double[][] r = { //
        {w * w + a * a - b * b - c * c, 2 * (a * b - w * c), 2 * (a * c + w * b), 0},
        {2 * (a * b + w * c), w * w - a * a + b * b - c * c, 2 * (b * c - w * a), 0},
        {2 * (a * c - w * b), 2 * (b * c + w * a), w * w - a * a - b * b + c * c, 0}};
    for (int k = 0; k < 3; k++) {
      r[k][3] = cy[k] - r[k][0] * cx[0] - r[k][1] * cx[1] - r[k][2] * cx[2];
    }
    return new Transformation(r);
  }

  /** The unit eigenvector for the largest eigenvalue of a symmetric matrix, by Jacobi rotations. */
  private static double[] largestEigenvector(double[][] a) {
    final int n = a.length;
    double[][] v = new double[n][n];
    double norm = 0.0;
    for (int i = 0; i < n; i++) {
      v[i][i] = 1.0;
      for (int j = 0; j < n; j++) {
        norm += a[i][j] * a[i][j];
      }
    }
    for (int sweep = 0; sweep < 50; sweep++) {
      double off = 0.0;
      for (int p = 0; p < n; p++) {
        for (int q = p + 1; q < n; q++) {
          off += a[p][q] * a[p][q];
        }
      }
      if (off <= 1.0e-32 * norm) {
        break;
      }
      for (int p = 0; p < n; p++) {
        for (int q = p + 1; q < n; q++) {
          if (a[p][q] == 0.0) {
            continue;
          }
          double theta = (a[q][q] - a[p][p]) / (2 * a[p][q]);
          double t = (theta >= 0 ? 1.0 : -1.0) / (Math.abs(theta) + Math.hypot(theta, 1.0));
          double cos = 1.0 / Math.sqrt(t * t + 1.0);
          double sin = t * cos;
          for (int k = 0; k < n; k++) {
            double kp = a[k][p];
            double kq = a[k][q];
            a[k][p] = cos * kp - sin * kq;
            a[k][q] = sin * kp + cos * kq;
          }
          for (int k = 0; k < n; k++) {
            double pk = a[p][k];
            double qk = a[q][k];
            a[p][k] = cos * pk - sin * qk;
            a[q][k] = sin * pk + cos * qk;
          }
          for (int k = 0; k < n; k++) {
            double kp = v[k][p];
            double kq = v[k][q];
            v[k][p] = cos * kp - sin * kq;
            v[k][q] = sin * kp + cos * kq;
          }
        }
      }
    }
    int best = 0;
    for (int i = 1; i < n; i++) {
      if (a[i][i] > a[best][best]) {
        best = i;
      }
    }
    double[] result = new double[n];
    double length = 0.0;
    for (int k = 0; k < n; k++) {
      result[k] = v[k][best];
      length += result[k] * result[k];
    }
    length = Math.sqrt(length);
    for (int k = 0; k < n; k++) {
      result[k] /= length;
    }
    return result;
  }
}
