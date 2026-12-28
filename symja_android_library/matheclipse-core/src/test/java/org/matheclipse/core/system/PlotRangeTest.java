package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The range <code>PlotRange(graphics)</code> reports for function plots and their combinations. */
public class PlotRangeTest extends ExprEvaluatorTestCase {

  @Test
  public void testDefaultXRangeIsTheIteratorRange() {
    // the curve has no values left of 0, the picture still spans the whole iterator range
    check("PlotRange(Plot(Log(x), {x, -2, 3}))[[1]]", //
        "{-2.0,3.0}");
    // an explicit Automatic spans the sampled points, reaching to 0 when close to it
    check("PlotRange(Plot(Log(x), {x, -2, 3}, PlotRange -> Automatic))[[1]]", //
        "{0.0,3.0}");
    // a range given for y only keeps the iterator range as machine numbers
    check("PlotRange(Plot(x, {x, 3, 7}, PlotRange -> {-1, 20}))", //
        "{{3.0,7.0},{-1.0,20.0}}");
    check("PlotRange(Plot(x, {x, 0.25, 4}, PlotRange -> {-1, 20}))[[1, 1]]", //
        "0.25");
  }

  @Test
  public void testAllSpansTheSampledPoints() {
    check("PlotRange(Plot(x^2, {x, 1, 3}, PlotRange -> All))", //
        "{{1.0,3.0},{1.0,9.0}}");
    check("Map(# > 1&, Flatten(PlotRange(Plot(x^2, {x, 1, 3}, PlotRange -> All))[[All, 1]]))", //
        "{True,True}");
  }

  @Test
  public void testYRangeReachesToZero() {
    check("PlotRange(Plot(0.05 + 2*x, {x, 0, 2}))[[2, 1]]", //
        "0.0");
    check("PlotRange(Plot(-0.05 - 2*x, {x, 0, 2}))[[2, 2]]", //
        "0.0");
    check("PlotRange(Plot(0.5 + x, {x, 0, 2}))[[2, 1]] > 0.5", //
        "True");
  }

  @Test
  public void testConstantCurve() {
    check("PlotRange(Plot(2.5, {x, -1, 1}))[[2]]", //
        "{0.0,5.0}");
    check("PlotRange(Plot(-3, {x, -1, 1}))[[2]]", //
        "{-6.0,0.0}");
    check("PlotRange(Plot(0.0, {x, -1, 1}))[[2]]", //
        "{-1.0,1.0}");
  }

  @Test
  public void testEndSamplesInsideTheRange() {
    // the last sample lies just before the jump at the end of the range
    check("PlotRange(Plot(Floor(2*x), {x, 0, 2}, Exclusions -> None))", //
        "{{0.0,2.0},{0.0,3.0}}");
    check("Reap(Plot(x^2, {x, 1, 2}, PlotPoints -> 5, EvaluationMonitor :> Sow(x)))[[2, 1]]", //
        "{1.0,1.25,1.5,1.75,2.0}");
    check("Reap(Plot(x^2, {x, 1, 2}, PlotPoints -> 5, EvaluationMonitor :> Sow(x)))[[2, 1, {1, 5}]]"
        + " - {1, 2}", //
        "{2.5*10^-7,-2.5*10^-7}");
  }

  @Test
  public void testShowKeepsTheRangeOfTheFirstPlot() {
    check("PlotRange(Show(Plot(Cos(x), {x, 0, 2}), Plot(5*Cos(x), {x, 0, 8})))", //
        "{{0.0,2.0},{-0.416147,1.0}}");
    // unless the first plot asked for All
    check("Round(PlotRange(Show(Plot(Cos(x), {x, 0, 2}, PlotRange -> All), "
        + "Plot(5*Cos(x), {x, 0, 8}))))", //
        "{{0,8},{-5,5}}");
    // a plain graphic first spans everything shown
    check("Round(PlotRange(Show(Graphics(Point({{0, 0}, {1, 1}})), Plot(5*Cos(x), {x, 0, 8}))))", //
        "{{0,8},{-5,5}}");
  }

