package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>PIDTune</code>, <code>PIDData</code> and <code>SystemsModelControllerData</code>. */
public class PIDTuneTest extends ExprEvaluatorTestCase {

  /** The differences of the values are small. */
  private void checkNear(String values, String expected) {
    check("Max(Abs(N({" + values + "} - {" + expected + "}))) < 10^-6", "True");
  }

  /** The closed loop of <code>k/(s+1)^3</code> oscillates with the frequency Sqrt(3) at k = 8. */
  @Test
  public void testUltimateGain() {
    evalString("g = TransferFunctionModel(1/(s+1)^3, s)");
    checkNear("PIDTune(g, \"P\", \"ProportionalGain\")", "4");
    checkNear("PIDTune(g, \"PI\", {\"ProportionalGain\",\"IntegralTime\",\"IntegralGain\"})",
        "{3.6, 2*Pi/Sqrt(3)/1.2, 3.6*1.2*Sqrt(3)/(2*Pi)}");
    checkNear("PIDTune(g, \"PID\", {\"ProportionalGain\",\"IntegralTime\",\"DerivativeTime\"})",
        "{4.8, Pi/Sqrt(3), Pi/(4*Sqrt(3))}");
    checkNear("PIDTune(g, \"PD\", {\"ProportionalGain\",\"DerivativeTime\"})",
        "{6.4, Pi/(4*Sqrt(3))}");
    // the default is a PI controller
    check("PIDTune(g) === PIDTune(g, {\"PI\", \"ZieglerNichols\"})", "True");
    // an integrator with a delay: the phase is -Pi at w = Pi/2
    checkNear("PIDTune(TransferFunctionModel(Exp(-s)/s, s), \"P\", \"ProportionalGain\")", "Pi/4");
    // a system which responds in the opposite direction
    checkNear("PIDTune(TransferFunctionModel(-1/(s+1)^3, s), \"P\", \"ProportionalGain\")", "-4");
  }

  /** The step response <code>1-(1+t)/E^t</code> is steepest at t = 1. */
  @Test
  public void testReactionCurve() {
    String slope = "(1/E)";
    String delay = "(3-E)";
    evalString("g = TransferFunctionModel(1/(s+1)^2, s)");
    checkNear("PIDTune(g, \"PI\", {\"ProportionalGain\",\"IntegralTime\"})",
        "{0.9/(" + slope + "*" + delay + "), 10/3*" + delay + "}");
    checkNear("PIDTune(g, {\"PID\",\"ChienHronesReswick\"}, "
        + "{\"ProportionalGain\",\"IntegralTime\",\"DerivativeTime\"})",
        "{0.6/(" + slope + "*" + delay + "), E, " + delay + "/2}");
  }

  /** A first-order system: k = 2, l = 1, t = 4. */
  @Test
  public void testRulesOfDelay() {
    evalString("g = TransferFunctionModel(2*Exp(-s)/(4*s+1), s)");
    checkNear("PIDTune(g, {\"PI\",\"CohenCoon\"}, {\"ProportionalGain\",\"IntegralTime\"})",
        "{4/2*(0.9+1/48), (30+3/4)/(9+20/4)}");
    checkNear("PIDTune(g, {\"PI\",\"SIMC\"}, {\"ProportionalGain\",\"IntegralTime\"})", "{1, 4}");
    checkNear("PIDTune(g, {\"PID\",\"AMIGO\"}, "
        + "{\"ProportionalGain\",\"IntegralTime\",\"DerivativeTime\"})",
        "{(0.2+0.45*4)/2, (0.4+0.8*4)/(1+0.1*4), 0.5*4/(0.3+4)}");
    checkNear("PIDTune(g, {\"PI\",\"AMIGO\"}, {\"ProportionalGain\",\"IntegralTime\"})",
        "{0.15/2+(0.35-4/25)*4/2, 0.35+13*16/(16+12*4+7)}");
  }

  @Test
  public void testController() {
    // without a delay the closed loop is as fast as the system
    check("PIDTune(TransferFunctionModel(3/(2*s+1), s), \"PI\", \"TuningRule\")", "SIMC");
    checkNear("PIDTune(TransferFunctionModel(1/(s+1), s), \"PI\", \"ReferenceOutput\")[2.0]", "1/3");
    evalString("d = PIDTune(TransferFunctionModel(1/(s+1)^3, s), \"PIDF\", \"PIDData\")");
    check("Head(d)", "PIDData");
    check("d(\"Properties\")", //
        "{Type,TuningRule,ProportionalGain,IntegralGain,IntegralTime,DerivativeGain,DerivativeTime,FilterTime,Feedback}");
    // kp + ki/s + kd*s/(1+tf*s)
    check("Abs(d(\"Feedback\")[2.0][[1,1]] - (d(\"ProportionalGain\")+d(\"IntegralGain\")/2+"
        + "2*d(\"DerivativeGain\")/(1+2*d(\"FilterTime\")))) < 10^-10", "True");
    check("SystemsModelControllerData(<|\"Feedback\"->3, \"Feedforward\"->None|>)[{\"Feedforward\",\"Feedback\"}]", //
        "{None,3}");
  }

