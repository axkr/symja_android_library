package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;

/**
 * <code>FindSystemModelEquilibrium</code>, <code>SystemModelLinearize</code>,
 * <code>SystemModelSimulateSensitivity</code> and <code>SystemModelMeasurements</code>.
 */
public class SystemModelAnalysisTest {

  private static final String INPUT = "\\[Element] \"Modelica.Blocks.Interfaces.RealInput\"";
  private static final String OUTPUT = "\\[Element] \"Modelica.Blocks.Interfaces.RealOutput\"";

  private static final String LAG = "TransferFunctionModel({{{1}}, s+2}, s)";

  static {
    F.initSymja();
    ModelInit.init();
  }

  /** Each test has its own session, and so its own models. */
  private final ExprEvaluator evaluator = new ExprEvaluator(true, (short) 100);

  private void check(String input, String expected) {
    assertEquals(expected, evaluator.eval(input).toString());
  }

  /** Whether a numerical value or a list of them is an exact one. */
  private void checkClose(String input, String exact) {
    checkClose(input, exact, "10^-6");
  }

  private void checkClose(String input, String exact, String tolerance) {
    check("Max(Abs(N(Flatten({" + input + "}) - Flatten({" + exact + "})))) < " + tolerance,
        "True");
  }

  /** The numbers in the result, in their order. */
  private void checkNumbers(String input, String exact) {
    checkClose("Cases(" + input + ", _?NumberQ, Infinity)", exact);
  }

  /** <code>a*h' = q - k*Sqrt(h)</code>. */
  private void tank() {
    check("CreateSystemModel(\"Tank\", {a*h'(t)==q(t)-k*Sqrt(h(t)), h(0)==1}, t, {q " + INPUT
        + "}, <|\"ParameterValues\"->{k->2, a->3}|>)", "SystemModel(Tank)");
  }

  private void pendulum() {
    check("CreateSystemModel(\"Pendulum\", {ph''(t)==-Sin(ph(t))-ph'(t)/2+m(t), y(t)==ph(t)^2, "
        + "ph(0)==1/2, ph'(0)==0}, t, {m " + INPUT + ", y " + OUTPUT + "})", //
        "SystemModel(Pendulum)");
  }

  // ------------------------------------------------------------------------- equilibrium

  @Test
  public void testEquilibriumWithConstraints() {
    tank();
    check("e = FindSystemModelEquilibrium(\"Tank\", {\"q\"==3}); Map(First, e, {2})", //
        "{{h},{q},{}}");
    checkNumbers("e", "9/4, 3");
    // a rule or a symbol is another way to write it
    checkNumbers("FindSystemModelEquilibrium(\"Tank\", {\"q\"->3})", "9/4, 3");
    checkNumbers("FindSystemModelEquilibrium(\"Tank\", {h==4})", "4, 4");
    // no level lets water flow in
    check("FindSystemModelEquilibrium(\"Tank\", {\"q\"==-3})", //
        "FindSystemModelEquilibrium(Tank,{q==-3})");
    check("FindSystemModelEquilibrium(\"Tank\", {\"level\"==3})", //
        "FindSystemModelEquilibrium(Tank,{level==3})");
  }

  @Test
  public void testEquilibriumNearStart() {
    pendulum();
    checkNumbers("FindSystemModelEquilibrium(\"Pendulum\", {\"m\"==0})", "0, 0, 0, 0");
    checkNumbers(
        "FindSystemModelEquilibrium(\"Pendulum\", {\"m\"==0}, {{{\"ph\", 3}}, {}, {}})", //
        "Pi, 0, 0, Pi^2");
    // the values of the states and of the free input are changed together
    checkClose("With({p=FindSystemModelEquilibrium(\"Pendulum\")}, "
        + "p[[2,1,2]]-Sin(p[[1,1,2]]))", "0");
  }

