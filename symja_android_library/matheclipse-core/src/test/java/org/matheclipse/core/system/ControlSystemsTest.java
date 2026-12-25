package org.matheclipse.core.system;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for the linear control system functions: <code>TransferFunctionModel</code>, its poles,
 * zeros and responses, the conversions between continuous and sampled models and the
 * frequency-response plots.
 */
public class ControlSystemsTest extends ExprEvaluatorTestCase {

  /** The JUnit setup method */
  @Override
  @BeforeEach
  public void setUp() {
    super.setUp();
  }

  @Test
  public void testTransferFunctionModelNormalForm() {
    check("TransferFunctionModel((s+3)/(s^2+5*s+7), s)", //
        "TransferFunctionModel({{{3+s}},7+5*s+s^2},s)");
    // different denominators give a matrix of them
    check("TransferFunctionModel({{1/(s+4), (s+1)/s}}, s)", //
        "TransferFunctionModel({{{1,1+s}},{{4+s,s}}},s)");
    // a shared denominator is written once
    check("TransferFunctionModel({{2/(s+5)},{s/(s+5)}}, s)", //
        "TransferFunctionModel({{{2},{s}},5+s},s)");
    check("TransferFunctionModel(1/(s+1)-1/(s+3), s)", //
        "TransferFunctionModel({{{2}},(1+s)*(3+s)},s)");
    // nothing is cancelled
    check("TransferFunctionModel((s^2-4)/(s^2+5*s+6), s)", //
        "TransferFunctionModel({{{-4+s^2}},6+5*s+s^2},s)");
    check("TransferFunctionModel(a/(s+b), s)", //
        "TransferFunctionModel({{{a}},b+s},s)");
    check("TransferFunctionModel({{3}}, s, SamplingPeriod->0.2)", //
        "TransferFunctionModel({{{3}},1},s,SamplingPeriod->0.2)");
    // the normal form stays as it is
    check("TransferFunctionModel({{{3}},1}, s, SamplingPeriod->0.2)", //
        "TransferFunctionModel({{{3}},1},s,SamplingPeriod->0.2)");
    check("TransferFunctionModel({{{1,s}},{{2+s,4+s}}}, s)", //
        "TransferFunctionModel({{{1,s}},{{2+s,4+s}}},s)");
  }

  @Test
  public void testTransferFunctionModelDelay() {
    // a delay stays a factor of the numerator
    check("TransferFunctionModel(E^(-2*s)*(s+1)/(s+4), s)", //
        "TransferFunctionModel({{{(1+s)/E^(2*s)}},4+s},s)");
    // an inexact delay is written exactly
    check("TransferFunctionModel(4/(E^(0.5*s)*(2.0+s)), s)", //
        "TransferFunctionModel({{{4.0/E^(s/2)}},2.0+s},s)");
    check("SystemsModelDelay(1/2)", //
        "SystemsModelDelay(1/2)");
  }

  @Test
  public void testTransferFunctionPolesZeros() {
    check("TransferFunctionPoles(TransferFunctionModel((s+2)/(s^2+2*s+5), s))", //
        "{{{-1-I*2,-1+I*2}}}");
    check("TransferFunctionZeros(TransferFunctionModel((s+2)/(s^2+2*s+5), s))", //
        "{{{-2}}}");
    // repeated by multiplicity
    check("TransferFunctionPoles(TransferFunctionModel(1/((s+2)^2*(s+5)), s))", //
        "{{{-2,-2,-5}}}");
    check("TransferFunctionZeros(TransferFunctionModel({{(s-3)/(s+1), 2/(s+1)}}, s))", //
        "{{{3},{}}}");
    check("TransferFunctionPoles(TransferFunctionModel(E^(-s)/(s+7), s))", //
        "{{{-7}}}");
    check("TransferFunctionPoles(TransferFunctionModel(1/(s^2+0.5*s+2.0), s))", //
        "{{{-0.25+I*(-1.39194),-0.25+I*1.39194}}}");
  }

