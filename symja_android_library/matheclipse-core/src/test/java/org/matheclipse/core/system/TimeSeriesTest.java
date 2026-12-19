package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Time series, event series and the operations on them. */
public class TimeSeriesTest extends ExprEvaluatorTestCase {

  private static final String SERIES = "ts = TimeSeries({{2,9},{3,4},{6,10},{11,5}}); ";

  @Test
  public void testTimeSeriesMapShiftThread() {
    check(SERIES + "Normal(TimeSeriesMap(h, ts))", //
        "{{2,h(9)},{3,h(4)},{6,h(10)},{11,h(5)}}");
    check(SERIES + "TimeSeriesShift(ts, -2)[\"Path\"]", //
        "{{0,9},{1,4},{4,10},{9,5}}");
    // at the times of one series the others are interpolated, outside they hold their ends
    check("a = TimeSeries({{0,1},{4,9}}); b = TimeSeries({{1,10},{3,20},{5,40}}); "
        + "TimeSeriesThread(Total, {a, b})[\"Path\"]", //
        "{{0,11},{1,13},{3,27},{4,39},{5,49}}");
    // an event series without an event has no value there
    check("a = EventSeries({{1,p},{2,q},{4,r}}); b = EventSeries({{2,s},{4,t},{7,u}}); "
        + "Normal(TimeSeriesThread(g, {a, b}))", //
        "{{1,g({p,Missing(NotAvailable)})},{2,g({q,s})},{4,g({r,t})},"
            + "{7,g({Missing(NotAvailable),u})}}");
    // every path of a temporal data object
    check("TimeSeriesShift(TemporalData({{2,6,4},{8,1,3}}, {0}), 5)[\"Paths\"]", //
        "{{{5,2},{6,6},{7,4}},{{5,8},{6,1},{7,3}}}");
  }

  @Test
  public void testTimeSeriesWindowInsertRescale() {
    check(SERIES + "{TimeSeriesWindow(ts, {3,6})[\"Path\"], "
        + "TimeSeriesWindow(ts, {Infinity,4})[\"Path\"], "
        + "TimeSeriesWindow(ts, {Automatic,2})[\"Path\"]}", //
        "{{{3,4},{6,10}},{{6,10},{11,5}},{{2,9}}}");
    // All isn't an end of a window
    check(SERIES + "TimeSeriesWindow(ts, {All,2})", //
        "Failure(LeftTimeWindow,<|MessageTemplate:>TimeSeriesWindow::bdtmn,MessageParameters->{All}|>)");
    check(SERIES + "TimeSeriesWindow(ts, {3,All})", //
        "Failure(RightTimeWindow,<|MessageTemplate:>TimeSeriesWindow::bdtmx,MessageParameters->{All}|>)");
    // the left end is checked first
    check(SERIES + "TimeSeriesWindow(ts, {All,All})", //
        "Failure(LeftTimeWindow,<|MessageTemplate:>TimeSeriesWindow::bdtmn,MessageParameters->{All}|>)");
    // outside of its times a time series holds its first and its last value
    check(SERIES + "{ts[0], ts[5/2], ts[20]}", //
        "{9,13/2,5}");
    // a list of numbers is a list of times, not a date
    check(SERIES + "{ts({1,2,3}), ts({3,6,11})}", //
        "{{9,9,4},{4,10,5}}");
    // values without times are at the times 0, 1, ...
    check("v = TimeSeries({5,1,9}); {v[\"Path\"], v[3/2], v[4], "
        + "TimeSeries(Range(10))[\"Times\"]}", //
        "{{{0,5},{1,1},{2,9}},5,9,{0,1,2,3,4,5,6,7,8,9}}");
    check("{Normal(EventSeries({u,w})), TimeSeries({{2,0,1},{7,3,5}})[\"Path\"], "
        + "TimeSeries({4,{6,8}})[\"Path\"], Head(TimeSeries({}))}", //
        "{{{0,u},{1,w}},{{0,{2,0,1}},{1,{7,3,5}}},{{0,4},{1,{6,8}}},TimeSeries}");
    // the mean of the values, whatever the times, of all paths of temporal data
    check("{Mean(v), Mean(TimeSeries({{0,3},{2,5},{20,13}})), Mean(EventSeries({{2,u},{9,w}})), "
        + "Mean(TimeSeries({{2,1},{6,3}}, {0})), Mean(TemporalData({{2,5},{6,7}}, {0}))}", //
        "{5,7,1/2*(u+w),{4,2},5}");
    // a window without values is an empty series
    check(SERIES + "TimeSeriesWindow(ts, {20,30})[\"PathLength\"]", //
        "0");
    check(SERIES + "TimeSeriesInsert(ts, {4,7})[\"Path\"]", //
        "{{2,9},{3,4},{4,7},{6,10},{11,5}}");
    // an inserted value replaces the value of its time
    check(SERIES + "TimeSeriesInsert(ts, {{3,0},{1,1}})[\"Path\"]", //
        "{{1,1},{2,9},{3,0},{6,10},{11,5}}");
    check(SERIES + "TimeSeriesRescale(ts, {0,1})[\"Times\"]", //
        "{0,1/9,4/9,1}");
    check(SERIES + "Head(TimeSeriesRescale(ts, {1,0}))", //
        "TimeSeriesRescale");
  }