  @Test
  public void testEquilibriumOfOutput() {
    checkNumbers("FindSystemModelEquilibrium(StateSpaceModel({{{0,1},{-4,-1/2}}, {{0},{1}}, "
        + "{{1,0}}, {{0}}}), {\"y\"==3})", "3, 0, 12, 3");
  }

  @Test
  public void testNoEquilibrium() {
    evaluator.eval("CreateSystemModel(\"Clock\", {x'(t)==1, x(0)==0}, t)");
    check("FindSystemModelEquilibrium(\"Clock\")", "FindSystemModelEquilibrium(Clock)");
    check("FindSystemModelEquilibrium(\"Nothing\")", "FindSystemModelEquilibrium(Nothing)");
    check("FindSystemModelEquilibrium(x)", "FindSystemModelEquilibrium(x)");
  }

  @Test
  public void testStartValuesOfConstraint() {
    // a value which the call finds in a variable
    tank();
    checkNumbers("c = {\"q\"->3}; FindSystemModelEquilibrium(\"Tank\", c)", "9/4, 3");
    evaluator.eval("ImportString(\"model Two Real x(start = 0.3); equation der(x) = x - x^3; "
        + "end Two;\", \"MO\")");
    checkNumbers("FindSystemModelEquilibrium(\"Two\", {{{\"x\", 2}}, {}, {}})", "1");
    checkNumbers("FindSystemModelEquilibrium(\"Two\", {{{\"x\", -2}}, {}, {}})", "-1");
  }

  // ----------------------------------------------------------------------------- linearize

  @Test
  public void testLinearizeAtEquilibrium() {
    tank();
    check("s = SystemModelLinearize(\"Tank\", {{}, {{\"q\", 3}}}); Head(s)", "StateSpaceModel");
    // h' = -k/(2*a*Sqrt(h))*dh + dq/a at h = 9/4
    checkNumbers("s[[1]]", "-2/9, 1/3");
    checkNumbers("Rest(List@@s)", "9/4, 3, 9/4");
  }

  @Test
  public void testLinearizeAtStart() {
    pendulum();
    check("SystemModelLinearize(\"Pendulum\", \"InitialValues\")", //
        "StateSpaceModel({{{0,1},{-Cos(1/2),-1/2}},{{0},{1}},{{1,0}},{{0}}},{{ph,1/2},{ph_der,\n"
            + "0}},{{m,0}},{{y,1/4}})");
  }

  @Test
  public void testLinearizeOfLinearModel() {
    check("SystemModelLinearize(StateSpaceModel({{{0,1},{-4,-1/2}}, {{0},{1}}, {{1,0}}, "
        + "{{2}}}))[[1]]", "{{{0,1},{-4,-1/2}},{{0},{1}},{{1,0}},{{2}}}");
    check("SystemModelLinearize(StateSpaceModel({{}, {}, {}, {{3}}}))[[1]]", "{{},{},{},{{3}}}");
    // without an input and an output, whose place the states take
    evaluator.eval("CreateSystemModel(\"Decay\", {x'(t)==-3*x(t), x(0)==1}, t)");
    check("SystemModelLinearize(\"Decay\")[[1]]", "{{{-3}},{{}}}");
  }

  @Test
  public void testLinearizeImplicit() {
    // z(x) has the slope 1/(3*z^2+1), and z = 1 at x = 2
    evaluator.eval("CreateSystemModel(\"Implicit\", {x'(t)+z(t)==0, z(t)^3+z(t)==x(t), x(0)==2, "
        + "w(t)==z(t)*x(t)}, t, {w " + OUTPUT + "})");
    checkNumbers("SystemModelLinearize(\"Implicit\", \"InitialValues\")[[1]]", "-1/4, 3/2");
  }

