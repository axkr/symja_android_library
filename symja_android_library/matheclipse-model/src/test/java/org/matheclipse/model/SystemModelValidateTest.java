package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;

/** <code>SystemModelValidate</code> and the statements about the time in its requirements. */
public class SystemModelValidateTest {

  static {
    F.initSymja();
    ModelInit.init();
  }

  private final ExprEvaluator evaluator = new ExprEvaluator(true, (short) 100);

  private void check(String input, String expected) {
    assertEquals(expected, evaluator.eval(input).toString());
  }

  /** <code>x = c*Exp(-a*t)</code>, and the simulation <code>y = Sin(t)</code> up to 10. */
  @BeforeEach
  public void models() {
    evaluator.eval("CreateSystemModel(\"Decay\", {x'(t)==-a*x(t), x(0)==1}, t, "
        + "<|\"ParameterValues\"->{a->1}|>)");
    evaluator.eval("sine = SystemModelSimulate(StateSpaceModel({{{0,1},{-1,0}}, {{0},{0}}, "
        + "{{1,0}}}), 10, <|\"InitialValues\"->{\"x_2\"->1}|>)");
  }

  /** The intervals in which the statement isn't always true for <code>y = Sin(t)</code>. */
  private void checkFailures(String statement, String intervals) {
    check("Module({a = SystemModelValidate(sine, SystemModelAlways(t, " + statement
        + "), \"FailureIntervals\"), b = " + intervals + "}, If(b=={}, a=={}, "
        + "Dimensions(a)=={1,Length(b),2} && Max(Abs(N(First(a)-b)))<10^-6))", "True");
  }

  @Test
  public void testAlways() {
    evaluator.eval("v = SystemModelValidate(\"Decay\", SystemModelAlways(t, \"x\"[t]>1/2), "
        + "<|\"SimulationInterval\"->2|>)");
    check("v", "SystemModelValidationData(0,<>)");
    check("Abs(v(\"FirstFailureTime\")-Log(2))<10^-6", "True");
    check("v(\"SuccessProbability\")", "0");
    check("SystemModelValidate(\"Decay\", SystemModelAlways(t, \"x\"[t]>1/4), "
        + "\"SuccessProbability\")", "1");
    // only where the condition holds
    check("SystemModelValidate(\"Decay\", SystemModelAlways(t, t>0.8, x[t]<1/2), "
        + "\"SuccessProbability\")", "1");
    check("SystemModelValidate(\"Decay\", SystemModelAlways(t, t>0.6, x[t]<1/2), "
        + "\"SuccessProbability\")", "0");
  }

  @Test
  public void testEventually() {
    check("SystemModelValidate(\"Decay\", SystemModelEventually(t, \"x\"[t]<1/4), "
        + "\"FailureIntervals\")", "{{{0.0,1.0}}}");
    evaluator.eval("v = SystemModelValidate(\"Decay\", SystemModelEventually(t, \"x\"[t]<1/4), "
        + "<|\"SimulationInterval\"->2|>)");
    check("v({\"SuccessProbability\", \"FailureIntervals\", \"FirstFailureTime\"})", //
        "{1,{},Missing(NotAvailable)}");
    check("SystemModelValidate(sine, SystemModelEventually(t, t<1.5, \"y\"[t]>0.999), "
        + "\"SuccessProbability\")", "0");
  }

  @Test
  public void testLogic() {
    checkFailures("\"y\"[t]>=0", "{{Pi,2*Pi},{3*Pi,10}}");
    checkFailures("-1/2<\"y\"[t]<=1/2", //
        "{{Pi/6,5*Pi/6},{7*Pi/6,11*Pi/6},{13*Pi/6,17*Pi/6},{19*Pi/6,10}}");
    // y is zero at the start
    checkFailures("\"y\"[t]>0 || \"x_2\"[t]<0", "{{0,0},{3*Pi/2,2*Pi}}");
    checkFailures("!(\"y\"[t]>0 && \"x_2\"[t]>0)", "{{0,Pi/2},{2*Pi,5*Pi/2}}");
    checkFailures("Implies(\"y\"[t]>1/2, \"x_2\"[t]>0)", "{{Pi/2,5*Pi/6},{5*Pi/2,17*Pi/6}}");
    // a short time between two steps
    checkFailures("\"y\"[t]<1-10^-8", "{ArcSin(1-10^-8),Pi-ArcSin(1-10^-8)}+#& /@ {0,2*Pi}");
    checkFailures("\"y\"[t]<1.1", "{}");
  }

