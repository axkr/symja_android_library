package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.ode.EquationsMapper;
import org.hipparchus.ode.LocalizedODEFormats;
import org.hipparchus.ode.ODEStateAndDerivative;
import org.hipparchus.ode.sampling.AbstractODEStateInterpolator;
import org.hipparchus.util.FastMath;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * An adaptive implicit Runge-Kutta integrator for very stiff systems: the Radau IIA method with
 * three stages and order 5, an embedded formula of order 3 and the collocation polynomial as
 * continuous extension (Hairer, Wanner: Solving Ordinary Differential Equations II, section IV.8).
 *
 * <p>
 * The stages <code>z[i] == y(t+c[i]*h) - y(t)</code> solve a nonlinear system, by a simplified
 * Newton iteration with the Jacobian of the right hand side. A change of variables splits its linear
 * systems into a real and a complex one of the size of the equations. The Jacobian only determines
 * how fast the iteration converges, not the result. So it may be that of an earlier step, and its
 * errors don't reduce the order of the method, unlike those of {@link RosenbrockIntegrator}.
 */
final class RadauIntegrator extends StiffIntegrator {

  private static final double ROOT6 = 2.449489742783178;

  /** The times of the stages, the last one is the end of the step. */
  private static final double C1 = (4.0 - ROOT6) / 10.0, C2 = (4.0 + ROOT6) / 10.0;

  /** The weights of the stages in the error. */
  private static final double E1 = -(13.0 + 7.0 * ROOT6) / 3.0, E2 = (-13.0 + 7.0 * ROOT6) / 3.0,
      E3 = -1.0 / 3.0;

  /** The weights of the stages in the derivative of their polynomial at the start of the step. */
  private static final double W1 = C2 / (C1 * (C1 - C2) * (C1 - 1.0)),
      W2 = C1 / (C2 * (C2 - C1) * (C2 - 1.0)), W3 = C1 * C2 / ((1.0 - C1) * (1.0 - C2));

  /** The largest value of <code>s*(s-C1)*(s-C2)*(s-1)</code> between 0 and 1. */
  private static final double LARGEST_W = 0.0182;

  /**
   * The eigenvalues <code>GAMMA</code> and <code>ALPHA +- BETA*I</code> of the inverse of the
   * matrix of the method.
   */
  private static final double GAMMA = 3.637834252744496, ALPHA = 2.681082873627752,
      BETA = 3.0504301992474106;

  /** The change of variables which gives that matrix its real block diagonal form. */
  private static final double T11 = 0.09123239487089295, T12 = -0.1412552950209542,
      T13 = -0.030029194105147424;
  private static final double T21 = 0.241717932707107, T22 = 0.20412935229379994,
      T23 = 0.3829421127572619;
  private static final double T31 = 0.9660481826150930;

  /** Its inverse. */
  private static final double TI11 = 4.325579890063155, TI12 = 0.33919925181580987,
      TI13 = 0.5417705399358749;
  private static final double TI21 = -4.178718591551905, TI22 = -0.3276828207610624,
      TI23 = 0.47662355450055046;
  private static final double TI31 = -0.5028726349457869, TI32 = 2.571926949855605,
      TI33 = -0.5960392048282249;

  /** The most iterations for the stages of one step. */
  private static final int MAX_ITERATIONS = 7;

  /**
   * The corrections of the second iteration may be larger than the first ones by this factor. They
   * are about as large if the error of the Jacobian couples a component which decays fast with
   * another one, and the next corrections are then much smaller.
   */
  private static final double MAX_SECOND_RATIO = 5.0;

  /** The error of the iteration relative to the tolerances. */
  private static final double ITERATION_GOAL = 0.01;

  /**
   * The integration stops with a {@link NoConvergence} if so many more steps were without a
   * convergence than with one, although their last correction was smaller than the tolerances.
   */
  private static final int MAX_UNCONVERGED = 100;

  /**
   * Thrown between two steps where the equations jump or change too fast for the iteration, but
   * only by values within the tolerances. A method without an iteration goes on there.
   */
  static final class NoConvergence extends RuntimeException {
    private static final long serialVersionUID = 1L;

