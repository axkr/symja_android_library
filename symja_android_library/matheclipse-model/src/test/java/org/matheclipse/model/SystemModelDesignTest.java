package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;

/**
 * The calibration, the influence of uncertain values, surrogates, controllers, lifetimes and the
 * examples.
 */
public class SystemModelDesignTest {

  static {
    F.initSymja();
    ModelInit.init();
  }

  private final ExprEvaluator evaluator = new ExprEvaluator(true, (short) 100);

  private void check(String input, String expected) {
    assertEquals(expected, evaluator.eval(input).toString());
  }

  /** The value differs from the expected one by less than the tolerance. */
  private void checkNear(String input, String expected, double tolerance) {
    double error = evaluator.eval("N(Max(Abs(Flatten({" + input + "}-{" + expected + "}))))")
        .evalf();
    assertTrue(error < tolerance, () -> input + " differs by " + error);
  }

  /** <code>x = c*Exp(-a*t)</code>, and data for <code>a=2, c=3</code> with small errors. */
  @BeforeEach
  public void models() {
    evaluator.eval("CreateSystemModel(\"Decay\", {x'(t)==-a*x(t)+b, x(0)==3}, t, "
        + "<|\"ParameterValues\"->{a->1, b->0}|>)");
    evaluator.eval("exact = Table({k/4, 3*Exp(-k/2.0)}, {k, 0, 12})");
    evaluator.eval("data = Table({k/4, 3*Exp(-k/2.0)+(-1)^k*(1+Mod(k,3))/100}, {k, 0, 12})");
  }

  /** Load a model from its source code. */
  private void load(String name, String source) {
    check("ImportString(\"" + source.replace("\n", "\\n") + "\", \"MO\")",
        "SystemModel(" + name + ")");
  }

  // ------------------------------------------------------------------------- the calibration

  @Test
  public void testCalibrate() {
    evaluator.eval("m = SystemModelCalibrate(<|\"x\"->exact|>, \"Decay\", {a})");
    check("m === \"Decay\"", "False");
    checkNear("a /. m(\"ParameterValues\")", "2", 1.0e-7);
    // the model itself didn't change
    check("a /. SystemModel(\"Decay\")[\"ParameterValues\"]", "1");
    check("SystemModelCalibrate(<|x->exact|>, \"Decay\", {a}, "
        + "<|\"CalibratedModelName\"->\"Fitted\"|>)", "SystemModel(Fitted)");
    check("SystemModelCalibrate(<|x->exact|>, \"Decay\", {a}, "
        + "<|\"CalibratedModelName\"->None|>)", "SystemModel(Decay)");
    checkNear("a /. SystemModel(\"Decay\")[\"ParameterValues\"]", "2", 1.0e-7);
  }

  /** The solution is known, therefore the same function can be fitted without a simulation. */
  @Test
  public void testStatistics() {
    evaluator.eval("nmf = NonlinearModelFit(data, 3*Exp(-p*s)+q/p*(1-Exp(-p*s)), "
        + "{{p,1.5},{q,0.1}}, s)");
    evaluator.eval("c = SystemModelCalibrate(<|x->data|>, \"Decay\", {{a,1.5},{b,0.1}}, "
        + "{\"CalibratedParameters\", \"ParameterConfidence\", \"CorrelationMatrix\", "
        + "\"CalibrationDataResiduals\", \"SinglePredictionBands\", \"MSE\", \"RMSE\"})");
    checkNear("{a,b} /. c[[1]]", "{p,q} /. nmf(\"BestFitParameters\")", 1.0e-6);
    checkNear("#(\"StandardError\")& /@ Values(c[[2]])", "nmf(\"ParameterErrors\")", 1.0e-6);
    checkNear("c[[4]][x]", "nmf(\"FitResiduals\")", 1.0e-6);
    checkNear("c[[6]][x]", "Mean(nmf(\"FitResiduals\")^2)", 1.0e-8);
    checkNear("c[[7]][x]^2", "c[[6]][x]", 1.0e-12);
    check("c[[3]][[1,2]]==c[[3]][[2,1]] && c[[3]][[1,1]]==1", "True");
    // the band for a single measurement is at least as wide as the error of the data
    check("d = c[[5]][x][1.0]; d[[1]] < 3*Exp(-2.0) < d[[2]] && d[[2]]-d[[1]]>0.04", "True");
  }

  @Test
  public void testConstraints() {
    checkNear("a /. SystemModelCalibrate(<|x->exact|>, {\"Decay\", 0<a<=3/2}, {a}, "
        + "\"CalibratedParameters\")", "3/2", 1.0e-12);
    checkNear("a^2 /. SystemModelCalibrate(<|x->exact|>, {\"Decay\", a^2>=5}, {a}, "
        + "\"CalibratedParameters\")", "5", 1.0e-7);
    checkNear("a+b /. SystemModelCalibrate(<|x->exact|>, {\"Decay\", a+b==5/2}, {a,b}, "
        + "\"CalibratedParameters\")", "5/2", 1.0e-7);
    // a constraint which holds anyway doesn't change the result
    checkNear("a /. SystemModelCalibrate(<|x->exact|>, {\"Decay\", a^2<=5}, {a}, "
        + "\"CalibratedParameters\")", "2", 1.0e-6);
    for (String constraint : new String[] {"a>2 && a<1", "a^2==-9", "a!=2"}) {
      check("Head(SystemModelCalibrate(<|x->exact|>, {\"Decay\", " + constraint + "}, {a}))",
          "SystemModelCalibrate");
    }
  }