  @Test
  public void testLinearizeAtSimulation() {
    evaluator.eval("CreateSystemModel(\"Cubic\", {x'(t)==-x(t)^3, x(0)==1}, t)");
    evaluator.eval("sim = SystemModelSimulate(\"Cubic\", 4)");
    // x(t) = 1/Sqrt(1+2*t)
    checkNumbers("SystemModelLinearize(\"Cubic\", {sim, \"StartTime\"})[[1]]", "-3");
    checkNumbers("SystemModelLinearize(\"Cubic\", {sim, 1})[[1]]", "-1");
    checkNumbers("SystemModelLinearize(\"Cubic\", sim)[[1]]", "-1/3");
    checkNumbers("SystemModelLinearize(\"Cubic\", {sim, \"StopTime\"})[[1]]", "-1/3");
    check("Head(SystemModelLinearize(\"Cubic\", {sim, 5}))", "SystemModelLinearize");
    check("Head(SystemModelLinearize(\"Cubic\", \"Somewhere\"))", "SystemModelLinearize");
  }

  @Test
  public void testLinearizeWithBranches() {
    evaluator.eval("CreateSystemModel(\"Branches\", {x'(t)==Max(-1, 2-3*x(t))-Abs(v(t)), "
        + "v'(t)==If(x(t)>0, -v(t), v(t)), x(0)==1/2, v(0)==-1}, t)");
    checkNumbers("SystemModelLinearize(\"Branches\", \"InitialValues\")[[1,1]]", "-3, 1, 0, -1");
  }

  // -------------------------------------------------------------------------- sensitivities

  @Test
  public void testSensitivityOfDecay() {
    evaluator.eval("CreateSystemModel(\"Decay\", {x'(t)==-a*x(t), y(t)==b*x(t), x(0)==c}, t, "
        + "<|\"ParameterValues\"->{a->1, b->2, c->a+1}|>)");
    evaluator.eval("sim = SystemModelSimulateSensitivity(\"Decay\", 2, {\"a\", \"b\"})");
    check("sim(\"SensitivityNames\")", "{{x,a},{x,b},{y,a},{y,b}}");
    // x = (a+1)*Exp(-a*t)
    checkClose("sim({{\"x\", \"a\"}, {\"x\", \"b\"}, {\"y\", \"a\"}, {\"y\", \"b\"}}, 1.5)", //
        "Exp(-3/2)-3*Exp(-3/2), 0, 2*Exp(-3/2)-6*Exp(-3/2), 2*Exp(-3/2)");
    checkClose("sim(\"x\", 1.5)", "2*Exp(-3/2)");
    check("sim(\"ParameterValues\")", "{a->1.0,b->2.0,c->2.0}");
    check("Head(SystemModelPlot(sim, {{\"y\", \"a\"}, {\"x\", \"a\", 0.1}}))", "Legended");
    check("SystemModelSimulateSensitivity(\"Decay\", {\"x\"}, 2, {\"a\"})[\"SensitivityNames\"]",
        "{{x,a}}");
  }

  @Test
  public void testSensitivityOfBounce() {
    // the time of the bounce depends on g
    evaluator.eval("CreateSystemModel(\"Ball\", {h'(t)==v(t), v'(t)==-g, h(0)==1, v(0)==0, "
        + "WhenEvent(h(t)<0, v(t)->-e*v(t))}, t, <|\"ParameterValues\"->{g->10, e->4/5}|>)");
    evaluator.eval("sim = SystemModelSimulateSensitivity(\"Ball\", 1, {\"g\", \"e\"})");
    evaluator.eval("height = e1*Sqrt(2*g1)*(s-Sqrt(2/g1))-g1/2*(s-Sqrt(2/g1))^2");
    evaluator.eval("at = {g1->10, e1->4/5, s->9/10}");
    checkClose("sim({{\"h\", \"g\"}, {\"h\", \"e\"}, {\"v\", \"g\"}, {\"v\", \"e\"}}, 0.9)", //
        "{D(height, g1), D(height, e1), D(height, s, g1), D(height, s, e1)} /. at");
    checkClose("sim({{\"h\", \"g\"}, {\"v\", \"g\"}}, 0.4)", "-0.08, -0.4");
  }