    NoConvergence() {
      super("no convergence", null, false, false);
    }
  }

  /**
   * The Jacobian is kept if the iteration converged at least this fast: the second bound is for one
   * from finite differences, which takes an evaluation of the right hand side for each component.
   */
  private static final double FAST_CONVERGENCE = 1.0e-3, FAST_CONVERGENCE_OF_DIFFERENCES = 0.1;

  /** The step size control: safety factor and the bounds of the change of one step. */
  private static final double SAFETY = 0.9, MIN_REDUCTION = 0.2, MAX_GROWTH = 8.0;

  /** A step which would grow by less than this keeps its size and the decomposed matrices. */
  private static final double SMALL_GROWTH = 1.2;

  RadauIntegrator(double minStep, double maxStep, double absoluteTolerance,
      double relativeTolerance, Jacobian jacobian, Runnable check) {
    super("Radau", minStep, maxStep, absoluteTolerance, relativeTolerance, jacobian, check);
  }

  @Override
  @SuppressFBWarnings(value = "FE_FLOATING_POINT_EQUALITY",
      justification = "an event handler which stopped the step returns a different time")
  protected void steps(final EquationsMapper mapper, final boolean forward,
      final double finalTime) {
    final int n = mapper.getTotalDimension();
    final int mainDimension = getStepSizeHelper().getMainSetDimension();

    // the matrices of the real and of the complex linear system
    final double[][] real = new double[n][n];
    final double[][] re = new double[n][n], im = new double[n][n];
    final int[] realPivot = new int[n], pivot = new int[n];
    final double[][] dfdy = new double[n][n];
    final double[] dfdt = new double[n];
    final double[][] z = new double[3][n], w = new double[3][n], f = new double[3][];
    final double[] d1 = new double[n], d2 = new double[n], d3 = new double[n];
    final double[] yStage = new double[n], error = new double[n], scale = new double[n];

    // the last step, whose polynomial is the start of the iteration, or null
    StepInterpolator last = null;
    boolean derives = false;
    boolean isCurrent = false;
    boolean needsJacobian = true;
    int lower = 0, upper = 0;
    double decomposedStep = Double.NaN;
    double convergence = 1.0;
    double acceptedStep = 0.0, acceptedError = 0.0;
    int unconverged = 0;

    double hNew = 0.0;
    boolean firstTime = true;
    setIsLastStep(false);
    do {
      check();
      if (unconverged > MAX_UNCONVERGED) {
        throw new NoConvergence();
      }
      final ODEStateAndDerivative start = getStepStart();
      final double t = start.getTime();
      final double[] y = start.getCompleteState();
      final double[] f0 = start.getCompleteDerivative();
      final double tolerance = getStepSizeHelper().getTolerance(0, 1.0);
      final double iterationGoal =
          FastMath.max(10.0 * FastMath.ulp(1.0) / tolerance, ITERATION_GOAL);
      for (int i = 0; i < n; i++) {
        scale[i] = getStepSizeHelper().getTolerance(FastMath.min(i, mainDimension - 1),
            FastMath.abs(y[i]));
      }
      if (needsJacobian) {
        derives = jacobian(t, y, f0, dfdy, dfdt);
        lower = lowerBand(dfdy);
        upper = upperBand(dfdy);
        isCurrent = true;
        needsJacobian = false;
        decomposedStep = Double.NaN;
      }
      if (firstTime) {
        hNew = initializeStep(forward, 4, Arrays.copyOf(scale, mainDimension), start);
        if (!Double.isFinite(hNew)) {
          hNew = NDSolve.SMALL_START * (finalTime - t);
        }
        firstTime = false;
      }

      double size = Double.POSITIVE_INFINITY;
      boolean rejected = false;
      int iterations = 0;
      double[] yNew = null;
      double[] fNew = null;
      while (!(size < 1.0)) {
        check();
        setStepSize(hNew);
        if (forward ? t + getStepSize() >= finalTime : t + getStepSize() <= finalTime) {
          setStepSize(finalTime - t);
        }
        final double h = getStepSize();
        if (h != decomposedStep) {
          if (!decomposeAll(dfdy, h, real, realPivot, re, im, pivot, lower, upper)) {
            // singular for this step size: try a smaller one
            rejected = true;
            decomposedStep = Double.NaN;
            hNew = getStepSizeHelper().filterStep(h * 0.5, forward, false);
            continue;
          }
          decomposedStep = h;
        }

        // the start of the iteration
        for (int k = 0; k < 3; k++) {
          if (last == null) {
            Arrays.fill(z[k], 0.0);
          } else {
            last.extrapolate(h, k == 0 ? C1 : k == 1 ? C2 : 1.0, z[k]);
          }
        }
        for (int i = 0; i < n; i++) {
          w[0][i] = TI11 * z[0][i] + TI12 * z[1][i] + TI13 * z[2][i];
          w[1][i] = TI21 * z[0][i] + TI22 * z[1][i] + TI23 * z[2][i];
          w[2][i] = TI31 * z[0][i] + TI32 * z[1][i] + TI33 * z[2][i];
        }

        // simplified Newton iteration
        convergence = FastMath.pow(FastMath.max(convergence, FastMath.ulp(1.0)), 0.8);
        double lastNorm = 0.0, lastRatio = 0.0, theta = 0.0;
        boolean converged = false;
        double factor = 0.5;
        for (iterations = 1; iterations <= MAX_ITERATIONS; iterations++) {
          boolean isFinite = true;
          for (int k = 0; k < 3 && isFinite; k++) {
            for (int i = 0; i < n; i++) {
              yStage[i] = y[i] + z[k][i];
            }
            f[k] = computeDerivatives(t + (k == 0 ? C1 : k == 1 ? C2 : 1.0) * h, yStage).clone();
            isFinite = isFinite(f[k]);
          }
          if (!isFinite) {
            break;
          }
          final double gamma = GAMMA / h, alpha = ALPHA / h, beta = BETA / h;
          for (int i = 0; i < n; i++) {
            final double f1 = f[0][i], f2 = f[1][i], f3 = f[2][i];
            d1[i] = TI11 * f1 + TI12 * f2 + TI13 * f3 - gamma * w[0][i];
            d2[i] = TI21 * f1 + TI22 * f2 + TI23 * f3 - alpha * w[1][i] + beta * w[2][i];
            d3[i] = TI31 * f1 + TI32 * f2 + TI33 * f3 - alpha * w[2][i] - beta * w[1][i];
          }
          solve(real, realPivot, lower, upper, d1);
          solve(re, im, pivot, lower, upper, d2, d3);
          double sum = 0.0;
          for (int i = 0; i < mainDimension; i++) {
            if (derives && fJacobian.isDerived(i)) {
              d1[i] = 0.0;
              d2[i] = 0.0;
              d3[i] = 0.0;
              continue;
            }
            final double a = d1[i] / scale[i], b = d2[i] / scale[i], c = d3[i] / scale[i];
            sum += a * a + b * b + c * c;
          }
          final double norm = FastMath.sqrt(sum / (3.0 * mainDimension));
          if (!Double.isFinite(norm)) {
            break;
          }
          if (iterations > 1) {
            final double ratio = norm / lastNorm;
            theta = iterations == 2 ? ratio : FastMath.sqrt(ratio * lastRatio);
            lastRatio = ratio;
            if (iterations == 2 ? !(theta < MAX_SECOND_RATIO) : !(theta < 0.99)) {
              break;
            }
            convergence = theta < 0.99 ? theta / (1.0 - theta) : 100.0;
            final double remaining = convergence * norm
                * FastMath.pow(theta, MAX_ITERATIONS - 1 - iterations) / iterationGoal;
            if (iterations > 2 && remaining >= 1.0) {
              factor = 0.8 * FastMath.pow(FastMath.max(1.0e-4, FastMath.min(20.0, remaining)),
                  -1.0 / (4.0 + MAX_ITERATIONS - 1 - iterations));
              break;
            }
          }
          lastNorm = FastMath.max(norm, FastMath.ulp(1.0));
          for (int i = 0; i < n; i++) {
            w[0][i] += d1[i];
            w[1][i] += d2[i];
            w[2][i] += d3[i];
            z[0][i] = T11 * w[0][i] + T12 * w[1][i] + T13 * w[2][i];
            z[1][i] = T21 * w[0][i] + T22 * w[1][i] + T23 * w[2][i];
            z[2][i] = T31 * w[0][i] + w[1][i];
          }
          if (convergence * norm <= iterationGoal) {
            converged = true;
            break;
          }
        }
        if (!converged) {
          rejected = true;
          convergence = 1.0;
          if (!isCurrent) {
            // perhaps only the Jacobian of an earlier step is too old
            derives = jacobian(t, y, f0, dfdy, dfdt);
            lower = lowerBand(dfdy);
            upper = upperBand(dfdy);
            isCurrent = true;
            decomposedStep = Double.NaN;
          } else {
            if (lastNorm > 0.0 && lastNorm < 1.0) {
              unconverged++;
            }
            hNew = getStepSizeHelper().filterStep(h * factor, forward, false);
          }
          continue;
        }

        // the local error
        size = error(y, f0, z, h, real, realPivot, lower, upper, derives, scale, error, null);
        if (size >= 1.0 && (last == null || rejected)) {
          for (int i = 0; i < n; i++) {
            yStage[i] = y[i] + error[i];
          }
          final double[] shifted = computeDerivatives(t, yStage);
          if (isFinite(shifted)) {
            size =
                error(y, f0, z, h, real, realPivot, lower, upper, derives, scale, error, shifted);
          }
        }
        if (size < 1.0) {
          size = FastMath.max(size, denseError(z, y, h, f0, last, derives, scale));
        }
        if (size < 1.0) {
          yNew = new double[n];
          for (int i = 0; i < n; i++) {
            yNew[i] = y[i] + z[2][i];
          }
          if (derives) {
            fJacobian.derive(t + h, yNew);
          }
          fNew = computeDerivatives(t + h, yNew);
          if (!isFinite(fNew)) {
            // the step ends where the equations have no value
            if (FastMath.abs(h * MIN_REDUCTION) < getMinStep()) {
              throw new MathIllegalStateException(
                  LocalizedODEFormats.NAN_APPEARING_DURING_INTEGRATION, t + h);
            }
            size = Double.NaN;
          }
        }
        if (!(size < 1.0)) {
          rejected = true;
          hNew = getStepSizeHelper().filterStep(h * change(size, iterations), forward, false);
          if (!isCurrent) {
            derives = jacobian(t, y, f0, dfdy, dfdt);
            lower = lowerBand(dfdy);
            upper = upperBand(dfdy);
            isCurrent = true;
            decomposedStep = Double.NaN;
          }
        }
      }

      final double h = getStepSize();
      final double stepEnd = t + h;
      final ODEStateAndDerivative end = mapper.mapStateAndDerivative(stepEnd, yNew, fNew);
      final double[] y1 = y.clone(), y2 = y.clone();
      for (int i = 0; i < n; i++) {
        y1[i] += z[0][i];
        y2[i] += z[1][i];
      }
      if (derives) {
        fJacobian.derive(t + C1 * h, y1);
        fJacobian.derive(t + C2 * h, y2);
      }
      final StepInterpolator interpolator =
          StepInterpolator.of(forward, start, end, mapper, y.clone(), y1, y2, yNew);
      setStepStart(acceptStep(interpolator, finalTime));
      if (!rejected && unconverged > 0) {
        unconverged--;
      }
      needsJacobian =
          !(convergence < (derives ? FAST_CONVERGENCE : FAST_CONVERGENCE_OF_DIFFERENCES));
      isCurrent = false;
      if (resetOccurred() || getStepStart().getTime() != stepEnd) {
        // an event changed the state or stopped the step early
        last = null;
        needsJacobian = true;
      } else {
        last = interpolator;
      }

      if (!isLastStep()) {
        double factor = change(size, iterations);
        if (acceptedStep != 0.0 && last != null) {
          // the error may grow at the rate of the last steps
          final double predicted = h / acceptedStep * SAFETY
              * FastMath.pow(acceptedError / (size * size), 0.25);
          factor = FastMath.max(MIN_REDUCTION, FastMath.min(factor, predicted));
        }
        acceptedStep = h;
        acceptedError = FastMath.max(0.01, size);
        if (rejected) {
          // don't grow right after a rejected attempt
          factor = FastMath.min(1.0, factor);
        }
        if (!needsJacobian && factor >= 1.0 && factor <= SMALL_GROWTH) {
          factor = 1.0;
        }
        hNew = nextStep(h * factor, forward, finalTime);
      }
    } while (!isLastStep());
  }

