package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Tests for the design of controllers and estimators from state-space models:
 * <code>StateFeedbackGains</code>, <code>LQRegulatorGains</code>, <code>EstimatorGains</code>,
 * <code>KalmanEstimator</code>, <code>EstimatorRegulator</code>, <code>LQGRegulator</code> and the
 * properties of the models they start from.
 */
public class ControlDesignTest extends ExprEvaluatorTestCase {

  @Test
  public void testOrderAndDimensions() {
    check("SystemsModelOrder(StateSpaceModel({{{1,2},{3,4}},{{0},{1}},{{1,0}},{{0}}}))", "2");
    // a state without a derivative isn't counted
    check("SystemsModelOrder(StateSpaceModel({{{a,b},{c,d}},{{0},{1}},{{1,0}},{{0}},"
        + "{{1,0},{0,0}}}))", "1");
    check("SystemsModelDimensions(StateSpaceModel({{{1,2},{3,4}},{{0,1,2},{1,1,1}},"
        + "{{1,0},{5,7}},{{0,0,0},{0,0,0}}}))", "{3,2}");
    check("SystemsModelDimensions(TransferFunctionModel({{1/s,1/(s+1),2}},s))", "{3,1}");
    check("SystemsModelDimensions(NonlinearStateSpaceModel({{x*u-v},{x,x^2,1}},{x},{u,v}))",
        "{2,3}");
  }

  @Test
  public void testControllableObservable() {
    check("ControllableModelQ(StateSpaceModel({{{a1,0},{0,a2}},{{b1},{b2}},{{1,0}},{{0}}}))",
        "True");
    check("ControllableModelQ(StateSpaceModel({{{a1,0},{0,a2}},{{b1},{0}},{{1,0}},{{0}}}))",
        "False");
    check("ObservableModelQ(StateSpaceModel({{{a1,0},{0,a2}},{{b1},{0}},{{1,0}},{{0}}}))",
        "False");
    check("ObservableModelQ(StateSpaceModel({{{a1,1},{0,a2}},{{b1},{0}},{{1,0}},{{0}}}))",
        "True");
    check("ControllableModelQ(StateSpaceModel({{{0.5,1.0},{0,0.25}},{{1.0},{0}}}))", "False");
    check("ControllableModelQ(StateSpaceModel({{{0.5,1.0},{0,0.25}},{{0.0},{1}}}))", "True");
    // only the unstable mode, only the mode of the eigenvalue -2
    check("ControllableModelQ({StateSpaceModel({{{-2,0},{0,3}},{{0},{1}},{{1,0}},{{0}}}),"
        + "\"Unstable\"})", "True");
    check("ControllableModelQ({StateSpaceModel({{{-2,0},{0,3}},{{0},{1}},{{1,0}},{{0}}}),"
        + "{-2}})", "False");
  }

  @Test
  public void testUnstablePartBesideFastState() {
    check("ControllableModelQ({StateSpaceModel({{{1,0},{0,-10^10}},{{1},{1}},{{1,1}}}),"
        + "\"Unstable\"})", "True");
    check("ObservableModelQ({StateSpaceModel({{{1,0},{0,-10^10}},{{1},{1}},{{1,1}}}),"
        + "\"Unstable\"})", "True");
    check("ControllableModelQ({StateSpaceModel({{{1.0,0},{0,-10.0^6}},{{0.001},{1}}}),"
        + "\"Unstable\"})", "True");
    check("ControllableModelQ({StateSpaceModel({{{1.0,0},{0,-10.0^6}},{{0.0},{1}}}),"
        + "\"Unstable\"})", "False");
    // only the modes 1/2-Sqrt(5)/2 and 1/2+Sqrt(5)/2 aren't controllable
    String sys = "StateSpaceModel({{{0,1,0},{1,1,0},{0,0,-10^12}},{{0},{0},{1}}})";
    check("ControllableModelQ({" + sys + ",\"Unstable\"})", "False");
    check("ControllableModelQ({" + sys + ",{-10^12}})", "True");
  }