  @Test
  public void testOutputResponseSymbolic() {
    check("OutputResponse(TransferFunctionModel(2/(s+2), s), 1, tt)", //
        "{2*(1/2-1/(2*E^(2*tt)))}");
    // an input switched on at 0
    check("OutputResponse(TransferFunctionModel(2/(s+2), s), UnitStep(tt), tt)", //
        "{2*(1/2-1/(2*E^(2*tt)))*UnitStep(tt)}");
    check("OutputResponse(TransferFunctionModel(2/(s+2), s), DiracDelta(tt), tt)", //
        "{(2*HeavisideTheta(tt))/E^(2*tt)}");
    // one input per column
    check("OutputResponse(TransferFunctionModel({{1/(s+1), 1/(s+2)}}, s), {1, Sin(tt)}, tt)", //
        "{1+1/(5*E^(2*tt))-1/E^tt+1/5*(-Cos(tt)+2*Sin(tt))}");
    // a delay can't be simulated exactly
    check("OutputResponse(TransferFunctionModel(E^(-3*s)/(s+2), s), Sin(tt), tt)", //
        "OutputResponse(TransferFunctionModel({{{E^(-3*s)}},2+s},s),Sin(tt),tt)");
  }

  @Test
  public void testOutputResponseTimeSpan() {
    // without a delay the closed form
    check("rr=OutputResponse(TransferFunctionModel(1/(s+2), s), Sin(tt), {tt,0,4}); "
        + "{Head(rr[[1,0]]), Round(rr[[1]] /. tt->1.0, 10.0^-6)}", //
        "{Symbol,0.255595}");
    // a delay is simulated
    check("rr=OutputResponse(TransferFunctionModel(E^(-s)/(s+2), s), 1, {tt,0,5}); "
        + "{Head(rr[[1,0]]), Round(Table(rr[[1]] /. tt->x, {x, {0.5, 1.0, 3.0}}), 10.0^-6)}", //
        "{InterpolatingFunction,{0.0,0.0,0.490842}}");
    check("rr=OutputResponse(TransferFunctionModel(E^(-1/2*s)*4/(s^2+2*s+4), s), Sin(tt), {tt,0,8}); "
        + "Chop(Table((rr[[1]] /. tt->x) - (InverseLaplaceTransform(E^(-s/2)*4/(s^2+2*s+4)/(s^2+1), s, tt) /. tt->x), "
        + "{x, {0.3, 1.7, 4.2, 7.9}}), 10^-7)", //
        "{0,0,0,0}");
    // an input switched on later, and a model with two outputs
    check("rr=OutputResponse(TransferFunctionModel({{E^(-s)/(s+1)},{(s+2)/(s+3)}}, s), UnitStep(tt-1), {tt,0,5}); "
        + "{Length(rr), Round(rr[[1]] /. tt->3.0, 10.0^-6), Round(rr[[2]] /. tt->3.0, 10.0^-6)}", //
        "{2,0.632121,0.667493}");
  }

  @Test
  public void testToDiscreteTimeModel() {
    // the bilinear transform is the default
    check("ToDiscreteTimeModel(TransferFunctionModel(1/(s+3), s), 0.2)", //
        "TransferFunctionModel({{{0.2+0.2*z}},-1.4+2.6*z},z,SamplingPeriod->0.2)");
    check("ToDiscreteTimeModel(TransferFunctionModel(1/(s+3), s), 0.2, Method->\"ForwardRectangularRule\")", //
        "TransferFunctionModel({{{1}},-2.0+5.0*z},z,SamplingPeriod->0.2)");
    check("ToDiscreteTimeModel(TransferFunctionModel(1/(s+3), s), 0.2, w, Method->\"BackwardRectangularRule\")", //
        "TransferFunctionModel({{{0.2*w}},-1.0+1.6*w},w,SamplingPeriod->0.2)");
    check("ToDiscreteTimeModel(TransferFunctionModel(1/(s+3), s), 0.2, Method->\"Unknown\")", //
        "ToDiscreteTimeModel(TransferFunctionModel({{{1}},3+s},s),0.2,Method->Unknown)");
  }

  @Test
  public void testToContinuousTimeModel() {
    // the bilinear transform is undone
    check("ToContinuousTimeModel(ToDiscreteTimeModel(TransferFunctionModel(1/(s+3), s), 1/5), s)", //
        "TransferFunctionModel({{{4/5}},12/5+4/5*s},s,SamplingPeriod->None)");
    check("ToContinuousTimeModel(TransferFunctionModel(1/(z-1/2), z, SamplingPeriod->1/4), s, "
        + "Method->\"ForwardRectangularRule\")", //
        "TransferFunctionModel({{{1}},1/2+s/4},s,SamplingPeriod->None)");
    check("m=ToContinuousTimeModel(TransferFunctionModel(0.5/(z-0.8), z, SamplingPeriod->0.1), s); "
        + "{Round(CoefficientList(m[[1,1,1,1]], s), 10.0^-10), Round(CoefficientList(m[[1,2]], s), 10.0^-10), m[[3]]}", //
        "{{1.0,-0.05},{0.4,0.18},SamplingPeriod->None}");
  }