  @Test
  public void testPlotWritesItsRange() {
    // the iterator bounds as they were given, and the automatic y range
    check("PlotRange /. Rest(List @@ Plot(Cos(x), {x, 0, 2}))", //
        "{{0,2},{-0.416147,1.0}}");
    check("PlotRange /. Rest(List @@ Plot(x, {x, 3, 7}, PlotRange -> {-1, 20}))", //
        "{{3.0,7.0},{-1.0,20.0}}");
    // All is kept, and spans whatever a combined picture shows
    check("PlotRange /. Rest(List @@ Plot(Cos(x), {x, 0, 2}, PlotRange -> All))", //
        "{All,All}");
  }

  @Test
  public void testListPlotRange() {
    // values start at x = 0; y goes out by an 18th of the span when it stays far from 0
    check("PlotRange(ListPlot({3, 4, 5}))", //
        "{{0.0,3.0},{2.88889,5.0}}");
    check("PlotRange(ListLinePlot({7, 8}))", //
        "{{0.0,2.0},{6.94444,8.0}}");
    // points: x goes out by a 48th of the span, y reaches 0 within half of the far end
    check("PlotRange(ListPlot({{2, 1}, {4, 8}}))", //
        "{{1.95833,4.0},{0.0,8.0}}");
    check("PlotRange /. Rest(List @@ ListPlot({{2, 1}, {4, 8}}))", //
        "{{1.95833,4.0},{0,8.0}}");
    // All moves x out without reaching 0; negative values far from 0 keep their range
    check("PlotRange(ListPlot({-6, -5, -4}, PlotRange -> All))", //
        "{{0.958333,3.0},{-6.0,-4.0}}");
    // DataRange -> All reads each list as values
    check("PlotRange(ListPlot({{1, 5}, {2, 7}}, DataRange -> All))", //
        "{{0.0,2.0},{0.0,7.0}}");
  }

  @Test
  public void testUnshadedContourPlotKeepsTheSampledBox() {
    // the curve of an equation covers a part of the box of x and y only
    check("PlotRange(ContourPlot(x^2 + 2*y^2 == 1, {x, -2, 3}, {y, -4, 5}))", //
        "{{-2.0,3.0},{-4.0,5.0}}");
    check("PlotRange(ContourPlot(x*y, {x, 0, 2}, {y, 1, 4}, ContourShading -> False))", //
        "{{0.0,2.0},{1.0,4.0}}");
    check("PlotRange(Show(ContourPlot(y == x^3, {x, -1, 2}, {y, -6, 7}), "
        + "Graphics(Point({1/2, 1/2}))))", //
        "{{-1.0,2.0},{-6.0,7.0}}");
    // a range of the call is kept
    check("PlotRange(ContourPlot(y == x^3, {x, -1, 2}, {y, -6, 7}, "
        + "PlotRange -> {{0, 1}, {0, 2}}))", //
        "{{0.0,1.0},{0.0,2.0}}");
    check("PlotRangePadding /. Options(ContourPlot(y == x^3, {x, -1, 2}, {y, -6, 7}, "
        + "PlotRangePadding -> None))", //
        "None");
  }

  @Test
  public void testEmptyPlot() {
    // no numeric sample: an Automatic axis is the single value 0, drawn as -1..1; an All axis 0..1
    check("PlotRange(Plot(noValue(t), {t, -2, 9}))", //
        "{{-2.0,9.0},{-1.0,1.0}}");
    check("PlotRange(Plot(noValue(t), {t, 2, 5}, PlotRange -> Automatic))", //
        "{{-1.0,1.0},{-1.0,1.0}}");
    check("PlotRange(Plot(noValue(t), {t, 2, 5}, PlotRange -> All))", //
        "{{0.0,1.0},{0.0,1.0}}");
    check("PlotRange(Plot(noValue(t), {t, 2, 5}, PlotRange -> {All, {-3, 4}}))", //
        "{{0.0,1.0},{-3.0,4.0}}");
    check("PlotRange(Plot(noValue(t), {t, 2, 5}, PlotRange -> {-3, 4}))", //
        "{{-1.0,1.0},{-3.0,4.0}}");
    check("PlotRange(Plot(noValue(t), {t, 2, 5}, PlotRange -> {{1, 6}, Automatic}))", //
        "{{1.0,6.0},{-1.0,1.0}}");
    // the Automatic end of a partly given range is 0
    check("PlotRange(Plot(noValue(t), {t, 2, 5}, PlotRange -> {Automatic, {-3, Automatic}}))", //
        "{{-1.0,1.0},{-3.0,0.0}}");
    check("PlotRange /. Options(Plot(noValue(t), {t, 2, 5}, PlotRange -> Automatic))", //
        "{{0.0,0.0},{0.0,0.0}}");
    // a logarithmic axis without values: one to ten
    check("PlotRange(Plot(noValue(t), {t, 2, 5}, ScalingFunctions -> \"Log\"))", //
        "{{2.0,5.0},{0.1,10.0}}");
    // a graphic without content spans 0..1 on every open axis
    check("PlotRange(Graphics({}))", //
        "{{0.0,1.0},{0.0,1.0}}");
    check("PlotRange(Graphics({}, PlotRange -> Automatic))", //
        "{{0.0,1.0},{0.0,1.0}}");
    check("PlotRange(Graphics({}, PlotRange -> {Automatic, {2, 3}}))", //
        "{{0.0,1.0},{2.0,3.0}}");
    // a y range given for a plot with values keeps its x range
    check("PlotRange(Plot(t, {t, 2, 5}, PlotRange -> {-3, 4}))", //
        "{{2.0,5.0},{-3.0,4.0}}");
  }