  @Test
  public void testControllableObservableAffine() {
    check("ControllableModelQ(AffineStateSpaceModel({{x2,-Sin(x1)},{{0},{1}}},{x1,x2}))",
        "True");
    check("ControllableModelQ(AffineStateSpaceModel({{x2,-Sin(x2)},{{1},{0}}},{x1,x2}))",
        "False");
    check("ObservableModelQ(AffineStateSpaceModel({{x2,-Sin(x1)},{{0},{1}},{x1}},{x1,x2}))",
        "True");
    check("ObservableModelQ(AffineStateSpaceModel({{x1,-Sin(x1)},{{0},{1}},{x1}},{x1,x2}))",
        "False");
  }

  @Test
  public void testControllableObservableSampled() {
    // the output is x1*x2 at every step
    check("ObservableModelQ(AffineStateSpaceModel({{x2,x1},{{0},{0}},{x1*x2},{{0}}},{x1,x2},"
        + "SamplingPeriod->1))", "False");
    check("ObservableModelQ(AffineStateSpaceModel({{x2,x1*x2},{{0},{1}},{x1},{{0}}},{x1,x2},"
        + "SamplingPeriod->1))", "True");
    // the second state is seen only with an input
    check("ObservableModelQ(AffineStateSpaceModel({{0,x2/2},{{x2},{0}},{x1},{{0}}},{x1,x2},"
        + "SamplingPeriod->1))", "True");
    check("ControllableModelQ(AffineStateSpaceModel({{x2,Sin(x1)},{{0},{1}}},{x1,x2},"
        + "SamplingPeriod->1))", "True");
    check("ControllableModelQ(AffineStateSpaceModel({{x1,x2},{{1},{1}}},{x1,x2},"
        + "SamplingPeriod->1))", "False");
  }

  @Test
  public void testStateFeedbackGains() {
    check("StateFeedbackGains(StateSpaceModel({{{0,1},{-2,-1}},{{0},{1}}}),{-3,-5})",
        "{{13,7}}");
    check("StateFeedbackGains(StateSpaceModel({{{0,1},{c,d}},{{0},{b}}}),{p,q})",
        "{{(c+p*q)/b,(d-p-q)/b}}");
    check("StateFeedbackGains(StateSpaceModel({{{1,0},{0,1}},{{1,0},{0,1}}}),{-1,-2})",
        "{{2,0},{0,3}}");
    // the second state follows from the first one
    check("StateFeedbackGains(StateSpaceModel({{{1,2},{0,3}},{{1},{1}},{{1,0}},{{0}},"
        + "{{1,0},{0,0}}}),{-2})", "{{9,0}}");
    // u == 1 at the operating point
    check("StateFeedbackGains(NonlinearStateSpaceModel({{-1+x2,u+x1-2*x2},{x1+x2}},"
        + "{{x1,1},{x2,1}},{{u,1}}),{-3,-4})", "{-19+13*x1+5*x2}");
  }

  @Test
  public void testStateFeedbackGainsSeveralInputs() {
    // a double pole and complex poles with two inputs
    check("a={{0.5,1.5,0,2},{-1,0.25,1,0},{2,-1,1.5,1},{0,1,-2,0.75}};"
        + "b={{1,0},{0.5,2},{0,1},{-1,1}};"
        + "k=StateFeedbackGains(StateSpaceModel({a,b}),{-3,-3,-1+2*I,-1-2*I});"
        + "Chop(CharacteristicPolynomial(a-b.k,s)-Expand((s+3)^2*(s^2+2*s+5)),10^-9)",
        "0");
  }