  @Test
  public void testSensitivityOfBranch() {
    // x = t up to p, then p+3*(t-p)
    evaluator.eval("CreateSystemModel(\"Ramp\", {x'(t)==If(x(t)<p, 1, 3), x(0)==0}, t, "
        + "<|\"ParameterValues\"->{p->1}|>)");
    checkClose("SystemModelSimulateSensitivity(\"Ramp\", 2, {\"p\"})[{{\"x\", \"p\"}}, "
        + "{0.5, 1.5}]", "0, -2");
    // the friction force changes its sign with the velocity
    evaluator.eval("CreateSystemModel(\"Friction\", {v'(t)==-1-mu*Sign(v(t)), v(0)==1}, t, "
        + "<|\"ParameterValues\"->{mu->1/2}|>)");
    // v = (1-mu)*(1/(1+mu)-t) after v = 0
    checkClose("SystemModelSimulateSensitivity(\"Friction\", 2, {\"mu\"})[{{\"v\", \"mu\"}}, "
        + "{0.5, 1.5}]", "-1/2, 3/2-2/3-(1/2)*(4/9)");
  }

  @Test
  public void testSensitivityOfDiscreteVariable() {
    // the first event sets off the second one at the same time, whose action sees the new n
    evaluator.eval("CreateSystemModel(\"Cascade\", {x'(t)==1, x(0)==0, n(0)==0, z'(t)==0, "
        + "z(0)==1, WhenEvent(x(t)>lim, n(t)->x(t)^2+1), WhenEvent(n(t)>1.5, z(t)->x(t)*n(t))}, "
        + "t, <|\"DiscreteVariables\"->{n}, \"ParameterValues\"->{lim->1}|>)");
    checkClose("SystemModelSimulateSensitivity(\"Cascade\", 2, {\"lim\"})[{{\"n\", \"lim\"}, "
        + "{\"z\", \"lim\"}}, 1.5]", "2, 4");
    evaluator.eval("ImportString(\"model Chain parameter Real lim = 1; Real x(start = 0, "
        + "fixed = true); discrete Real n(start = 0, fixed = true); discrete Real z(start = 1, "
        + "fixed = true); discrete Real w(start = 1, fixed = true); equation der(x) = 1; "
        + "when x > lim then n = x^2+1; end when; when n > 1.5 then z = x*n; w = x*pre(n)+x; "
        + "end when; end Chain;\", \"MO\")");
    checkClose("SystemModelSimulate(\"Chain\", 2)[{\"n\", \"z\", \"w\"}, 1.5]", "2, 2, 1");
    checkClose("SystemModelSimulateSensitivity(\"Chain\", 2, {\"lim\"})[{{\"n\", \"lim\"}, "
        + "{\"z\", \"lim\"}, {\"w\", \"lim\"}}, 1.5]", "2, 4, 1");
  }

  @Test
  public void testSensitivityOfImplicitEquations() {
    // the initial value follows from x' = 0, so x^3+x = a at the start
    evaluator.eval("ImportString(\"model Steady parameter Real a = 2; Real x; Real y(start = 1, "
        + "fixed = true); equation der(x) = a*y - x - x^3; der(y) = -y; initial equation "
        + "der(x) = 0; end Steady;\", \"MO\")");
    checkClose("SystemModelSimulateSensitivity(\"Steady\", 1, {\"a\"})[{{\"x\", \"a\"}}, 0.0]",
        "1/4");
    // r^3+r = a-x, where r is the rate
    evaluator.eval("CreateSystemModel(\"Rate\", {x'(t)+x'(t)^3==a-x(t), x(0)==a, r(t)==x'(t)}, "
        + "t, <|\"ParameterValues\"->{a->2}|>)");
    checkClose("SystemModelSimulateSensitivity(\"Rate\", 1, {\"a\"})[{{\"x\", \"a\"}, "
        + "{\"r\", \"a\"}}, 0.5]", "1, 0");
  }

