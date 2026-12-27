package org.matheclipse.core.builtin;

import java.util.Arrays;
import java.util.function.Predicate;
import org.hipparchus.complex.Complex;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.RealVector;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * {@link S#PIDTune} chooses the controller <code>kp + ki/s + kd*s</code> of a system by a tuning
 * rule. The rules know a system by one of two experiments:
 *
 * <ul>
 * <li>the ultimate gain <code>ku</code>, at which a proportional feedback starts to oscillate, and
 * the period <code>tu</code> of this oscillation,
 * <li>the response to a unit step: the tangent at its steepest point cuts the time axis at the
 * apparent delay <code>l</code> and has the slope <code>r</code>; the end value is <code>k</code>.
 * </ul>
 */
final class PIDTuning {

  /** Intervals of the search for the phase crossover. */
  private static final int INTERVALS = 4000;

  /** The step of a simulation, relative to the reciprocal size of the largest pole. */
  private static final double PHASE_STEP = 0.1;

  /** The decay after which a part of the step response is over. */
  private static final double END_OF_DECAY = 40.0;

  /** A response which needs more steps doesn't settle in practice. */
  private static final int MAX_STEPS = 4_000_000;

  /** The ratio of the derivative time to the time constant of its filter. */
  private static final double FILTER_RATIO = 10.0;

  private static final String AUTOMATIC = "Automatic";

  /** Relative to the largest pole: a real part below it is a pole on the imaginary axis. */
  private static final double AXIS_TOLERANCE = 1e-7;

  static void initialize() {
    S.PIDTune.setEvaluator(new PIDTune());
    S.PIDData.setEvaluator(new Data(S.PIDData));
    S.SystemsModelControllerData.setEvaluator(new Data(S.SystemsModelControllerData));
  }

  /** The reason why a system can't be tuned, which is the text of a message. */
  private static final class TuningException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    TuningException(String message) {
      super(message, null, false, false);
    }
  }

  // ----------------------------------------------------------------------- the experiments

  /** A transfer function <code>E^(-tau*s)*num/den</code> with ascending coefficients. */
  static final class Plant {
    final double[] num;
    final double[] den;
    final double tau;
    private final Complex[] poles;
    /** The largest and the smallest modulus of the poles other than 0. */
    private double fastest = 0.0;
    private double slowest = Double.POSITIVE_INFINITY;

    Plant(double[] num, double[] den, double tau) {
      this.num = trimmed(num);
      this.den = trimmed(den);
      this.tau = tau;
      if (this.num.length > this.den.length || this.num[this.num.length - 1] == 0.0) {
        throw new TuningException("the system isn't proper or has no response");
      }
      if (this.den.length < 2) {
        poles = new Complex[0];
      } else {
        poles = RootsFunctions.allComplexRootsLaguerre(this.den);
        if (poles == null) {
          throw new TuningException("the poles of the system can't be determined");
        }
      }
      for (Complex pole : poles) {
        fastest = Math.max(fastest, pole.norm());
      }
      for (Complex pole : poles) {
        if (pole.norm() > fastest * AXIS_TOLERANCE) {
          slowest = Math.min(slowest, pole.norm());
        }
        if (pole.getReal() > fastest * AXIS_TOLERANCE) {
          throw new TuningException("the system isn't stable");
        }
      }
    }

    private static double[] trimmed(double[] p) {
      int n = p.length;
      while (n > 1 && p[n - 1] == 0.0) {
        n--;
      }
      return Arrays.copyOf(p, n);
    }

    Complex at(double omega) {
      Complex s = new Complex(0, omega);
      return horner(num, s).divide(horner(den, s)).multiply(new Complex(0, -omega * tau).exp());
    }

    private static Complex horner(double[] p, Complex s) {
      Complex result = Complex.ZERO;
      for (int k = p.length - 1; k >= 0; k--) {
        result = result.multiply(s).add(p[k]);
      }
      return result;
    }

    /** The sign of the response to a step in the long run. */
    double sign() {
      int n = 0;
      while (num[n] == 0.0) {
        n++;
      }
      int d = 0;
      while (den[d] == 0.0) {
        d++;
      }
      return Math.signum(num[n] * den[d]);
    }

    /**
     * <code>{ku, tu}</code>: the smallest gain at which the closed loop oscillates and the period of
     * this oscillation, or <code>null</code> if it is stable for every gain.
     */
    double[] ultimate(double sign, EvalEngine engine) {
      double from = Double.isInfinite(slowest) ? 0.0 : slowest;
      double to = fastest;
      if (tau > 0) {
        from = from == 0.0 ? 1 / tau : Math.min(from, 1 / tau);
        to = Math.max(to, 1 / tau);
      }
      if (to == 0.0) {
        return null;
      }
      from *= 1e-4;
      to *= 1e4;
      double step = Math.log(to / from) / INTERVALS;
      double[] best = null;
      double omega0 = from;
      Complex g0 = at(omega0).multiply(sign);
      for (int k = 1; k <= INTERVALS; k++) {
        if (k % 256 == 0) {
          engine.checkTimeLimit();
        }
        double omega1 = from * Math.exp(k * step);
        Complex g1 = at(omega1).multiply(sign);
        boolean isAbove = g0.getImaginary() > 0;
        if (isAbove != g1.getImaginary() > 0 && g0.getReal() < 0 && g1.getReal() < 0) {
          double low = omega0;
          double high = omega1;
          for (int i = 0; i < 80; i++) {
            double middle = 0.5 * (low + high);
            boolean isLow = at(middle).multiply(sign).getImaginary() > 0 == isAbove;
            low = isLow ? middle : low;
            high = isLow ? high : middle;
          }
          double gain = 1 / at(low).norm();
          if (best == null || gain < best[0]) {
            best = new double[] {gain, 2 * Math.PI / low};
          }
        }
        omega0 = omega1;
        g0 = g1;
      }
      return best;
    }

    /**
     * The response to a unit step.
     *
     * @return <code>{r, l, k, t63}</code> with the end value <code>k</code>, which is infinite for a
     *         system with a pole at 0, and the time at which <code>1 - 1/E</code> of it is reached
     */
    double[] reaction(double sign, EvalEngine engine) {
      int zeros = 0;
      double decay = Double.POSITIVE_INFINITY;
      for (Complex pole : poles) {
        if (pole.norm() <= fastest * AXIS_TOLERANCE) {
          zeros++;
        } else if (pole.getReal() > -fastest * AXIS_TOLERANCE) {
          throw new TuningException("the response of the system doesn't settle");
        } else {
          decay = Math.min(decay, -pole.getReal());
        }
      }
      if (zeros > 1) {
        throw new TuningException("the response of the system doesn't settle");
      }
      int n = den.length - 1;
      if (n == 0 || Double.isInfinite(decay)) {
        // a static system and an integrator respond at once
        return new double[] {n == 0 ? Double.POSITIVE_INFINITY : sign * num[0] / den[1], tau,
            n == 0 ? sign * num[0] / den[0] : Double.POSITIVE_INFINITY, tau};
      }
      Step step = new Step(sign);
      double value = zeros == 1 ? Double.POSITIVE_INFINITY : sign * num[0] / den[0];
      double level = value * (1 - Math.exp(-1));
      double end = END_OF_DECAY / decay;
      Point steepest = new Point(0.0, step.start, step.slope.dotProduct(step.start));
      double t63 = step.output.dotProduct(step.start) >= level ? 0.0 : Double.POSITIVE_INFINITY;
      RealVector state = step.start;
      double time = 0.0;
      double interval = 0.0;
      RealMatrix transition = null;
      for (int i = 1; time < end; i++) {
        if (i % 256 == 0) {
          engine.checkTimeLimit();
        }
        if (i > MAX_STEPS) {
          throw new TuningException("the response of the system doesn't settle");
        }
        // the parts of the response which are over allow longer steps
        double next = step.interval(time);
        if (next != interval) {
          interval = next;
          transition = MatrixUtils.matrixExponential(step.a.scalarMultiply(interval));
        }
        RealVector following = transition.operate(state);
        boolean isEnd = time + interval >= end;
        // the curvature changes its sign at the steepest point
        double curvature = step.curvature.dotProduct(state);
        double followingCurvature = step.curvature.dotProduct(following);
        if (curvature > 0 && (followingCurvature <= 0 || isEnd)) {
          double slope = Math.max(step.slope.dotProduct(state), step.slope.dotProduct(following));
          // within a step the slope exceeds the ones at its ends only by a little
          if (slope > 0.95 * steepest.slope) {
            Point point = step.last(time, state, interval,
                x -> step.curvature.dotProduct(x) > 0);
            if (point.slope > steepest.slope + 1e-9 * Math.abs(steepest.slope)) {
              steepest = point;
            }
          }
        }
        if (Double.isInfinite(t63) && step.output.dotProduct(following) >= level) {
          t63 = step.last(time, state, interval,
              x -> step.output.dotProduct(x) < level).time;
        }
        state = following;
        time += interval;
      }
      double slope = steepest.slope;
      double delay = steepest.time - step.output.dotProduct(steepest.state) / slope;
      // relative to the time at which the response is steepest, rounding errors are no delay
      double error = 1e-9 * Math.max(steepest.time, 1 / fastest);
      if (!(slope > 0) || delay < -error) {
        throw new TuningException("the step response of the system has no apparent delay");
      }
      return new double[] {slope, tau + (delay < error ? 0.0 : delay), value, tau + t63};
    }

    /** A point of the step response with the state of the system. */
    private record Point(double time, RealVector state, double slope) {
    }

    /** The states of the system with a constant input, which is the last state. */
    private final class Step {
      final RealMatrix a;
      final RealVector start;
      final RealVector output;
      final RealVector slope;
      final RealVector curvature;

      Step(double sign) {
        int n = den.length - 1;
        double lead = den[n];
        // the derivatives of the first state are divided by the powers of the size of the poles
        double size = fastest == 0.0 ? 1.0 : fastest;
        a = MatrixUtils.createRealMatrix(n + 1, n + 1);
        double[] c = new double[n + 1];
        double direct = num.length > n ? num[n] / lead : 0.0;
        for (int i = 0; i < n; i++) {
          if (i < n - 1) {
            a.setEntry(i, i + 1, size);
          }
          a.setEntry(n - 1, i, -den[i] / lead * Math.pow(size, i - n + 1));
          c[i] = sign * ((i < num.length ? num[i] / lead : 0.0) - direct * den[i] / lead)
              * Math.pow(size, i);
        }
        a.setEntry(n - 1, n, Math.pow(size, 1 - n));
        c[n] = sign * direct;
        double[] first = new double[n + 1];
        first[n] = 1.0;
        start = MatrixUtils.createRealVector(first);
        output = MatrixUtils.createRealVector(c);
        slope = a.preMultiply(output);
        curvature = a.preMultiply(slope);
      }

      /** The length of a step which follows the parts of the response that aren't over. */
      double interval(double time) {
        double size = 0.0;
        for (Complex pole : poles) {
          if (-pole.getReal() * time <= END_OF_DECAY && pole.norm() > fastest * AXIS_TOLERANCE) {
            size = Math.max(size, pole.norm());
          }
        }
        return PHASE_STEP / (size == 0.0 ? slowest : size);
      }

      /** The last point of a step of the simulation at which a condition holds. */
      Point last(double time, RealVector state, double interval,
          Predicate<RealVector> condition) {
        double low = 0.0;
        double high = interval;
        RealVector found = state;
        for (int i = 0; i < 50; i++) {
          double middle = 0.5 * (low + high);
          RealVector x =
              MatrixUtils.matrixExponential(a.scalarMultiply(middle)).operate(state);
          if (condition.test(x)) {
            low = middle;
            found = x;
          } else {
            high = middle;
          }
        }
        return new Point(time + low, found, slope.dotProduct(found));
      }
    }

    // ------------------------------------------------------------------- the closed loop

    /**
     * Whether the closed loop with the controller <code>c/d</code> is stable.
     *
     * @param c ascending coefficients
     * @param d ascending coefficients
     */
    boolean isStable(double[] c, double[] d, EvalEngine engine) {
      double[] open = trimmed(product(num, trimmed(c)));
      double[] closed = product(den, trimmed(d));
      if (tau == 0.0) {
        double[] sum = Arrays.copyOf(closed, Math.max(closed.length, open.length));
        for (int k = 0; k < open.length; k++) {
          sum[k] += open[k];
        }
        sum = trimmed(sum);
        if (sum.length < 2) {
          return sum[0] != 0.0;
        }
        for (Complex root : roots(sum)) {
          if (!(root.getReal() < 0)) {
            return false;
          }
        }
        return true;
      }
      int n = closed.length - 1;
      int m = open.length - 1;
      double lead = closed[n];
      if (m > n || m == n && Math.abs(open[m] / lead) >= 1
          || !((closed[0] + open[0]) / lead > 0)) {
        return false;
      }
      Complex[] poles = n == 0 ? new Complex[0] : roots(closed);
      double smallest = 1 / tau;
      double largest = 1 / tau;
      int integrators = 0;
      for (Complex[] list : new Complex[][] {poles, m == 0 ? new Complex[0] : roots(open)}) {
        for (Complex root : list) {
          largest = Math.max(largest, root.norm());
        }
      }
      for (Complex pole : poles) {
        if (pole.norm() > largest * AXIS_TOLERANCE) {
          smallest = Math.min(smallest, pole.norm());
        } else {
          integrators++;
        }
      }
      if (integrators > 0 && closed[integrators] != 0.0 && open[0] != 0.0) {
        // the poles of the closed loop of a slow controller
        smallest = Math.min(smallest,
            Math.pow(Math.abs(open[0] / closed[integrators]), 1.0 / integrators));
      }
      // The zeros of closed + open*E^(-tau*s) on the right-hand side are counted by the change of
      // its angle on the imaginary axis. The factor (s+size)^n keeps the values finite.
      double size = largest;
      double omega = 0.0;
      Complex value = characteristic(closed, open, size, omega);
      double angle = 0.0;
      double step = 1e-3 * smallest;
      for (int i = 0; i < MAX_STEPS; i++) {
        if (i % 256 == 0) {
          engine.checkTimeLimit();
        }
        double ratio = largest / omega;
        if (ratio <= 0.5 && Math.abs(open[m] / lead) * Math.pow(omega, m - n)
            * Math.pow(1 + ratio, m) / Math.pow(1 - ratio, n) < 1) {
          // the gain of the loop is less than 1 from here on: the angle of the poles is left
          Complex s = new Complex(0, omega);
          Complex loop = horner(open, s).divide(horner(closed, s))
              .multiply(new Complex(0, -omega * tau).exp());
          double expected =
              loop.add(1).getArgument() - n * (Math.atan(omega / size) - 0.5 * Math.PI);
          for (Complex pole : poles) {
            expected += s.subtract(pole).getArgument() - 0.5 * Math.PI;
          }
          return Math.abs(angle - expected) < 1;
        }
        Complex next = characteristic(closed, open, size, omega + step);
        double change = next.divide(value).getArgument();
        if (!(Math.abs(change) < 0.5)) {
          step *= 0.5;
          if (step < 1e-12 * omega || step < 1e-9 * smallest) {
            // a zero on the imaginary axis
            return false;
          }
          continue;
        }
        angle += change;
        omega += step;
        value = next;
        step = Math.min(1.5 * step,
            Math.min(3 * PHASE_STEP / tau, Math.max(1e-3 * smallest, 0.05 * omega)));
      }
      return false;
    }

    private Complex characteristic(double[] closed, double[] open, double size, double omega) {
      Complex s = new Complex(0, omega);
      int n = closed.length - 1;
      return horner(closed, s)
          .add(horner(open, s).multiply(new Complex(0, -omega * tau).exp()))
          .divide(new Complex(size, omega).pow(n)).divide(closed[n]);
    }

    private static double[] product(double[] p, double[] q) {
      double[] result = new double[p.length + q.length - 1];
      for (int i = 0; i < p.length; i++) {
        for (int k = 0; k < q.length; k++) {
          result[i + k] += p[i] * q[k];
        }
      }
      return result;
    }

    private static Complex[] roots(double[] polynomial) {
      Complex[] roots = RootsFunctions.allComplexRootsLaguerre(polynomial);
      if (roots == null) {
        throw new TuningException("the poles of the system can't be determined");
      }
      return roots;
    }
  }

  // ------------------------------------------------------------------------------ the rules

  /** The controller <code>kp*(1 + 1/(ti*s) + td*s)</code>. */
  private static final class Gains {
    final String rule;
    final double kp;
    /** Infinite without an integral part. */
    final double ti;
    /** 0 without a derivative part. */
    final double td;

    Gains(String rule, double kp, double ti, double td) {
      this.rule = rule;
      this.kp = kp;
      this.ti = ti;
      this.td = td;
    }

    /** A controller by the response to a step; the times are given in units of the delay. */
    static Gains ofDelay(String rule, double gain, double ti, double td, double delay) {
      return new Gains(rule, gain, ti * delay, td * delay);
    }

    /** Whether these are gains of a controller of a type. */
    boolean isValid(String type) {
      return Double.isFinite(kp) && kp != 0.0 && ti > 0 && td >= 0 && Double.isFinite(td)
          && type.contains("I") == Double.isFinite(ti);
    }

    /** The controller with a smaller gain and the same times. */
    Gains reduced(double factor) {
      return new Gains(AUTOMATIC, factor * kp, ti, td);
    }

    /** The time constant of the filter of the derivative part. */
    double filter(boolean isFiltered) {
      return isFiltered ? td / FILTER_RATIO : 0.0;
    }

    /** The ascending coefficients of the numerator of <code>kp + ki/s + kd*s/(1+filter*s)</code>. */
    double[] numerator(double filter) {
      double ki = kp / ti;
      return new double[] {ki, kp + ki * filter, kp * td + kp * filter};
    }

    static double[] denominator(double filter) {
      return new double[] {0.0, 1.0, filter};
    }

    /** Whether the closed loop with a system is stable. */
    boolean isStable(Plant plant, boolean isFiltered, EvalEngine engine) {
      double filter = filter(isFiltered);
      double[] numerator = numerator(filter);
      double[] denominator = denominator(filter);
      if (numerator[0] == 0.0) {
        // without an integral part there is no pole at 0
        numerator = Arrays.copyOfRange(numerator, 1, 3);
        denominator = Arrays.copyOfRange(denominator, 1, 3);
      }
      return plant.isStable(numerator, denominator, engine);
    }
  }

  private static TuningException unavailable(String rule, String type) {
    return new TuningException(
        "the rule " + rule + " has no controller of the type " + type + " for this system");
  }

  /**
   * The gains of a rule. A rule may destabilize a system which it isn't made for, such as one with
   * a resonance: <code>Automatic</code> reduces its gain, any other rule gives a message.
   *
   * @param type one of P, PI, PD and PID
   */
  private static Gains tune(Plant plant, String type, String rule, boolean isFiltered,
      EvalEngine engine) {
    Gains gains = ofRule(plant, type, rule, engine);
    if (gains.isStable(plant, isFiltered, engine)) {
      return gains;
    }
    if (!rule.equals(AUTOMATIC)) {
      Errors.printMessage(S.PIDTune, "error", F.List(F.stringx("the closed loop with the rule "
          + gains.rule + " isn't stable")), engine);
      return gains;
    }
    boolean isStable = false;
    for (int k = 1; k <= 40; k++) {
      Gains reduced = gains.reduced(Math.pow(0.5, k));
      boolean wasStable = isStable;
      isStable = reduced.isStable(plant, isFiltered, engine);
      if (isStable && wasStable) {
        // stable with the double gain as well
        return reduced;
      }
    }
    throw new TuningException("no stable closed loop with a controller of the type " + type
        + " is found");
  }

  /** The gains of a rule, whether the closed loop is stable or not. */
  private static Gains ofRule(Plant plant, String type, String rule, EvalEngine engine) {
    double sign = plant.sign();
    boolean isAutomatic = rule.equals(AUTOMATIC);
    if (isAutomatic || rule.equals("ZieglerNichols")) {
      double[] ultimate = plant.ultimate(sign, engine);
      if (ultimate != null) {
        return signed(ofUltimateGain(type, ultimate[0], ultimate[1]), sign);
      }
    }
    double[] reaction = plant.reaction(sign, engine);
    double l = reaction[1];
    boolean isDelayed = l > 0;
    String used = !isAutomatic ? rule : isDelayed ? "ZieglerNichols" : "SIMC";
    if (!isDelayed && !used.equals("SIMC") || Double.isInfinite(reaction[0])) {
      throw new TuningException(
          "the step response of the system has no apparent delay, which the rule needs");
    }
    // the height at which the tangent cuts the vertical axis
    double a = reaction[0] * l;
    double r = a / reaction[2];
    Gains gains = switch (used) {
      case "ZieglerNichols" -> switch (type) {
        case "P" -> Gains.ofDelay(used, 1 / a, Double.POSITIVE_INFINITY, 0, l);
        case "PI" -> Gains.ofDelay(used, 0.9 / a, 10 / 3.0, 0, l);
        case "PD" -> Gains.ofDelay(used, 1.2 / a, Double.POSITIVE_INFINITY, 0.5, l);
        default -> Gains.ofDelay(used, 1.2 / a, 2, 0.5, l);
      };
      case "CohenCoon" -> switch (type) {
        case "P" -> Gains.ofDelay(used, (1 + r / 3) / a, Double.POSITIVE_INFINITY, 0, l);
        case "PI" -> Gains.ofDelay(used, (0.9 + r / 12) / a, (30 + 3 * r) / (9 + 20 * r), 0, l);
        case "PD" -> Gains.ofDelay(used, (1.25 + r / 6) / a, Double.POSITIVE_INFINITY,
            (6 - 2 * r) / (22 + 3 * r), l);
        default -> Gains.ofDelay(used, (4 / 3.0 + r / 4) / a, (32 + 6 * r) / (13 + 8 * r),
            4 / (11 + 2 * r), l);
      };
      // no overshoot of the response to a change of the reference
      case "ChienHronesReswick" -> switch (type) {
        case "P" -> Gains.ofDelay(used, 0.3 / a, Double.POSITIVE_INFINITY, 0, l);
        case "PI" -> Gains.ofDelay(used, 0.35 / a, 1.2 / r, 0, l);
        case "PID" -> Gains.ofDelay(used, 0.6 / a, 1 / r, 0.5, l);
        default -> throw unavailable(used, type);
      };
      case "AMIGO" -> ofTimeConstant(used, type, reaction);
      case "SIMC" -> withoutDerivative(type, reaction, plant.slowest, isAutomatic);
      default -> throw new TuningException("not a tuning rule: " + rule);
    };
    if (!gains.isValid(type)) {
      throw unavailable(used, type);
    }
    return signed(gains, sign);
  }

  private static Gains signed(Gains gains, double sign) {
    return new Gains(gains.rule, sign * gains.kp, gains.ti, gains.td);
  }

  private static Gains ofUltimateGain(String type, double ku, double tu) {
    String rule = "ZieglerNichols";
    return switch (type) {
      case "P" -> new Gains(rule, 0.5 * ku, Double.POSITIVE_INFINITY, 0);
      case "PI" -> new Gains(rule, 0.45 * ku, tu / 1.2, 0);
      case "PD" -> new Gains(rule, 0.8 * ku, Double.POSITIVE_INFINITY, tu / 8);
      default -> new Gains(rule, 0.6 * ku, tu / 2, tu / 8);
    };
  }

  /**
   * The rule SIMC, which has no derivative part.
   *
   * @param slowest the size of the slowest pole other than 0, infinite if there is none
   * @param isAutomatic <code>true</code> to choose a derivative part as well
   */
  private static Gains withoutDerivative(String type, double[] reaction, double slowest,
      boolean isAutomatic) {
    double l = reaction[1];
    boolean isIntegrating = Double.isInfinite(reaction[2]);
    double constant = isIntegrating ? Double.POSITIVE_INFINITY : reaction[3] - l;
    // the slope of the first-order system with this time constant
    double slope = isIntegrating ? reaction[0] : reaction[2] / constant;
    // the closed loop is as fast as the delay allows, or as the system without a delay; an
    // integrator has no time constant: the unit of the time is used
    double closed = l > 0 ? l : !isIntegrating ? constant
        : Double.isInfinite(slowest) ? 1.0 : 1 / slowest;
    double kp = 1 / (slope * (closed + l));
    double ti = Math.min(constant, 4 * (closed + l));
    boolean isIntegral = type.contains("I");
    if (type.contains("D")) {
      if (!isAutomatic) {
        throw unavailable("SIMC", type);
      }
      // the usual ratio of the times
      return new Gains(AUTOMATIC, kp, isIntegral ? ti : Double.POSITIVE_INFINITY, ti / 4);
    }
    return new Gains("SIMC", kp, isIntegral ? ti : Double.POSITIVE_INFINITY, 0);
  }

  /** A rule which uses the time at which 63 % of the end value are reached. */
  private static Gains ofTimeConstant(String rule, String type, double[] reaction) {
    double l = reaction[1];
    boolean isIntegrating = Double.isInfinite(reaction[2]);
    double constant = isIntegrating ? Double.POSITIVE_INFINITY : reaction[3] - l;
    double a = (isIntegrating ? reaction[0] : reaction[2] / constant) * l;
    double r = l / constant;
    return switch (type) {
      case "PI" -> Gains.ofDelay(rule, (0.15 * r + 0.35 - r / ((1 + r) * (1 + r))) / a,
          0.35 + 13 / (1 + 12 * r + 7 * r * r), 0, l);
      case "PID" -> Gains.ofDelay(rule, (0.2 * r + 0.45) / a, (0.4 * r + 0.8) / (r + 0.1),
          0.5 / (0.3 * r + 1), l);
      default -> throw unavailable(rule, type);
    };
  }

  // -------------------------------------------------------------------------- the functions

  /**
   * <code>PIDTune(system)</code>, <code>PIDTune(system, "type")</code>,
   * <code>PIDTune(system, {"type", "rule"})</code> and
   * <code>PIDTune(system, {"type", "rule"}, "property")</code>. The type is <code>"P"</code>,
   * <code>"PI"</code> (the default), <code>"PD"</code>, <code>"PID"</code>, or
   * <code>"PDF"</code> and <code>"PIDF"</code> with a filter of the derivative.
   */
  private static final class PIDTune extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr system = ast.arg1();
      if (NonlinearStateSpace.isModel(system)) {
        system = engine.evaluate(F.unaryAST1(S.StateSpaceModel, system));
      }
      if (system.isAST(S.StateSpaceModel)) {
        system = engine.evaluate(F.unaryAST1(S.TransferFunctionModel, system));
      }
      if (!system.isAST(S.TransferFunctionModel)) {
        return F.NIL;
      }
      try {
        return tune(ast, system, engine);
      } catch (TuningException e) {
        return Errors.printMessage(S.PIDTune, "error", F.List(F.stringx(e.getMessage())), engine);
      }
    }

    private static IExpr tune(IAST ast, IExpr system, EvalEngine engine) {
      IAST specification = ast.argSize() >= 2 ? ast.arg2().makeList() : F.CEmptyList;
      String type = name(specification, 1, "PI");
      String rule = name(specification, 2, AUTOMATIC);
      boolean isFiltered = type.equals("PDF") || type.equals("PIDF");
      String unfiltered = isFiltered ? type.substring(0, type.length() - 1) : type;
      if (specification.argSize() > 2 || !java.util.List.of("P", "PI", "PD", "PID")
          .contains(unfiltered)) {
        throw new TuningException("not a type of a controller: " + ast.arg2());
      }
      if (ControlSystems.isDiscrete((IAST) system)) {
        throw new TuningException("a discrete-time system isn't supported");
      }
      double[][] element = ControlSystems.numericElement(system, engine);
      if (element == null) {
        throw new TuningException(
            "the system needs one input, one output and numbers as coefficients");
      }
      Gains gains = PIDTuning.tune(new Plant(element[0], element[1], element[2][0]), unfiltered,
          rule, isFiltered, engine);
      IAssociation data = data(gains, type, isFiltered, system.second(), engine);
      IExpr feedback = data.getValue(F.stringx("Feedback"));
      if (ast.argSize() < 3) {
        return feedback;
      }
      return property(ast.arg3(), data, feedback, system, engine);
    }

    private static String name(IAST specification, int position, String automatic) {
      if (specification.argSize() < position || specification.get(position).equals(S.Automatic)) {
        return automatic;
      }
      return specification.get(position).toString();
    }

    private static IExpr property(IExpr key, IAssociation data, IExpr feedback, IExpr system,
        EvalEngine engine) {
      if (key.isList()) {
        return ((IAST) key).map(k -> property(k, data, feedback, system, engine));
      }
      switch (key.toString()) {
        case "PIDData":
          return F.unaryAST1(S.PIDData, data);
        case "ReferenceOutput":
          return engine.evaluate(F.unaryAST1(S.SystemsModelFeedbackConnect,
              F.binaryAST2(S.SystemsModelSeriesConnect, feedback, system)));
        case "DisturbanceOutput":
          return engine.evaluate(F.binaryAST2(S.SystemsModelFeedbackConnect, system, feedback));
        default:
          if (!data.isKey(key)) {
            throw new TuningException("not a property: " + key);
          }
          return data.getValue(key);
      }
    }

    private static IAssociation data(Gains gains, String type, boolean isFiltered, IExpr s,
        EvalEngine engine) {
      double ki = gains.kp / gains.ti;
      double kd = gains.kp * gains.td;
      double filter = gains.filter(isFiltered);
      double[] numerator = gains.numerator(filter);
      IExpr[] denominator = {F.C0, F.C1, F.num(filter)};
      int first = ki == 0.0 ? 1 : 0;
      IExpr matrix = F.List(F.List(F.List(polynomial(Arrays.stream(numerator)
          .mapToObj(c -> c == 0.0 ? F.C0 : F.num(c)).toArray(IExpr[]::new), first, s))),
          polynomial(filter == 0.0 ? Arrays.copyOf(denominator, 2) : denominator, first, s));
      IASTAppendable rules = F.ListAlloc();
      rules.append(F.Rule(F.stringx("Type"), F.stringx(type)));
      rules.append(F.Rule(F.stringx("TuningRule"), F.stringx(gains.rule)));
      rules.append(F.Rule(F.stringx("ProportionalGain"), F.num(gains.kp)));
      if (ki != 0.0) {
        rules.append(F.Rule(F.stringx("IntegralGain"), F.num(ki)));
        rules.append(F.Rule(F.stringx("IntegralTime"), F.num(gains.ti)));
      }
      if (kd != 0.0) {
        rules.append(F.Rule(F.stringx("DerivativeGain"), F.num(kd)));
        rules.append(F.Rule(F.stringx("DerivativeTime"), F.num(gains.td)));
      }
      if (isFiltered) {
        rules.append(F.Rule(F.stringx("FilterTime"), F.num(filter)));
      }
      rules.append(F.Rule(F.stringx("Feedback"),
          engine.evaluate(F.binaryAST2(S.TransferFunctionModel, matrix, s))));
      return F.assoc(rules);
    }

    /** <code>c[first] + c[first+1]*s + ...</code>. */
    private static IExpr polynomial(IExpr[] c, int first, IExpr s) {
      IASTAppendable sum = F.PlusAlloc(c.length);
      for (int k = first; k < c.length; k++) {
        sum.append(F.Times(c[k], F.Power(s, F.ZZ(k - first))));
      }
      return EvalEngine.get().evaluate(sum);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  /**
   * An object with named values: <code>data("name")</code>, <code>data({"name1", ...})</code> and
   * the names <code>data("Properties")</code>.
   */
  private static final class Data extends AbstractFunctionEvaluator {
    private final ISymbol symbol;

    Data(ISymbol symbol) {
      this.symbol = symbol;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr head = ast.head();
      if (!head.isAST(symbol, 2) || !ast.isAST1()) {
        return F.NIL;
      }
      IExpr values = head.first();
      return values.isAssociation() ? property(ast.arg1(), (IAssociation) values, engine) : F.NIL;
    }

    private @AllowNIL IExpr property(IExpr key, IAssociation values, EvalEngine engine) {
      if (key.isList()) {
        return ((IAST) key).map(k -> property(k, values, engine).orElse(F.Missing("NotAvailable")));
      }
      if (key.isString("Properties")) {
        return values.keys();
      }
      IExpr value = values.getValue(key, () -> F.NIL);
      return value.isPresent() ? value
          : Errors.printMessage(symbol, "error", F.List(F.stringx("not a property: " + key)),
              engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ast.head().isAST() ? null : ARGS_1_1;
    }
  }

  private PIDTuning() {}
}