  @Test
  public void testComplexPolesWithTheSameImaginaryPart() {
    check("a={{0,1.0,0,0},{0,0,1,0},{0,0,0,1},{0,0,0,0}};b={{0,0},{1,0},{0,0},{0,1}};"
        + "k=StateFeedbackGains(StateSpaceModel({a,b}),{-1+I,-1-I,-2+I,-2-I});"
        + "Chop(CharacteristicPolynomial(a-b.k,s)-Expand((s^2+2*s+2)*(s^2+4*s+5)),10^-9)",
        "0");
    check("a={{0,0,0,0},{1.0,0,0,0},{0,1,0,0},{0,0,1,0}};c={{0,1,0,0},{0,0,0,1}};"
        + "l=EstimatorGains(StateSpaceModel({a,{{1},{0},{0},{0}},c}),{-1-I,-2+I,-2-I,-1+I});"
        + "Chop(CharacteristicPolynomial(a-l.c,s)-Expand((s^2+2*s+2)*(s^2+4*s+5)),10^-9)",
        "0");
  }

  @Test
  public void testStateFeedbackGainsMessages() {
    check("StateFeedbackGains(StateSpaceModel({{{1,0},{0,2}},{{1},{0}}}),{-1,-2})",
        "StateFeedbackGains(StateSpaceModel({{{1,0},{0,2}},{{1},{0}}}),{-1,-2})");
    check("StateFeedbackGains(StateSpaceModel({{{0,1},{-2,-1}},{{0},{1}}}),{-3})",
        "StateFeedbackGains(StateSpaceModel({{{0,1},{-2,-1}},{{0},{1}}}),{-3})");
    check("StateFeedbackGains(x,{1})", "StateFeedbackGains(x,{1})");
  }

  @Test
  public void testTracking() {
    String plant = "<|\"InputModel\"->StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{4,0}},{{0}}}),"
        + "\"TrackedOutputs\"->1|>";
    check("StateFeedbackGains(" + plant + ",{-1,-2,-3})", "{{9,3,-3/2}}");
    check("StateFeedbackGains(" + plant + ",{-1,-2,-3},{\"ClosedLoopPoles\",\"ControllerModel\"})",
        "{{-3,-2,-1},StateSpaceModel({{{0}},{{1,-1,0,0}},{{3/2}},{{0,0,-9,-3}}})}");
    // the output reaches the reference 1
    check("y=OutputResponse(StateFeedbackGains(" + plant
        + ",{-1,-2,-3},\"ClosedLoopSystem\"),1,t)[[1]];{y/.t->0,Limit(y,t->Infinity)}", "{0,1}");
    // the error of a discrete-time model vanishes after two steps
    check(
        "OutputResponse(StateFeedbackGains(<|\"InputModel\"->StateSpaceModel({{{1/2}},{{1}},{{1}},"
            + "{{0}}},SamplingPeriod->1),\"TrackedOutputs\"->1|>,{0,0},\"ClosedLoopSystem\"),"
            + "{3,3,3,3,3})",
        "{{0,0,3,3,3}}");
    // references with r''+4*r == 0
    check("StateFeedbackGains(<|\"InputModel\"->StateSpaceModel({{{-1}},{{1}},{{1}},{{0}}}),"
        + "\"TrackedOutputs\"->1,\"TrackedSignal\"->Function({r,t},r''(t)+4*r(t))|>,{-1,-2,-3})",
        "{{5,18,-7}}");
  }