  @Test
  public void testZeroWidthRange() {
    // a single value v on an axis spans v-|v|..v+|v|
    check("PlotRange(Graphics(Point({3, 5})))", //
        "{{0.0,6.0},{0.0,10.0}}");
    check("PlotRange(Graphics(Point({-2, 1/2})))", //
        "{{-4.0,0.0},{0.0,1.0}}");
    check("PlotRange(Graphics(Line({{-1, -7}, {4, -7}})))", //
        "{{-1.0,4.0},{-14.0,0.0}}");
    // and -1..1 around 0
    check("PlotRange(Graphics(Line({{0, 1}, {0, 3}})))", //
        "{{-1.0,1.0},{1.0,3.0}}");
    check("PlotRange(Plot(3, {x, 0, 2}))", //
        "{{0.0,2.0},{0.0,6.0}}");
    // a logarithmic axis opens the same way in the logarithm
    check("PlotRange(Plot(2, {x, 1, 3}, ScalingFunctions -> \"Log\"))", //
        "{{1.0,3.0},{1.0,4.0}}");
    check("PlotRange(Plot(1, {x, 1, 3}, ScalingFunctions -> \"Log\"))", //
        "{{1.0,3.0},{0.367879,2.71828}}");
    // where the square of the value leaves the doubles a decade either way
    check("PlotRange(ListLogPlot({1.0*^200, 1.0*^200}))[[2]] * 10^-200", //
        "{0.1,10.0}");
    check("PlotRange(ListLogPlot({1.0*^-200, 1.0*^-200}))[[2]] * 10^200", //
        "{0.1,10.0}");
    // and stays inside the positive doubles
    check("Map(Positive(#) && # < Infinity &, PlotRange(ListLogPlot({1.0*^308, 1.0*^308}))[[2]])", //
        "{True,True}");
  }

  @Test
  public void testListPlotWithoutData() {
    check("PlotRange(ListPlot({}))", //
        "{{-1.0,1.0},{-1.0,1.0}}");
    check("PlotRange(ListPlot({}, PlotRange -> All))", //
        "{{0.0,1.0},{0.0,1.0}}");
    check("PlotRange(ListPlot({}, PlotRange -> {Automatic, {2, 3}}))", //
        "{{-1.0,1.0},{2.0,3.0}}");
    // a single point is drawn
    check("Cases(ListPlot({{3, -1}}), _Point, Infinity)", //
        "{Point({{3,-1}})}");
    check("PlotRange(ListPlot({{3, -1}}))", //
        "{{0.0,6.0},{-2.0,0.0}}");
    // a single point of joined data is a line from the point to itself
    check("Cases(ListLinePlot({{3, -1}}), _Line, Infinity)", //
        "{Line({{3,-1},{3,-1}})}");
    // a point next to a gap isn't drawn, also when it is the only one
    check("Cases(ListLinePlot({5, None}), _Line, Infinity)", //
        "{}");
    check("Cases(ListLinePlot({None, 5}), _Line, Infinity)", //
        "{}");
    check("Cases(ListLinePlot({5}), _Line, Infinity)", //
        "{Line({{1.0,5},{1.0,5}})}");
    check("PlotRange(ListLinePlot({{3, -1}}))", //
        "{{0.0,6.0},{-2.0,0.0}}");
    // a point alone between gaps isn't drawn
    check("Cases(ListLinePlot({1, None, 3, 4}), _Line, Infinity)", //
        "{Line({{3.0,3},{4.0,4}})}");
    check("PlotRange(ListLinePlot({}))", //
        "{{-1.0,1.0},{-1.0,1.0}}");
    check("PlotRange(ListLinePlot({}, PlotRange -> All))", //
        "{{0.0,1.0},{0.0,1.0}}");
    // a logarithmic axis without data spans 0.1..10
    check("PlotRange(ListPlot({}, ScalingFunctions -> \"Log\"))", //
        "{{-1.0,1.0},{0.1,10.0}}");
    check("PlotRange(ListPlot({}, ScalingFunctions -> {\"Log\", \"Log\"}))", //
        "{{0.1,10.0},{0.1,10.0}}");
  }

