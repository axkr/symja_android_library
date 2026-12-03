package org.matheclipse.core.numerics.series.dp.complex;

import org.hipparchus.complex.Complex;

/**
 * Implements the Wynn Rho algorithm for convergence of infinite series introduced in [1] and as
 * described in [2].
 * 
 * <p>
 * References:
 * <ul>
 * <li>[1] Wynn, Peter. "On a procrustean technique for the numerical transformation of slowly
 * convergent sequences and series." Mathematical Proceedings of the Cambridge Philosophical
 * Society. Vol. 52. No. 4. Cambridge University Press, 1956.</li>
 * <li>[2] Osada, Naoki. Acceleration methods for slowly convergent sequences and their
 * applications. Diss. PhD thesis, Nagoya University, 1993.</li>
 * </ul>
 * </p>
 */
public final class WynnRhoComplex extends OsadaAdaptiveAlgorithmComplex {

  private final Complex[][] myTab, myTab2;

  public WynnRhoComplex(final double tolerance, final int maxIters, final int patience) {
    super(tolerance, maxIters, patience);
    myTab = new Complex[2][maxIters + 1];
    myTab2 = new Complex[2][maxIters + 1];
    // entries a transform stopped short of are zero, as in the real WynnRho, not null
    for (Complex[] row : myTab) {
      java.util.Arrays.fill(row, Complex.ZERO);
    }
    for (Complex[] row : myTab2) {
      java.util.Arrays.fill(row, Complex.ZERO);
    }
  }

  @Override
  protected final Complex transform(final Complex xx, final boolean alphaTable, final int n,
      final Complex theta) {
    return wynnrho(xx, alphaTable ? myTab2 : myTab, n, theta);
  }

  private final Complex wynnrho(final Complex xx, final Complex[][] tab, final int n,
      final Complex theta) {
    status = 0;
    if (n != 1) {
      System.arraycopy(tab[1], 0, tab[0], 0, n);
    }
    tab[1][0] = xx;
    if (n == 1) {
      tab[1][1] = theta.negate().divide(xx);
      return xx;
    }
    Complex drho = tab[1][0].subtract(tab[0][0]);
    if (drho.norm() < TINY) {
      status = 1;
      return xx;
    }
    tab[1][1] = theta.negate().divide(drho);
    for (int k = 2; k <= n; ++k) {
      drho = tab[1][k - 1].subtract(tab[0][k - 1]);
      if (drho.norm() < TINY) {
        if ((k & 1) == 0) {
          status = 1;
          return xx;
        } else {
          return tab[1][k - 1];
        }
      }
      tab[1][k] = tab[0][k - 2].add((new Complex(k - 1.0).subtract(theta)).divide(drho));
    }
    if ((n & 1) == 0) {
      return tab[1][n];
    } else {
      return tab[1][n - 1];
    }
  }

  @Override
  public final String getName() {
    return "Wynn Rho";
  }
}