  /** The steepest point of a slow system with a fast oscillation is in the first period. */
  @Test
  public void testDifferentTimeScales() {
    evalString("gain(a_) := PIDTune(TransferFunctionModel(1/((s+a)*(s^2+2*s+100)), s), "
        + "{\"P\",\"CohenCoon\"}, \"ProportionalGain\")");
    // the gains converge to the one of the integrator
    check("Max(Abs(Quiet(Table(gain(a), {a,{0.01,0.005,0.003,0.002,0.0001}}))/Quiet(gain(0)) - 1)) < 0.005",
        "True");
    // a delay much shorter than the time constant: r = 1, l = 1/1000 + 1/1200 approximately
    check("Abs(PIDTune(TransferFunctionModel(1.2*10^6/((s+1)*(s+1000)*(s+1200)), s), {\"PI\",\"SIMC\"}, "
        + "\"IntegralTime\")*(1/1000+1/1200)^-1/8 - 1) < 0.4", "True");
  }

  /** The poles of the closed loop are on the left-hand side. */
  private void checkStable(String arguments, String isStable) {
    check("Max(Re(Flatten(TransferFunctionPoles(Quiet(PIDTune(" + arguments
        + ", \"DisturbanceOutput\")))))) < 0", isStable);
  }

  /** The rules are made for systems without a resonance. */
  @Test
  public void testStabilityOfClosedLoop() {
    evalString("g = TransferFunctionModel(1/(s^2+0.2*s+1), s)");
    for (String type : new String[] {"P", "PI", "PD", "PID", "PIDF"}) {
      checkStable("g, \"" + type + "\"", "True");
    }
    check("PIDTune(g, \"PI\", \"TuningRule\")", "Automatic");
    // a named rule isn't changed
    checkStable("g, {\"PI\",\"CohenCoon\"}", "False");
    check("Check(PIDTune(g, {\"PI\",\"CohenCoon\"}); ok, warned)", "warned");
    // a delay: the gain of the resonance is 5
    check("PIDTune(TransferFunctionModel(Exp(-s/10)/(s^2+0.2*s+1), s), {\"PI\",\"SIMC\"}); "
        + "PIDTune(TransferFunctionModel(Exp(-s/10)/(s^2+0.2*s+1), s), \"PI\", \"ProportionalGain\") > 0", //
        "True");
  }

  /** No rule is made for these systems. */
  @Test
  public void testAutomaticRule() {
    evalString("g = TransferFunctionModel(2/s, s)");
    check("PIDTune(g, \"P\")", "TransferFunctionModel({{{0.5}},1},s)");
    check("PIDTune(g)", "TransferFunctionModel({{{0.125+0.5*s}},s},s)");
    for (String system : new String[] {"2/s", "1/(s+1)", "(s+1)/(s*(s+2))"}) {
      evalString("g = TransferFunctionModel(" + system + ", s)");
      for (String type : new String[] {"PD", "PID", "PIDF"}) {
        checkStable("g, \"" + type + "\"", "True");
      }
    }
    check("PIDTune(g, \"PID\", \"TuningRule\")", "Automatic");
  }

  @Test
  public void testStateSpaceModels() {
    checkNear("PIDTune(StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{1,0}}}))[1.0]", //
        "PIDTune(TransferFunctionModel(1/((s+1)*(s+2)), s))[1.0]");
    // the linear approximation
    checkNear("PIDTune(NonlinearStateSpaceModel({{q,r,Sin(m)-p-3*q-3*r},{p}}, {p,q,r}, {m}), \"P\", \"ProportionalGain\")", //
        "4");
  }

  @Test
  public void testUnsupportedSystems() {
    for (String arguments : new String[] {"TransferFunctionModel(1/(s-1), s)",
        "TransferFunctionModel(k/(s+1), s)", "TransferFunctionModel(3, s)",
        "TransferFunctionModel(1/(s^2+1), s)", "TransferFunctionModel(1/s^3, s)",
        "TransferFunctionModel({{1/(s+1), 1/(s+2)}}, s)",
        "TransferFunctionModel(1/(z+1/2), z, SamplingPeriod->1)",
        // the integral time is infinite
        "TransferFunctionModel(1/(s*(s+1)), s), {\"PI\",\"ChienHronesReswick\"}",
        "TransferFunctionModel(1/(s*(s+1)), s), {\"PID\",\"ChienHronesReswick\"}",
        "TransferFunctionModel(1/(s+1)^3, s), \"XY\"",
        "TransferFunctionModel(1/(s+1)^3, s), {\"PI\",\"Unknown\"}",
        "TransferFunctionModel(1/(s+1)^3, s), {\"PID\",\"SIMC\"}",
        "TransferFunctionModel(1/(s+1)^3, s), \"PI\", \"Unknown\""}) {
      check("Quiet(Head(PIDTune(" + arguments + ")))", "PIDTune");
    }
  }
}