  @Test
  public void testTimeSeriesResample() {
    // the smallest step between the times of the series is the default
    check("TimeSeriesResample(TimeSeries({{0,2},{2,6},{3,3}}))[\"Path\"]", //
        "{{0,2},{1,4},{2,6},{3,3}}");
    check(SERIES + "TimeSeriesResample(ts, 3)[\"Path\"]", //
        "{{2,9},{5,8},{8,8},{11,5}}");
    // outside of the series the value of the nearest end
    check(SERIES + "TimeSeriesResample(ts, {0,12,6})[\"Path\"]", //
        "{{0,9},{6,10},{12,5}}");
    check(SERIES + "TimeSeriesResample(ts, {{5/2,17/2}})[\"Path\"]", //
        "{{5/2,13/2},{17/2,15/2}}");
    check("es = EventSeries({{1,p},{3,q}}); Normal(TimeSeriesResample(es, 1))", //
        "{{1,p},{2,Missing(NotAvailable)},{3,q}}");
    // the step must be positive
    check(SERIES + "Head(TimeSeriesResample(ts, -1))", //
        "TimeSeriesResample");
  }

  @Test
  public void testRegularlySampledQ() {
    check("{RegularlySampledQ(TimeSeries({4,1,7}, {0,1})), "
        + "RegularlySampledQ(TimeSeries({4,1,7}, {{0,1,3}})), "
        + "RegularlySampledQ(TimeSeries({4,1,7,2}, {0.1,0.4,0.1})), "
        + "RegularlySampledQ({{1,a},{3,b},{5,c}}), RegularlySampledQ({1,2,4}), "
        + "RegularlySampledQ({{1,2,3},{4,5,6}}), RegularlySampledQ(x)}", //
        "{True,False,True,True,True,True,False}");
  }

  @Test
  public void testEventSeries() {
    String events = "es = EventSeries({{8,r},{1,p},{4,q}}); ";
    check(events + "{Normal(es), es[\"Times\"], Length(es)}", //
        "{{{1,p},{4,q},{8,r}},{1,4,8},3}");
    check(events + "{es[4], es[5]}", //
        "{q,Missing(NotAvailable)}");
    check(events + "{EventSeriesQ(es), EventSeriesQ(TimeSeries(es)), EventSeriesQ(7)}", //
        "{True,False,False}");
    // a time series made of the events has values between them
    check(events + "{TimeSeries(es)[5/2], TimeSeries({{0,2},{4,10}})[3]}", //
        "{p+1/2*(-p+q),8}");
    // the events nearest to a time, both of them half way between two
    check(events + "{EventSeriesLookup(es, 5), EventSeriesLookup(es, 6), EventSeriesLookup(es, 100)}", //
        "{{{4,q}},{{4,q},{8,r}},{{8,r}}}");
    check(events + "c = EventSeriesAccumulate(es); {Normal(c), EventSeriesQ(c)}", //
        "{{{1,1},{4,2},{8,3}},False}");
    check(events + "{EventSeriesQ(TimeSeriesWindow(es, {2,8})), "
        + "EventSeriesQ(TimeSeriesShift(es, 1))}", //
        "{True,True}");
  }