  /** The multiplier of the first round is too large for this constraint. */
  @Test
  @Tag("slow")
  public void testConstraintIsReached() {
    evaluator.eval("c = SystemModelCalibrate(<|x->exact|>, {\"Decay\", a<b}, {a,b}, "
        + "{\"CalibratedParameters\", \"MSE\"})");
    checkNear("{a,b} /. c[[1]]", "{4.94005, 4.94005}", 1.0e-4);
    checkNear("c[[2]][x]", "0.573198", 1.0e-5);
  }

  @Test
  public void testNarrowBounds() {
    evaluator.eval("c = SystemModelCalibrate(<|x->exact|>, {\"Decay\", 2<=b<=2}, {a,b}, "
        + "{\"CalibratedParameters\", \"ParameterConfidence\", \"CorrelationMatrix\"})");
    evaluator.eval("one = SystemModelCalibrate(<|x->exact|>, \"Decay\", {a}, "
        + "<|\"ParameterValues\"->{b->2}|>, {\"CalibratedParameters\", "
        + "\"ParameterConfidence\"})");
    // the same as without the known parameter
    checkNear("{a,b} /. c[[1]]", "{a /. one[[1]], 2}", 1.0e-6);
    checkNear("c[[2]][a][\"StandardError\"]", "one[[2]][a][\"StandardError\"]", 1.0e-5);
    checkNear("c[[2]][b][\"StandardError\"]", "0", 1.0e-15);
    check("c[[3]]", "{{1.0,0.0},{0.0,1.0}}");
    checkNear("{a,b} /. SystemModelCalibrate(<|x->exact|>, {\"Decay\", 0.5<=b<=0.50001}, {a,b}, "
        + "\"CalibratedParameters\")", "{2.54897, 0.5}", 1.0e-4);
  }

  /** A start value of 0 doesn't tell the size of the parameter. */
  @Test
  public void testStartAtZero() {
    for (String factor : new String[] {"1000000", "1", "1/1000000"}) {
      evaluator.eval("CreateSystemModel(\"Scaled\", {x'(t)==-c*" + factor
          + "*x(t), x(0)==3}, t, <|\"ParameterValues\"->{c->0}|>)");
      checkNear(factor + "*c /. SystemModelCalibrate(<|x->exact|>, \"Scaled\", {c}, "
          + "\"CalibratedParameters\")", "2", 1.0e-6);
    }
    // the derivative with respect to c is 0 at the start, but not the change
    evaluator.eval("CreateSystemModel(\"Square\", {x'(t)==-c^2*x(t), x(0)==3}, t, "
        + "<|\"ParameterValues\"->{c->0}|>)");
    check("Head(SystemModelCalibrate(<|x->exact|>, \"Square\", {c}))", "SystemModelCalibrate");
    checkNear("c^2 /. SystemModelCalibrate(<|x->exact|>, \"Square\", {{c,1}}, "
        + "\"CalibratedParameters\")", "2", 1.0e-6);
  }

  @Test
  public void testInheritedParameter() {
    load("BaseD", "model BaseD parameter Real a = 1; Real x(start=3); equation der(x) = -a*x; "
        + "annotation(experiment(StopTime=3)); end BaseD;");
    load("DerD", "model DerD extends BaseD; end DerD;");
    check("SystemModelCalibrate(<|x->exact|>, \"DerD\", {a}, "
        + "<|\"CalibratedModelName\"->\"FitD\"|>)", "SystemModel(FitD)");
    checkNear("SystemModelSimulate(\"FitD\")[\"x\", 1.0]", "3*Exp(-2.0)", 1.0e-6);
    // the base model didn't change
    checkNear("SystemModelSimulate(\"DerD\")[\"x\", 1.0]", "3*Exp(-1.0)", 1.0e-6);
  }

