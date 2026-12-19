package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * The Hessenberg and the Schur decomposition of a square matrix of arbitrary-precision numbers,
 * <code>a == p . t . ConjugateTranspose(p)</code> with a unitary <code>p</code>.
 *
 * <p>
 * A real matrix is reduced to upper Hessenberg form by Householder reflections and then to the real
 * Schur form by Francis' implicit double-shift QR iteration: <code>t</code> is upper triangular
 * except for 2x2 blocks on its diagonal, one for each pair of complex conjugate eigenvalues, and
 * <code>p</code> is orthogonal. A complex matrix is reduced to upper Hessenberg form by complex
 * Householder reflections and then to a triangular <code>t</code> by the single-shift QR iteration
 * with Givens rotations and the eigenvalue of the trailing 2x2 block nearer to its last diagonal
 * entry as shift. Both iterations use exceptional shifts after 10 and 30 (20) iterations without
 * deflation.
 *
 * <p>
 * All operations are done with the digits given to the methods; an entry below the diagonal is
 * deflated when it is smaller than <code>10^(3-digits)</code> times its diagonal neighbours.
 */
public final class ApfloatSchur {

  /** The largest number of QR iterations for one eigenvalue. */
  private static final int MAX_ITERATIONS = 100;

  private final FixedPrecisionApfloatHelper h;
  private final Runnable checkpoint;
  private final Apfloat epsilon;
  private final Apfloat[][] t;
  private final Apfloat[][] p;