  /**
   * The factor for the size of the next step, smaller if the stages took many iterations.
   *
   * @param size the local error relative to the tolerances, NaN if there is none
   */
  private static double change(double size, int iterations) {
    if (!Double.isFinite(size)) {
      return MIN_REDUCTION;
    }
    final double safety = FastMath.min(SAFETY,
        SAFETY * (1.0 + 2.0 * MAX_ITERATIONS) / (iterations + 2.0 * MAX_ITERATIONS));
    return FastMath.max(MIN_REDUCTION,
        FastMath.min(MAX_GROWTH, safety * FastMath.pow(FastMath.max(size, 1.0e-20), -0.25)));
  }

  /**
   * The size of the local error relative to the tolerances, the difference to a formula of order 3
   * which also uses the derivative at the start. The real matrix of the step keeps it bounded for
   * the components which decay fast.
   *
   * @param shifted the derivative at the start with the error added to the state, or
   *        <code>null</code>
   * @param error receives the error
   */
  private double error(double[] y, double[] f0, double[][] z, double h, double[][] real,
      int[] pivot, int lower, int upper, boolean derives, double[] scale, double[] error,
      double[] shifted) {
    final int n = y.length;
    for (int i = 0; i < n; i++) {
      error[i] = (shifted == null ? f0[i] : shifted[i])
          + (E1 * z[0][i] + E2 * z[1][i] + E3 * z[2][i]) / h;
    }
    solve(real, pivot, lower, upper, error);
    final int mainDimension = getStepSizeHelper().getMainSetDimension();
    double sum = 0.0;
    for (int i = 0; i < mainDimension; i++) {
      if (derives && fJacobian.isDerived(i)) {
        error[i] = 0.0;
        continue;
      }
      final double ratio = error[i] / scale[i];
      sum += ratio * ratio;
    }
    return FastMath.max(1.0e-10, FastMath.sqrt(sum / mainDimension));
  }