  /** The values which <code>extends</code> gives to the elements of the other model. */
  @Test
  public void testExtendsWithModifiers() {
    load("BaseE", "model BaseE parameter Real a = 1; constant Real c = 1; Real x(start=3); "
        + "equation der(x) = -a*c*x; end BaseE;");
    load("MidE", "model MidE extends BaseE(a = q, x.start = 2); parameter Real q = 4; end MidE;");
    load("TopE", "model TopE extends MidE; end TopE;");
    checkNear("SystemModelSimulate(\"MidE\")[\"x\", 1.0]", "2*Exp(-4.0)", 1.0e-6);
    check("SetSystemModel(\"TopE\", {\"ParameterValues\"->{q->3}, "
        + "\"InitialValues\"->{x->5}})", "SystemModel(TopE)");
    checkNear("SystemModelSimulate(\"TopE\")[\"x\", 1.0]", "5*Exp(-3.0)", 1.0e-6);
    // the source code keeps the values
    evaluator.eval("src = SystemModel(\"TopE\")[\"ModelicaString\"]; "
        + "DeleteObject(SystemModel(\"TopE\")); ImportString(src, \"MO\")");
    checkNear("SystemModelSimulate(\"TopE\")[\"x\", 1.0]", "5*Exp(-3.0)", 1.0e-6);
    check("SystemModel(\"TopE\")[\"ExtendsModels\"]", "{SystemModel(MidE)}");
    check("Head(SetSystemModel(\"TopE\", {\"ParameterValues\"->{c->2}}))", "SetSystemModel");
    load("BadE", "model BadE extends BaseE(z = 3); end BadE;");
    check("Head(SystemModelSimulate(\"BadE\"))", "SystemModelSimulate");
  }

  /** The range of time doesn't depend on a parameter without a value. */
  @Test
  public void testParameterWithoutValue() {
    load("NoVal", "model NoVal parameter Real a = 1; parameter Real b; Real x(start=3); "
        + "equation der(x) = -a*x + b; annotation(experiment(StopTime=3)); end NoVal;");
    checkNear("a /. SystemModelCalibrate(<|x->exact|>, \"NoVal\", {a}, "
        + "<|\"ParameterValues\"->{b->0}|>, \"CalibratedParameters\")", "2", 1.0e-6);
    checkNear("{a,b} /. SystemModelCalibrate(<|x->exact|>, \"NoVal\", {a,{b,0.1}}, "
        + "\"CalibratedParameters\")", "{2, 0}", 1.0e-6);
    check("Head(SystemModelUncertaintyPlot(\"NoVal\", <|\"ParameterValues\"->"
        + "{b->Interval({0,1})}, \"SimulationCount\"->3|>))", "Legended");
  }

  @Test
  public void testStartFarAway() {
    checkNear("a /. SystemModelCalibrate(<|x->exact|>, \"Decay\", {{a,-20.0}}, "
        + "\"CalibratedParameters\")", "2", 1.0e-6);
    checkNear("a /. SystemModelCalibrate(<|x->exact|>, \"Decay\", {{a,20.0}}, "
        + "\"CalibratedParameters\")", "2", 1.0e-6);
  }

  @Test
  public void testSeveralVariables() {
    evaluator.eval("CreateSystemModel(\"Pair\", {u'(t)==-k*u(t), w'(t)==k*u(t)-m*w(t), u(0)==1, "
        + "w(0)==0}, t, <|\"ParameterValues\"->{k->1.0, m->1.0}|>)");
    evaluator.eval("s = SystemModelSimulate(\"Pair\", 5, <|\"ParameterValues\"->"
        + "{k->0.8, m->0.3}|>)");
    evaluator.eval("both = <|\"u\"->Table({i/2.0, s[\"u\", i/2.0]}, {i, 0, 10}), "
        + "\"w\"->Table({i/1.0, s[\"w\", i/1.0]}, {i, 0, 5})|>");
    checkNear("{k,m} /. SystemModelCalibrate(both, \"Pair\", {k,m}, \"CalibratedParameters\")",
        "{0.8,0.3}", 1.0e-6);
    // a very large weight of a variable with other data decides
    evaluator.eval("both[\"u\"] = Table({i/2.0, Exp(-0.5*i/2.0)}, {i, 0, 10})");
    checkNear("k /. SystemModelCalibrate(both, \"Pair\", {k,m}, <|\"Weights\"->{10^8,1}|>, "
        + "\"CalibratedParameters\")", "0.5", 1.0e-4);
  }

  @Test
  public void testValidationSetAndOptions() {
    check("SystemModelCalibrate(<|x->exact|>, \"Decay\", {a}, "
        + "{\"CalibrationDataResponse\", \"ValidationDataResponse\"}, "
        + "ValidationSet->Scaled(0.25), ProgressReporting->None) // Map(Length(First(#))&, #)&",
        "{10,3}");
    check("SystemModelCalibrate(<|x->exact|>, \"Decay\", {a}, \"ValidationData\")",
        "Missing(NotAvailable)");
    // the sum of the squares of the parameters draws them to 0
    check("(a /. SystemModelCalibrate(<|x->exact|>, \"Decay\", {a}, \"CalibratedParameters\", "
        + "FitRegularization->{\"Tikhonov\",0.5})) < 1.9", "True");
    // one point doesn't determine two parameters
    check("SystemModelCalibrate(<|x->{{1,1.0}}|>, \"Decay\", {{a,1.5},{b,0.1}}, "
        + "\"ParameterConfidence\")", "Missing(NotAvailable)");
    for (String option : new String[] {"ConfidenceLevel->2", "Foo->1",
        "FitRegularization->{\"LASSO\",1}", "ValidationSet->Scaled(2)"}) {
      check("Head(SystemModelCalibrate(<|x->exact|>, \"Decay\", {a}, " + option + "))",
          "SystemModelCalibrate");
    }
    for (String arguments : new String[] {"<|\"nix\"->exact|>, \"Decay\", {a}",
        "<|x->exact|>, \"Decay\", {nix}", "<|x->exact|>, \"Decay\", {a,a}",
        "<|x->exact|>, \"Decay\", {a}, <|\"SimulationInterval\"->1|>",
        "<|x->exact|>, \"Decay\", {a}, <|\"ParameterValues\"->{a->1}|>"}) {
      check("Head(SystemModelCalibrate(" + arguments + "))", "SystemModelCalibrate");
    }
  }