  @Test
  public void testTinyAndHugeRanges() {
    // distinct values far below 1 keep their range
    check("PlotRange(Graphics(Point({{0, 1.*^-20}, {1, 3.*^-20}})))", //
        "{{0.0,1.0},{1.*10^-20,3.*10^-20}}");
    check("PlotRange(ListPlot({1.*^-20, 3.*^-20}))", //
        "{{0.0,2.0},{0.0,3.*10^-20}}");
    // a single value near the end of the doubles opens to the largest double
    check("PlotRange(Graphics(Point({1, 1.5*^308})))", //
        "{{0.0,2.0},{0.0,1.79769*10^308}}");
    check("PlotRange(Graphics(Point({1, -1.5*^308})))", //
        "{{0.0,2.0},{-1.79769*10^308,0.0}}");
    // values alone between gaps draw nothing and leave no style behind
    check("ListLinePlot({5, None, 7})[[1]]", //
        "{}");
  }

  @Test
  public void testAutomaticRangeCutsFarEnds() {
    // a side running far past the body is cut 1.4 body spans past it, a nearer one is kept
    check("PlotRange(Plot(Log(x), {x, 0.1, 100}))[[2, 1]] > 0.6", //
        "True");
    check("PlotRange(Plot(Log(x), {x, 0.5, 100}))[[2, 1]]", //
        "-0.693143");
    check("PlotRange(Plot(Exp(5*x), {x, 0, 1}))[[2, 2]]", //
        "148.4131");
    check("8000 < PlotRange(Plot(Exp(10*x), {x, 0, 1}))[[2, 2]] < 10000", //
        "True");
    check("0.5 < PlotRange(Plot(1/(1 + 100*x^2), {x, -1, 1}))[[2, 2]] < 0.65", //
        "True");
    // a body of tiny values is still cut
    check("0 < PlotRange(Plot(Exp(-1000*x^2), {x, -1, 1}))[[2, 2]] < 10^-10", //
        "True");
    // the steep start of a curve is no jump
    check("Length(Cases(Plot(Log(x), {x, 0.1, 100}), _Line, Infinity))", //
        "1");
  }

  @Test
  public void testLogPlotsWithoutData() {
    check("PlotRange(ListLogPlot({}))", //
        "{{-1.0,1.0},{0.1,10.0}}");
    check("PlotRange(ListLogLogPlot({}))", //
        "{{0.1,10.0},{0.1,10.0}}");
    check("PlotRange(DateListPlot({}))", //
        "{{-1.0,1.0},{-1.0,1.0}}");
  }

  @Test
  public void testLogPlotRange() {
    // sampled on the logarithmic scale, reaching to 1 as a linear axis reaches to 0
    check("PlotRange(LogPlot(x, {x, 1, 100}))", //
        "{{1.0,100.0},{1.0,100.0}}");
    check("PlotRange(LogLogPlot(x^2, {x, 1, 100}))", //
        "{{1.0,100.0},{1.0,9999.998}}");
    // the near end within 0.1228 of the span from log 0 reaches to 1, a farther one stays
    check("PlotRange(LogPlot(Exp(x), {x, 1, 10}))", //
        "{{1.0,10.0},{1.0,22026.46}}");
    check("PlotRange(LogPlot(Exp(x), {x, 2, 10}))", //
        "{{2.0,10.0},{7.38906,22026.46}}");
    check("PlotRange(LogPlot(10 + x, {x, 0, 1}))", //
        "{{0.0,1.0},{10.0,11.0}}");
    // an infinite end of an explicit range is left as it is
    check("PlotRange(Graphics(Point({1, 2}), PlotRange -> {{0, 1}, {1, Infinity}}))", //
        "{{0.0,1.0},{1.0,Infinity}}");
  }