  @Test
  public void testSensitivityWithoutParameter() {
    evaluator.eval("CreateSystemModel(\"Decay\", {x'(t)==-a*x(t), x(0)==1}, t, "
        + "<|\"ParameterValues\"->{a->1}|>)");
    check("Head(SystemModelSimulateSensitivity(\"Decay\", 2, {\"b\"}))", //
        "SystemModelSimulateSensitivity");
    check("Head(SystemModelSimulateSensitivity(\"Decay\", 2))", //
        "SystemModelSimulateSensitivity");
    check("Map(#({{\"x\", \"a\"}}, 0.0)&, SystemModelSimulateSensitivity(\"Decay\", {\"a\"}, "
        + "<|\"ParameterValues\"->{a->{1,2}}|>))", "{{0.0},{0.0}}");
  }

  // --------------------------------------------------------------------------- measurements

  @Test
  public void testMeasurementsOfLag() {
    checkClose("SystemModelMeasurements(" + LAG + ", {\"RiseTime\", \"DelayTime\", "
        + "\"SettlingTime\", \"FinalValue\", \"InitialValue\", \"MaxOvershootPercent\"})", //
        "Log(9)/2, Log(2)/2, Log(50)/2, 1/2, 0, 0", "10^-5");
    checkClose("SystemModelMeasurements(" + LAG + ", \"RiseTime\", "
        + "Method->{\"RiseTimeLowerThreshold\"->0.2, \"RiseTimeUpperThreshold\"->0.8})", "Log(2)", "10^-5");
  }

  @Test
  public void testMeasurementsOfOscillation() {
    evaluator.eval("m = SystemModelMeasurements(TransferFunctionModel({{{4}}, s^2+2*s+4}, s))");
    checkClose("m(\"MaxValueTime\"), m(\"MaxValue\"), m(\"MaxOvershootPercent\"), "
        + "m(\"MinValue\")", //
        "Pi/Sqrt(3), 1+Exp(-Pi/Sqrt(3)), 100*Exp(-Pi/Sqrt(3)), 0", "10^-4");
    check("Keys(m)", "{RiseTime,DelayTime,TransientTime,SettlingTime,MinValueTime,MaxValueTime,"
        + "InitialValue,FinalValue,MaxOvershootPercent,MaxUndershootPercent,MinValue,MaxValue,"
        + "SettlingMinValue,SettlingMaxValue}");
  }

  @Test
  public void testMeasurementsOfSeveralSignals() {
    evaluator.eval("sys = StateSpaceModel({{{-1,0},{0,-2}}, {{1,0},{0,1}}, {{1,1}}, {{0,0}}})");
    evaluator.eval("m = SystemModelMeasurements(sys, \"FinalValue\")");
    check("Keys(m)", "{u_1,u_2}");
    checkClose("Values(m)", "1, 1/2", "10^-5");
    checkClose("SystemModelMeasurements(<|\"Model\"->sys, \"Inputs\"->{\"u_2\"}, "
        + "\"SimulationInterval\"->2|>, \"FinalValue\")", "(1-Exp(-4))/2");
  }

  @Test
  public void testMeasurementsOfModelAndSimulation() {
    tank();
    check("Head(SystemModelMeasurements(\"Tank\", \"Response\")) =!= SystemModelMeasurements",
        "True");
    evaluator.eval("sim = SystemModelSimulate(" + LAG + ", 1, <|\"Inputs\"->{\"u\"->4}|>)");
    checkClose("SystemModelMeasurements(sim, \"FinalValue\")", "2*(1-Exp(-2))");
    check("Head(SystemModelMeasurements(" + LAG + ", \"Plot\"))", "Graphics");
  }

  @Test
  public void testNoMeasurements() {
    check("Head(SystemModelMeasurements(TransferFunctionModel({{{1}}, s-2}, s)))", //
        "SystemModelMeasurements");
    check("Head(SystemModelMeasurements(" + LAG + ", \"Weight\"))", "SystemModelMeasurements");
  }

  // --------------------------------------------------------------- difficult equilibria