  @Test
  public void testFrequencyResponsePlots() {
    check("b=BodePlot(TransferFunctionModel((s+10)/(s^2+s+100), s)); {Head(b), Dimensions(b[[1]]), Head(b[[1,1,1]])}", //
        "{Grid,{2,1},Graphics}");
    check("{Head(NyquistPlot(2/(s^2+3*s+2), s)), Head(NicholsPlot(TransferFunctionModel(E^(-s/2)*5/(s+2), s))), "
        + "Head(BodePlot({TransferFunctionModel(1/(s+3), s), TransferFunctionModel(4/(s^2+s+4), s)}, {0.01, 10})), "
        + "Head(BodePlot(TransferFunctionModel(0.5/(z-0.8), z, SamplingPeriod->0.1)))}", //
        "{Graphics,Graphics,Grid,Grid}");
    check("StringQ(ExportString(BodePlot(TransferFunctionModel((s+10)/(s^2+s+100), s)), \"SVG\"))", //
        "True");
    check("StringQ(ExportString(NyquistPlot(2/(s^2+3*s+2), s), \"SVG\"))", //
        "True");
    check("StringQ(ExportString(NicholsPlot(TransferFunctionModel(E^(-s/2)*5/(s+2), s)), \"SVG\"))", //
        "True");
    check("BodePlot(x, y)", //
        "BodePlot(x,y)");
  }

  @Test
  public void testSystemsModelSeriesConnect() {
    check("SystemsModelSeriesConnect(TransferFunctionModel((s+1)/(s^2+2*s+3), s), TransferFunctionModel(2/(s+4), s))", //
        "TransferFunctionModel({{{2*(1+s)}},(4+s)*(3+2*s+s^2)},s)");
    // a state-space model among them gives a state-space model
    check("SystemsModelSeriesConnect(StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{1,0}},{{0}}}), TransferFunctionModel(1/(s+1), s))", //
        "StateSpaceModel({{{0,1,0},{-2,-3,0},{1,0,-1}},{{0},{1},{0}},{{0,0,1}},{{0}}})");
    check("TransferFunctionModel(SystemsModelSeriesConnect(StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{1,0}},{{0}}}), TransferFunctionModel(1/(s+1), s)), s)", //
        "TransferFunctionModel({{{1}},2+5*s+4*s^2+s^3},s)");
    // the outputs of the first model are the inputs of the second one: tm2.tm1
    check("SystemsModelSeriesConnect(TransferFunctionModel({{1/(s+1)},{2/s}}, s), TransferFunctionModel({{1, 1/(s+3)}}, s))", //
        "TransferFunctionModel({{{2+5*s+s^2}},s*(1+s)*(3+s)},s)");
    // the dimensions don't fit
    check("SystemsModelSeriesConnect(TransferFunctionModel({{1/(s+1)},{2/s}}, s), TransferFunctionModel(1/(s+3), s))", //
        "SystemsModelSeriesConnect(TransferFunctionModel({{{1},{2}},{{1+s},{s}}},s),TransferFunctionModel({{{\n1}},3+s},s))");
    // a continuous-time and a discrete-time model
    check("SystemsModelSeriesConnect(TransferFunctionModel(1/(z-1/2), z, SamplingPeriod->1), TransferFunctionModel(1/s, s))", //
        "SystemsModelSeriesConnect(TransferFunctionModel({{{1}},-1/2+z},z,SamplingPeriod->\n1),TransferFunctionModel({{{1}},s},s))");
  }

  @Test
  public void testSystemsModelParallelConnect() {
    check("SystemsModelParallelConnect(TransferFunctionModel((s+1)/(s^2+2*s+3), s), TransferFunctionModel(2/(s+4), s))", //
        "TransferFunctionModel({{{10+9*s+3*s^2}},(4+s)*(3+2*s+s^2)},s)");
    check("SystemsModelParallelConnect(StateSpaceModel({{{-1}},{{1}},{{2}},{{0}}}), StateSpaceModel({{{-3}},{{1}},{{1}},{{1}}}))", //
        "StateSpaceModel({{{-1,0},{0,-3}},{{1},{1}},{{2,1}},{{1}}})");
  }

