package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Tests for <code>LQEstimatorGains</code>, <code>DiscreteLQEstimatorGains</code>,
 * <code>LQOutputRegulatorGains</code>, <code>DiscreteLQRegulatorGains</code> and
 * <code>StateOutputEstimator</code>.
 */
public class LQDesignTest extends ExprEvaluatorTestCase {

  private static final String SAMPLED =
      "{StateSpaceModel({{{0,1},{-0.1,0.4}},{{0,0},{1,1}},{{5,0}}},SamplingPeriod->1),All,{1}}";

  @Test
  public void testLQEstimatorGains() {
    check("LQEstimatorGains(StateSpaceModel({{{-1}},{{1}},{{1}},{{0}}}),{{{3}},{{1}}})", "{{1}}");
    // the noise of both may be correlated: (x.c + b.h)/v with the solution x of the Riccati equation
    check("(a={{0,1},{-1,-0.5}};b={{0},{1}};c={{2,0}};h={{0.3}};v={{0.5}};"
        + "l=LQEstimatorGains(StateSpaceModel({a,b,c}),{{{4}},v,h});"
        + "x=RiccatiSolve({Transpose(a)-Transpose(c).Inverse(v).Transpose(b.h),Transpose(c)},"
        + "{4*b.Transpose(b)-b.h.Inverse(v).Transpose(b.h),v});"
        + "Chop(l-(x.Transpose(c)+b.h).Inverse(v),10^-9))", //
        "{{0},{0}}");
  }

  @Test
  public void testSampledEstimatorGains() {
    // the gains of the prediction are a.l for the gains l of the correction
    check("Chop({{0,1},{-0.1,0.4}}.LQEstimatorGains(" + SAMPLED + ",{{{20}},{{3}}})-"
        + "LQEstimatorGains(" + SAMPLED + ",{{{20}},{{3}}},Method->\"PredictionEstimator\"))", //
        "{{0},{0}}");
    // the process noise of a step and the noise of the next measurement may be correlated; the
    // variance x == (1/4+Sqrt(253)/4)/2 solves x == x/4 + 2 - (x/2+1/4)^2/(x+2)
    check("Round(10^6*LQEstimatorGains(StateSpaceModel({{{1/2}},{{1}},{{1}}},SamplingPeriod->1),"
        + "{{{2.0}},{{1}},{{1/2}}}))", //
        "{{635325}}");
    check("x=(1/4+Sqrt(253)/4)/2;{PossibleZeroQ(x/4+2-(x/2+1/4)^2/(x+2)-x),"
        + "Round(10^6*(x+1/2)/(x+2))}", "{True,635325}");
  }

  @Test
  public void testStateOutputEstimator() {
    check("StateOutputEstimator(StateSpaceModel({{{a}},{{b}},{{c}},{{d}}}),{{l}})", //
        "StateSpaceModel({{{a-c*l}},{{b-d*l,l}},{{1},{c}},{{0,0},{d,0}}})");
    // with the optimal gains it is the Kalman estimator
    check("Union(Flatten(Chop(First(StateOutputEstimator(" + SAMPLED + ",LQEstimatorGains(" + SAMPLED
        + ",{{{20}},{{3}}})))-First(KalmanEstimator(" + SAMPLED + ",{{{20}},{{3}}})))))", //
        "{0}");
    check("StateOutputEstimator(AffineStateSpaceModel({{x2,-Sin(x1)},{{0},{1}},{x1}},{x1,x2},{u}),"
        + "{{3},{4}})", //
        "AffineStateSpaceModel({{-3*x1+x2,-4*x1-Sin(x1)},{{0,3},{1,4}},{x1,x2,x1},{{0,0},{\n"
            + "0,0},{0,0}}},{x1,x2},{u,Subscript(y,1)})");
    check("Head(StateOutputEstimator(StateSpaceModel({{{a}},{{b}},{{c}},{{d}}}),{{l,m}}))", //
        "StateOutputEstimator");
  }

  @Test
  public void testLQOutputRegulatorGains() {
    check("LQOutputRegulatorGains(StateSpaceModel({{{0,1},{0,0}},{{0},{1}},{{1,0}}}),{{{1}},{{1}}})", //
        "{{1,Sqrt(2)}}");
    // the cost of the outputs c.x + d.u as a cost of the states and inputs
    check("Chop(LQOutputRegulatorGains(StateSpaceModel({{{0,1},{-1,-1.0}},{{0},{1}},{{1,0},{0,1}},"
        + "{{1},{0}}}),{{{2,0},{0,1}},{{1}},{{0.1},{0.2}}})-LQRegulatorGains(StateSpaceModel("
        + "{{{0,1},{-1,-1.0}},{{0},{1}}}),{{{2,0},{0,1}},{{3.2}},{{2.1},{0.2}}}))", //
        "{{0,0}}");
    check("LQOutputRegulatorGains(<|\"InputModel\"->StateSpaceModel({{{0,1},{0,0}},{{0},{1}},"
        + "{{0,7},{1,0}}}),\"RegulatedOutputs\"->2|>,{{{1}},{{1}}},"
        + "{\"FeedbackGains\",\"RegulatedOutputs\"})", //
        "{{{1,Sqrt(2)}},{2}}");
  }