  @Test
  public void testEquilibriumAtMultipleZero() {
    evaluator.eval("CreateSystemModel(\"Slow\", {x'(t)==-x(t)^2, y'(t)==-(y(t)-2)^3, x(0)==1, "
        + "y(0)==1}, t)");
    checkNumbers("FindSystemModelEquilibrium(\"Slow\")", "0, 2");
    // the rate gets small, but there is no zero
    evaluator.eval("CreateSystemModel(\"Never\", {x'(t)==Exp(-x(t)), x(0)==1}, t)");
    check("FindSystemModelEquilibrium(\"Never\")", "FindSystemModelEquilibrium(Never)");
  }

  @Test
  public void testEquilibriumFromEmptyTank() {
    // the slope of Sqrt(h) isn't finite at the start
    evaluator.eval("CreateSystemModel(\"Empty\", {h'(t)==q(t)-2*Sqrt(h(t)), h(0)==0}, t, {q "
        + INPUT + "})");
    checkNumbers("FindSystemModelEquilibrium(\"Empty\", {\"q\"==3})", "9/4, 3");
    check("FindSystemModelEquilibrium(\"Empty\", {\"q\"==-3})", //
        "FindSystemModelEquilibrium(Empty,{q==-3})");
  }

  @Test
  public void testEquilibriumOfSmallRates() {
    evaluator.eval("CreateSystemModel(\"Drift\", {x'(t)==10^-10, x(0)==0}, t)");
    check("FindSystemModelEquilibrium(\"Drift\")", "FindSystemModelEquilibrium(Drift)");
    evaluator.eval("CreateSystemModel(\"Leak\", {x'(t)==u(t)-10^-10*x(t), x(0)==0}, t, {u "
        + INPUT + "})");
    checkClose("FindSystemModelEquilibrium(\"Leak\", {\"u\"==3*10^-10})[[1,1,2]]", "3");
  }

  // ------------------------------------------------------------- points of a simulation

  @Test
  public void testLinearizeWithParametersOfSimulation() {
    evaluator.eval("CreateSystemModel(\"Rate\", {x'(t)==-a*x(t), x(0)==1}, t, "
        + "<|\"ParameterValues\"->{a->1}|>)");
    check("SystemModelLinearize(\"Rate\", SystemModelSimulate(\"Rate\", 1, "
        + "<|\"ParameterValues\"->{a->5}|>))[[1]]", "{{{-5}},{{}}}");
  }

  /** <code>y^2-3*y+2 = x</code> has two solutions for <code>y</code>. */
  @Test
  public void testSolutionOfSimulation() {
    evaluator.eval("CreateSystemModel(\"Two\", {x'(t)==-k*y(t)-w(t)^3, w(t)==x(t), "
        + "y(t)^2-3*y(t)+2==x(t), x(0)==1/2}, t, <|\"ParameterValues\"->{k->1.0}|>)");
    checkClose("SystemModelSimulateSensitivity(\"Two\", 0.3, {\"k\"})[{\"x\",\"y\"}, 0.2]",
        "SystemModelSimulate(\"Two\", 0.3)[{\"x\",\"y\"}, 0.2]");
    // no slope at the guess 0 for x'
    evaluator.eval("CreateSystemModel(\"Root\", {x'(t)==-k*y(t), y(t)^2==x(t), x(0)==1}, t, "
        + "<|\"ParameterValues\"->{k->1.0}|>)");
    checkClose("SystemModelSimulateSensitivity(\"Root\", 1, {\"k\"})[{\"x\",{\"x\",\"k\"}}, "
        + "0.5]", "9/16, -3/8");
    checkNumbers("SystemModelLinearize(\"Root\", \"InitialValues\")[[1]]", "-1/2");
  }

  // ------------------------------------------------------------ difficult sensitivities