  @Test
  public void testSystemsModelFeedbackConnect() {
    // negative feedback g/(1+g*h)
    check("SystemsModelFeedbackConnect(TransferFunctionModel((s+1)/(s^2+2*s+3), s), TransferFunctionModel(2/(s+4), s))", //
        "TransferFunctionModel({{{4+5*s+s^2}},14+13*s+6*s^2+s^3},s)");
    // unity feedback
    check("SystemsModelFeedbackConnect(TransferFunctionModel((s+1)/(s^2+2*s+3), s))", //
        "TransferFunctionModel({{{1+s}},4+3*s+s^2},s)");
    check("SystemsModelFeedbackConnect(StateSpaceModel({{{-1}},{{1}},{{2}},{{0}}}), StateSpaceModel({{{-3}},{{1}},{{1}},{{1}}}))", //
        "StateSpaceModel({{{-3,-1},{2,-3}},{{1},{0}},{{2,0}},{{0}}})");
    // a direct term in the loop
    check("ssm = SystemsModelFeedbackConnect(StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{1,0}},{{1}}}))", //
        "StateSpaceModel({{{0,1},{-5/2,-3}},{{0},{1/2}},{{1/2,0}},{{1/2}}})");
    check("TransferFunctionModel(ssm, s)", //
        "TransferFunctionModel({{{3/2+3/2*s+s^2/2}},5/2+3*s+s^2},s)");
  }

  @Test
  public void testSystemsModelSimplify() {
    check("SystemsModelSimplify(TransferFunctionModel((s+1)/((s+1)*(s+2)), s))", //
        "TransferFunctionModel({{{1}},2+s},s)");
    // the second state is not controllable
    check("SystemsModelSimplify(StateSpaceModel({{{-1,0},{0,-2}},{{1},{0}},{{1,1}},{{0}}}))", //
        "StateSpaceModel({{{-1}},{{1}},{{1}},{{0}}})");
    check("SystemsModelSimplify(x)", //
        "SystemsModelSimplify(x)");
  }

  @Test
  public void testHoldMethods() {
    check("ToDiscreteTimeModel(TransferFunctionModel(4/s, s), 1/2, Method->\"ZeroOrderHold\")", //
        "TransferFunctionModel({{{2}},-1+z},z,SamplingPeriod->1/2)");
    // the trapezoidal rule
    check("ToDiscreteTimeModel(TransferFunctionModel(4/s, s), 1/2, w, Method->\"FirstOrderHold\")", //
        "TransferFunctionModel({{{1+w}},-1+w},w,SamplingPeriod->1/2)");
    check("ToDiscreteTimeModel(TransferFunctionModel(1/(s+3), s), 1/3, Method->\"ZeroOrderHold\")", //
        "TransferFunctionModel({{{1/3-1/(3*E)}},-1/E+z},z,SamplingPeriod->1/3)");
    check("ToDiscreteTimeModel(StateSpaceModel({{{0, 1}, {0, 0}}, {{0}, {1}}, {{1, 0}}, {{0}}}), T, "
        + "Method->\"ZeroOrderHold\")", //
        "StateSpaceModel({{{1,T},{0,1}},{{T^2/2},{T}},{{1,0}},{{0}}},SamplingPeriod->T)");
    check("ToDiscreteTimeModel(TransferFunctionModel(1/(s+3), s), 1, Method->\"Impulse\")", //
        "ToDiscreteTimeModel(TransferFunctionModel({{{1}},3+s},s),1,Method->Impulse)");
  }

  @Test
  public void testContinuousStateSpaceModel() {
    // back to the model for every method
    check("m=StateSpaceModel({{{0, 1}, {-2, -3}}, {{0}, {1}}, {{1, 4}}, {{1/3}}}); "
        + "Table(First(ToContinuousTimeModel(ToDiscreteTimeModel(m, 1/4, Method->k), Method->k))==First(m), "
        + "{k, {\"BilinearTransform\", \"ForwardRectangularRule\", \"BackwardRectangularRule\"}})", //
        "{True,True,True}");
    // a singular matrix has no continuous model
    check("Head(ToContinuousTimeModel(StateSpaceModel({{{-1}}, {{1}}, {{1}}, {{0}}}, SamplingPeriod->1)))", //
        "ToContinuousTimeModel");
  }

