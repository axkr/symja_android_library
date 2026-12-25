package org.matheclipse.core.builtin;

import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The values of sampled data beyond its ends, the setting of the option <code>Padding</code> of the
 * filter functions: a constant, <code>None</code>, <code>"Fixed"</code> (the end value repeated),
 * <code>"Periodic"</code>, <code>"Reflected"</code> (mirrored at the end value, which isn't
 * repeated) or <code>"Reversed"</code> (mirrored behind the end value, which is repeated).
 */
final class SamplePadding {

  private enum Mode {
    CONSTANT, NONE, FIXED, PERIODIC, REFLECTED, REVERSED
  }

  static final SamplePadding FIXED = new SamplePadding(Mode.FIXED, F.NIL);

  private final Mode mode;
  private final IExpr constant;

  private SamplePadding(Mode mode, IExpr constant) {
    this.mode = mode;
    this.constant = constant;
  }

  /**
   * The padding of an option value; <code>Automatic</code> is <code>"Fixed"</code>.
   *
   * @return <code>null</code> if <code>value</code> is no valid setting
   */
  static SamplePadding of(IExpr value) {
    if (value == S.None) {
      return new SamplePadding(Mode.NONE, F.NIL);
    }
    if (value == S.Automatic) {
      return FIXED;
    }
    if (value.isString()) {
      switch (value.toString()) {
        case "Fixed":
          return FIXED;
        case "Periodic":
          return new SamplePadding(Mode.PERIODIC, F.NIL);
        case "Reflected":
          return new SamplePadding(Mode.REFLECTED, F.NIL);
        case "Reversed":
          return new SamplePadding(Mode.REVERSED, F.NIL);
        default:
          return null;
      }
    }
    return value.isList() || value.isRuleAST() ? null : new SamplePadding(Mode.CONSTANT, value);
  }

  /** Whether the data isn't padded, so that only outputs inside of the data exist. */
  boolean isNone() {
    return mode == Mode.NONE;
  }

  /** The constant value beyond the ends, or {@link F#NIL} if the values are those of the data. */
  IExpr constant() {
    return constant;
  }

  /**
   * The position <code>0, ..., length-1</code> in the data whose value is at the position
   * <code>i</code>, or <code>-1</code> for the constant beyond the ends.
   */
  int index(int i, int length) {
    if (i >= 0 && i < length) {
      return i;
    }
    switch (mode) {
      case FIXED:
        return i < 0 ? 0 : length - 1;
      case PERIODIC:
        return Math.floorMod(i, length);
      case REFLECTED: {
        if (length == 1) {
          return 0;
        }
        int k = Math.floorMod(i, 2 * length - 2);
        return k < length ? k : 2 * length - 2 - k;
      }
      case REVERSED: {
        int k = Math.floorMod(i, 2 * length);
        return k < length ? k : 2 * length - 1 - k;
      }
      default:
        return -1;
    }
  }

  /** The value of <code>data</code> at the 0-based position <code>i</code>, also beyond its ends. */
  IExpr value(IAST data, int i) {
    int k = index(i, data.argSize());
    return k < 0 ? constant : data.get(k + 1);
  }
}
