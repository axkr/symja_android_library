package org.matheclipse.core.reflection.system;

import org.hipparchus.ode.EquationsMapper;
import org.hipparchus.ode.ExpandableODE;
import org.hipparchus.ode.ODEState;
import org.hipparchus.ode.ODEStateAndDerivative;
import org.hipparchus.ode.nonstiff.AdaptiveStepsizeIntegrator;
import org.hipparchus.util.FastMath;

/**
 * An integrator for stiff systems, whose steps solve linear systems with the Jacobian of the right
 * hand side.
 *
 * <p>
 * It plugs into the integrator framework as an ordinary adaptive integrator: step handlers such as
 * a {@link org.hipparchus.ode.DenseOutputModel} and event detectors work with it unchanged.
 */
abstract class StiffIntegrator extends AdaptiveStepsizeIntegrator {

  /** The partial derivatives of the right hand side <code>f(t, y)</code>. */
  interface Jacobian {
    /**
     * Fill <code>dfdy[i][j] = df_i/dy_j</code> and <code>dfdt[i] = df_i/dt</code> at
     * <code>(t, y)</code>.
     *
     * @return <code>false</code> if they could not be computed; they are then approximated by
     *         finite differences
     */
    boolean compute(double t, double[] y, double[][] dfdy, double[] dfdt);

    /**
     * Whether a component isn't integrated, but a function of the time and the integrated ones. Its
     * row and column in the derivatives are zero.
     */
    default boolean isDerived(int component) {
      return false;
    }

    /** Set the derived components of <code>y</code> to their values at <code>(t, y)</code>. */
    default void derive(double t, double[] y) {}

    /**
     * Set the derived components of a small change of the state to the ones which follow from the
     * integrated ones, with the derivatives of the last {@link #compute}.
     */
    default void deriveChange(double[] change) {}
  }

  /** The partial derivatives of the right hand side, or <code>null</code>. */
  protected final Jacobian fJacobian;

  /** Called once per step, to stop an integration which has run out of time. */
  protected final Runnable fCheck;

  /** The components whose derivatives are always zero: only events change them. */
  private boolean[] fConstant = null;

  /**
   * @param name the name of the method
   * @param minStep the smallest step before the integration gives up
   * @param maxStep the largest step
   * @param absoluteTolerance the allowed absolute local error
   * @param relativeTolerance the allowed relative local error
   * @param jacobian the partial derivatives of the right hand side, or <code>null</code> to
   *        approximate them by finite differences
   * @param check called once per step; may throw to stop the integration
   */
  StiffIntegrator(String name, double minStep, double maxStep, double absoluteTolerance,
      double relativeTolerance, Jacobian jacobian, Runnable check) {
    super(name, minStep, maxStep, absoluteTolerance, relativeTolerance);
    this.fJacobian = jacobian;
    this.fCheck = check;
  }

  @Override
  public final ODEStateAndDerivative integrate(ExpandableODE equations, ODEState initialState,
      double finalTime) {
    sanityChecks(initialState, finalTime);
    setStepStart(initIntegration(equations, initialState, finalTime));
    steps(equations.getMapper(), finalTime > initialState.getTime(), finalTime);
    final ODEStateAndDerivative finalState = getStepStart();
    resetInternalState();
    return finalState;
  }

  /** Take the steps from the current start of a step to <code>finalTime</code>. */
  protected abstract void steps(EquationsMapper mapper, boolean forward, double finalTime);

  /** The size of the next step, which ends at <code>finalTime</code> if it would get behind it. */
  protected double nextStep(double size, boolean forward, double finalTime) {
    final double start = getStepStart().getTime();
    final double end = start + size;
    final double filtered = getStepSizeHelper().filterStep(size, forward,
        forward ? end >= finalTime : end <= finalTime);
    final double filteredEnd = start + filtered;
    return (forward ? filteredEnd >= finalTime : filteredEnd <= finalTime) ? finalTime - start
        : filtered;
  }

  /** Stop an integration which has run out of time. */
  protected void check() {
    if (fCheck != null) {
      fCheck.run();
    }
  }

  /** @param constant which of the components have always the derivative zero */
  void setConstant(boolean[] constant) {
    fConstant = constant;
  }