  @Test
  public void testZeroPoleGainModel() {
    check("TransferFunctionModel({{{{1}, {}}}, {{{2, 3}, {4}}}, {{5, k}}}, s)", //
        "TransferFunctionModel({{{5*(-1+s),k}},{{(-3+s)*(-2+s),-4+s}}},s)");
    // one list of poles for all elements
    check("TransferFunctionModel({{{{}}}, {-2}, {{7}}}, s)", //
        "TransferFunctionModel({{{7}},2+s},s)");
    // the shapes don't fit
    check("Head(TransferFunctionModel({{{{1, 2}}}, 3, 4}, s))", //
        "TransferFunctionModel");
  }

  @Test
  public void testZeroPoleMapping() {
    check("ToDiscreteTimeModel(TransferFunctionModel(6/(s+Log(4)), s), 1/2, z, Method->\"ZeroPoleMapping\")", //
        "TransferFunctionModel({{{3/Log(4)}},-1/2+z},z,SamplingPeriod->1/2)");
    // the same value at the frequency 0, for complex poles too
    check("c=TransferFunctionModel((s+7)/(s^2+2.0*s+5), s); "
        + "d=ToDiscreteTimeModel(c, 0.1, z, Method->\"ZeroPoleMapping\"); Chop(c[0]-d[1])", //
        "{{0}}");
    // the same magnitude at the frequency 1 for a pole at 0
    check("c=TransferFunctionModel(-3/(s*(s+2.0)), s); "
        + "d=ToDiscreteTimeModel(c, 0.1, z, Method->\"ZeroPoleMapping\"); "
        + "{Chop(Abs(c[I])-Abs(d[Exp(0.1*I)])), d[2][[1,1]]<0}", //
        "{{{0}},True}");
  }

  @Test
  public void testInexactSampledModelDegree() {
    // no common factor of the inexact numerator and denominator is left
    check("m=ToDiscreteTimeModel(TransferFunctionModel(1/((s+1)*(s+3)), s), 0.25, z, Method->\"ZeroOrderHold\"); "
        + "{Exponent(m[[1,1,1,1]], z), Exponent(m[[1,2]], z)}", //
        "{1,2}");
  }

  @Test
  public void testDiscreteStateSpaceModel() {
    // the bilinear transform and the rectangular rules
    check("ToDiscreteTimeModel(StateSpaceModel({{{-2}}, {{1}}, {{3}}, {{0}}}), 1/2)", //
        "StateSpaceModel({\n{{1/3}},\n{{2/3}},{{1}},{{1/2}}},SamplingPeriod->1/2)");
    check("ToDiscreteTimeModel(StateSpaceModel({{{-2}}, {{1}}, {{3}}, {{0}}}), 1/2, Method->\"ForwardRectangularRule\")", //
        "StateSpaceModel({{{0}},{{1/2}},{{3}},{{0}}},SamplingPeriod->1/2)");
    check("ToDiscreteTimeModel(StateSpaceModel({{{-2}}, {{1}}, {{3}}, {{0}}}), 1/2, Method->\"BackwardRectangularRule\")", //
        "StateSpaceModel({\n{{1/2}},{{1/4}},\n{{3/2}},{{3/4}}},SamplingPeriod->1/2)");
    // the same transfer function as from the transfer function of the model
    check("m=StateSpaceModel({{{0, 1}, {-2, -3}}, {{0}, {1}}, {{1, 4}}, {{0}}}); "
        + "f(mod_, w_):=(mod[[1,1,1,1]]/mod[[1,2]]/.z->w); "
        + "Table(Chop(N(f(TransferFunctionModel(ToDiscreteTimeModel(m, 1/2, Method->k), z), 5)"
        + " - f(ToDiscreteTimeModel(TransferFunctionModel(m, s), 1/2, z, Method->k), 5))), "
        + "{k, {\"BilinearTransform\", \"ForwardRectangularRule\", \"BackwardRectangularRule\"}})", //
        "{0,0,0}");
  }

