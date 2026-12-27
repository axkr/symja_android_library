package org.matheclipse.core.numerics.optim;

import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.optim.ConvergenceChecker;
import org.hipparchus.optim.PointValuePair;
import org.hipparchus.optim.nonlinear.scalar.GoalType;
import org.hipparchus.optim.nonlinear.scalar.LineSearch;
import org.hipparchus.optim.nonlinear.scalar.MultivariateOptimizer;
import org.hipparchus.optim.univariate.UnivariatePointValuePair;

/**
 * Powell's method: line searches along a set of directions, one of which is replaced by the
 * direction of the whole step after an iteration.
 *
 * <p>
 * It differs in three points from
 * {@link org.hipparchus.optim.nonlinear.scalar.noderiv.PowellOptimizer}, which can stop beside the
 * minimum of <code>x^2-x*y+3/2*y^2-2*x-2*y</code>:
 * <ul>
 * <li>The point which belongs to the function value at the start of an iteration is the one after
 * the additional line search along the new direction, not the one before it.
 * <li>A new direction whose line search makes no step is no direction, and isn't stored.
 * <li>The directions become linearly dependent in the course of the search, which then stays in a
 * subspace or converges slowly. They are replaced by the coordinate directions after some
 * iterations, and before an optimum found with other directions is accepted.
 * </ul>
 */
public final class PowellSearch extends MultivariateOptimizer {

  /** The iterations with one set of directions, for each dimension. */
  private static final int ITERATIONS_PER_DIMENSION = 5;

  private final double relativeThreshold;

  private final double absoluteThreshold;

  private final LineSearch line;

  /**
   * @param relative relative tolerance of the function value
   * @param absolute absolute tolerance of the function value
   * @param lineRelative relative tolerance of the line search
   * @param lineAbsolute absolute tolerance of the line search
   */
  public PowellSearch(double relative, double absolute, double lineRelative, double lineAbsolute) {
    this(relative, absolute, lineRelative, lineAbsolute, null);
  }

  /**
   * @param checker is asked in addition to the tolerances whether the search has converged, may be
   *        <code>null</code>
   */
  public PowellSearch(double relative, double absolute, double lineRelative, double lineAbsolute,
      ConvergenceChecker<PointValuePair> checker) {
    super(checker);
    this.relativeThreshold = relative;
    this.absoluteThreshold = absolute;
    this.line = new LineSearch(this, lineRelative, lineAbsolute, 1.0);
  }

  @Override
  protected PointValuePair doOptimize() {
    if (getLowerBound() != null || getUpperBound() != null) {
      throw new MathRuntimeException(LocalizedCoreFormats.CONSTRAINT);
    }
    double[] x = getStartPoint();
    final int n = x.length;
    final double sign = getGoalType() == GoalType.MAXIMIZE ? -1.0 : 1.0;
    final ConvergenceChecker<PointValuePair> checker = getConvergenceChecker();
    double[][] directions = coordinateDirections(n);
    boolean coordinates = true;
    int iterations = 0;
    double value = computeObjectiveValue(x);
    PointValuePair converged = null;
    while (true) {
      try {
        incrementIterationCount();
        final double[] start = x;
        final double startValue = value;
        double largestGain = 0.0;
        int largest = 0;
        for (int i = 0; i < n; i++) {
          final double previous = value;
          final UnivariatePointValuePair optimum = line.search(x, directions[i]);
          value = optimum.getValue();
          x = move(x, directions[i], optimum.getPoint());
          final double gain = sign * (previous - value);
          if (gain > largestGain) {
            largestGain = gain;
            largest = i;
          }
        }
        final double gain = sign * (startValue - value);
        final PointValuePair before = new PointValuePair(start, startValue);
        final PointValuePair after = new PointValuePair(x, value);
        boolean stop = 2.0 * gain <= relativeThreshold * (Math.abs(startValue) + Math.abs(value))
            + absoluteThreshold;
        if (!stop && checker != null) {
          stop = checker.converged(getIterations(), before, after);
        }
        if (stop) {
          final PointValuePair best = gain > 0.0 ? after : before;
          if (coordinates) {
            return best;
          }
          converged = best;
          x = best.getPoint();
          value = best.getValue();
        } else {
          // the search goes on from a better point than the one where it had stopped
          converged = null;
        }
        if (stop || ++iterations >= ITERATIONS_PER_DIMENSION * (n + 1)) {
          directions = coordinateDirections(n);
          coordinates = true;
          iterations = 0;
          continue;
        }

        final double[] step = new double[n];
        final double[] extrapolated = new double[n];
        for (int i = 0; i < n; i++) {
          step[i] = x[i] - start[i];
          extrapolated[i] = 2.0 * x[i] - start[i];
        }
        final double extrapolatedGain = sign * (startValue - computeObjectiveValue(extrapolated));
        if (extrapolatedGain > 0.0) {
          // the average direction is no better than the old ones if the gain comes mostly from one
          // direction, or if the function has a large curvature along it
          final double rest = gain - largestGain;
          if (2.0 * (2.0 * gain - extrapolatedGain) * rest * rest
              - largestGain * extrapolatedGain * extrapolatedGain < 0.0) {
            final UnivariatePointValuePair optimum = line.search(x, step);
            value = optimum.getValue();
            final double[] next = move(x, step, optimum.getPoint());
            final double[] direction = new double[n];
            boolean moved = false;
            for (int i = 0; i < n; i++) {
              direction[i] = step[i] * optimum.getPoint();
              moved |= direction[i] != 0.0;
            }
            x = next;
            if (moved) {
              directions[largest] = directions[n - 1];
              directions[n - 1] = direction;
              coordinates = false;
            }
          }
        }
      } catch (MathIllegalStateException mise) {
        if (converged == null) {
          throw mise;
        }
        // no iterations or evaluations are left for the search which only confirms the optimum; the
        // line searches of the last iteration may have found a better point
        return sign * (converged.getValue() - value) > 0.0 ? new PointValuePair(x, value)
            : converged;
      }
    }
  }

  private static double[][] coordinateDirections(int n) {
    final double[][] directions = new double[n][n];
    for (int i = 0; i < n; i++) {
      directions[i][i] = 1.0;
    }
    return directions;
  }

  private static double[] move(double[] x, double[] direction, double t) {
    final double[] result = new double[x.length];
    for (int i = 0; i < x.length; i++) {
      result[i] = x[i] + direction[i] * t;
    }
    return result;
  }
}