  /**
   * The partial derivatives at <code>(t, y)</code>, from the {@link Jacobian} if it can, otherwise
   * by forward differences.
   *
   * @param f0 the right hand side at <code>(t, y)</code>
   * @return whether the {@link Jacobian} was used
   */
  protected boolean jacobian(double t, double[] y, double[] f0, double[][] dfdy, double[] dfdt) {
    if (fJacobian != null && fJacobian.compute(t, y, dfdy, dfdt) && isFinite(dfdy, dfdt)) {
      return true;
    }
    final int n = y.length;
    final double root = FastMath.sqrt(FastMath.ulp(1.0));
    final double[] shifted = y.clone();
    for (int j = 0; j < n; j++) {
      if (fConstant != null && j < fConstant.length && fConstant[j]) {
        // this component stays the same during a step
        for (int i = 0; i < n; i++) {
          dfdy[i][j] = 0.0;
        }
        continue;
      }
      double delta = root * FastMath.max(1.0e-5, FastMath.abs(y[j]));
      shifted[j] = y[j] + delta;
      double[] f = computeDerivatives(t, shifted);
      if (!isFinite(f)) {
        // there may be values only on the other side
        delta = -delta;
        shifted[j] = y[j] + delta;
        f = computeDerivatives(t, shifted);
      }
      for (int i = 0; i < n; i++) {
        dfdy[i][j] = (f[i] - f0[i]) / delta;
      }
      shifted[j] = y[j];
    }
    final double delta = root * FastMath.max(1.0e-5, FastMath.abs(t));
    final double[] f = computeDerivatives(t + delta, y);
    for (int i = 0; i < n; i++) {
      dfdt[i] = (f[i] - f0[i]) / delta;
    }
    return false;
  }

  protected static boolean isFinite(double[] values) {
    for (double value : values) {
      if (!Double.isFinite(value)) {
        return false;
      }
    }
    return true;
  }

  protected static boolean isFinite(double[][] dfdy, double[] dfdt) {
    for (int i = 0; i < dfdt.length; i++) {
      if (!Double.isFinite(dfdt[i])) {
        return false;
      }
      for (double value : dfdy[i]) {
        if (!Double.isFinite(value)) {
          return false;
        }
      }
    }
    return true;
  }

  /** The largest distance of a nonzero entry below the diagonal of <code>a</code> to it. */
  protected static int lowerBand(double[][] a) {
    int band = 0;
    for (int i = 0; i < a.length; i++) {
      for (int j = 0; j < i - band; j++) {
        if (a[i][j] != 0.0) {
          band = i - j;
          break;
        }
      }
    }
    return band;
  }

  /** The largest distance of a nonzero entry above the diagonal of <code>a</code> to it. */
  protected static int upperBand(double[][] a) {
    int band = 0;
    for (int i = 0; i < a.length; i++) {
      for (int j = a.length - 1; j > i + band; j--) {
        if (a[i][j] != 0.0) {
          band = j - i;
          break;
        }
      }
    }
    return band;
  }

  /**
   * Replace <code>a</code> by its LU decomposition with partial pivoting. A row swap leaves the
   * multipliers of the columns before it where they are, which {@link #solve} relies on and which
   * keeps them within the band.
   *
   * @param lower the entries more than <code>lower</code> below the diagonal are zero
   * @param upper the entries more than <code>upper</code> above the diagonal are zero
   * @return <code>false</code> if it is singular
   */
  protected static boolean decompose(double[][] a, int[] pivot, int lower, int upper) {
    final int n = a.length;
    for (int k = 0; k < n; k++) {
      final int lastRow = FastMath.min(n - 1, k + lower);
      final int lastColumn = FastMath.min(n - 1, k + lower + upper);
      int p = k;
      double largest = FastMath.abs(a[k][k]);
      for (int i = k + 1; i <= lastRow; i++) {
        if (FastMath.abs(a[i][k]) > largest) {
          largest = FastMath.abs(a[i][k]);
          p = i;
        }
      }
      if (!(largest > 0.0) || !Double.isFinite(largest)) {
        return false;
      }
      pivot[k] = p;
      if (p != k) {
        for (int j = k; j <= lastColumn; j++) {
          final double swap = a[p][j];
          a[p][j] = a[k][j];
          a[k][j] = swap;
        }
      }
      for (int i = k + 1; i <= lastRow; i++) {
        final double factor = a[i][k] / a[k][k];
        a[i][k] = factor;
        if (factor != 0.0) {
          for (int j = k + 1; j <= lastColumn; j++) {
            a[i][j] -= factor * a[k][j];
          }
        }
      }
    }
    return true;
  }

  /** Overwrite <code>b</code> with the solution of <code>a.x == b</code>, factored by decompose. */
  protected static void solve(double[][] lu, int[] pivot, int lower, int upper, double[] b) {
    final int n = b.length;
    for (int k = 0; k < n; k++) {
      final int p = pivot[k];
      if (p != k) {
        double swap = b[p];
        b[p] = b[k];
        b[k] = swap;
      }
      final int lastRow = FastMath.min(n - 1, k + lower);
      for (int i = k + 1; i <= lastRow; i++) {
        b[i] -= lu[i][k] * b[k];
      }
    }
    for (int i = n - 1; i >= 0; i--) {
      final int lastColumn = FastMath.min(n - 1, i + lower + upper);
      double sum = b[i];
      for (int j = i + 1; j <= lastColumn; j++) {
        sum -= lu[i][j] * b[j];
      }
      b[i] = sum / lu[i][i];
    }
  }
}
