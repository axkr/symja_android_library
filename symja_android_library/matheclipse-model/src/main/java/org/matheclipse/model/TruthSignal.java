package org.matheclipse.model;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.function.BiPredicate;

/**
 * A statement about the time in a range: whether it is true at each of the times where it may
 * change, and in the open intervals between them. So a statement can also be true at a single
 * instant only.
 */
final class TruthSignal {

  /** An interval of time, or an instant if both ends are the same. */
  record Interval(double from, double to) {
    double length() {
      return to - from;
    }
  }

  /** An interval in which the statement is true, and whether it is true at the ends. */
  private record Run(double from, double to, boolean isFromIncluded, boolean isToIncluded) {
    double length() {
      return to - from;
    }
  }

  /** The times where the value may change, from the start to the end of the range. */
  private final double[] times;
  /** The values at the times. */
  private final boolean[] at;
  /** The values between a time and the next one. */
  private final boolean[] after;

  /**
   * @param times increasing times, the first and the last of which are the ends of the range
   * @param at the values at these times
   * @param after the values between each time and the next one
   */
  TruthSignal(double[] times, boolean[] at, boolean[] after) {
    this.times = times;
    this.at = at;
    this.after = after;
  }

  /** A statement which is always true or always false. */
  static TruthSignal constant(double from, double to, boolean value) {
    return new TruthSignal(new double[] {from, to}, new boolean[] {value, value},
        new boolean[] {value});
  }

  private double from() {
    return times[0];
  }

  private double to() {
    return times[times.length - 1];
  }

  /** Times closer than this are the same. */
  static double smallest(double from, double to) {
    return 1.0e-12 * Math.max(to - from, Math.max(Math.abs(from), Math.abs(to)));
  }

  private double smallest() {
    return smallest(from(), to());
  }

  boolean isAlways() {
    return isAll(true);
  }

  boolean isEventually() {
    return !isAll(false);
  }

  private boolean isAll(boolean value) {
    for (boolean x : at) {
      if (x != value) {
        return false;
      }
    }
    for (boolean x : after) {
      if (x != value) {
        return false;
      }
    }
    return true;
  }

  /** The value at a time, or at the time of a change next to it. */
  private boolean at(double time) {
    int nearest = 0;
    int last = 0;
    for (int i = 0; i < times.length; i++) {
      if (Math.abs(times[i] - time) < Math.abs(times[nearest] - time)) {
        nearest = i;
      }
      if (times[i] <= time) {
        last = i;
      }
    }
    return Math.abs(times[nearest] - time) <= smallest() ? at[nearest]
        : after[Math.min(last, after.length - 1)];
  }

  TruthSignal not() {
    boolean[] notAt = new boolean[at.length];
    boolean[] notAfter = new boolean[after.length];
    for (int i = 0; i < at.length; i++) {
      notAt[i] = !at[i];
    }
    for (int i = 0; i < after.length; i++) {
      notAfter[i] = !after[i];
    }
    return new TruthSignal(times, notAt, notAfter);
  }

  /** Increasing times without the ones which are the same as the one before. */
  private static double[] distinct(TreeSet<Double> all, double from, double to) {
    double smallest = smallest(from, to);
    List<Double> times = new ArrayList<>();
    times.add(from);
    for (double time : all) {
      if (time - times.get(times.size() - 1) > smallest && to - time > smallest) {
        times.add(time);
      }
    }
    times.add(to);
    return times.stream().mapToDouble(Double::doubleValue).toArray();
  }