  @Test
  public void testListPlotLogScalingFunctions() {
    // a logarithmic axis keeps the range of the drawn values, it never reaches 0
    check("PlotRange(ListPlot({2, 20, 200}, ScalingFunctions -> \"Log\"))", //
        "{{0.0,3.0},{2.0,200.0}}");
    check("PlotRange(ListPlot({{2, 1}, {20, 3}}, ScalingFunctions -> {\"Log\", None}))", //
        "{{2.0,20.0},{0.0,3.0}}");
    check("PlotRange(ListPlot({2, 20, 200}, ScalingFunctions -> \"Log\", "
        + "PlotRange -> {Automatic, {All, 1000}}))", //
        "{{0.0,3.0},{2.0,1000.0}}");
  }

  @Test
  public void testOptionsInAList() {
    check("PlotRange(Graphics(Point({3, 4}), {PlotRange -> {{1, 5}, {2, 6}}}))", //
        "{{1.0,5.0},{2.0,6.0}}");
    check("PlotRange(Graphics(Point({3, 4}), {{PlotRange -> {{1, 5}, {2, 6}}}, Axes -> True}))", //
        "{{1.0,5.0},{2.0,6.0}}");
    check("AbsoluteOptions(Graphics(Disk(), {PlotRange -> {{-3, 3}, {-2, 2}}}), PlotRange)", //
        "{PlotRange->{{-3.0,3.0},{-2.0,2.0}}}");
  }

  @Test
  public void testPlotRangeReachesAxesOrigin() {
    check("PlotRange(Plot(x^2, {x, 1, 3}, AxesOrigin -> {-1, 0}))", //
        "{{-1.0,3.0},{0.0,9.0}}");
    check("PlotRange(Plot(x^2, {x, 1, 3}, AxesOrigin -> {2, 12}))", //
        "{{1.0,3.0},{1.0,12.0}}");
    check("PlotRange(ListPlot({1, 2, 3}, AxesOrigin -> {-3, 0}))", //
        "{{-3.0,3.0},{0.0,3.0}}");
    // an explicit range stays
    check("PlotRange(Plot(x^2, {x, 1, 3}, AxesOrigin -> {-1, 0}, PlotRange -> {{1, 3}, All}))", //
        "{{1.0,3.0},{1.0,9.0}}");
  }

  @Test
  public void testPlotRangeFullKeepsEveryValue() {
    // Full keeps the sampled values an automatic range cuts off as outliers, the steep start too
    check("Last(PlotRange /. AbsoluteOptions(Plot(2 - 2*Exp(-150*t) + 0.03*Cos(9*t), {t, 0, 20}, "
        + "PlotRange -> Full), PlotRange))[[1]] < 0.05", //
        "True");
    check("Last(PlotRange /. AbsoluteOptions(Plot(2 - 2*Exp(-150*t) + 0.03*Cos(9*t), {t, 0, 20}, "
        + "PlotRange -> {Automatic, Full}), PlotRange))[[1]] < 0.05", //
        "True");
    // the curve is still broken at a pole
    check("{Length(Cases(Plot(Tan(x), {x, 0, 3}, PlotRange -> All), _Line, Infinity)), "
        + "Length(Cases(Plot(1/(x - 1), {x, 0, 3}, PlotRange -> Full), _Line, Infinity))}", //
        "{2,2}");
    // a ListPlot with Full reaches an AxesOrigin outside its points
    check("PlotRange /. AbsoluteOptions(ListPlot({{2, 3}, {4, 5}}, PlotRange -> Full, "
        + "AxesOrigin -> {-1, -2}), PlotRange)", //
        "{{-1.0,4.0},{-2.0,5.0}}");
    check("Last(PlotRange /. AbsoluteOptions(Plot(2 - 2*Exp(-150*t) + 0.03*Cos(9*t), {t, 0, 20}), "
        + "PlotRange))[[1]] > 1.8", //
        "True");
  }