  @Test
  public void testExponentialMovingAverage() {
    check("ExponentialMovingAverage({u,v}, w)", //
        "{u,u*(1-w)+v*w}");
    check("ExponentialMovingAverage({8,2,6,6}, 1/4)", //
        "{8,13/2,51/8,201/32}");
    check("ExponentialMovingAverage({8.0,2,6}, 0.25)", //
        "{8.0,6.5,6.375}");
    check("ExponentialMovingAverage({{4,0},{8,2}}, 1/2)", //
        "{{4,0},{6,1}}");
    check("ExponentialMovingAverage(TimeSeries({{3,10},{5,20},{9,40}}), 1/2)[\"Path\"]", //
        "{{3,10},{5,15},{9,55/2}}");
    check("ExponentialMovingAverage({}, 1/2)", //
        "ExponentialMovingAverage({},1/2)");
  }

  @Test
  public void testValueDimensions() {
    check("{TimeSeries({{1,2},{3,4},{5,6}}, {0})[\"ValueDimensions\"], "
        + "TimeSeries({7,8}, {0})[\"ValueDimensions\"], "
        + "EventSeries({{1,{a,b,c}}})[\"ValueDimensions\"]}", //
        "{2,1,3}");
    check("TimeSeries({{1,2},{3,4}}, {0}, ValueDimensions->2)[\"Values\"]", //
        "{{1,2},{3,4}}");
    // the values don't have the stated dimensions
    check("Head(TimeSeries({1,2}, {0}, ValueDimensions->3))", //
        "TimeSeries");
  }

  @Test
  public void testDateStamps() {
    String dates = "d = TimeSeries({3,1,2}, {{DateObject({2026,7,27}), "
        + "DateObject({2026,7,20}), DateObject({2026,7,21})}}); ";
    // ordered by the dates
    check(dates + "d[\"Values\"]", //
        "{1,2,3}");
    // the times of dates are absolute times
    check(dates + "d[\"Times\"] == N(Map(AbsoluteTime, {DateObject({2026,7,20}), "
        + "DateObject({2026,7,21}), DateObject({2026,7,27})}))", //
        "True");
    // a list of numbers is a list of times, also for dates
    check(dates + "{d[DateObject({2026,7,24})], d[{2026,7,21}], RegularlySampledQ(d), "
        + "d[{DateObject({2026,7,21}), DateObject({2026,7,27})}]}", //
        "{5/2,{1,1,1},False,{2,3}}");
    check(dates + "{TimeSeriesResample(d, Monday)[\"Values\"], "
        + "TimeSeriesWindow(d, {DateObject({2026,7,21}), Infinity})[\"Values\"]}", //
        "{{1,3},{2,3}}");
    check(dates + "{TimeSeriesRescale(d, {0,7})[\"Times\"], "
        + "TimeSeriesInsert(d, {DateObject({2026,7,22}), 9})[\"Values\"]}", //
        "{{0,1,7},{1,2,9,3}}");
    check("Normal(TimeSeriesShift(EventSeries({p}, {{DateObject({2026,7,20})}}), "
        + "Quantity(3,\"Days\")))", //
        "{{DateObject({2026,7,23},Day),p}}");
  }

  @Test
  public void testListPlotsOfTimeSeries() {
    check("ser=TimeSeries({4,1,3},{{2,5,6}});Cases(ListLinePlot(ser),_Line,Infinity)", //
        "{Line({{2,4},{5,1},{6,3}})}");
    check("Head /@ {ListPlot(ser),ListStepPlot(ser),ListLogPlot(ser),DateListPlot(ser)}", //
        "{Graphics,Graphics,Graphics,Graphics}");
    // a data set for each path
    check(
        "Count(ListLinePlot(TemporalData({{4,1,3},{2,2,5}},{{2,5,6}})),_Line,Infinity)", //
        "2");
    check("Count(ListLinePlot({ser,TemporalData({{4,1,3},{2,2,5}},{{2,5,6}})}),_Line,Infinity)", //
        "3");
    // dates need a date axis
    check("days=TimeSeries({4,1,3},{{{2021,3,1},{2021,4,1},{2021,5,1}}});"
        + "Head /@ {ListLinePlot(days),DateListPlot(days),DateListPlot({days,days})}", //
        "{ListLinePlot,Graphics,Graphics}");
  }
}