  private ApfloatSchur(Apfloat[][] a, long digits, Runnable checkpoint) {
    h = new FixedPrecisionApfloatHelper(digits);
    this.checkpoint = checkpoint;
    epsilon = new Apfloat("1e-" + Math.max(1L, digits - 3L), digits);
    final int n = a.length;
    t = new Apfloat[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        t[i][j] = a[i][j].precision(digits);
      }
    }
    p = new Apfloat[n][n];
  }

  /**
   * The Hessenberg decomposition <code>{p, h}</code> of a real square matrix.
   *
   * @param a the matrix, which isn't changed
   * @param digits the working precision
   * @param checkpoint called in the long loops; it may throw to stop the computation, for a
   *        time limit
   */
  public static Apfloat[][][] hessenberg(Apfloat[][] a, long digits, Runnable checkpoint) {
    ApfloatSchur schur = new ApfloatSchur(a, digits, checkpoint);
    schur.toHessenberg();
    return new Apfloat[][][] {schur.p, schur.t};
  }

  /**
   * The real Schur decomposition <code>{p, t}</code> of a real square matrix.
   *
   * @param a the matrix, which isn't changed
   * @param digits the working precision
   * @param checkpoint called in the long loops; it may throw to stop the computation, for a
   *        time limit
   * @return <code>null</code> if the iteration doesn't converge
   */
  public static Apfloat[][][] realSchur(Apfloat[][] a, long digits, Runnable checkpoint) {
    ApfloatSchur schur = new ApfloatSchur(a, digits, checkpoint);
    schur.toHessenberg();
    if (!schur.toSchur()) {
      return null;
    }
    return new Apfloat[][][] {schur.p, schur.t};
  }

  private Apfloat abs(Apfloat x) {
    return ApfloatMath.abs(x);
  }

  private Apfloat add(Apfloat x, Apfloat y) {
    return h.add(x, y);
  }

  private Apfloat sub(Apfloat x, Apfloat y) {
    return h.subtract(x, y);
  }

  private Apfloat mul(Apfloat x, Apfloat y) {
    return h.multiply(x, y);
  }

  private Apfloat div(Apfloat x, Apfloat y) {
    return h.divide(x, y);
  }

  private Apfloat num(String value) {
    return new Apfloat(value, h.precision());
  }

  /**
   * Householder reduction of {@link #t} to upper Hessenberg form; {@link #p} receives the
   * accumulated orthogonal transformation.
   */
  private void toHessenberg() {
    final int n = t.length;
    final int high = n - 1;
    final Apfloat[] ort = new Apfloat[n];
    java.util.Arrays.fill(ort, Apfloat.ZERO);
    // the Householder vectors stay below the subdiagonal of t until p is formed
    for (int m = 1; m <= high - 1; m++) {
      checkpoint.run();
      Apfloat scale = Apfloat.ZERO;
      for (int i = m; i <= high; i++) {
        scale = add(scale, abs(t[i][m - 1]));
      }
      if (scale.signum() != 0) {
        Apfloat hh = Apfloat.ZERO;
        for (int i = high; i >= m; i--) {
          ort[i] = div(t[i][m - 1], scale);
          hh = add(hh, mul(ort[i], ort[i]));
        }
        Apfloat g = h.sqrt(hh);
        if (ort[m].signum() > 0) {
          g = g.negate();
        }
        hh = sub(hh, mul(ort[m], g));
        ort[m] = sub(ort[m], g);
        // t = (I - u u'/hh) t (I - u u'/hh)
        for (int j = m; j < n; j++) {
          Apfloat f = Apfloat.ZERO;
          for (int i = high; i >= m; i--) {
            f = add(f, mul(ort[i], t[i][j]));
          }
          f = div(f, hh);
          for (int i = m; i <= high; i++) {
            t[i][j] = sub(t[i][j], mul(f, ort[i]));
          }
        }
        for (int i = 0; i <= high; i++) {
          Apfloat f = Apfloat.ZERO;
          for (int j = high; j >= m; j--) {
            f = add(f, mul(ort[j], t[i][j]));
          }
          f = div(f, hh);
          for (int j = m; j <= high; j++) {
            t[i][j] = sub(t[i][j], mul(f, ort[j]));
          }
        }
        ort[m] = mul(scale, ort[m]);
        t[m][m - 1] = mul(scale, g);
      }
    }
    // accumulate the transformations
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        p[i][j] = i == j ? Apfloat.ONE : Apfloat.ZERO;
      }
    }
    for (int m = high - 1; m >= 1; m--) {
      if (t[m][m - 1].signum() != 0) {
        for (int i = m + 1; i <= high; i++) {
          ort[i] = t[i][m - 1];
        }
        for (int j = m; j <= high; j++) {
          Apfloat g = Apfloat.ZERO;
          for (int i = m; i <= high; i++) {
            g = add(g, mul(ort[i], p[i][j]));
          }
          g = div(div(g, ort[m]), t[m][m - 1]);
          for (int i = m; i <= high; i++) {
            p[i][j] = add(p[i][j], mul(g, ort[i]));
          }
        }
      }
    }
    // the Householder vectors below the subdiagonal are zeros of h
    for (int i = 2; i < n; i++) {
      for (int j = 0; j < i - 1; j++) {
        t[i][j] = Apfloat.ZERO;
      }
    }
  }

  /** The shifts of the double-shift QR step. */
  private static final class Shift {
    Apfloat x = Apfloat.ZERO;
    Apfloat y = Apfloat.ZERO;
    Apfloat w = Apfloat.ZERO;
    Apfloat exShift = Apfloat.ZERO;
  }

  /**
   * Francis' double-shift QR iteration on the Hessenberg matrix {@link #t}.
   *
   * @return <code>false</code> if an eigenvalue doesn't converge
   */
  private boolean toSchur() {
    final int n = t.length;
    Apfloat norm = Apfloat.ZERO;
    for (int i = 0; i < n; i++) {
      for (int j = Math.max(i - 1, 0); j < n; j++) {
        norm = add(norm, abs(t[i][j]));
      }
    }
    final Shift shift = new Shift();
    int iteration = 0;
    int iu = n - 1;
    while (iu >= 0) {
      checkpoint.run();
      final int il = smallSubDiagonal(iu, norm);
      if (il == iu) {
        // one root
        t[iu][iu] = add(t[iu][iu], shift.exShift);
        iu--;
        iteration = 0;
      } else if (il == iu - 1) {
        // two roots
        Apfloat pp = div(sub(t[iu - 1][iu - 1], t[iu][iu]), num("2"));
        Apfloat q = add(mul(pp, pp), mul(t[iu][iu - 1], t[iu - 1][iu]));
        t[iu][iu] = add(t[iu][iu], shift.exShift);
        t[iu - 1][iu - 1] = add(t[iu - 1][iu - 1], shift.exShift);
        if (q.signum() >= 0) {
          // two real roots: a rotation makes the block triangular
          Apfloat z = h.sqrt(abs(q));
          z = pp.signum() >= 0 ? add(pp, z) : sub(pp, z);
          final Apfloat x = t[iu][iu - 1];
          final Apfloat s = add(abs(x), abs(z));
          pp = div(x, s);
          q = div(z, s);
          final Apfloat r = h.sqrt(add(mul(pp, pp), mul(q, q)));
          pp = div(pp, r);
          q = div(q, r);
          for (int j = iu - 1; j < n; j++) {
            z = t[iu - 1][j];
            t[iu - 1][j] = add(mul(q, z), mul(pp, t[iu][j]));
            t[iu][j] = sub(mul(q, t[iu][j]), mul(pp, z));
          }
          for (int i = 0; i <= iu; i++) {
            z = t[i][iu - 1];
            t[i][iu - 1] = add(mul(q, z), mul(pp, t[i][iu]));
            t[i][iu] = sub(mul(q, t[i][iu]), mul(pp, z));
          }
          for (int i = 0; i < n; i++) {
            z = p[i][iu - 1];
            p[i][iu - 1] = add(mul(q, z), mul(pp, p[i][iu]));
            p[i][iu] = sub(mul(q, p[i][iu]), mul(pp, z));
          }
          t[iu][iu - 1] = Apfloat.ZERO;
        }
        iu -= 2;
        iteration = 0;
      } else {
        computeShift(il, iu, iteration, shift);
        if (++iteration > MAX_ITERATIONS) {
          return false;
        }
        final Apfloat[] hVec = new Apfloat[3];
        final int im = initQRStep(il, iu, shift, hVec);
        doubleQRStep(il, im, iu, shift, hVec, norm);
      }
    }
    return true;
  }

  private int smallSubDiagonal(int startIdx, Apfloat norm) {
    int l = startIdx;
    while (l > 0) {
      Apfloat s = add(abs(t[l - 1][l - 1]), abs(t[l][l]));
      if (s.signum() == 0) {
        s = norm;
      }
      if (abs(t[l][l - 1]).compareTo(mul(epsilon, s)) <= 0) {
        t[l][l - 1] = Apfloat.ZERO;
        break;
      }
      l--;
    }
    return l;
  }

  private void computeShift(int l, int idx, int iteration, Shift shift) {
    shift.x = t[idx][idx];
    shift.y = Apfloat.ZERO;
    shift.w = Apfloat.ZERO;
    if (l < idx) {
      shift.y = t[idx - 1][idx - 1];
      shift.w = mul(t[idx][idx - 1], t[idx - 1][idx]);
    }
    if (iteration == 10) {
      // exceptional shift
      shift.exShift = add(shift.exShift, shift.x);
      for (int i = 0; i <= idx; i++) {
        t[i][i] = sub(t[i][i], shift.x);
      }
      final Apfloat s =
          add(abs(t[idx][idx - 1]), idx >= 2 ? abs(t[idx - 1][idx - 2]) : Apfloat.ZERO);
      shift.x = mul(num("0.75"), s);
      shift.y = shift.x;
      shift.w = mul(num("-0.4375"), mul(s, s));
    }
    if (iteration == 30) {
      // another exceptional shift
      Apfloat s = div(sub(shift.y, shift.x), num("2"));
      s = add(mul(s, s), shift.w);
      if (s.signum() > 0) {
        s = h.sqrt(s);
        if (shift.y.compareTo(shift.x) < 0) {
          s = s.negate();
        }
        s = sub(shift.x, div(shift.w, add(div(sub(shift.y, shift.x), num("2")), s)));
        for (int i = 0; i <= idx; i++) {
          t[i][i] = sub(t[i][i], s);
        }
        shift.exShift = add(shift.exShift, s);
        shift.x = num("0.964");
        shift.y = shift.x;
        shift.w = shift.x;
      }
    }
  }

  private int initQRStep(int il, int iu, Shift shift, Apfloat[] hVec) {
    int im = iu - 2;
    while (im >= il) {
      final Apfloat z = t[im][im];
      final Apfloat r = sub(shift.x, z);
      final Apfloat s = sub(shift.y, z);
      hVec[0] = add(div(sub(mul(r, s), shift.w), t[im + 1][im]), t[im][im + 1]);
      hVec[1] = sub(sub(sub(t[im + 1][im + 1], z), r), s);
      hVec[2] = t[im + 2][im + 1];
      if (im == il) {
        break;
      }
      final Apfloat lhs = mul(abs(t[im][im - 1]), add(abs(hVec[1]), abs(hVec[2])));
      final Apfloat rhs =
          mul(abs(hVec[0]), add(add(abs(t[im - 1][im - 1]), abs(z)), abs(t[im + 1][im + 1])));
      if (lhs.compareTo(mul(epsilon, rhs)) < 0) {
        break;
      }
      im--;
    }
    return im;
  }

  private void doubleQRStep(int il, int im, int iu, Shift shift, Apfloat[] hVec, Apfloat norm) {
    final int n = t.length;
    Apfloat pp = hVec[0];
    Apfloat q = hVec[1];
    Apfloat r = hVec[2];
    for (int k = im; k <= iu - 1; k++) {
      final boolean notlast = k != iu - 1;
      if (k != im) {
        pp = t[k][k - 1];
        q = t[k + 1][k - 1];
        r = notlast ? t[k + 2][k - 1] : Apfloat.ZERO;
        shift.x = add(add(abs(pp), abs(q)), abs(r));
        if (shift.x.compareTo(mul(epsilon, norm)) <= 0) {
          continue;
        }
        pp = div(pp, shift.x);
        q = div(q, shift.x);
        r = div(r, shift.x);
      }
      Apfloat s = h.sqrt(add(add(mul(pp, pp), mul(q, q)), mul(r, r)));
      if (pp.signum() < 0) {
        s = s.negate();
      }
      if (s.signum() != 0) {
        if (k != im) {
          t[k][k - 1] = mul(s.negate(), shift.x);
        } else if (il != im) {
          t[k][k - 1] = t[k][k - 1].negate();
        }
        pp = add(pp, s);
        shift.x = div(pp, s);
        shift.y = div(q, s);
        final Apfloat z = div(r, s);
        q = div(q, pp);
        r = div(r, pp);
        for (int j = k; j < n; j++) {
          pp = add(t[k][j], mul(q, t[k + 1][j]));
          if (notlast) {
            pp = add(pp, mul(r, t[k + 2][j]));
            t[k + 2][j] = sub(t[k + 2][j], mul(pp, z));
          }
          t[k][j] = sub(t[k][j], mul(pp, shift.x));
          t[k + 1][j] = sub(t[k + 1][j], mul(pp, shift.y));
        }
        for (int i = 0; i <= Math.min(iu, k + 3); i++) {
          pp = add(mul(shift.x, t[i][k]), mul(shift.y, t[i][k + 1]));
          if (notlast) {
            pp = add(pp, mul(z, t[i][k + 2]));
            t[i][k + 2] = sub(t[i][k + 2], mul(pp, r));
          }
          t[i][k] = sub(t[i][k], pp);
          t[i][k + 1] = sub(t[i][k + 1], mul(pp, q));
        }
        for (int i = 0; i < n; i++) {
          pp = add(mul(shift.x, p[i][k]), mul(shift.y, p[i][k + 1]));
          if (notlast) {
            pp = add(pp, mul(z, p[i][k + 2]));
            p[i][k + 2] = sub(p[i][k + 2], mul(pp, r));
          }
          p[i][k] = sub(p[i][k], pp);
          p[i][k + 1] = sub(p[i][k + 1], mul(pp, q));
        }
      }
    }
    // the rounding noise below the subdiagonal
    for (int i = im + 2; i <= iu; i++) {
      t[i][i - 2] = Apfloat.ZERO;
      if (i > im + 2) {
        t[i][i - 3] = Apfloat.ZERO;
      }
    }
  }

  /**
   * The complex Schur decomposition <code>{p, t}</code> of a complex square matrix, with an upper
   * triangular <code>t</code>.
   *
   * @param a the matrix, which isn't changed
   * @param digits the working precision
   * @param checkpoint called in the long loops; it may throw to stop the computation, for a
   *        time limit
   * @return <code>null</code> if the iteration doesn't converge
   */
  public static Apcomplex[][][] complexSchur(Apcomplex[][] a, long digits,
      Runnable checkpoint) {
    final FixedPrecisionApcomplexHelper c = new FixedPrecisionApcomplexHelper(digits);
    final Apfloat epsilon = new Apfloat("1e-" + Math.max(1L, digits - 3L), digits);
    final int n = a.length;
    final Apcomplex[][] t = new Apcomplex[n][n];
    final Apcomplex[][] p = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        t[i][j] = a[i][j].precision(digits);
        p[i][j] = i == j ? Apcomplex.ONE : Apcomplex.ZERO;
      }
    }
    complexHessenberg(t, p, c, checkpoint);
    // the single-shift QR iteration
    Apfloat norm = Apfloat.ZERO;
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        norm = c.add(norm, c.abs(t[i][j])).real();
      }
    }
    Apcomplex shift = Apcomplex.ZERO;
    Apcomplex exShift = Apcomplex.ZERO;
    int iteration = 0;
    int iu = n - 1;
    while (iu > 0) {
      checkpoint.run();
      int il = iu;
      while (il > 0) {
        Apfloat s = c.add(c.abs(t[il - 1][il - 1]), c.abs(t[il][il])).real();
        if (s.signum() == 0) {
          s = norm;
        }
        if (c.abs(t[il][il - 1]).real().compareTo(c.multiply(epsilon, s).real()) <= 0) {
          t[il][il - 1] = Apcomplex.ZERO;
          break;
        }
        il--;
      }
      if (il == iu) {
        t[iu][iu] = c.add(t[iu][iu], exShift);
        iu--;
        iteration = 0;
        continue;
      }
      if (++iteration > MAX_ITERATIONS) {
        return null;
      }
      if (iteration == 10 || iteration == 20 || iteration == 30) {
        // exceptional shift: subtracted from the diagonal and added back when the entries deflate,
        // the QR step itself then runs without a shift
        Apfloat s = c.add(c.abs(t[iu][iu - 1]), iu > 1 ? c.abs(t[iu - 1][iu - 2]) : Apfloat.ZERO)
            .real();
        final Apcomplex exceptional =
            c.multiply(new Apfloat(iteration == 30 ? "0.964" : "0.75", digits), s);
        exShift = c.add(exShift, exceptional);
        for (int i = 0; i <= iu; i++) {
          t[i][i] = c.subtract(t[i][i], exceptional);
        }
        shift = Apcomplex.ZERO;
      } else {
        // the eigenvalue of the trailing 2x2 block nearer to its last diagonal entry
        final Apcomplex aa = t[iu - 1][iu - 1];
        final Apcomplex bb = t[iu - 1][iu];
        final Apcomplex cc = t[iu][iu - 1];
        final Apcomplex dd = t[iu][iu];
        final Apcomplex tr = c.add(aa, dd);
        final Apcomplex det = c.subtract(c.multiply(aa, dd), c.multiply(bb, cc));
        final Apcomplex disc = c.sqrt(c.subtract(c.multiply(tr, tr), c.multiply(det, new Apfloat(4))));
        final Apfloat half = new Apfloat("0.5", digits);
        final Apcomplex root1 = c.multiply(c.add(tr, disc), half);
        final Apcomplex root2 = c.multiply(c.subtract(tr, disc), half);
        shift = c.abs(c.subtract(root1, dd)).real().compareTo(c.abs(c.subtract(root2, dd)).real()) < 0
            ? root1
            : root2;
      }
      // one QR step with Givens rotations
      Apcomplex x = c.subtract(t[il][il], shift);
      Apcomplex y = t[il + 1][il];
      for (int k = il; k < iu; k++) {
        if (k > il) {
          x = t[k][k - 1];
          y = t[k + 1][k - 1];
        }
        final Apfloat absX = c.abs(x).real();
        final Apfloat absY = c.abs(y).real();
        if (absY.signum() == 0) {
          continue;
        }
        final Apfloat r = c.sqrt(c.add(c.multiply(absX, absX), c.multiply(absY, absY))).real();
        final Apfloat cs = c.divide(absX, r).real();
        final Apcomplex alpha = absX.signum() == 0 ? Apcomplex.ONE : c.divide(x, absX);
        final Apcomplex sn = c.divide(c.multiply(alpha, c.conj(y)), r);
        final Apcomplex snConj = c.conj(sn);
        for (int j = k == il ? k : k - 1; j < n; j++) {
          final Apcomplex t1 = t[k][j];
          final Apcomplex t2 = t[k + 1][j];
          t[k][j] = c.add(c.multiply(t1, cs), c.multiply(sn, t2));
          t[k + 1][j] = c.subtract(c.multiply(t2, cs), c.multiply(t1, snConj));
        }
        for (int i = 0; i <= Math.min(iu, k + 2); i++) {
          final Apcomplex t1 = t[i][k];
          final Apcomplex t2 = t[i][k + 1];
          t[i][k] = c.add(c.multiply(t1, cs), c.multiply(t2, snConj));
          t[i][k + 1] = c.subtract(c.multiply(t2, cs), c.multiply(t1, sn));
        }
        for (int i = 0; i < n; i++) {
          final Apcomplex p1 = p[i][k];
          final Apcomplex p2 = p[i][k + 1];
          p[i][k] = c.add(c.multiply(p1, cs), c.multiply(p2, snConj));
          p[i][k + 1] = c.subtract(c.multiply(p2, cs), c.multiply(p1, sn));
        }
        if (k > il) {
          t[k + 1][k - 1] = Apcomplex.ZERO;
        }
      }
    }
    if (n > 0) {
      t[0][0] = c.add(t[0][0], exShift);
    }
    // the rounding noise below the diagonal
    for (int i = 1; i < n; i++) {
      for (int j = 0; j < i; j++) {
        t[i][j] = Apcomplex.ZERO;
      }
    }
    return new Apcomplex[][][] {p, t};
  }

  /**
   * The Hessenberg decomposition <code>{p, h}</code> of a complex square matrix by Householder
   * reflections: <code>a == p . h . ConjugateTranspose(p)</code> with a unitary <code>p</code>.
   *
   * @param a the matrix, which isn't changed
   * @param digits the working precision
   * @param checkpoint called in the long loops; it may throw to stop the computation, for a
   *        time limit
   */
  public static Apcomplex[][][] complexHessenberg(Apcomplex[][] a, long digits,
      Runnable checkpoint) {
    final FixedPrecisionApcomplexHelper c = new FixedPrecisionApcomplexHelper(digits);
    final int n = a.length;
    final Apcomplex[][] t = new Apcomplex[n][n];
    final Apcomplex[][] p = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        t[i][j] = a[i][j].precision(digits);
        p[i][j] = i == j ? Apcomplex.ONE : Apcomplex.ZERO;
      }
    }
    complexHessenberg(t, p, c, checkpoint);
    return new Apcomplex[][][] {p, t};
  }

  /**
   * Reduction of <code>t</code> to upper Hessenberg form with a real subdiagonal. A step multiplies
   * with the unitary matrix <code>1 - tau*v*ConjugateTranspose(v)</code>, <code>v[0]</code> is 1,
   * which maps the column below the diagonal to the negative of its norm, times the sign of the
   * real part of its first element.
   */
  private static void complexHessenberg(Apcomplex[][] t, Apcomplex[][] p,
      FixedPrecisionApcomplexHelper c, Runnable checkpoint) {
    final int n = t.length;
    for (int k = 0; k < n - 1; k++) {
      checkpoint.run();
      final Apcomplex pivot = t[k + 1][k];
      Apfloat rest = Apfloat.ZERO;
      for (int i = k + 2; i < n; i++) {
        rest = c.add(rest, c.norm(t[i][k])).real();
      }
      if (rest.signum() == 0 && pivot.imag().signum() == 0) {
        continue;
      }
      final Apfloat norm = c.sqrt(c.add(rest, c.norm(pivot))).real();
      final Apfloat beta = pivot.real().signum() < 0 ? norm : norm.negate();
      final Apcomplex tau = c.divide(c.subtract(beta, pivot), beta);
      final Apcomplex scale = c.subtract(pivot, beta);
      final int length = n - (k + 1);
      final Apcomplex[] v = new Apcomplex[length];
      v[0] = Apcomplex.ONE;
      for (int i = 1; i < length; i++) {
        v[i] = c.divide(t[k + 1 + i][k], scale);
      }
      final Apcomplex conjugateTau = c.conj(tau);
      for (int j = k + 1; j < n; j++) {
        Apcomplex dot = Apcomplex.ZERO;
        for (int i = 0; i < length; i++) {
          dot = c.add(dot, c.multiply(c.conj(v[i]), t[k + 1 + i][j]));
        }
        dot = c.multiply(dot, conjugateTau);
        for (int i = 0; i < length; i++) {
          t[k + 1 + i][j] = c.subtract(t[k + 1 + i][j], c.multiply(dot, v[i]));
        }
      }
      multiplyRight(t, v, tau, k + 1, c);
      multiplyRight(p, v, tau, k + 1, c);
      t[k + 1][k] = beta;
      for (int i = k + 2; i < n; i++) {
        t[i][k] = Apcomplex.ZERO;
      }
    }
  }

  /**
   * Multiply the columns from <code>first</code> of <code>m</code> by
   * <code>1 - tau*v*ConjugateTranspose(v)</code> from the right.
   */
  private static void multiplyRight(Apcomplex[][] m, Apcomplex[] v, Apcomplex tau, int first,
      FixedPrecisionApcomplexHelper c) {
    for (Apcomplex[] row : m) {
      Apcomplex dot = Apcomplex.ZERO;
      for (int j = 0; j < v.length; j++) {
        dot = c.add(dot, c.multiply(row[first + j], v[j]));
      }
      dot = c.multiply(dot, tau);
      for (int j = 0; j < v.length; j++) {
        row[first + j] = c.subtract(row[first + j], c.multiply(dot, c.conj(v[j])));
      }
    }
  }
}