  @Test
  public void testDurations() {
    evaluator.eval("high = \"y\"[t]>1/2");
    checkFailures("!SystemModelSustain(high, {2, Infinity})", //
        "{{Pi/6,5*Pi/6},{13*Pi/6,17*Pi/6}}");
    checkFailures("!SystemModelSustain(high, {0, 2})", "{}");
    checkFailures("!SystemModelDelay(high, 1)", "{{Pi/6,5*Pi/6},{13*Pi/6,17*Pi/6}}+1 "
        + "/. x_Real /; x>10 -> 10");
    checkFailures("!SystemModelDelay(high, {1, 2})", //
        "{{Pi/6+1,5*Pi/6+2},{13*Pi/6+1,10}}");
    checkFailures("!SystemModelUntil(\"y\"[t]>0, high)", "{{0,Pi/6},{2*Pi,13*Pi/6}}");
    // the end never comes
    checkFailures("!SystemModelUntil(\"y\"[t]>0, \"y\"[t]>2)", "{}");
  }

  @Test
  public void testListOfValues() {
    evaluator.eval("v = SystemModelValidate(\"Decay\", SystemModelAlways(t, \"x\"[t]>1/4), "
        + "<|\"ParameterValues\"->{a->{1/2,1,2,3}}|>)");
    check("v({\"SuccessProbability\", \"SimulationCount\", \"Configuration\"})", //
        "{1/2,4,{<|a->2|>,<|a->3|>}}");
    check("v(\"Configuration\", 2)", "<|a->3|>");
    check("Abs(v(\"FirstFailureTime\")-Log(4)/3)<10^-6", "True");
    check("Abs(v(\"FirstFailureTime\", 1)-Log(4)/2)<10^-6", "True");
    // every combination of the values
    check("SystemModelValidate(\"Decay\", SystemModelAlways(t, \"x\"[t]>1/4), "
        + "<|\"ParameterValues\"->{a->{1,2}}, \"InitialValues\"->{\"x\"->{1,1.5,2}}|>)"
        + "[{\"SimulationCount\", \"SuccessProbability\"}]", "{6,2/3}");
    check("Length(SystemModelValidate(\"Decay\", SystemModelAlways(t, \"x\"[t]>1/4), "
        + "<|\"ParameterValues\"->{a->{2,3,4}}, \"MaxFailureIntervals\"->2|>, "
        + "\"FailureIntervals\"))", "2");
  }

  @Test
  public void testDistributions() {
    for (String values : new String[] {"{\"a\"->Interval({1.5,3})}",
        "{\"a\"->CenteredInterval(2,1/2)}", "{\"a\"->UniformDistribution({1.5,2})}",
        "{\"a\"->Around(2,0.01)}"}) {
      check("SystemModelValidate(\"Decay\", SystemModelAlways(t, \"x\"[t]>1/4), "
          + "<|\"ParameterValues\"->" + values + ", \"SimulationCount\"->3|>)"
          + "[{\"SuccessProbability\", \"SimulationCount\"}]", "{0,3}");
    }
    evaluator.eval("CreateSystemModel(\"Free\", {x'(t)==v(t), v'(t)==0, x(0)==0, v(0)==0}, t)");
    check("SystemModelValidate(\"Free\", SystemModelAlways(t, \"x\"[t]^2+\"v\"[t]^2<5.001), "
        + "<|\"InitialValues\"->{{\"x\",\"v\"}->Disk()}, \"SimulationCount\"->4|>, "
        + "\"SuccessProbability\")", "1");
  }

  @Test
  public void testInputs() {
    evaluator.eval("lag = TransferFunctionModel({{{1}}, s+1}, s)");
    check("SystemModelValidate(lag, SystemModelAlways(t, \"y\"[t]<1.5), "
        + "<|\"Inputs\"->{\"u\"->{1&, 2&}}, \"SimulationInterval\"->3|>)"
        + "[{\"SuccessProbability\", \"SimulationCount\"}]", "{1/2,2}");
  }

  @Test
  public void testProperties() {
    evaluator.eval("v = SystemModelValidate(\"Decay\", SystemModelAlways(t, \"x\"[t]>1/2))");
    check("v(\"Properties\")", "{Configuration,FailureIntervals,FailureIntervalsPlot,FailurePlot,"
        + "FirstFailureTime,Properties,SimulationCount,SimulationInterval,SuccessProbability,"
        + "Summary}");
    check("{Head(v(\"FailurePlot\")), Head(v(\"FailureIntervalsPlot\", 1))}", //
        "{Graphics,Graphics}");
    check("Keys(v(\"Summary\"))", "{Requirement,SuccessProbability,SimulationCount,"
        + "SimulationInterval,FirstFailureTime}");
    check("v(\"Nothing\")", "SystemModelValidationData(0,<>)[Nothing]");
  }

  @Test
  public void testInvalid() {
    check("SystemModelValidate(\"Decay\", x>1)", "SystemModelValidate(Decay,x>1)");
    check("SystemModelValidate(\"Decay\", SystemModelAlways(t, \"w\"[t]>1))", //
        "SystemModelValidate(Decay,SystemModelAlways(t,w[t]>1))");
    check("Head(SystemModelValidate(sine, SystemModelAlways(t, \"y\"[t]>1), "
        + "<|\"SimulationInterval\"->20|>))", "SystemModelValidate");
    check("Head(SystemModelValidate(\"Decay\", SystemModelAlways(t, \"x\"[t]>1/2), "
        + "<|\"Inputs\"->{1->WienerProcess(0,1)}|>))", "SystemModelValidate");
  }