  /** Combine the values of two statements at the same time. */
  TruthSignal combine(TruthSignal other, BiPredicate<Boolean, Boolean> operator) {
    TreeSet<Double> all = new TreeSet<>();
    for (double[] some : new double[][] {times, other.times}) {
      for (double time : some) {
        all.add(time);
      }
    }
    double[] both = distinct(all, from(), to());
    boolean[] newAt = new boolean[both.length];
    boolean[] newAfter = new boolean[both.length - 1];
    for (int i = 0; i < both.length; i++) {
      newAt[i] = operator.test(at(both[i]), other.at(both[i]));
      if (i < newAfter.length) {
        double middle = (both[i] + both[i + 1]) / 2;
        newAfter[i] = operator.test(at(middle), other.at(middle));
      }
    }
    return new TruthSignal(both, newAt, newAfter);
  }

  /** The longest intervals and the instants in which the statement is true, in their order. */
  private List<Run> runs() {
    List<Run> runs = new ArrayList<>();
    double start = Double.NaN;
    boolean isStartIncluded = false;
    for (int i = 0; i < times.length; i++) {
      boolean isOpen = !Double.isNaN(start);
      if (at[i]) {
        if (!isOpen) {
          start = times[i];
          isStartIncluded = true;
          isOpen = true;
        }
      } else if (isOpen) {
        runs.add(new Run(start, times[i], isStartIncluded, false));
        start = Double.NaN;
        isOpen = false;
      }
      boolean isTrueAfter = i < after.length && after[i];
      if (isOpen && !isTrueAfter) {
        runs.add(new Run(start, times[i], isStartIncluded, true));
        start = Double.NaN;
      } else if (!isOpen && isTrueAfter) {
        start = times[i];
        isStartIncluded = false;
      }
    }
    return runs;
  }

  /** The intervals and the instants in which the statement is true, in their order. */
  List<Interval> intervals() {
    return runs().stream().map(r -> new Interval(r.from, r.to)).toList();
  }

  /** The statement which is true in all of these intervals, as far as they are in the range. */
  private TruthSignal of(List<Run> runs) {
    TreeSet<Double> all = new TreeSet<>();
    for (Run run : runs) {
      all.add(run.from);
      all.add(run.to);
    }
    all.removeIf(time -> !(time > from() && time < to()));
    double[] ends = distinct(all, from(), to());
    boolean[] newAt = new boolean[ends.length];
    boolean[] newAfter = new boolean[ends.length - 1];
    double smallest = smallest();
    for (Run run : runs) {
      for (int i = 0; i < ends.length; i++) {
        double time = ends[i];
        boolean isStart = Math.abs(time - run.from) <= smallest;
        boolean isEnd = Math.abs(time - run.to) <= smallest;
        newAt[i] |= isStart || isEnd ? isStart && run.isFromIncluded || isEnd && run.isToIncluded
            : run.from < time && time < run.to;
        if (i < newAfter.length) {
          double middle = (time + ends[i + 1]) / 2;
          newAfter[i] |= run.from < middle && middle < run.to;
        }
      }
    }
    return new TruthSignal(ends, newAt, newAfter);
  }

  /** The intervals in which the statement is true for a length of time in these bounds. */
  TruthSignal sustain(double min, double max) {
    double rounding = smallest() * 100;
    return of(runs().stream()
        .filter(r -> r.length() >= min - rounding && r.length() <= max + rounding).toList());
  }

  /** Where the statement was true at least <code>min</code> and at most <code>max</code> ago. */
  TruthSignal delay(double min, double max) {
    return of(runs().stream()
        .map(r -> new Run(r.from + min, r.to + max, r.isFromIncluded, r.isToIncluded))
        .toList());
  }

  /**
   * Where the statement is true and the other one hasn't become true since this one did. An
   * interval in which the other one never becomes true doesn't count.
   */
  TruthSignal until(TruthSignal other) {
    List<Run> result = new ArrayList<>();
    double smallest = smallest();
    for (Run run : runs()) {
      for (Run end : other.runs()) {
        if (end.to - run.from > smallest && end.from <= run.to + smallest) {
          if (end.from - run.from > smallest) {
            result.add(new Run(run.from, end.from, run.isFromIncluded, false));
          }
          break;
        }
      }
    }
    return of(result);
  }
}