  @Test
  public void testOutputResponseOfSamples() {
    check("OutputResponse(TransferFunctionModel(1/(z-1/3), z, SamplingPeriod->1), {9, 0, 0, 0})", //
        "{{0,9,3,1}}");
    // the sum over the inputs
    check("OutputResponse(TransferFunctionModel({{1/(z-1/3), z/(z-1)}}, z, SamplingPeriod->1), "
        + "{{9, 0, 0, 0}, {1, 1, 1, 1}})", //
        "{{1,11,6,5}}");
    check("OutputResponse(StateSpaceModel({{{1/3}}, {{1}}, {{2}}, {{0}}}, SamplingPeriod->1), {9, 0, 0})", //
        "{{0,18,6}}");
    check("OutputResponse(TransferFunctionModel(1/(s+1), s), {1, 2})", //
        "OutputResponse(TransferFunctionModel({{{1}},1+s},s),{1,2})");
  }

  @Test
  public void testRecurrenceFilterLevelsAndHistory() {
    // along the rows and the columns
    check("RecurrenceFilter({{1, -1/2}, {1}}, {{8, 4}, {0, 2}})", //
        "{{8,8},{4,6}}");
    // the outputs before the data
    check("RecurrenceFilter({{2, -1}, {2, 4}}, {3, 1}, {6, 5})", //
        "{6,10}");
    check("Table(RecurrenceFilter({{1}, {1, 10, 100}}, {1, 2, 3}, Padding->p), "
        + "{p, {0, \"Fixed\", \"Periodic\", \"Reflected\", \"Reversed\", 5, None}})", //
        "{{1,12,123},{111,112,123},{231,312,123},{321,212,123},{211,112,123},{551,512,123},{\n123}}");
    check("RecurrenceFilter({{1, 0}, {1}}, {1, 2.0})", //
        "{1.0,2.0}");
    check("RecurrenceFilter({{1, -a}, {1}}, {1, 0, 0})", //
        "{1,a,a^2}");
    check("{RecurrenceFilter({{1}, {1}}, {}), RecurrenceFilter({{0, 1}, {1}}, {1, 2}), "
        + "RecurrenceFilter({{1}, {1}}, {{1, 2}, {3}})}", //
        "{{},RecurrenceFilter({{0,1},{1}},{1,2}),RecurrenceFilter({{1},{1}},{{1,2},{3}})}");
  }

  @Test
  public void testButterworthOrderFromBandEdges() {
    // the denominator has one factor per pole and the passband edge is met
    check("m=ButterworthFilterModel({\"Lowpass\", {1.0, 3}, {3, 20}}); "
        + "{Length(TransferFunctionPoles(m)[[1,1]]), Round(-20*Log10(Abs(m[I*1.0][[1,1]])), 10.0^-6), -20*Log10(Abs(m[I*3.0][[1,1]]))>=20}", //
        "{3,3.0,True}");
    check("m=ButterworthFilterModel({\"Highpass\", {1.0, 3}, {20, 3}}); "
        + "{Length(TransferFunctionPoles(m)[[1,1]]), Round(-20*Log10(Abs(m[I*3.0][[1,1]])), 10.0^-6), -20*Log10(Abs(m[I*1.0][[1,1]]))>=20}", //
        "{3,3.0,True}");
    check("m=ButterworthFilterModel({\"Bandpass\", {1.0, 3, 4, 12}, {40, 3}}); "
        + "{Length(TransferFunctionPoles(m)[[1,1]]), Round(-20*Log10(Abs(m[I*3.0][[1,1]])), 10.0^-6), -20*Log10(Abs(m[I*12.0][[1,1]]))>=40}", //
        "{4,3.0,True}");
    check("m=ButterworthFilterModel({\"Bandstop\", {1.0, 3, 4, 12}, {3, 40}}); "
        + "{Length(TransferFunctionPoles(m)[[1,1]]), Round(-20*Log10(Abs(m[I*4.0][[1,1]])), 10.0^-6), -20*Log10(Abs(m[I*1.0][[1,1]]))<=3}", //
        "{4,40.0,True}");
    // exact edges and attenuations give an exact model
    check("ButterworthFilterModel({\"Lowpass\", {2, 9}, {10, 11}}, s)", //
        "TransferFunctionModel({{{2}},{{3*(2/3+s)}}},s)");
    // one machine number makes all of them machine numbers
    check("FreeQ(ButterworthFilterModel({\"Highpass\", {1.0, 3}, {20, 3}}, s), Power(10, _))", //
        "True");
    // the stopband edge must be behind the passband edge
    check("ButterworthFilterModel({\"Lowpass\", {3, 1}, {3, 20}}, s)", //
        "ButterworthFilterModel({Lowpass,{3,1},{3,20}},s)");
  }