  /** Statements which are true or false at single times. */
  @Test
  public void testInstants() {
    check("SystemModelValidate(\"Decay\", SystemModelEventually(t, \"x\"[t]==1/2), "
        + "\"SuccessProbability\")", "1");
    check("SystemModelValidate(\"Decay\", SystemModelEventually(t, \"x\"[t]==1/4), "
        + "\"SuccessProbability\")", "0");
    check("SystemModelValidate(\"Decay\", SystemModelAlways(t, \"x\"[t]!=1/2), "
        + "\"SuccessProbability\")", "0");
    checkFailures("\"y\"[t]!=0", "{{0,0},{Pi,Pi},{2*Pi,2*Pi},{3*Pi,3*Pi}}");
    // touches 1 up to rounding errors
    check("SystemModelValidate(sine, SystemModelEventually(t, \"y\"[t]>=1), "
        + "\"SuccessProbability\")", "1");
    checkFailures("\"y\"[t]<=1", "{}");
    checkFailures("\"y\"[t]>1/2 || \"y\"[t]<=1/2", "{}");
    checkFailures("!SystemModelDelay(\"y\"[t]==0, {0, 1})", //
        "{{0,1},{Pi,Pi+1},{2*Pi,2*Pi+1},{3*Pi,10}}");
    evaluator.eval("CreateSystemModel(\"Ramp\", {x'(t)==1, x(0)==0}, t)");
    check("SystemModelValidate(\"Ramp\", SystemModelEventually(t, #), \"SuccessProbability\")& "
        + "/@ {\"x\"[t]>=1, \"x\"[t]>1}", "{1,0}");
    // an event where the height is zero up to rounding errors
    evaluator.eval("CreateSystemModel(\"Ball\", {x'(t)==v(t), v'(t)==-1, x(0)==1, v(0)==0, "
        + "WhenEvent(x(t)<0, {x(t)->0, v(t)->-0.8*v(t)})}, t)");
    check("SystemModelValidate(\"Ball\", SystemModelAlways(t, \"x\"[t]>=0), "
        + "<|\"SimulationInterval\"->5|>, \"SuccessProbability\")", "1");
  }

  @Test
  public void testBrokenSimulation() {
    evaluator.eval("CreateSystemModel(\"Pole\", {x'(t)==x(t)^2, x(0)==1}, t)");
    check("Head(SystemModelValidate(\"Pole\", SystemModelAlways(t, \"x\"[t]>0), "
        + "<|\"SimulationInterval\"->2|>))", "SystemModelValidate");
    // an event of the model ends the simulation
    evaluator.eval("CreateSystemModel(\"Stop\", {x'(t)==1, x(0)==0, WhenEvent(x(t)>1/2, "
        + "\"StopIntegration\")}, t)");
    check("SystemModelValidate(\"Stop\", SystemModelAlways(t, \"x\"[t]<1), "
        + "<|\"SimulationInterval\"->2|>, {\"SuccessProbability\", \"SimulationInterval\"})", //
        "{1,{0.0,0.5}}");
  }

  @Test
  public void testIntervalWithoutLength() {
    for (String interval : new String[] {"{3,1}", "{1,1}", "0"}) {
      check("Head(SystemModelValidate(sine, SystemModelAlways(t, \"y\"[t]<2), "
          + "<|\"SimulationInterval\"->" + interval + "|>))", "SystemModelValidate");
    }
  }

  @Test
  public void testCombinations() {
    String requirement = "SystemModelAlways(t, \"x\"[t]>2)";
    // more than the default number of random simulations
    check("SystemModelValidate(\"Decay\", " + requirement + ", <|\"ParameterValues\"->"
        + "{a->Range(210)/100}, \"SimulationInterval\"->1/10|>, \"SimulationCount\")", "210");
    check("c = SystemModelValidate(\"Decay\", " + requirement + ", <|\"ParameterValues\"->"
        + "{a->Range(8)}, \"SimulationCount\"->6, \"MaxFailureIntervals\"->9|>, "
        + "\"Configuration\"); {Length(c), Length(Union(c))}", "{6,6}");
    // each value of a list next to a random value
    check("c = SystemModelValidate(\"Decay\", " + requirement + ", <|\"ParameterValues\"->"
        + "{a->{1,2,3}}, \"InitialValues\"->{\"x\"->Interval({0,1})}, \"SimulationCount\"->3|>, "
        + "\"Configuration\"); Sort(#(a)& /@ c)", "{1,2,3}");
    check("Head(SystemModelValidate(\"Decay\", " + requirement + ", <|\"ParameterValues\"->"
        + "{a->Range(1000)}, \"InitialValues\"->{\"x\"->Range(1000)}|>))", "SystemModelValidate");
  }
}
