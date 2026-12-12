package org.matheclipse.core.reflection.system;

import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IBuiltInSymbol;

/**
 * <code>EventSeries({x1, x2, ...}, tspec)</code> or
 * <code>EventSeries({{t1, x1}, {t2, x2}, ...})</code> - the series of the events with the values
 * <code>xi</code> at their times, which takes the arguments of a {@link TimeSeries}.
 *
 * <p>
 * Other than a time series an event series has no values between its times: <code>es(t)</code> is
 * <code>Missing("NotAvailable")</code> if there is no event at the time <code>t</code>.
 */
public class EventSeries extends TimeSeries {

  @Override
  protected IBuiltInSymbol type() {
    return S.EventSeries;
  }
}