  // ------------------------------------------------------------------- the uncertainty plot

  @Test
  public void testUncertaintyPlot() {
    evaluator.eval("p = SystemModelUncertaintyPlot(\"Decay\", <|\"ParameterValues\"->"
        + "{a->{1,2,3}}, \"SimulationInterval\"->2, \"SliceFunction\"->\"MinMax\"|>, "
        + "PlotLayout->\"Association\", PlotLegends->None)");
    check("Keys(p)", "{x}");
    check("FreeQ(p[\"x\"], Graphics)", "False");
    // the curves of the smallest and the largest value end at Exp(-6) and Exp(-2)
    evaluator.eval("l = Cases(p[\"x\"], Line(q_) :> Last(q), Infinity)");
    checkNear("Sort(Select(l, First(#)==2.0&)[[All,2]])[[{1,-1}]]", "3*{Exp(-6),Exp(-2)}",
        1.0e-6);
  }

  @Test
  public void testUncertainInputs() {
    evaluator.eval("CreateSystemModel(\"Integrator\", {y'(t)==u(t), y(0)==0}, t, "
        + "{Element(u, \"Modelica.Blocks.Interfaces.RealInput\")})");
    // the integral of a Wiener process with the drift 1 has the mean 1/2
    evaluator.eval("SeedRandom(11)");
    evaluator.eval("p = SystemModelUncertaintyPlot(\"Integrator\", <|\"Inputs\"->"
        + "{\"u\"->WienerProcess(1, 1/100)}, \"SimulationInterval\"->1, \"SimulationCount\"->20, "
        + "\"SliceFunction\"->Mean|>, PlotLayout->\"Association\", PlotLegends->None)");
    checkNear("Cases(p[\"y\"], Line(q_) :> Last(q), Infinity)[[1]]", "{1,1/2}", 0.01);
    // one value of a function for each of several inputs, and a process which jumps
    check("SystemModelValidate(\"Integrator\", SystemModelAlways(t, \"y\"[t]>=0), "
        + "<|\"Inputs\"->{{\"u\"}->({#}&)}, \"SimulationInterval\"->1|>, "
        + "\"SuccessProbability\")", "1");
    check("SystemModelValidate(\"Integrator\", SystemModelAlways(t, \"y\"[t]>=0), "
        + "<|\"Inputs\"->{\"u\"->PoissonProcess(3)}, \"SimulationInterval\"->1, "
        + "\"SimulationCount\"->10|>, {\"SuccessProbability\", \"SimulationCount\"})", "{1,10}");
    check("Head(SystemModelValidate(\"Integrator\", SystemModelAlways(t, \"y\"[t]>=0), "
        + "<|\"Inputs\"->{\"u\"->NormalDistribution(0,1)}|>))", "SystemModelValidate");
  }

  /** The states 1, 2, 1, 2, ... of a process with discrete times, one in each period. */
  @Test
  public void testDiscreteProcess() {
    evaluator.eval("CreateSystemModel(\"Int\", {y'(t)==u(t), y(0)==0}, t, "
        + "{Element(u,\"Modelica.Blocks.Interfaces.RealInput\")})");
    evaluator.eval("integral(tmax_, period_) := Max(Cases(SystemModelUncertaintyPlot(\"Int\", "
        + "<|\"Inputs\"->{\"u\"->DiscreteMarkovProcess(1,{{0,1},{1,0}})}, "
        + "\"SimulationInterval\"->tmax, \"SimulationCount\"->1, \"SliceFunction\"->Mean|>, "
        + "PlotLayout->\"Association\", PlotLegends->None, SamplingPeriod->period)[\"y\"], "
        + "Line(q_):>Map(Last,q), Infinity))");
    // the integral of the input
    checkNear("integral(1, 0.1)", "1.5", 1.0e-6);
    checkNear("integral(0.5, 0.1)", "0.7", 1.0e-6);
    checkNear("integral(1, Automatic)", "1", 1.0e-6);
  }