  @Test
  public void testLQRegulatorGains() {
    check("LQRegulatorGains(StateSpaceModel({{{-3}},{{1}}}),{{{7}},{{1}}})", "{{1}}");
    check("LQRegulatorGains(StateSpaceModel({{{a}},{{b}}}),{{{q}},{{r}}})",
        "{{(a+Sqrt(a^2+(b^2*q)/r))/b}}");
    // a double pole of the closed loop
    check("LQRegulatorGains(StateSpaceModel({{{0,1},{0,0}},{{0},{1}}}),{{{1,0},{0,2}},{{1}}})",
        "{{1,2}}");
    check("LQRegulatorGains(StateSpaceModel({{{0,1},{0,0}},{{0},{1}}}),{{{1,0},{0,1}},{{1}}})",
        "{{1,Sqrt(3)}}");
    // the first state decays without the input, the second one can't be stabilized
    check("LQRegulatorGains(StateSpaceModel({{{-2,0},{0,3}},{{0},{1}}}),{{{1,0},{0,1}},{{2}}})",
        "{{0,3+Sqrt(19/2)}}");
    check("LQRegulatorGains(StateSpaceModel({{{-2,0},{0,3}},{{1},{0}}}),{{{1,0},{0,1}},{{2}}})",
        "LQRegulatorGains(StateSpaceModel({{{-2,0},{0,3}},{{1},{0}}}),{{{1,0},{0,1}},{{2}}})");
    // no weight of the states
    check("LQRegulatorGains(StateSpaceModel({{{0,1},{-1,-1.0}},{{0},{1}}}),"
        + "{{{0,0},{0,0}},{{1}}})", "{{0.0,0.0}}");
    check("LQRegulatorGains(StateSpaceModel({{{0.5,1},{0,0.9}},{{0},{1}}},SamplingPeriod->1),"
        + "{{{0,0},{0,0}},{{1}}})", "{{0.0,0.0}}");
  }

  @Test
  public void testWeightsWhichAreNotSymmetric() {
    // x.q.x == x1^2+x1*x2+x2^2
    check("LQRegulatorGains(StateSpaceModel({{{0,1},{0,0}},{{0},{1}}}),{{{1.0,1},{0,1}},{{1}}})",
        "{{1.0,1.73205}}");
    check("LQRegulatorGains(StateSpaceModel({{{0,1},{0,0}},{{0,1},{1,0}}}),"
        + "{{{1.0,0},{0,1}},{{1,1},{0,1}}})=="
        + "LQRegulatorGains(StateSpaceModel({{{0,1},{0,0}},{{0,1},{1,0}}}),"
        + "{{{1.0,0},{0,1}},{{1,0.5},{0.5,1}}})", "True");
    String sampled = "LQRegulatorGains(StateSpaceModel({{{0.5,1},{0,0.9}},{{0},{1}}},"
        + "SamplingPeriod->1),{";
    check(sampled + "{{1,1},{0,1}},{{1}}})==" + sampled + "{{1,1/2},{1/2,1}},{{1}}})", "True");
  }

  @Test
  public void testSmallWeights() {
    check("LQRegulatorGains(StateSpaceModel({{{0,1.0},{0,0}},{{0},{1}}}),"
        + "{{{1,0},{0,0}},{{10^-12}}})", "{{1.*10^6,1414.214}}");
    check("KalmanEstimator(StateSpaceModel({{{0,1.0},{0,0}},{{0},{1}},{{1,0}}}),"
        + "{{{1}},{{10^-12}}})[[1,2]]", "{{1414.214},{1.*10^6}}");
  }

  @Test
  public void testEstimatorGains() {
    check("EstimatorGains(StateSpaceModel({{{1,2},{0,-1}},{{0},{1}},{{1,0}},{{0}}}),{-4,-5})",
        "{{9},{6}}");
    // only the second output is measured
    check("EstimatorGains({StateSpaceModel({{{1,2},{0,-1}},{{0},{1}},{{0,1},{1,0}},"
        + "{{0},{0}}}),2},{-4,-5})", "{{9},{6}}");
  }