  @Test
  public void testFillingLinesKeepTheRange() {
    // the foot of a filling line is no value of the data, most of which lies close to 0 here
    String bell = "Table(Exp(-(k - 20)^2/40.0), {k, 0, 60})";
    check("Last(PlotRange(ListPlot(" + bell + ")))", //
        "{0.0,1.0}");
    check("Map(Last(PlotRange(ListPlot(" + bell + ", Filling -> #)))&, {Axis, Bottom, Top, 0.5})", //
        "{{0.0,1.0},{0.0,1.0},{0.0,1.0},{0.0,1.0}}");
    check("Last(PlotRange(ListPlot({" + bell + ", RotateRight(" + bell
        + ", 20)}, Filling -> Axis)))", //
        "{0.0,1.0}");
    // a far value is still cut, at the same height with and without a filling
    String outlier = "Append(Table(Mod(7*k, 5) + 1, {k, 0, 40}), 500)";
    check("PlotRange(ListPlot(" + outlier + "))[[2, 2]]", //
        "10.6");
    check("PlotRange(ListPlot(" + outlier + ", Filling -> Axis))[[2, 2]]", //
        "10.6");
  }

  @Test
  public void testCurvesOfOneFunctionShareItsStyle() {
    check("Cases(Plot({Table(j*x, {j, 2}), {x + 3, x + 4}, x - 2}, {x, 0, 1}), _RGBColor, Infinity)", //
        "{RGBColor(0.24,0.6,0.8),RGBColor(0.24,0.6,0.8),RGBColor(0.95,0.627,0.1425),RGBColor(0.455,0.7,0.21),RGBColor(0.922526,0.385626,0.209179)}");
    // a function written in the call whose value is a list is one group, also alone
    check("Cases(Plot(Table(j*x, {j, 3}), {x, 0, 1}), _RGBColor, Infinity)", //
        "{RGBColor(0.24,0.6,0.8),RGBColor(0.24,0.6,0.8),RGBColor(0.24,0.6,0.8)}");
    check("Cases(Plot(Evaluate(Table(j*x, {j, 3})), {x, 0, 1}), _RGBColor, Infinity)", //
        "{RGBColor(0.24,0.6,0.8),RGBColor(0.95,0.627,0.1425),RGBColor(0.455,0.7,0.21)}");
    check("Cases(Plot({Table(j*x, {j, 2}), x - 2}, {x, 0, 1}, PlotStyle -> {Green, Gray}), "
        + "_RGBColor|_GrayLevel, Infinity)", //
        "{RGBColor(0,1,0),RGBColor(0,1,0),GrayLevel(0.5)}");
    // the legend names the groups: a call whose value is a list has no entry of its own, and the
    // labels beyond the number of groups are dropped
    check("Cases(Plot(Table(j*x, {j, 3}), {x, 0, 1}, PlotLegends -> Automatic), _LineLegend, "
        + "Infinity)", //
        "{}");
    check("Cases(Plot({Table(j*x, {j, 2}), x - 2}, {x, 0, 1}, PlotLegends -> {\"u\", \"v\", \"z\"}), "
        + "LineLegend(c_, l_) :> {c, l}, Infinity)", //
        "{{{RGBColor(0.24,0.6,0.8),RGBColor(0.95,0.627,0.1425)},{u,v}}}");
    // a symbol stands for its value, a curve per entry, also inside a list
    check("ws = {x + 1, x - 1}; Length(Union(Cases(Plot({ws, x}, {x, 0, 1}), _RGBColor, Infinity)))", //
        "3");
    check("ws = {x + 1, x - 1}; Union(Cases(Plot(ws, {x, 0, 1}), _RGBColor, Infinity))", //
        "{RGBColor(0.24,0.6,0.8),RGBColor(0.95,0.627,0.1425)}");
    // Evaluate inside a display wrapper also gives a curve per entry
    check("Cases(Plot(Style(Evaluate(Table(j*x, {j, 2})), Thick), {x, 0, 1}, "
        + "PlotLegends -> Automatic), LineLegend(c_, l_) :> {c, l}, Infinity)", //
        "{{{RGBColor(0.24,0.6,0.8),RGBColor(0.95,0.627,0.1425)},{x,2*x}}}");
  }

}