  @Test
  public void testSliceFunctions() {
    String plot = "Head(SystemModelUncertaintyPlot(\"Decay\", <|\"ParameterValues\"->"
        + "{a->{1,2,3}}, \"SimulationInterval\"->2, \"SliceFunction\"->";
    for (String slice : new String[] {"{\"Quantiles\",{0.1,0.9}}", "{\"Confidence\",{0.5,0.9}}",
        "{Min,Median,Max}"}) {
      check(plot + slice + "|>, PlotLegends->None))", "Graphics");
    }
    for (String slice : new String[] {"\"Foo\"", "{\"Quantiles\",{2}}", "{\"Confidence\",{1}}",
        "{}", "(\"a\"&)"}) {
      check(plot + slice + "|>))", "SystemModelUncertaintyPlot");
    }
    assertEquals(1.0, UncertaintyPlot.quantile(new double[] {1, 2, 3, 4}, 0.25));
    assertEquals(3.0, UncertaintyPlot.quantile(new double[] {1, 2, 3, 4}, 0.51));
    assertEquals(4.0, UncertaintyPlot.quantile(new double[] {1, 2, 3, 4}, 1.0));
  }

  // -------------------------------------------------------------------------- the surrogate

  private void trainSurrogate() {
    evaluator.eval("SeedRandom(3)");
    evaluator.eval("s = SystemModelSurrogateTrain(\"Decay\", <|\"ParameterValues\"->"
        + "{a->Range(1.0, 2.0, 0.05)}, \"SimulationInterval\"->2|>)");
  }

  @Test
  public void testSurrogate() {
    trainSurrogate();
    check("s", "SystemModelSurrogate(Decay,{x},<>)");
    check("s(\"ParameterRanges\")", "{a->{1.0,2.0}}");
    check("s(\"RRMSE\")[\"x\"] < 10^-6", "True");
    String expected = "3*Exp(-1.4)";
    checkNear("s({1.4})[1.0]", expected, 1.0e-6);
    checkNear("s(\"ParametricFunction\")[1.4][1.0]", expected, 1.0e-6);
    checkNear("SystemModelSimulate(s, <|\"ParameterValues\"->{a->1.4}|>)[\"x\", 1.0]", expected,
        1.0e-6);
    check("SystemModelValidate(s, SystemModelAlways(t, \"x\"[t]>1/2), <|\"ParameterValues\"->"
        + "{a->{1.0,2.0}}, \"SimulationInterval\"->1|>, \"SuccessProbability\")", "1/2");
    // no extrapolation
    check("Head(SystemModelSimulate(s, <|\"ParameterValues\"->{a->3}|>))", "SystemModelSimulate");
    check("Head(SystemModelSimulate(s, 5))", "SystemModelSimulate");
  }

  /** The model which the surrogate gives. */
  /** The ends of an interval belong to the range of the surrogate. */
  @Test
  public void testSurrogateRange() {
    evaluator.eval("SeedRandom(1); s = SystemModelSurrogateTrain(\"Decay\", "
        + "<|\"ParameterValues\"->{a->Interval({1,2})}, \"SimulationCount\"->20|>)");
    check("s(\"ParameterRanges\")", "{a->{1.0,2.0}}");
    for (String a : new String[] {"1", "2"}) {
      checkNear("SystemModelSimulate(s, <|\"ParameterValues\"->{a->" + a + "}|>)[\"x\", 0.7]",
          "3*Exp(-0.7*" + a + ")", 1.0e-5);
    }
  }

  /** An output which changes much between equidistant times. */
  @Test
  @Tag("slow")
  public void testSurrogateOfOscillation() {
    evaluator.eval("CreateSystemModel(\"Swing\", {x''(t)==-k*x(t), x(0)==1, x'(0)==0}, t, "
        + "<|\"ParameterValues\"->{k->1.0}|>)");
    evaluator.eval("SeedRandom(1); s = SystemModelSurrogateTrain(\"Swing\", "
        + "<|\"ParameterValues\"->{k->Range(0.998,1.002,0.0004)}, \"Outputs\"->{x}, "
        + "\"SimulationInterval\"->200|>)");
    checkNear("Table(SystemModelSimulate(s, <|\"ParameterValues\"->{k->1.0}|>)[\"x\", j], "
        + "{j, 100.5, 104.5, 0.5})", "Table(Cos(j), {j, 100.5, 104.5, 0.5})", 1.0e-3);
    check("Max(Values(s(\"RRMSE\"))) < 10^-3", "True");
  }

  /** The error between the times counts too, if there can't be enough times. */
  @Test
  @Tag("slow")
  public void testSurrogateTellsError() {
    evaluator.eval("CreateSystemModel(\"Fast\", {x''(t)==-k*x(t), x(0)==1, x'(0)==0}, t, "
        + "<|\"ParameterValues\"->{k->1.0}|>)");
    evaluator.eval("SeedRandom(1); s = SystemModelSurrogateTrain(\"Fast\", "
        + "<|\"ParameterValues\"->{k->Range(0.999,1.001,0.0002)}, \"Outputs\"->{x}, "
        + "\"SimulationInterval\"->1000|>)");
    evaluator.eval("f = SystemModelSimulate(s, <|\"ParameterValues\"->{k->1.0}|>); "
        + "e = Sqrt(Mean(Table((f[\"x\", j]-Cos(j))^2, {j, 300.0, 700.0, 0.37}))*2)");
    check("0.2 < e/Max(Values(s(\"RRMSE\"))) < 5 && e < 0.01", "True");
  }

