package org.matheclipse.core.expression.data;

import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * A function <code>y</code> at an earlier time than the one an integration has reached:
 * <code>y(t - tau)</code> in the equations becomes <code>f(t - tau)</code> with this object as the
 * head <code>f</code>, which reads the value from the part of the solution that is known already.
 */
public final class DelayedValueExpr extends InterpolatingFunctionExpr<DelayedValueExpr.History> {
  private static final long serialVersionUID = 6340938277716215071L;

  /** The known part of a solution. */
  @FunctionalInterface
  public interface History {
    /**
     * @param time a time at which the solution is known, or a little after it
     * @param order <code>0</code> for the value, <code>1</code> for the first derivative
     */
    double value(double time, int order);
  }

  private final ISymbol function;
  private final int order;

  private DelayedValueExpr(ISymbol function, History history, int order) {
    super(history, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
    this.function = function;
    this.order = order;
  }

  public DelayedValueExpr(ISymbol function, History history) {
    this(function, history, 0);
  }

  /** The function <code>y</code> whose earlier values this is. */
  public ISymbol function() {
    return function;
  }

  public double machineValue(double time) {
    return toData().value(time, order);
  }

  @Override
  public IExpr derivative(int n) {
    // the known part consists of polynomials between the steps, whose slope is a good one
    return order + n == 1 ? new DelayedValueExpr(function, toData(), 1) : F.NIL;
  }

  @Override
  public boolean equals(Object obj) {
    return obj == this || obj instanceof DelayedValueExpr other && other.toData() == toData()
        && other.order == order;
  }

  @Override
  public int hashCode() {
    return 31 * System.identityHashCode(toData()) + order;
  }

  @Override
  public IExpr copy() {
    return new DelayedValueExpr(function, toData(), order);
  }

  @Override
  public String toString() {
    return "DelayedValue(" + function + "," + order + ")";
  }

  @Override
  public String fullFormString() {
    return toString();
  }

  @Override
  public String toHTML() {
    return toString();
  }
}
