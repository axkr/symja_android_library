package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;

/**
 * <code>SystemModelSimulate</code>, <code>SystemModelSimulationData</code>,
 * <code>SystemModelPlot</code> and <code>SystemModelParametricSimulate</code>. The comparison with
 * another simulator is in the SymjaTests repository.
 */
public class SystemModelSimulateTest {

  private static final String INPUT = "\\[Element] \"Modelica.Blocks.Interfaces.RealInput\"";
  private static final String OUTPUT = "\\[Element] \"Modelica.Blocks.Interfaces.RealOutput\"";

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
    check("Max(Abs(N(Flatten({" + input + "}) - Flatten({" + exact + "})))) < 10^-6", "True");
  }

  private void decay() {
    check("CreateSystemModel(\"Decay\", {x'(t)==-a*x(t), y(t)==2*x(t), x(0)==1}, t, "
        + "<|\"ParameterValues\"->{a->1}, \"SimulationSettings\"->{\"StopTime\"->2}|>)", //
        "SystemModel(Decay)");
  }

  /** <code>x' = -a*x + u, y = x</code>. */
  private void lag() {
    check("CreateSystemModel(\"Lag\", {x'(t)==-a*x(t)+u(t), y(t)==x(t), x(0)==0}, t, {u " + INPUT
        + ", y " + OUTPUT + "}, <|\"ParameterValues\"->{a->1}|>)", //
        "SystemModel(Lag)");
  }

  @Test
  public void testResult() {
    decay();
    check("sim = SystemModelSimulate(\"Decay\")", "SystemModelSimulationData(Decay,{0.0,2.0},<>)");
    check("Head(sim)", "SystemModelSimulationData");
    check("sim(\"ModelName\")", "Decay");
    check("sim(\"Model\")", "SystemModel(Decay)");
    check("sim(\"VariableNames\")", "{x,y}");
    check("sim(\"StateVariables\")", "{x}");
    check("sim(\"ParameterNames\")", "{a}");
    check("sim(\"ParameterValues\")", "{a->1}");
    check("sim(\"SimulationInterval\")", "{0.0,2.0}");
    check("sim(\"SimulationLength\")", "2.0");
    check("sim(\"Events\")", "{}");
    check("sim({\"VariableNames\", \"y*\"})", "{y}");
    check("sim({x, \"y\", a}, 0.0)", "{1.0,2.0,1}");
    checkClose("sim(\"x\", 2), sim(x)[2], sim(\"y\", {1, 2})",
        "Exp(-2), Exp(-2), 2*Exp(-1), 2*Exp(-2)");
    checkClose("sim(\"x\"')[1]", "-Exp(-1)");
    check("sim(\"VariableValues\", 0.0)", "{x->1.0,y->2.0}");
    check("With({raw = sim(\"RawData\", {x})[[1]]}, "
        + "{First(raw), Last(raw)[[1]], Length(raw)==Length(sim(\"Samples\"))})", //
        "{{0.0,1.0},2.0,True}");
    check("Sort(sim(\"Properties\"))==sim(\"Properties\") && MemberQ(sim(\"Properties\"), \"RawData\")",
        "True");
    check("sim(\"nothing\")", "SystemModelSimulationData(Decay,{0.0,2.0},<>)[nothing]");
  }

  @Test
  public void testRangeAndVariables() {
    decay();
    checkClose("SystemModelSimulate(\"Decay\", 3)[\"x\", 3]", "Exp(-3)");
    check("SystemModelSimulate(\"Decay\", {1, 3})[\"SimulationInterval\"]", "{1.0,3.0}");
    checkClose("SystemModelSimulate(\"Decay\", {1, 3})[\"x\", 3]", "Exp(-2)");
    check("SystemModelSimulate(\"Decay\", {y}, 3)[\"VariableNames\"]", "{y}");
    check("SystemModelSimulate(\"Decay\", All, 3)[\"VariableNames\"]", "{x,y}");
    check("SystemModelSimulate(\"Decay\", {3, 1})", "SystemModelSimulate(Decay,{3,1})");
    check("SystemModelSimulate(\"Decay\", {q})", "SystemModelSimulate(Decay,{q})");
    check("SystemModelSimulate(\"Unknown\")", "SystemModelSimulate(Unknown)");
  }

  @Test
  public void testValues() {
    decay();
    checkClose("SystemModelSimulate(\"Decay\", <|\"ParameterValues\"->{a->3}, "
        + "\"InitialValues\"->{\"x\"->5}|>)[\"x\", 1]", "5*Exp(-3)");
    // one simulation for each value
    check("sims = SystemModelSimulate(\"Decay\", <|\"ParameterValues\"->{a->{1,2,3}}|>); "
        + "Map(Function(s, Head(s)), sims)", //
        "{SystemModelSimulationData,SystemModelSimulationData,SystemModelSimulationData}");
    checkClose("Map(Function(s, s[\"x\", 1]), sims)", "Exp({-1,-2,-3})");
    check("SystemModelSimulate(\"Decay\", <|\"ParameterValues\"->{q->3}|>)", //
        "SystemModelSimulate(Decay,<|ParameterValues->{q->3}|>)");
    // the model isn't changed
    checkClose("SystemModelSimulate(\"Decay\")[\"x\", 1]", "Exp(-1)");
  }

  @Test
  public void testInputs() {
    lag();
    checkClose("SystemModelSimulate(\"Lag\", 2)[\"x\", 2]", "0");
    checkClose("SystemModelSimulate(\"Lag\", 2, <|\"Inputs\"->{u->1}|>)[\"x\", 2]", "1-Exp(-2)");
    checkClose("SystemModelSimulate(\"Lag\", 2, <|\"Inputs\"->{1->Function(s, s)}|>)[\"y\", 2]",
        "1+Exp(-2)");
    checkClose("SystemModelSimulate(TransferFunctionModel(1/(s+1), s), 2, "
        + "<|\"Inputs\"->{1->UnitStep}|>)[\"y\", 2]", "1-Exp(-2)");
    check("SystemModelSimulate(\"Lag\", <|\"Inputs\"->{2->1}|>)", //
        "SystemModelSimulate(Lag,<|Inputs->{2->1}|>)");
  }

  @Test
  public void testAlgebraicEquations() {
    check("CreateSystemModel(\"Dae\", {x'(t)==-y(t), y(t)+z(t)==x(t), z(t)==k*y(t), x(0)==1}, t, "
        + "<|\"ParameterValues\"->{k->1}|>)", "SystemModel(Dae)");
    check("sim = SystemModelSimulate(\"Dae\"); sim[\"StateVariables\"]", "{x}");
    checkClose("sim({x,y,z}, 1)", "Exp(-1/2)*{1, 1/2, 1/2}");
    // an equation which can't be solved for a variable
    check("CreateSystemModel(\"Implicit\", {x'(t)==1, y(t)+y(t)^3==x(t), x(0)==0}, t, "
        + "<|\"SimulationSettings\"->{\"StopTime\"->2}|>)", "SystemModel(Implicit)");
    checkClose("SystemModelSimulate(\"Implicit\")[\"y\", 2]", "1");
    check("CreateSystemModel(\"Missing\", {x'(t)==y(t)}, t)", "SystemModel(Missing)");
    check("SystemModelSimulate(\"Missing\")", "SystemModelSimulate(Missing)");
  }

  @Test
  public void testInitialEquations() {
    check("CreateSystemModel(\"Start\", {x'(t)==y(t)-x(t), y'(t)==-y(t), x(0)+y(0)==3, "
        + "x(0)==2*y(0)}, t)", "SystemModel(Start)");
    checkClose("SystemModelSimulate(\"Start\")[{x,y}, 1]", "{3*Exp(-1), Exp(-1)}");
    check("Head(ImportString(\"model Steady Real x; Real y(start = 1, fixed = true); equation "
        + "der(x) = y - x; der(y) = -y; initial equation der(x) = 0; end Steady;\", \"MO\"))", //
        "SystemModel");
    checkClose("SystemModelSimulate(\"Steady\")[\"x\", 1]", "2*Exp(-1)");
  }

  @Test
  public void testArray() {
    // each element is a variable of its own
    check("Head(ImportString(\"model Rotation Real x[2](start = {1, 0}); equation "
        + "der(x[1]) = x[2]; der(x[2]) = -x[1]; end Rotation;\", \"MO\"))", "SystemModel");
    check("sim = SystemModelSimulate(\"Rotation\"); sim[\"VariableNames\"]", "{x[1],x[2]}");
    checkClose("sim(\"x\", 1), sim(\"x[2]\", 1)", "Cos(1), -Sin(1), -Sin(1)");
  }

  @Test
  public void testEvents() {
    check("CreateSystemModel(\"Ball\", {h'(t)==v(t), v'(t)==-10, h(0)==5, v(0)==0, "
        + "WhenEvent(h(t)<=0, v(t)->-v(t)/2)}, t)", "SystemModel(Ball)");
    check("sim = SystemModelSimulate(\"Ball\", 1.5); sim[\"NumberOfEvents\"]", "1");
    checkClose("sim(\"Events\"), sim({h,v}, 1.5)", "1, 5/4, 0");
    check("CreateSystemModel(\"Stop\", {x'(t)==1, x(0)==0, WhenEvent(x(t)>3, "
        + "\"StopIntegration\")}, t)", "SystemModel(Stop)");
    checkClose("SystemModelSimulate(\"Stop\", 5)[\"SimulationInterval\"]", "0, 3");
  }

  @Test
  public void testDiscreteVariables() {
    // the sample at the start time is a part of the initial values
    check("Head(ImportString(\"model Counter Real x(start = 0, fixed = true); discrete Real "
        + "n(start = 0, fixed = true); equation der(x) = n; when sample(0, 0.5) then "
        + "n = pre(n) + 1; end when; end Counter;\", \"MO\"))", "SystemModel");
    check("sim = SystemModelSimulate(\"Counter\", 1.8); sim[\"n\", {0.1, 0.6, 1.1, 1.6}]", //
        "{1.0,2.0,3.0,4.0}");
    checkClose("sim(\"x\", 1.8)", "0.5+1+1.5+4*0.3");
    // a new value which depends on another one of the same event
    check("Head(ImportString(\"model Chain Real x(start = 0, fixed = true); discrete Real a; "
        + "discrete Real b; equation der(x) = 1; when x > 0.5 then a = 3; b = pre(a) + 2*a; "
        + "end when; end Chain;\", \"MO\"))", "SystemModel");
    check("SystemModelSimulate(\"Chain\")[{\"a\",\"b\"}, 0.9]", "{3.0,6.0}");
    check("CreateSystemModel(\"Switch\", {x'(t)==If(up(t),1,-1), up(0)==True, x(0)==0, "
        + "WhenEvent(x(t)>1, up(t)->False), WhenEvent(x(t)<0, up(t)->True)}, t, "
        + "{up \\[Element] \"Boolean\"}, <|\"DiscreteVariables\"->{up}|>)", "SystemModel(Switch)");
    check("sim = SystemModelSimulate(\"Switch\", 2.5); sim[\"up\", {0.5, 1.5, 2.4}]",
        "{1.0,0.0,1.0}");
    checkClose("sim(\"x\", {0.5, 1.5, 2.4})", "0.5, 0.5, 0.4");
  }

  @Test
  public void testComponents() {
    lag();
    check("ConnectSystemModelComponents(\"Line\", {\"a\" \\[Element] SystemModel(\"Lag\"), "
        + "\"b\" \\[Element] SystemModel(\"Lag\")}, {\"a.y\"->\"b.u\"}, "
        + "<|\"ParameterValues\"->{\"b.a\"->2}|>)", "SystemModel(Line)");
    check("sim = SystemModelSimulate(\"Line\", 1, <|\"Inputs\"->{\"a.u\"->1}|>); "
        + "sim[\"VariableNames\"]", "{a.x,a.u,a.y,b.x,b.u,b.y}");
    check("sim(\"ParameterValues\")", "{a.a->1,b.a->2}");
    checkClose("sim({\"a.y\",\"b.y\"}, 1)", "1-Exp(-1), 1/2-Exp(-1)+Exp(-2)/2");
    // feedback
    check("ConnectSystemModelComponents(\"Loop\", {\"a\" \\[Element] SystemModel(\"Lag\")}, "
        + "{\"a.y\"->\"a.u\"}, <|\"ParameterValues\"->{\"a.a\"->2}, "
        + "\"InitialValues\"->{\"a.x\"->1}|>)", "SystemModel(Loop)");
    checkClose("SystemModelSimulate(\"Loop\")[\"a.x\", 1]", "Exp(-1)");
    check("ConnectSystemModelComponents(\"Library\", {\"s\" \\[Element] "
        + "\"Modelica.Blocks.Sources.Sine\", \"b\" \\[Element] SystemModel(\"Lag\")}, "
        + "{\"s.y\"->\"b.u\"})", "SystemModel(Library)");
    // the frequency 1 is the start value of a parameter without a value
    checkClose("SystemModelSimulate(\"Library\", 1)[\"s.y\", 0.1]", "Sin(Pi/5)");
    // a connector inside of the component
    check("Head(ConnectSystemModelComponents(\"Deep\", {\"l\" \\[Element] SystemModel(\"Line\"), "
        + "\"b\" \\[Element] SystemModel(\"Lag\")}, {\"l.b.y\"->\"b.u\"}))",
        "ConnectSystemModelComponents");
  }

  @Test
  public void testTables() {
    check("CreateDataSystemModel(\"Table\", {{0,1},{1,3},{2,2}})", "SystemModel(Table)");
    checkClose("SystemModelSimulate(\"Table\", 3)[\"y\", {0.5, 1.5, 2.5}]", "2, 2.5, 2");
    check("CreateDataSystemModel(\"Steps\", {1,4,9}, SamplingPeriod->0.5, InterpolationOrder->0)",
        "SystemModel(Steps)");
    checkClose("SystemModelSimulate(\"Steps\", 3)[\"y\", {0.2, 0.7, 1.2, 2.5}]", "1, 4, 9, 9");
    check("CreateDataSystemModel(\"Two\", {{0,1,10},{1,3,20}})", "SystemModel(Two)");
    checkClose("SystemModelSimulate(\"Two\")[\"y\", 0.5]", "2, 15");
    // both signals are one array, which can't be connected with a single one
    lag();
    check("ConnectSystemModelComponents(\"Pair\", {\"d\" \\[Element] SystemModel(\"Two\"), "
        + "\"p\" \\[Element] SystemModel(\"Lag\")}, {\"d.y\"->\"p.u\"})", "SystemModel(Pair)");
    check("SystemModelSimulate(\"Pair\")", "SystemModelSimulate(Pair)");
    // a characteristic curve
    check("CreateDataSystemModel(\"Curve\", {{0,1},{1,3},{2,2}}, \"1D\")", "SystemModel(Curve)");
    checkClose("SystemModelSimulate(\"Curve\", 4, <|\"Inputs\"->{1->Function(s, s-1)}|>)"
        + "[\"y\", {0.5, 1.5, 2.5, 3.5}]", "1, 2, 2.5, 2");
    lag();
    check("ConnectSystemModelComponents(\"Driven\", {\"d\" \\[Element] SystemModel(\"Table\"), "
        + "\"p\" \\[Element] SystemModel(\"Lag\")}, {\"d.y\"->\"p.u\"})", "SystemModel(Driven)");
    checkClose("SystemModelSimulate(\"Driven\")[\"p.x\", 1]", "1+Exp(-1)");
  }

  @Test
  public void testMethod() {
    decay();
    check("Map(Function(m, Abs(SystemModelSimulate(\"Decay\", Method->m)[\"x\", 1]-Exp(-1.0)) < "
        + "10^-3), {\"DASSL\", \"CVODES\", {\"Euler\", \"StepSize\"->0.001}, "
        + "{\"Heun\", \"StepSize\"->0.01}, {\"RungeKutta\", \"StepSize\"->0.1}, "
        + "{\"DASSL\", \"Tolerance\"->10^-10}, {\"NDSolve\", MaxSteps->1000}})", //
        "{True,True,True,True,True,True,True}");
    check("SystemModelSimulate(\"Decay\", Method->\"Guess\")", //
        "SystemModelSimulate(Decay,Method->Guess)");
  }

  @Test
  public void testParametricSimulate() {
    decay();
    check("f = SystemModelParametricSimulate(\"Decay\", x, a)", "ParametricFunction(<>)");
    checkClose("f(1)[2], f(3)[1]", "Exp(-2), Exp(-3)");
    // a variable stands for its initial value
    check("f = SystemModelParametricSimulate(\"Decay\", {x,y}, {a,x}, 1);", "Null");
    checkClose("Map(Function(g, g[1]), f(2,5))", "{5*Exp(-2), 10*Exp(-2)}");
    check("SystemModelParametricSimulate(\"Decay\", x, q)", //
        "SystemModelParametricSimulate(Decay,x,q)");
  }

  @Test
  public void testPlot() {
    decay();
    check("Head(SystemModelPlot(\"Decay\"))", "Legended");
    check("sim = SystemModelSimulate(\"Decay\"); "
        + "FreeQ(SystemModelPlot(sim, {x,y}, {0,1}, PlotLabel->\"two\"), \"two\")", "False");
    check("Head(SystemModelPlot({sim, sim}, x))", "Legended");
    check("SystemModelPlot(sim, {q})", "SystemModelPlot(SystemModelSimulationData(Decay,"
        + "{0.0,2.0},<>),{q})");
    check("SystemModelPlot(3)", "SystemModelPlot(3)");
  }

  /**
   * Load the model <code>M</code> with a clock <code>x</code> and simulate it.
   *
   * @param declarations declarations besides <code>x</code>
   */
  private void simulate(String declarations, String equations, String stopTime) {
    check("Head(ImportString(\"model M Real x(start = 0, fixed = true); " + declarations
        + " equation der(x) = 1; " + equations + " end M;\", \"MO\"))", "SystemModel");
    check("sim = SystemModelSimulate(\"M\", " + stopTime + ");", "Null");
  }

  private static final String COUNTER = "Integer n(start = 0, fixed = true);";

  @Test
  public void testFirstBranchWins() {
    simulate(COUNTER, "when sample(0.5,2) then n = pre(n)+10; elsewhen sample(0.5,1) then "
        + "n = pre(n)+1; end when;", "3");
    check("sim(\"n\", {0.4, 0.6, 1.6, 2.6})", "{0.0,10.0,11.0,21.0}");
    // the first sample is at the start
    check("SystemModelSimulate(\"M\", {1/2, 3})[\"n\", {0.6, 1.6, 2.6}]", "{10.0,11.0,21.0}");
    simulate(COUNTER, "when x >= 1 then n = 5; elsewhen time >= 1 then n = 7; end when;", "2");
    check("sim(\"n\", 1.5)", "5.0");
    check("sim(\"NumberOfEvents\")", "1");
    // one event sets off the other branch
    simulate(COUNTER, "when sample(1,1) then n = pre(n)+1; elsewhen n >= 3 then n = 0; end when;",
        "5");
    check("sim(\"n\", {1.5, 2.5, 3.2, 4.5})", "{1.0,2.0,0.0,1.0}");
  }

  @Test
  public void testConditionWithSamples() {
    // the condition stays true after x > 1.5
    simulate(COUNTER, "when sample(0,1) or x > 1.5 then n = pre(n)+1; end when;", "4.5");
    check("sim(\"n\", {0.5, 1.2, 1.7, 2.5, 4.4})", "{1.0,2.0,3.0,3.0,3.0}");
    // each condition of a list triggers, but only once at x == 2
    simulate(COUNTER, "when {sample(0,1), x > 1.5, x > 2} then n = pre(n)+1; end when;", "4.5");
    check("sim(\"n\", {0.5, 1.2, 1.7, 2.5, 4.4})", "{1.0,2.0,3.0,4.0,6.0}");
    simulate(COUNTER, "when sample(0,2) or sample(0,3) then n = pre(n)+1; end when;", "7");
    check("sim(\"n\", {0.5, 2.1, 3.1, 4.1, 6.1})", "{1.0,2.0,3.0,4.0,5.0}");
    simulate(COUNTER, "when sample(0,2) and sample(0,3) and x > 5 then n = pre(n)+1; end when;",
        "13");
    check("sim(\"n\", {0.5, 5.9, 6.1, 11.9, 12.1})", "{0.0,0.0,1.0,1.0,2.0}");
    // only one of the times is in the range, or none
    simulate(COUNTER, "when sample(1,1E60) then n = pre(n)+1; end when;", "3");
    check("sim(\"n\", {0.5, 1.5, 3.0})", "{0.0,1.0,1.0}");
    simulate(COUNTER, "when sample(0,5) then n = pre(n)+1; end when;", "3");
    check("sim(\"n\", {0.5, 1.5, 3.0})", "{1.0,1.0,1.0}");
    simulate(COUNTER, "when sample(3,5) then n = pre(n)+1; end when;", "3");
    check("sim(\"n\", {0.5, 1.5, 3.0})", "{0.0,0.0,1.0}");
    // a relation between integers
    simulate(COUNTER + " Integer m(start = 0, fixed = true);", "when sample(1,1) then "
        + "n = pre(n)+1; end when; when n == 2 or x > 3.5 then m = pre(m)+1; end when;", "5");
    check("sim(\"m\", {1.5, 2.5, 3.2, 3.7})", "{0.0,1.0,1.0,2.0}");
  }

  @Test
  public void testComparedTruthValues() {
    String declarations = COUNTER + " Boolean b(start = false, fixed = true); Boolean c;";
    String equations = "when x > 1 then b = true; end when; c = b == (x > 0.5); ";
    simulate(declarations, equations + "when c then n = pre(n)+1; end when;", "2");
    check("sim({\"n\", \"c\"}, {0.3, 0.7, 1.5})", "{{0.0,0.0,1.0},{1,0,1}}");
    simulate(declarations, equations + "when b <> (x > 0.5) then n = pre(n)+1; end when;", "2");
    check("sim(\"n\", {0.3, 0.7, 1.5})", "{0.0,1.0,1.0}");
  }

  @Test
  public void testBooleanInput() {
    simulate("input Boolean b; Boolean c;", "c = b == (time > 0.75);", "1");
    check("SystemModelSimulate(\"M\", 1, <|\"Inputs\"->{b->Function(s, s>1/2)}|>)"
        + "[{\"b\", \"c\"}, {0.25, 0.6, 0.9}]", "{{0,1,1},{1,0,1}}");
  }

  @Test
  public void testInitialValueBeforeTheFirstEvent() {
    check("Head(ImportString(\"model M discrete Real n; Real x; initial equation pre(n) = 5; "
        + "x = 2*n; equation der(x) = 1; when x > 11 then n = pre(n)+1; end when; end M;\", "
        + "\"MO\"))", "SystemModel");
    check("SystemModelSimulate(\"M\", 2)[{\"n\", \"x\"}, {0.5, 1.5}]", "{{5.0,6.0},{10.5,11.5}}");
  }

  @Test
  public void testResetToTheThreshold() {
    check("CreateSystemModel(\"Ball\", {h'(t)==v(t), v'(t)==-10, h(0)==5, v(0)==0, "
        + "WhenEvent(h(t)<=0, {h(t)->0, v(t)->-9/10*v(t)})}, t)", "SystemModel(Ball)");
    checkClose("SystemModelSimulate(\"Ball\", 1.6)[{h,v}, 1.5]", "13/4, 4");
  }

  @Test
  public void testEquationDeterminesInput() {
    check("Head(ImportString(\"block G input Real u; output Real y; parameter Real k = 1; "
        + "equation y = k*u; end G;\", \"MO\"))", "SystemModel");
    simulate("G g(k = 3);", "2*g.u = x;", "1");
    checkClose("sim({\"g.u\", \"g.y\"}, 1)", "1/2, 3/2");
    // here the input is only used
    simulate("G g(k = 3); Real z;", "z = 2*g.u + x;", "1");
    checkClose("SystemModelSimulate(\"M\", 1, <|\"Inputs\"->{\"g.u\"->4}|>)[\"z\", 1]", "9");
  }

  @Test
  public void testSimultaneousEvents() {
    check("eqn = {x'(t)==1, x(0)==0, n(0)==1};", "Null");
    for (String events : new String[] { //
        "{WhenEvent(Mod(t,2)==0, n(t)->n(t)+10), WhenEvent(Mod(t,1)==0, n(t)->n(t)+1)}",
        "{WhenEvent(Mod(t,2)==0, n(t)->n(t)+1), WhenEvent(Mod(t,3)==0, n(t)->2*n(t))}",
        "{WhenEvent(Mod(t,1)==0, n(t)->n(t)+1), WhenEvent(t==2, n(t)->2*n(t))}",
        "{WhenEvent(x(t)>1, n(t)->n(t)+1), WhenEvent(x(t)>1, n(t)->2*n(t))}"}) {
      check("events = " + events + ";", "Null");
      check("Head(CreateSystemModel(\"M\", Join(eqn, events), t))", "SystemModel");
      check("s = SystemModelSimulate(\"M\", 6.5)[\"n\", {0.5, 1.5, 2.5, 3.5, 4.5, 6.2}]; "
          + "Length(s) == 6 && s == NDSolveValue(Join(eqn, events), {n(0.5), n(1.5), n(2.5), n(3.5), "
          + "n(4.5), n(6.2)}, {t, 0, 6.5}, DiscreteVariables->{n})", "True");
    }
    // simultaneous only for these values of the parameters
    check("Head(CreateSystemModel(\"P\", Join(eqn, {WhenEvent(Mod(t,p)==0, n(t)->n(t)+1), "
        + "WhenEvent(t==a, n(t)->2*n(t))}), t, <|\"ParameterValues\"->{p->1, a->2}|>))",
        "CreateSystemModel");
    check("Head(CreateSystemModel(\"P\", Join(eqn, {WhenEvent(Mod(t,p)==0, n(t)->n(t)+1), "
        + "WhenEvent(t==a, n(t)->2*n(t))}), t, <|\"ParameterValues\"->{p->1, a->5/2}|>))",
        "SystemModel");
  }
}