  @Test
  public void testSampledStatesWhichDoNotReachTheOutput() {
    // the second state grows by the factor 9/5 but has the weight 0 in the output
    check("m=StateSpaceModel({{{0.2, 0}, {0, 9/5}}, {{1}, {0}}, {{1, 0}}, {{0}}}, SamplingPeriod->1); "
        + "u=ConstantArray(1.0, 100); "
        + "{OutputResponse(m, u)[[1, 100]], RecurrenceFilter(m, u)[[100]], RecurrenceFilter(m, u, Padding->None)[[98]]}", //
        "{1.25,1.25,1.25}");
    // the same for an exact model with machine numbers as samples
    check("m=StateSpaceModel({{{1/5, 0}, {0, 9/5}}, {{1}, {0}}, {{1, 0}}, {{0}}}, SamplingPeriod->1); "
        + "OutputResponse(m, ConstantArray(1.0, 100))[[1, 100]]", //
        "1.25");
  }

  @Test
  public void testSampledStateSpaceModelAsFilter() {
    // the same outputs as the filter of the transfer function
    check("m=StateSpaceModel({{{1/2, 1}, {0, 1/3}}, {{0}, {1}}, {{1, 2}}, {{3}}}, SamplingPeriod->1); "
        + "t=TransferFunctionModel(m); "
        + "{RecurrenceFilter(m, {6, 1, 0, 2}) == RecurrenceFilter(t, {6, 1, 0, 2}), "
        + "RecurrenceFilter(m, {{6, 1}, {0, 2}}) == RecurrenceFilter(t, {{6, 1}, {0, 2}}), "
        + "RecurrenceFilter(m, {6, 1, 0, 2}, Padding->None) == RecurrenceFilter(t, {6, 1, 0, 2}, Padding->None), "
        + "OutputResponse(m, {6, 1, 0, 2}) == OutputResponse(t, {6, 1, 0, 2})}", //
        "{True,True,True,True}");
    check("OutputResponse(StateSpaceModel({{}, {}, {}, {{3, 1}}}, SamplingPeriod->1), {{1, 2}, {5, 0}})", //
        "{{8,6}}");
  }

  @Test
  public void testHoldMethodsOfEachElement() {
    // every element has only the pole of its own
    check("ToDiscreteTimeModel(TransferFunctionModel({{1/(s+Log(2)), 0}, {0, 1/s}}, s), 1, z, Method->\"ZeroOrderHold\")", //
        "TransferFunctionModel({{{1/Log(4),0},{0,1}},{{-1/2+z,1},{1,-1+z}}},z,SamplingPeriod->\n1)");
    check("m=ToDiscreteTimeModel(TransferFunctionModel({{1/(s+1.0), 0}, {0, 1/(s-1.0)}}, s), 1, z, Method->\"ZeroOrderHold\"); "
        + "Round(OutputResponse(m, {ConstantArray(1.0, 100), ConstantArray(0, 100)})[[All, 100]], 10.0^-6)", //
        "{1.0,0.0}");
  }

  @Test
  public void testZeroPoleMappingOfZeroElement() {
    check("ToDiscreteTimeModel(TransferFunctionModel({{6/(s+Log(4)), 0}}, s), 1/2, z, Method->\"ZeroPoleMapping\")", //
        "TransferFunctionModel({{{3/Log(4),0}},{{-1/2+z,1}}},z,SamplingPeriod->1/2)");
  }

  @Test
  public void testRecurrenceFilterOfLists() {
    // initial outputs and coefficients are no lists
    check("RecurrenceFilter({{1, -1/3}, {1}}, {4, 1}, {{2, 7}})", //
        "RecurrenceFilter({{1,-1/3},{1}},{4,1},{{2,7}})");
    check("RecurrenceFilter({{1, {4, 1}}, {1}}, {2, 7})", //
        "RecurrenceFilter({{1,{4,1}},{1}},{2,7})");
    check("RecurrenceFilter({{1, -1/2}, {1}}, {{1, 2}, {3, 4}}, {4})", //
        "{{5,13/2},{13/2,37/4}}");
  }
}