  /**
   * The size of the error of the polynomial between the stages, relative to the tolerances. The
   * steps near a slowly varying solution may grow far beyond what it can follow. With
   * <code>w(s) = s*(s-C1)*(s-C2)*(s-1)</code> this error is about <code>w(s)*d</code>, where
   * <code>d</code> follows from the state at another time: the start of the last step or, after an
   * event, the derivative at the start.
   *
   * @param slope the derivative at the start
   * @param last the last step or <code>null</code>
   */
  private double denseError(double[][] z, double[] y, double h, double[] slope,
      StepInterpolator last, boolean derives, double[] scale) {
    final int mainDimension = getStepSizeHelper().getMainSetDimension();
    final double[] before = last == null ? null : last.start();
    final double s = last == null ? 0.0 : -last.length() / h;
    final double w1 = s * (s - C2) * (s - 1.0) / (C1 * (C1 - C2) * (C1 - 1.0));
    final double w2 = s * (s - C1) * (s - 1.0) / (C2 * (C2 - C1) * (C2 - 1.0));
    final double w3 = s * (s - C1) * (s - C2) / ((1.0 - C1) * (1.0 - C2));
    final double factor = LARGEST_W / (last == null ? C1 * C2 : s * (s - C1) * (s - C2) * (s - 1.0));
    double sum = 0.0;
    for (int i = 0; i < mainDimension; i++) {
      if (derives && fJacobian.isDerived(i)) {
        continue;
      }
      final double difference = last == null
          // h times the derivative at 0 of the polynomial through 0 and the stages
          ? W1 * z[0][i] + W2 * z[1][i] + W3 * z[2][i] - h * slope[i]
          : w1 * z[0][i] + w2 * z[1][i] + w3 * z[2][i] - (before[i] - y[i]);
      final double ratio = factor * difference / scale[i];
      sum += ratio * ratio;
    }
    return FastMath.sqrt(sum / mainDimension);
  }