  @Test
  public void testSurrogateModel() {
    trainSurrogate();
    checkNear("SystemModelSimulate(s(\"SystemModel\"), <|\"ParameterValues\"->{a->1.4}|>)"
        + "[\"x\", 1.0]", "3*Exp(-1.4)", 1.0e-6);
  }

  @Test
  public void testSurrogateOfSeveralValues() {
    evaluator.eval("SeedRandom(4)");
    evaluator.eval("s = SystemModelSurrogateTrain(\"Decay\", <|\"ParameterValues\"->"
        + "{a->Interval({1,2})}, \"InitialValues\"->{x->Interval({1,3})}, "
        + "\"SimulationInterval\"->1, \"SimulationCount\"->60|>, ValidationSet->{2,Scaled(0.2)})");
    checkNear("SystemModelSimulate(s, <|\"ParameterValues\"->{a->1.5}, \"InitialValues\"->"
        + "{\"x\"->2.0}|>)[\"x\", 1.0]", "2*Exp(-1.5)", 1.0e-4);
    for (String specification : new String[] {"<||>", "<|\"ParameterValues\"->{a->{1,2}}|>",
        "<|\"ParameterValues\"->{a->Table(1,{20})}|>"}) {
      check("Head(SystemModelSurrogateTrain(\"Decay\", " + specification + "))",
          "SystemModelSurrogateTrain");
    }
  }

  // ------------------------------------------------------------------------- the controller

  @Test
  public void testController() {
    evaluator.eval("plant = TransferFunctionModel({{1/(s+1)}}, s)");
    // 1/(s+1) with the gain 3 is 3/(s+4)
    check("ConnectSystemModelController(\"P\", plant, 3)", "SystemModel(P)");
    checkNear("SystemModelSimulate(\"P\", 2, <|\"Inputs\"->{\"ref\"->1, \"ctrlDist\"->0, "
        + "\"sensNoise\"->0}|>)[\"out\", 2.0]", "3/4*(1-Exp(-8))", 1.0e-6);
    checkNear("SystemModelSimulate(\"P\", 2, <|\"Inputs\"->{\"ref\"->0, \"ctrlDist\"->1, "
        + "\"sensNoise\"->1}|>)[\"out\", 2.0]", "(1-3)/4*(1-Exp(-8))", 1.0e-6);
    // an integral part leaves no error
    evaluator.eval("ConnectSystemModelController(\"PI\", plant, "
        + "TransferFunctionModel({{4+4/s}}, s))");
    checkNear("SystemModelSimulate(\"PI\", 3, <|\"Inputs\"->{\"ref\"->1, \"ctrlDist\"->0, "
        + "\"sensNoise\"->0}|>)[\"out\", 3.0]", "1-Exp(-12)", 1.0e-6);
    evaluator.eval("ConnectSystemModelController(\"FF\", plant, SystemsModelControllerData("
        + "<|\"Feedback\"->3, \"Feedforward\"->4|>))");
    checkNear("SystemModelSimulate(\"FF\", 2, <|\"Inputs\"->{\"ref\"->1, \"ctrlDist\"->0, "
        + "\"sensNoise\"->0}|>)[\"out\", 2.0]", "1-Exp(-8)", 1.0e-6);
  }

  /** The new models don't replace others, and aren't mixed up with them. */
  @Test
  public void testControllerNames() {
    evaluator.eval("CreateSystemModel(\"ControlSystem\", {x'(t)==-100*x(t)+u(t), x(0)==0, "
        + "y(t)==x(t)}, t, {Element(u,\"Modelica.Blocks.Interfaces.RealInput\"), "
        + "Element(y,\"Modelica.Blocks.Interfaces.RealOutput\")})");
    check("ConnectSystemModelController(\"Loop1\", TransferFunctionModel({{1/(s+1)}},s), 3)",
        "SystemModel(Loop1)");
    checkNear("SystemModelSimulate(\"Loop1\", 5, <|\"Inputs\"->{\"ref\"->1, "
        + "\"ctrlDist\"->0, \"sensNoise\"->0}|>)[\"out\", 5.0]", "0.75", 1.0e-5);
    // a loop can't be a component of itself
    check("Head(ConnectSystemModelController(\"ControlSystem\", \"ControlSystem\", 3))",
        "ConnectSystemModelController");
    check("Head(ConnectSystemModelController(\"ControlSystem\", \"Loop1\", "
        + "SystemsModelControllerData("
        + "<|\"Feedback\"->3, \"FeedbackInput\"->{1}|>)))", "SystemModel");
    check("Head(ConnectSystemModelController(\"Loop1_plant\", \"Loop1\", "
        + "SystemsModelControllerData("
        + "<|\"Feedback\"->3, \"FeedbackInput\"->{1}|>)))", "ConnectSystemModelController");
    // a call which fails leaves nothing behind
    evaluator.eval("loaded = SystemModels()");
    check("Head(ConnectSystemModelController(\"Loop2\", TransferFunctionModel({{1/(s+1)}},s), "
        + "{{1,2,3}}))", "ConnectSystemModelController");
    check("SystemModels() === loaded", "True");
  }