  @Test
  public void testSensitivityOfDefinedParameter() {
    // c changes with a
    evaluator.eval("CreateSystemModel(\"Chain\", {x'(t)==-a*x(t), x(0)==c}, t, "
        + "<|\"ParameterValues\"->{a->1, c->a+1}|>)");
    checkClose("SystemModelSimulateSensitivity(\"Chain\", 1, {\"a\"})[{{\"x\",\"a\"}}, 1]",
        "-Exp(-1)");
    checkClose("SystemModelSimulateSensitivity(\"Chain\", 1, {\"a\",\"c\"})[{{\"x\",\"a\"}, "
        + "{\"x\",\"c\"}}, 1]", "-Exp(-1), Exp(-1)");
    checkClose("SystemModelSimulateSensitivity(\"Chain\", 1, {\"a\",\"c\"}, "
        + "<|\"ParameterValues\"->{c->2}|>)[{{\"x\",\"a\"}, {\"x\",\"c\"}}, 1]",
        "-2*Exp(-1), Exp(-1)");
  }

  @Test
  public void testSensitivityAtSwitch() {
    evaluator.eval("CreateSystemModel(\"Stuck\", {x'(t)==If(x(t)>=p,-1,1)+a, x(0)==0}, t, "
        + "<|\"ParameterValues\"->{a->0.5, p->1}|>)");
    check("SystemModelSimulateSensitivity(\"Stuck\", 2, {\"a\"})", //
        "SystemModelSimulateSensitivity(Stuck,2,{a})");
    check("Head(SystemModelSimulateSensitivity(\"Stuck\", 2, {\"a\"}, "
        + "<|\"InitialValues\"->{\"x\"->1}|>))", "SystemModelSimulateSensitivity");
    checkClose("SystemModelSimulateSensitivity(\"Stuck\", 0.6, {\"a\"})[{{\"x\",\"a\"}}, 0.5]",
        "1/2");
    // full at x = p
    evaluator.eval("CreateSystemModel(\"Full\", {x'(t)==If(x(t)<p,a,0), x(0)==0}, t, "
        + "<|\"ParameterValues\"->{a->0.5, p->0.6}|>)");
    checkClose("SystemModelSimulateSensitivity(\"Full\", 2, {\"a\",\"p\"})[{{\"x\",\"a\"}, "
        + "{\"x\",\"p\"}}, 1.5]", "0, 1");
  }

  @Test
  public void testSensitivityWithoutStates() {
    evaluator.eval("CreateSystemModel(\"Curve\", {y(t)^3+y(t)==p*t, z(t)==2*y(t)}, t, "
        + "<|\"ParameterValues\"->{p->2.0}|>)");
    // y = 1 at t = 1, with the slope t/(3*y^2+1)
    checkClose("SystemModelSimulateSensitivity(\"Curve\", 2, {\"p\"})[{{\"y\",\"p\"}, "
        + "{\"z\",\"p\"}}, 1]", "1/4, 1/2");
  }

  @Test
  public void testSensitivityWithInfiniteSlope() {
    // t = -2*(Sqrt(h)+Log(1-Sqrt(h))) for k = q = 1
    evaluator.eval("CreateSystemModel(\"Fill\", {h'(t)==q-k*Sqrt(h(t)), h(0)==c}, t, "
        + "<|\"ParameterValues\"->{k->1.0, q->1.0, c->0}|>)");
    checkClose("SystemModelSimulateSensitivity(\"Fill\", 2, {\"k\"})[{{\"h\",\"k\"}}, 1]",
        "(SystemModelSimulate(\"Fill\", 2, <|\"ParameterValues\"->{k->1.001}|>)[\"h\", 1]"
            + "-SystemModelSimulate(\"Fill\", 2, <|\"ParameterValues\"->{k->0.999}|>)[\"h\", 1])"
            + "/0.002");
    // the start value itself moves
    check("SystemModelSimulateSensitivity(\"Fill\", 2, {\"c\"})", //
        "SystemModelSimulateSensitivity(Fill,2,{c})");
    evaluator.eval("CreateSystemModel(\"Power\", {x'(t)==1-x(t)^n, x(0)==0}, t, "
        + "<|\"ParameterValues\"->{n->1.0}|>)");
    // s' = -s-x*Log(x) with x = 1-Exp(-t)
    checkClose("SystemModelSimulateSensitivity(\"Power\", 2, {\"n\"})[{{\"x\",\"n\"}}, 1]",
        "-NIntegrate(Exp(s-1)*(1-Exp(-s))*Log(1-Exp(-s)), {s,0,1})");
  }