  /** Decompose the real and the complex matrix of a step, <code>false</code> if one is singular. */
  private static boolean decomposeAll(double[][] dfdy, double h, double[][] real, int[] realPivot,
      double[][] re, double[][] im, int[] pivot, int lower, int upper) {
    for (int i = 0; i < real.length; i++) {
      for (int j = 0; j < real.length; j++) {
        real[i][j] = -dfdy[i][j];
        re[i][j] = -dfdy[i][j];
        im[i][j] = 0.0;
      }
      real[i][i] += GAMMA / h;
      re[i][i] += ALPHA / h;
      im[i][i] = BETA / h;
    }
    return decompose(real, realPivot, lower, upper) && decompose(re, im, pivot, lower, upper);
  }

  /** {@link StiffIntegrator#decompose} for the complex matrix <code>re + I*im</code>. */
  private static boolean decompose(double[][] re, double[][] im, int[] pivot, int lower,
      int upper) {
    final int n = re.length;
    for (int k = 0; k < n; k++) {
      final int lastRow = FastMath.min(n - 1, k + lower);
      final int lastColumn = FastMath.min(n - 1, k + lower + upper);
      int p = k;
      double largest = 0.0;
      for (int i = k; i <= lastRow; i++) {
        final double size = FastMath.abs(re[i][k]) + FastMath.abs(im[i][k]);
        if (size > largest) {
          largest = size;
          p = i;
        }
      }
      if (!(largest > 0.0) || !Double.isFinite(largest)) {
        return false;
      }
      pivot[k] = p;
      if (p != k) {
        for (int j = k; j <= lastColumn; j++) {
          double swap = re[p][j];
          re[p][j] = re[k][j];
          re[k][j] = swap;
          swap = im[p][j];
          im[p][j] = im[k][j];
          im[k][j] = swap;
        }
      }
      final double a = re[k][k], b = im[k][k];
      final double norm = a * a + b * b;
      for (int i = k + 1; i <= lastRow; i++) {
        if (re[i][k] == 0.0 && im[i][k] == 0.0) {
          continue;
        }
        final double fr = (re[i][k] * a + im[i][k] * b) / norm;
        final double fi = (im[i][k] * a - re[i][k] * b) / norm;
        re[i][k] = fr;
        im[i][k] = fi;
        for (int j = k + 1; j <= lastColumn; j++) {
          re[i][j] -= fr * re[k][j] - fi * im[k][j];
          im[i][j] -= fr * im[k][j] + fi * re[k][j];
        }
      }
    }
    return true;
  }