  @Test
  public void testStateFeedback() {
    evaluator.eval("CreateSystemModel(\"Double\", {x'(t)==v(t), v'(t)==u(t), x(0)==1, v(0)==0}, "
        + "t, {Element(u, \"Modelica.Blocks.Interfaces.RealInput\")})");
    // the poles are at -1
    evaluator.eval("ConnectSystemModelController(\"SF\", \"Double\", {{1,2}})");
    checkNear("SystemModelSimulate(\"SF\", 2, <|\"Inputs\"->{\"ref\"->0, \"ctrlDist\"->0}|>)"
        + "[\"plant.x\", 2.0]", "3*Exp(-2)", 1.0e-6);
    for (String controller : new String[] {"{{1,2,3}}", "3", "\"nix\"",
        "SystemsModelControllerData(<|\"Foo\"->1|>)"}) {
      check("Head(ConnectSystemModelController(\"Bad\", \"Double\", " + controller + "))",
          "ConnectSystemModelController");
    }
    check("SystemModels(\"Bad*\")", "{}");
  }

  // --------------------------------------------------------------------------- the lifetime

  @Test
  public void testReliability() {
    evaluator.eval("CreateSystemModel(\"Pump\", {p'(t)==1}, t)");
    evaluator.eval("CreateSystemModel(\"Valve\", {p'(t)==1}, t)");
    evaluator.eval("ConnectSystemModelComponents(\"Station\", {Element(\"p1\",\"Pump\"), "
        + "Element(\"p2\",\"Pump\"), Element(\"v\",\"Valve\")}, {})");
    check("SystemModelReliability(\"Station\")", "Missing(NotAvailable)");
    evaluator.eval("SetSystemModel(\"Pump\", {\"Reliability\"->ExponentialDistribution(1/2)})");
    check("SystemModelReliability(\"Pump\")", "ExponentialDistribution(1/2)");
    evaluator.eval("SetSystemModel(\"Station\", {\"Reliability\"->(\"p1\"||\"p2\")&&\"v\", "
        + "\"ComponentReliability\"->{\"v\"->ExponentialDistribution(1)}})");
    // 2/(1/2+1) - 1/(1+1)
    check("Mean(SystemModelReliability(\"Station\"))", "5/6");
    check("SystemModelReliability(\"Station\", \"Components\")", "{p1,p2,v}");
    check("StructuralImportance(SystemModelReliability(\"Station\"))", "{1/4,1/4,3/4}");
    check("Last(SystemModelReliability(\"Station\", \"ComponentRules\"))",
        "v->ExponentialDistribution(1)");
    // the source code keeps the distributions
    evaluator.eval("src = SystemModel(\"Station\")[\"ModelicaString\"]; "
        + "DeleteObject(SystemModel(\"Station\"))");
    check("ImportString(src, \"MO\")", "SystemModel(Station)");
    check("Mean(SystemModelReliability(\"Station\"))", "5/6");
    evaluator.eval("SetSystemModel(\"Pump\", {\"Reliability\"->None})");
    check("Head(SystemModelReliability(\"Station\"))", "SystemModelReliability");
  }

  /** Only the lifetime of the whole model can be a condition. */
  @Test
  public void testLifetimeOfComponent() {
    evaluator.eval("CreateSystemModel(\"Part\", {p'(t)==1}, t); "
        + "SetSystemModel(\"Part\", {\"Reliability\"->ExponentialDistribution(1)})");
    evaluator.eval("ConnectSystemModelComponents(\"Two\", {Element(\"a\",\"Part\"), "
        + "Element(\"b\",\"Part\")}, {})");
    check("Head(SetSystemModel(\"Two\", {\"ComponentReliability\"->{\"a\"->(\"b\"&&\"b\")}}))",
        "SetSystemModel");
    load("Two2", "model Two2 Part a; Part b; annotation(__Symja("
        + "componentReliability(a = \\\"And[a, b]\\\"), reliability = \\\"Or[a, b]\\\")); end Two2;");
    check("Head(SystemModelReliability(\"Two2\"))", "SystemModelReliability");
  }

  /** The text of a file isn't evaluated unless it is a distribution. */
  @Test
  public void testReliabilityOfOtherText() {
    evaluator.eval("calls = 0; f(x_) := (calls = calls+1; ExponentialDistribution(1))");
    for (String text : new String[] {"f[1]", "Set[calls, 1]", "ExponentialDistribution[f[1]]",
        "Get[1]", "ExponentialDistribution[", "calls = 1", "Print[1]"}) {
      check("Head(SystemModelReliability(ImportString(\"model Evil\\n  Real x;\\nequation\\n"
          + "  der(x) = 1;\\n  annotation(__Symja(reliability = \\\"" + text
          + "\\\"));\\nend Evil;\", \"MO\")))", "SystemModelReliability");
      check("calls", "0");
    }
    check("Head(SetSystemModel(\"Decay\", {\"Reliability\"->g(1)}))", "SetSystemModel");
  }