  @Test
  public void testDiscreteTimeWeights() {
    // the integrals of E^(-2*t), (1-E^(-t))^2+1 and E^(-t)*(1-E^(-t)) over a period
    check("DiscreteLQRegulatorGains(StateSpaceModel({{{-1}},{{1}}}),{{{1}},{{1}}},1.0,"
        + "\"DiscreteTimeWeights\")-{{{(1-E^(-2))/2}},{{5/2-2*(1-E^(-1))-E^(-2)/2}},"
        + "{{1/2-E^(-1)+E^(-2)/2}}}//Chop", //
        "{{{0}},{{0}},{{0}}}");
    check("DiscreteLQRegulatorGains(StateSpaceModel({{{0}},{{1}}}),{{{1}},{{1}}},h,"
        + "\"DiscreteTimeWeights\")", //
        "{{{h}},{{1/3*(3*h+h^3)}},{{h^2/2}}}");
  }

  @Test
  public void testDiscreteTimeWeightsOfStiffModel() {
    // the fast state decays by E^(-250) in a period
    check("Chop(DiscreteLQRegulatorGains(StateSpaceModel({{{-50,0},{0,-1}},{{0},{1}}}),"
        + "{{{1,0},{0,1}},{{1}}},5.0,\"DiscreteTimeWeights\")[[1]]-{{1/100,0},{0,(1-E^(-10))/2}})", //
        "{{0,0},{0,0}}");
  }

  @Test
  public void testDiscreteLQRegulatorGains() {
    // for a short period those of the continuous-time model
    check("Round(100*DiscreteLQRegulatorGains(StateSpaceModel({{{0,1},{0,0}},{{0},{1}}}),"
        + "{{{1,0},{0,0}},{{1}}},1/1000))", //
        "{{100,141}}");
    // the cost for the best gain of a sampled feedback isn't larger than the one for others nearby
    check("(k=DiscreteLQRegulatorGains(StateSpaceModel({{{1}},{{1}}}),{{{1}},{{1}}},0.5)[[1,1]];"
        + "f(g_):=Module({n,c},c(x0_):=NIntegrate((x0*(E^t-g*(E^t-1)))^2+(g*x0)^2,{t,0,0.5});"
        + "c(1)/(1-(E^0.5-g*(E^0.5-1))^2));{f(k)<f(k+0.01),f(k)<f(k-0.01)})", //
        "{True,True}");
    check("DiscreteLQRegulatorGains(StateSpaceModel({{{0,1},{0,0}},{{0},{1}}}),{{{1,0},{0,0}},{{1}}},"
        + "1/10,{\"DiscreteTimeOpenLoopPoles\",\"OpenLoopPoles\",\"SamplingPeriod\"})", //
        "{{1.0,1.0},{0,0},1/10}");
    check("Head(DiscreteLQRegulatorGains(StateSpaceModel({{{1}},{{1}}},SamplingPeriod->1),"
        + "{{{1}},{{1}}},1/10))", //
        "DiscreteLQRegulatorGains");
  }

  @Test
  public void testDiscreteLQEstimatorGains() {
    // for a short period the gains divided by it are those of the continuous-time model
    check("Chop(DiscreteLQEstimatorGains(StateSpaceModel({{{0,1},{-1,-0.3}},{{0},{1}},{{1,0}}}),"
        + "{{{3}},{{1}},{{0.5}}},0.0001)/0.0001-LQEstimatorGains(StateSpaceModel({{{0,1},{-1,-0.3}},"
        + "{{0},{1}},{{1,0}}}),{{{3}},{{1}},{{0.5}}}),0.001)", //
        "{{0},{0}}");
    // the variance w*(1-E^(-2*h))/2 of the process noise of a period and v/h of the measurement
    check("Chop(DiscreteLQEstimatorGains(StateSpaceModel({{{-1}},{{1}},{{1}}}),{{{3}},{{1}}},0.5)-"
        + "LQEstimatorGains(StateSpaceModel({{{E^(-0.5)}},{{1}},{{1}}},SamplingPeriod->0.5),"
        + "{{{3*(1-E^(-1.0))/2}},{{2}}}))", //
        "{{0}}");
  }

  @Test
  public void testEstimatorOfDescriptorModel() {
    // the gains belong to the equation 2*x' = x + u + l*(y - x)
    String sys = "StateSpaceModel({{{1}},{{1}},{{1}},{{0}},{{2}}})";
    check("StateOutputEstimator(" + sys + ",EstimatorGains(" + sys + ",{-3}))", //
        "StateSpaceModel({{{-3}},{{1/2,7/2}},{{1},{1}},{{0,0},{0,0}}})");
    check("LQEstimatorGains(" + sys + ",{{{1}},{{1}}})", "{{1+Sqrt(2)}}");
    check("LQGRegulator({StateSpaceModel({{{1}},{{1,1}},{{1}},{{0,0}},{{2}}}),1,1},{{{1}},{{1}}},"
        + "{{{1}},{{1}}},\"EstimatorGains\")", //
        "{{1+Sqrt(2)}}");
    check("Simplify(First(StateOutputEstimator(" + sys + ",LQEstimatorGains(" + sys
        + ",{{{1}},{{1}}})))[[1]]-First(KalmanEstimator(" + sys + ",{{{1}},{{1}}}))[[1]])", //
        "{{0}}");
  }
}