  @Test
  public void testKalmanEstimator() {
    // the outputs are the estimates of the state and of the output
    check("KalmanEstimator(StateSpaceModel({{{-1}},{{1}},{{1}},{{0}}}),{{{3}},{{1}}})",
        "StateSpaceModel({{{-2}},{{1}},{{1},{1}},{{0},{0}}})");
    check("KalmanEstimator({StateSpaceModel({{{-1}},{{1,1}},{{1}},{{0,0}}}),All,{1}},"
        + "{{{3}},{{1}}})", "StateSpaceModel({{{-2}},{{1,1}},{{1},{1}},{{0,0},{0,0}}})");
    // noise which acts on the output too
    check("KalmanEstimator(StateSpaceModel({{{-1}},{{1}},{{1}},{{1}}}),"
        + "{{{1}},{{1}},{{1/2}}})",
        "StateSpaceModel({{{-Sqrt(7/3)}},{{-1+Sqrt(7/3)}},{{1},{1}},{{0},{0}}})");
    // the present measurement corrects the estimate of a discrete-time model
    check("KalmanEstimator({StateSpaceModel({{{0.5}},{{1,1}},{{1}},{{0,0}}},SamplingPeriod->1),"
        + "All,{1}},{{{3}},{{1}}})[[1,2]]", "{{1.0,0.380678}}");
    check("KalmanEstimator({StateSpaceModel({{{0.5}},{{1,1}},{{1}},{{0,0}}},SamplingPeriod->1),"
        + "All,{1}},{{{3}},{{1}}},Method->\"PredictionEstimator\")[[1,3]]", "{{1},{1}}");
  }

  @Test
  public void testEstimatorRegulator() {
    String gains = "StateSpaceModel({{{a}},{{b}},{{c}},{{d}}}),{{{l}},{{k}}}";
    check("EstimatorRegulator(" + gains + ")",
        "StateSpaceModel({{{a-c*l}},{{b-d*l,l}},{{k}},{{0,0}}})");
    check("EstimatorRegulator(" + gains + ",\"ControllerModel\")",
        "StateSpaceModel({{{a-b*k-c*l+d*k*l}},{{l}},{{-k}},{{0}}})");
    check("EstimatorRegulator(" + gains + ",\"ClosedLoopSystem\")",
        "StateSpaceModel({{{a,-b*k},{c*l,a-b*k-c*l}},{{b},{b}},{{c,-d*k}},{{d}}})");
    // the poles of the estimator, of the feedback and the tracking of the output
    check("p=<|\"InputModel\"->StateSpaceModel({{{0,1},{-4,-1}},{{0},{1}},{{2,0}},{{0}}}),"
        + "\"TrackedOutputs\"->1|>;c=EstimatorRegulator(p,{EstimatorGains(p,{-8,-9}),"
        + "StateFeedbackGains(p,{-3,-4,-5},\"Data\")},\"Data\");"
        + "{c(\"FeedbackGains\"),c(\"EstimatorGains\"),c(\"ClosedLoopPoles\")}",
        "{{{43,11,-30}},{{8},{26}},{-9,-8,-5,-4,-3}}");
  }

  @Test
  public void testEstimatorRegulatorNonlinear() {
    // the pendulum comes to rest, although only its angle is measured
    check("Abs((OutputResponse({EstimatorRegulator(NonlinearStateSpaceModel("
        + "{{x2,-4*Sin(x1)+u},{x1}},{x1,x2},{u}),{{{16},{60}},{{8,7}}},\"ClosedLoopSystem\"),"
        + "{1.0,0,0,0}},0,{t,0,8})/.t->8)[[1]])<10^-6", "True");
  }

  @Test
  public void testLQGRegulator() {
    check("LQGRegulator(<|\"InputModel\"->StateSpaceModel({{{0,1},{1,-0.5}},{{0,1},{1,0}},"
        + "{{1,0}},{{0,0}}}),\"FeedbackInputs\"->1|>,{{{4}},{{1}}},{{{1,0},{0,1}},{{1}}},"
        + "\"FeedbackGains\")", "{{2.41421,1.96545}}");
    // a stable discrete-time model without process noise needs no correction
    check("LQGRegulator(StateSpaceModel({{{0.5,1},{0,0.9}},{{0},{1}},{{1,0}},{{0}}},"
        + "SamplingPeriod->1),{{{}},{{1}}},{{{1,0},{0,1}},{{1}}},"
        + "{\"EstimatorGains\",\"FeedbackGains\"})", "{{{0.0},{0.0}},{{0.0815227,0.843204}}}");
  }