  /** Overwrite <code>br + I*bi</code> with the solution for a decomposed complex matrix. */
  private static void solve(double[][] re, double[][] im, int[] pivot, int lower, int upper,
      double[] br, double[] bi) {
    final int n = br.length;
    for (int k = 0; k < n; k++) {
      final int p = pivot[k];
      if (p != k) {
        double swap = br[p];
        br[p] = br[k];
        br[k] = swap;
        swap = bi[p];
        bi[p] = bi[k];
        bi[k] = swap;
      }
      final int lastRow = FastMath.min(n - 1, k + lower);
      for (int i = k + 1; i <= lastRow; i++) {
        br[i] -= re[i][k] * br[k] - im[i][k] * bi[k];
        bi[i] -= re[i][k] * bi[k] + im[i][k] * br[k];
      }
    }
    for (int i = n - 1; i >= 0; i--) {
      final int lastColumn = FastMath.min(n - 1, i + lower + upper);
      double sr = br[i], si = bi[i];
      for (int j = i + 1; j <= lastColumn; j++) {
        sr -= re[i][j] * br[j] - im[i][j] * bi[j];
        si -= re[i][j] * bi[j] + im[i][j] * br[j];
      }
      final double a = re[i][i], b = im[i][i];
      final double norm = a * a + b * b;
      br[i] = (sr * a + si * b) / norm;
      bi[i] = (si * a - sr * b) / norm;
    }
  }