  // --------------------------------------------------------------------------- the examples

  @Test
  public void testExamples() {
    check("SystemModelExamples(\"Models\", \"*Pend*\")", "{SystemModel(ExampleModels.Pendulum)}");
    check("SystemModelExamples() === SystemModelExamples(\"Models\")", "True");
    for (String name : ExampleModels.names()) {
      assertTrue(ExampleModels.load(name).isParsed(), name);
      check("Head(SystemModelSimulate(\"" + name + "\", " //
          + "SystemModelProgressReporting->None))", "SystemModelSimulationData");
    }
    // the energy of the pendulum becomes less, the parts of the population keep their sum
    checkNear("Total(SystemModelSimulate(\"ExampleModels.Epidemic\")[{\"s\",\"i\",\"r\"}, 50.0])",
        "1", 1.0e-6);
  }

  /** An example doesn't hide a model of the user with the same short name. */
  @Test
  public void testNamesOfExamples() {
    load("Lib.Pendulum", "within Lib; model Pendulum Real q(start=1); equation der(q) = -q; "
        + "end Pendulum;");
    check("SystemModel(\"Pendulum\")", "SystemModel(Lib.Pendulum)");
    evaluator.eval("SystemModelExamples(\"Models\")");
    evaluator.eval("SystemModelSimulate(\"ExampleModels.Pendulum\", 1)");
    check("SystemModel(\"Pendulum\")", "SystemModel(Lib.Pendulum)");
    checkNear("SystemModelSimulate(\"Pendulum\", 1)[\"q\", 1.0]", "Exp(-1.0)", 1.0e-6);
  }

  // --------------------------------------------------------------- nonlinear systems and PID

  /** The operating value of an input is its start value. */
  @Test
  public void testOperatingValueOfInput() {
    evaluator.eval("CreateSystemModel(\"Flow\", "
        + "NonlinearStateSpaceModel({{-v+u^2}, {v}}, {{v,9}}, {{u,3}}))");
    check("FindSystemModelEquilibrium(\"Flow\")", //
        "{{{x_1,9}},{{u,3}},{{y,9}}}");
    check("SystemModelLinearize(\"Flow\")", //
        "StateSpaceModel({{{-1}},{{6}},{{1}},{{0}}},{{x_1,9}},{{u,3}},{{y,9}})");
  }

  @Test
  public void testNonlinearSystem() {
    evaluator.eval("CreateSystemModel(\"Pendulum\", NonlinearStateSpaceModel("
        + "{{w, -k*Sin(a)-w+u}, {a}}, {{a,1},w}, {u}), <|\"ParameterValues\"->{k->2}|>)");
    checkNear("SystemModelSimulate(\"Pendulum\", {\"y\"}, 3)[\"y\"][2.0]",
        "OutputResponse(NonlinearStateSpaceModel({{w, -2*Sin(a)-w+u}, {a}}, {{a,1},w}, {u}), 0, "
            + "{t,0,3}) /. t->2.0", 1.0e-5);
    // the inputs keep their name although the system has a variable of this name
    check("SystemModel(\"Pendulum\")[\"InputVariables\"]", "{u}");
    check("TransferFunctionModel(SystemModelLinearize(NonlinearStateSpaceModel("
        + "{{w, -Sin(a)-w+u}, {a}}, {a,w}, {u})), s)", "TransferFunctionModel({{{1}},1+s+s^2},s)");
    check("CreateSystemModel(\"Rate\", AffineStateSpaceModel({{-p}, {{1,p}}, {2*p}}, {p}))",
        "SystemModel(Rate)");
    check("SystemModel(\"Rate\")[\"InputVariables\"]", "{u_1,u_2}");
  }

  @Test
  public void testTunedController() {
    evaluator.eval("g = TransferFunctionModel(1/(s+1)^3, s)");
    evaluator.eval("loop1 = ConnectSystemModelController(g, PIDTune(g, \"PI\", \"PIDData\"))");
    // the integral part removes the error
    checkNear("SystemModelSimulate(loop1, {\"out\"}, 60, "
        + "<|\"Inputs\"->{\"ref\"->(1&)}|>)[\"out\"][60]", "1", 1.0e-3);
    checkNear("SystemModelSimulate(loop1, {\"out\"}, 5, "
        + "<|\"Inputs\"->{\"ref\"->(1&)}|>)[\"out\"][2.0]",
        "OutputResponse(PIDTune(g, \"PI\", \"ReferenceOutput\"), 1, {t,0,5}) /. t->2.0", 1.0e-4);
    // the derivative of a controller needs a filter
    check("Head(Quiet(ConnectSystemModelController(g, PIDTune(g, \"PID\"))))",
        "ConnectSystemModelController");
    checkNear("SystemModelSimulate(ConnectSystemModelController(g, PIDTune(g, \"PIDF\")), "
        + "{\"out\"}, 30, <|\"Inputs\"->{\"ref\"->1}|>)[\"out\"][30]", "1", 1.0e-3);
  }
}