  @Test
  public void testStateFeedbackConnect() {
    String plant = "StateSpaceModel({{{a}},{{b}},{{c}},{{d}}})";
    check("SystemsModelStateFeedbackConnect(" + plant + ",{{k}})",
        "StateSpaceModel({{{a-b*k}},{{b}},{{c-d*k}},{{d}}})");
    check("SystemsModelStateFeedbackConnect(" + plant + ",{{k}},\"Positive\")",
        "StateSpaceModel({{{a+b*k}},{{b}},{{c+d*k}},{{d}}})");
    check("SystemsModelStateFeedbackConnect(" + plant
        + ",StateSpaceModel({{{p}},{{q}},{{r}},{{s}}}))",
        "StateSpaceModel({{{a-b*s,-b*r},{q,p}},{{b},{0}},{{c-d*s,-d*r}},{{d}}})");
    check("SystemsModelStateFeedbackConnect(NonlinearStateSpaceModel({{f(x,u)},{h(x,u)}},"
        + "{x},{u}),{k(x)})",
        "NonlinearStateSpaceModel({{f(x,u-k(x))},{h(x,u-k(x))}},{x},{u})");
    // the variables of the controller get other names
    check("SystemsModelStateFeedbackConnect(NonlinearStateSpaceModel({{f(x,u)},{h(x,u)}},"
        + "{x},{u}),NonlinearStateSpaceModel({{p(x,u)},{q(x,u)}},{x},{u}))[[1,1]]",
        "{f(x,u-q(Subscript(z,1),x)),p(Subscript(z,1),x)}");
  }

  @Test
  public void testRiccatiSolve() {
    // the Hamiltonian matrix has no basis of eigenvectors
    check("RiccatiSolve({{{0,1},{0,0}},{{0},{1}}},{{{1,0},{0,2}},{{1}}})",
        "{{2,1},\n" + " {1,2}}");
    // a small weight beside a large one
    check("x=RiccatiSolve({{{0,1.0},{0,0}},{{1,0},{0,1}}},{{{1,0},{0,1}},{{1,0},{0,10^-14}}});"
        + "a={{0,1},{0,0}};"
        + "Max(Abs(Transpose(a).x+x.a-x.{{1,0},{0,10^14}}.x+{{1,0},{0,1}}))<10^-6", "True");
    check("RiccatiSolve({{{0,1.0},{0,0}},{{0},{1}}},{{{1,0},{0,1}},{{0}}})",
        "RiccatiSolve({\n" + "{{0,1.0},\n" + " {0,0}},\n" + "{{0},\n" + " {1}}},{\n"
            + "{{1,0},\n" + " {0,1}},\n" + "{{0}}})");
    check("RiccatiSolve({{{0,0},{0,0}},{{1,0},{0,1}}},{{{4,0},{0,9}},{{1,0},{0,1}}})",
        "{{2,0},\n" + " {0,3}}");
  }

  @Test
  public void testModelsOfFeedbackDesign() {
    // the controller u = v - k.x has the inputs v and x
    check("StateFeedbackGains(StateSpaceModel({{{0,1},{-6,-1}},{{0},{2}},{{3,0}}}),{-3,-4},"
        + "{\"FeedbackGains\",\"ControllerModel\",\"DesignModel\"})", //
        "{{{3,3}},StateSpaceModel({{},{},{},{{1,-3,-3}}}),"
            + "StateSpaceModel({{{0,1},{-6,-1}},{{\n0},{2}}})}");
  }

  @Test
  public void testUndeterminedStatesAreNotControllable() {
    // x1' = x2 is the only equation for both states
    check("ControllableModelQ(StateSpaceModel({{{0,1},{0,0}},{{0},{1}},{{1,0}},{{0}},"
        + "{{1,0},{0,0}}}))", //
        "False");
  }
}