  /**
   * The polynomial of degree 3 through the start of a step and its stages, in the form
   * <code>y(t0 + s h) = y1 + (s-1) (a + (s-C2) (b + (s-C1) c))</code>.
   */
  private static final class StepInterpolator extends AbstractODEStateInterpolator {
    private final double[] fY1, fA, fB, fC;

    private StepInterpolator(boolean forward, ODEStateAndDerivative globalPrevious,
        ODEStateAndDerivative globalCurrent, ODEStateAndDerivative softPrevious,
        ODEStateAndDerivative softCurrent, EquationsMapper mapper, double[] y1, double[] a,
        double[] b, double[] c) {
      super(forward, globalPrevious, globalCurrent, softPrevious, softCurrent, mapper);
      fY1 = y1;
      fA = a;
      fB = b;
      fC = c;
    }

    static StepInterpolator of(boolean forward, ODEStateAndDerivative start,
        ODEStateAndDerivative end, EquationsMapper mapper, double[] y0, double[] yC1,
        double[] yC2, double[] y1) {
      final int n = y0.length;
      final double[] a = new double[n], b = new double[n], c = new double[n];
      for (int i = 0; i < n; i++) {
        // divided differences at 1, C2, C1, 0
        final double d1 = (yC2[i] - y1[i]) / (C2 - 1.0);
        final double d2 = (yC1[i] - yC2[i]) / (C1 - C2);
        final double d3 = (y0[i] - yC1[i]) / (0.0 - C1);
        final double d12 = (d2 - d1) / (C1 - 1.0);
        final double d23 = (d3 - d2) / (0.0 - C2);
        a[i] = d1;
        b[i] = d12;
        c[i] = (d23 - d12) / (0.0 - 1.0);
      }
      return new StepInterpolator(forward, start, end, start, end, mapper, y1, a, b, c);
    }

    /**
     * The change of the state from the end of this step to <code>c*h</code> after it, by the
     * polynomial of this step.
     */
    void extrapolate(double h, double c, double[] change) {
      final double s = 1.0 + c * h / length();
      for (int i = 0; i < change.length; i++) {
        change[i] = (s - 1.0) * (fA[i] + (s - C2) * (fB[i] + (s - C1) * fC[i]));
      }
    }

    /** The state at the start of the step. */
    double[] start() {
      return getGlobalPreviousState().getCompleteState();
    }

    double length() {
      return getGlobalCurrentState().getTime() - getGlobalPreviousState().getTime();
    }

    @Override
    protected StepInterpolator create(boolean newForward,
        ODEStateAndDerivative newGlobalPreviousState, ODEStateAndDerivative newGlobalCurrentState,
        ODEStateAndDerivative newSoftPreviousState, ODEStateAndDerivative newSoftCurrentState,
        EquationsMapper newMapper) {
      return new StepInterpolator(newForward, newGlobalPreviousState, newGlobalCurrentState,
          newSoftPreviousState, newSoftCurrentState, newMapper, fY1, fA, fB, fC);
    }

    @Override
    protected ODEStateAndDerivative computeInterpolatedStateAndDerivatives(
        EquationsMapper equationsMapper, double time, double theta, double thetaH,
        double oneMinusThetaH) {
      final double h = getGlobalCurrentState().getTime() - getGlobalPreviousState().getTime();
      final double s = theta;
      final int n = fY1.length;
      final double[] y = new double[n];
      final double[] yDot = new double[n];
      for (int i = 0; i < n; i++) {
        final double inner = fB[i] + (s - C1) * fC[i];
        final double middle = fA[i] + (s - C2) * inner;
        y[i] = fY1[i] + (s - 1.0) * middle;
        yDot[i] = (middle + (s - 1.0) * (inner + (s - C2) * fC[i])) / h;
      }
      return equationsMapper.mapStateAndDerivative(time, y, yDot);
    }
  }
}