  @Test
  public void testSensitivityOfStep() {
    evaluator.eval("CreateSystemModel(\"Stairs\", {x'(t)==Floor(b*t+0.3), x(0)==0}, t, "
        + "<|\"ParameterValues\"->{b->1.0}|>)");
    check("SystemModelSimulateSensitivity(\"Stairs\", 2, {\"b\"})", //
        "SystemModelSimulateSensitivity(Stairs,2,{b})");
    // steps at given times
    evaluator.eval("CreateSystemModel(\"Clocked\", {x'(t)==b*Floor(t+0.3), x(0)==0}, t, "
        + "<|\"ParameterValues\"->{b->1.0}|>)");
    checkClose("SystemModelSimulateSensitivity(\"Clocked\", 2, {\"b\"})[{{\"x\",\"b\"}}, 1.5]",
        "4/5");
  }

  @Test
  public void testNumbersOfInputs() {
    // the Boolean input counts
    evaluator.eval("ImportString(\"model Mixed input Boolean sw; input Real u; "
        + "parameter Real b = 1; Real x(start=0, fixed=true); Real y; equation der(x) = b*u - y; "
        + "y^3 + y = x + (if sw then u else 0); end Mixed;\", \"MO\")");
    checkClose("SystemModelSimulateSensitivity(\"Mixed\", 1, {\"b\"}, "
        + "<|\"Inputs\"->{1->True, 2->3}|>)[{\"x\",\"y\"}, 0.5]",
        "SystemModelSimulate(\"Mixed\", 1, <|\"Inputs\"->{1->True, 2->3}|>)[{\"x\",\"y\"}, "
            + "0.5]");
  }

  // ------------------------------------------------------------- difficult measurements

  @Test
  public void testMeasurementsOfPulse() {
    // t*Exp(-t) goes back to the initial value
    check("SystemModelMeasurements(TransferFunctionModel({{{s}}, s^2+2*s+1}, s), {\"RiseTime\", "
        + "\"MaxOvershootPercent\"})", "{Indeterminate,Indeterminate}");
    checkClose("SystemModelMeasurements(TransferFunctionModel({{{s}}, s^2+2*s+1}, s), "
        + "\"MaxValue\")", "Exp(-1)");
  }

  @Test
  public void testMeasurementsOfBrokenSimulation() {
    evaluator.eval("CreateSystemModel(\"Pole\", {x'(t)==u(t)*x(t)^2, x(0)==1}, t, {u " + INPUT
        + "})");
    check("Head(SystemModelMeasurements(<|\"Model\"->\"Pole\", \"SimulationInterval\"->2|>, "
        + "\"FinalValue\"))", "SystemModelMeasurements");
  }

  /** The second event sees the new <code>n</code>, but <code>v</code> before its reset. */
  @Test
  public void testSensitivityOfEventWithReset() {
    evaluator.eval("ImportString(\"model Reset parameter Real lim = 1; Real x(start = 0, "
        + "fixed = true); Real v(start = 2, fixed = true); discrete Real n(start = 0, "
        + "fixed = true); discrete Real m(start = 0, fixed = true); equation der(x) = 1; "
        + "der(v) = 0; when x > lim then n = x; reinit(v, x/4); end when; when n > 0.5 then "
        + "m = v^2+x*n; end when; end Reset;\", \"MO\")");
    checkClose("SystemModelSimulateSensitivity(\"Reset\", 2, {\"lim\"})[{{\"v\", \"lim\"}, "
        + "{\"m\", \"lim\"}}, 1.5]", "1/4, 2");
  }
}
