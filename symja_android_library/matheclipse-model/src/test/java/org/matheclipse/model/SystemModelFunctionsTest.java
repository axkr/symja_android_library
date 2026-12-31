package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;

/** <code>CreateSystemModel</code>, <code>SystemModel</code> and the related functions. */
public class SystemModelFunctionsTest {

  static {
    F.initSymja();
    ModelInit.init();
  }

  /** Each test has its own session, and so its own models. */
  private final ExprEvaluator evaluator = new ExprEvaluator(true, (short) 100);

  private void check(String input, String expected) {
    assertEquals(expected, evaluator.eval(input).toString());
  }

  private void oscillator() {
    check(
        "m = CreateSystemModel(\"Lib.Osc\", {x''(t)+d*x'(t)+k*x(t)==0, x(0)==1, x'(0)==0}, t, "
            + "<|\"ParameterValues\"->{d->0.5,k->4}, \"SimulationSettings\"->{\"StopTime\"->10}|>)", //
        "SystemModel(Lib.Osc)");
  }

  @Test
  public void testProperties() {
    oscillator();
    check("m[\"ModelicaString\"]", //
        """
            within Lib;
            model Osc
              parameter Real k = 4;
              parameter Real d = 0.5;
              Real x(start = 1, fixed = true);
              Real x_der(start = 0, fixed = true);
            equation
              der(x) = x_der;
              k*x + d*x_der + der(x_der) = 0;
              annotation(experiment(StopTime = 10));
            end Osc;
            """);
    check("m[\"ModelicaDisplay\"] === Cell(m[\"ModelicaString\"], \"Program\")", "True");
    check("m[\"ModelName\"]", "Lib.Osc");
    check("m[\"Balanced\"]", "True");
    check("m[\"SystemEquations\"]", //
        "{x'(t)==x_der(t),k*x(t)+d*x_der(t)+x_der'(t)==0}");
    check("m[\"SystemEquations\", tau]", //
        "{x'(tau)==x_der(tau),k*x(tau)+d*x_der(tau)+x_der'(tau)==0}");
    check("m[\"InitialEquations\"]", "{x(0)==1,x_der(0)==0}");
    check("m[\"StateVariables\"]", "{x,x_der}");
    check("m[\"ParameterValues\"]", "{k->4,d->0.5}");
    check("m[{\"ParameterValues\", \"d*\"}]", "{d->0.5}");
    check("m[\"SimulationSettings\"]", "{StopTime->10}");
    check("SystemModel(m, \"InitialValues\")", "{x->1,x_der->0}");
    check("m[\"PropertyAssociation\"][\"ModelName\"]", "Lib.Osc");
    check("Length(m[\"Properties\"]) == Length(m[\"PropertyAssociation\"]) + 1", "True");
  }

  @Test
  public void testUnknownNames() {
    check("SystemModel(\"Nothing\")", "SystemModel(Nothing)");
    check("SystemModel(\"Nothing\")[\"ModelName\"]", "SystemModel(Nothing)[ModelName]");
    oscillator();
    check("m[\"Colour\"]", "SystemModel(Lib.Osc)[Colour]");
    // a short name of one model
    check("SystemModel(\"Osc\")", "SystemModel(Lib.Osc)");
    check("CreateSystemModel(\"Other.Osc\", {y'(t)==1}, t)", "SystemModel(Other.Osc)");
    check("SystemModel(\"Osc\")", "SystemModel(Osc)");
  }

  @Test
  public void testCreateSystemModel() {
    check("CreateSystemModel({x'(t)==-x(t)}, t)", "SystemModel(Model1)");
    check("CreateSystemModel(x'(t)==-x(t), t)", "SystemModel(Model2)");
  }

  @Test
  public void testStringKeys() {
    // a string is the Modelica name
    check("n = CreateSystemModel(\"N\", {x'(t)==-a*x(t)}, t, "
        + "<|\"ParameterValues\"->{\"a\"->3}, \"InitialValues\"->{\"x\"->2}|>)", //
        "SystemModel(N)");
    check("n[\"ParameterValues\"]", "{a->3}");
    check("n[\"InitialValues\"]", "{x->2}");
  }

  @Test
  public void testCreateSystemModelRejects() {
    check("CreateSystemModel(5, t)", "CreateSystemModel(5,t)");
    check("CreateSystemModel(\"end\", {x'(t)==1}, t)", "CreateSystemModel(end,{x'(t)==1},t)");
    check("CreateSystemModel({x'(t)==f(x(t),y)}, t)", "CreateSystemModel({x'(t)==f(x(t),y)},t)");
    check("CreateSystemModel({x'(t)==1}, t, <|\"Colour\"->1|>)", //
        "CreateSystemModel({x'(t)==1},t,<|Colour->1|>)");
    check("CreateSystemModel({x'(t)==1}, t, <||>, 7)", //
        "CreateSystemModel({x'(t)==1},t,<||>,7)");
    // no model is left behind
    check("SystemModels()", "{}");
  }

  @Test
  public void testControlSystem() {
    check("s = CreateSystemModel(\"S\", TransferFunctionModel({{{1}},s^2+s+1},s))", //
        "SystemModel(S)");
    check("s[\"InputVariables\"]", "{u}");
    check("s[\"OutputVariables\"]", "{y}");
    check("s[\"SystemEquations\"]", //
        "{x_1'(t)==x_2(t),x_2'(t)==u(t)-x_1(t)-x_2(t),y(t)==x_1(t)}");
  }

  @Test
  public void testEvents() {
    check("b = CreateSystemModel({v'(t)==-9.81, h'(t)==v(t), h(0)==10, v(0)==0, "
        + "WhenEvent(h(t)<=0, v(t)->-0.8*v(t))}, t)", "SystemModel(Model1)");
    check("b[\"SystemEquations\"]", //
        "{v'(t)==-9.81,h'(t)==v(t),WhenEvent(h(t)<=0,v(t)->-0.8*v(t))}");
    check("c = CreateSystemModel({x'(t)==-x(t), n(0)==0, WhenEvent(Mod(t,2)==0, n(t)->n(t)+1)}, t,"
        + "<|\"DiscreteVariables\"->{n}|>)", "SystemModel(Model2)");
    check("c[\"SystemEquations\"]", //
        "{x'(t)==-x(t),WhenEvent(Mod(t,2)==0,n(t)->1+n(t))}");
    check("c[\"DiscreteVariables\"]", "{n}");
    check("c[\"StateVariables\"]", "{x}");
  }

  @Test
  public void testCreateDataSystemModel() {
    check("d = CreateDataSystemModel(\"D\", {{0,1},{1,3},{2,2}})", "SystemModel(D)");
    check("d[\"ModelicaString\"]", //
        """
            model D
              Modelica.Blocks.Interfaces.RealOutput y;
              Modelica.Blocks.Sources.CombiTimeTable data(table = [0.0, 1.0; 1.0, 3.0; 2.0, 2.0], \
            smoothness = Modelica.Blocks.Types.Smoothness.LinearSegments, \
            extrapolation = Modelica.Blocks.Types.Extrapolation.HoldLastPoint);
            equation
              y = data.y[1];
            end D;
            """);
    check("CreateDataSystemModel(\"E\", {1,4,9}, SamplingPeriod->0.5, InterpolationOrder->0)", //
        "SystemModel(E)");
    check("SystemModel(\"E\")[\"ParameterValues\"][[1;;2]]", //
        "{data.table->{{0.0,1.0},{0.5,4.0},{1.0,9.0}},"
            + "data.smoothness->Modelica.Blocks.Types.Smoothness.ConstantSegments}");
    check("CreateDataSystemModel(\"T\", TimeSeries({{0,1},{1,2}}))", "SystemModel(T)");
    check("SystemModel(\"T\")[\"ParameterValues\"][[1]]", "data.table->{{0.0,1.0},{1.0,2.0}}");
    check("CreateDataSystemModel(\"F\", #^2&, 0, 1, SamplingPeriod->0.5)", "SystemModel(F)");
    check("SystemModel(\"F\")[\"ParameterValues\"][[1]]", //
        "data.table->{{0.0,0.0},{0.5,0.25},{1.0,1.0}}");
    check("CreateDataSystemModel(\"G\", Interpolation({{0,1},{1,2},{2,5},{3,1}}))", //
        "SystemModel(G)");
    check("SystemModel(\"G\")[\"ParameterValues\"][[1]]", //
        "data.table->{{0.0,1.0},{1.0,2.0},{2.0,5.0},{3.0,1.0}}");
  }

  @Test
  public void testDataOfAnArgument() {
    check("CreateDataSystemModel(\"C\", {{0,1},{1,3}}, \"1D\")", "SystemModel(C)");
    check("SystemModel(\"C\")[\"Components\"]", //
        "{data∈Modelica.Blocks.Tables.CombiTable1Ds}");
    check("SystemModel(\"C\")[\"InputVariables\"]", "{u}");
  }

  @Test
  public void testCreateDataSystemModelRejects() {
    check("CreateDataSystemModel({{0,1},{1,a}})", "CreateDataSystemModel({{0,1},{1,a}})");
    check("CreateDataSystemModel({{1,2},{0,3}})", "CreateDataSystemModel({{1,2},{0,3}})");
    check("CreateDataSystemModel({{0,1},{1,2}}, \"2D\")", //
        "CreateDataSystemModel({{0,1},{1,2}},2D)");
    check("CreateDataSystemModel(Sin, 0, 1, SamplingPeriod->1/10^9)", //
        "CreateDataSystemModel(Sin,0,1,SamplingPeriod->1/1000000000)");
  }

  @Test
  public void testConnectSystemModelComponents() {
    check("CreateSystemModel(\"Lib.Src\", {x'(t)==1}, t)", "SystemModel(Lib.Src)");
    check("c = ConnectSystemModelComponents(\"Net\", "
        + "{\"src\" ∈ SystemModel(\"Src\"), \"g\" ∈ \"Modelica.Blocks.Math.Gain\"}, "
        + "{\"src.x\"->\"g.u\"}, <|\"ParameterValues\"->{\"g.k\"->3}|>)", //
        "SystemModel(Net)");
    check("c[\"ModelicaString\"]", //
        """
            model Net
              Lib.Src src;
              Modelica.Blocks.Math.Gain g(k = 3);
            equation
              connect(src.x, g.u);
            end Net;
            """);
    check("c[\"Components\"]", "{src∈Lib.Src,g∈Modelica.Blocks.Math.Gain}");
    check("c[\"Connections\"]", "{src.x->g.u}");
    check("c[\"ParameterValues\"]", "{g.k->3}");
    // that depends on the models of the components
    check("c[\"Balanced\"]", "Missing(NotAvailable)");
    check("ConnectSystemModelComponents({\"a\" ∈ \"A\"}, {\"a.x\"->\"b.x\"})", //
        "ConnectSystemModelComponents({a∈A},{a.x->b.x})");
  }

  @Test
  public void testSetSystemModel() {
    oscillator();
    check("SetSystemModel(m, {\"k\"->25, \"x\"->3})", "SystemModel(Lib.Osc)");
    check("m[\"ParameterValues\"]", "{k->25,d->0.5}");
    check("m[\"InitialValues\"]", "{x->3,x_der->0}");
    check("SetSystemModel(m, <|\"SimulationSettings\"->{\"InterpolationPoints\"->5}|>)", //
        "SystemModel(Lib.Osc)");
    check("m[\"SimulationSettings\"]", "{StopTime->10,StepSize->2.0}");
    check("SetSystemModel(m, {\"qq\"->3})", "SetSystemModel(SystemModel(Lib.Osc),{qq->3})");
  }

  @Test
  public void testRename() {
    oscillator();
    check("SetSystemModel(m, \"ModelName\"->\"Swing\")", "SystemModel(Swing)");
    check("m", "SystemModel(Swing)");
    check("SystemModel(\"Lib.Osc\")", "SystemModel(Swing)");
    check("SystemModels()", "{SystemModel(Swing)}");
    check("SetSystemModel(m, \"ModelName\"->\"Lib.Osc\")", "SystemModel(Lib.Osc)");
    check("SystemModel(\"Swing\")", "SystemModel(Lib.Osc)");
    check("CreateSystemModel(\"A\", {x'(t)==1}, t)", "SystemModel(A)");
    check("SetSystemModel(m, \"ModelName\"->\"A\")", //
        "SetSystemModel(SystemModel(Lib.Osc),ModelName->A)");
  }

  @Test
  public void testChangedCopy() {
    oscillator();
    check("c = SystemModel(m, <|\"ParameterValues\"->{k->9}|>)", "SystemModel(Model1)");
    check("{m[\"ParameterValues\"], c[\"ParameterValues\"]}", "{{k->4,d->0.5},{k->9,d->0.5}}");
    check("SystemModel(m, {\"ModelName\"->\"Copy\", \"Description\"->\"a copy\"})", //
        "SystemModel(Copy)");
    check("SystemModel(\"Copy\")[\"Description\"]", "a copy");
  }

  @Test
  public void testSystemModelsAndDeleteObject() {
    oscillator();
    check("CreateSystemModel(\"Rest\", {x'(t)==0}, t)", "SystemModel(Rest)");
    check("SystemModels()", "{SystemModel(Lib.Osc),SystemModel(Rest)}");
    check("SystemModels(\"Lib.*\")", "{SystemModel(Lib.Osc)}");
    check("SystemModels(__, \"block\")", "{}");
    check("DeleteObject(SystemModel(\"Rest\"))", "True");
    check("DeleteObject(SystemModel(\"Rest\"))", "$Failed");
    check("SystemModels()", "{SystemModel(Lib.Osc)}");
  }

  @Test
  public void testRoundTrip() {
    oscillator();
    check("src = ExportString(m, \"MO\"); src === m[\"ModelicaString\"]", "True");
    check("p = m[\"PropertyAssociation\"]; DeleteObject(m)", "True");
    check("ImportString(src, \"MO\")", "SystemModel(Lib.Osc)");
    check("m[\"PropertyAssociation\"] === p", "True");
    // written again, not copied
    check("SetSystemModel(m, \"k\"->4); m[\"ModelicaString\"] === src", "True");
  }

  private void checkImport(String source, String property, String expected) {
    evaluator.eval(F.Set(F.symbol("src", evaluator.getEvalEngine()), F.stringx(source)));
    check("imported = ImportString(src, \"MO\"); imported[\"" + property + "\"]", expected);
  }

  @Test
  public void testImport() {
    String source = """
        within Electric.Parts;
        // the source of a circuit
        model Rc "a circuit"
          extends Base;
          parameter Real c(min = 0, unit = "F") = 1e-3 "capacity";
          Resistor r(R = 2*c) annotation(Placement(a = 1));
        equation
          connect(r.p, r.n) annotation(Line(points = {{1, 2}}));
          annotation(experiment(StartTime = 1, StopTime = 5), Icon(a(b = 2)));
        end Rc;
        """;
    // the source code is kept as it is
    checkImport(source, "ModelicaString", source);
    check("imported", "SystemModel(Electric.Parts.Rc)");
    check("imported[\"Description\"]", "a circuit");
    check("imported[\"ExtendsModels\"]", "{Base}");
    check("imported[\"ParameterValues\"]", "{c->0.001,r.R->2*c}");
    check("imported[\"SimulationSettings\"]", "{StartTime->1,StopTime->5}");
    check("SetSystemModel(imported, {\"r.R\"->7}); imported[\"ParameterValues\"]", //
        "{c->0.001,r.R->7}");
  }

  @Test
  public void testImportExpressions() {
    checkImport("model V Real y; equation "
        + "y = if time < 1 then -2^3 elseif time < 2 then atan2(y, 2) else Modelica.Constants.pi; "
        + "end V;", "SystemEquations", //
        "{y(t)==Piecewise({{-8,t<1},{ArcTan(2,y(t)),t<2}},Pi)}");
    checkImport("model V Boolean b(start = false); equation when time > 1 then b = true; "
        + "elsewhen {time > 2, time > 3} then b = false; terminate(\"end\"); end when; end V;", //
        "SystemEquations", //
        "{WhenEvent(t>1,b(t)->True),WhenEvent(t>2||t>3,{b(t)->False,StopIntegration})}");
    // a long sum isn't a deep expression
    checkImport("model V Real y; equation y = 1" + "+time".repeat(9000) + "; end V;",
        "SystemEquations", "{y(t)==1+9000*t}");
    checkImport("model V Real y; equation y = .5*Modelica.Math.cos(noEvent(time)); end V;",
        "SystemEquations", "{y(t)==0.5*Cos(t)}");
    // a function without a Symja form
    checkImport("model V Real y; equation y = A.foo(3, b = 2); end V;", "SystemEquations", //
        "Missing(NotAvailable)");
    check("imported[\"SystemVariables\"]", "{y}");
    check("SetSystemModel(imported, \"y\"->2); imported[\"ModelicaString\"]", //
        """
            model V
              Real y(start = 2);
            equation
              y = A.foo(3, b = 2);
            end V;
            """);
  }

  @Test
  public void testImportNames() {
    // the relaxed syntax doesn't distinguish Vc and vc, and t is no time here
    checkImport("model V Real Vc; Real vc; Real t; equation der(Vc) = 2*vc; vc = 1; t = time; "
        + "end V;", "SystemEquations", "{Vc'(time)==2*vc(time),vc(time)==1,t(time)==time}");
    check("imported[\"StateVariables\"]", "{Vc}");
    check("imported[\"AlgebraicVariables\"]", "{vc,t}");
    check("imported[\"StateVariables\"] === imported[\"StateVariables\"]", "True");
  }

  @Test
  public void testImportUnsupportedElements() {
    String source = "model B operator O function f end f; end O; Real x; equation x = 1; end B;";
    checkImport(source, "ModelicaString", source);
    check("imported[\"SystemEquations\"]", "Missing(NotAvailable)");
    check("imported[\"Balanced\"]", "Missing(NotAvailable)");
    check("ExportString(imported, \"MO\") === src", "True");
    // the word would be lost
    check("SetSystemModel(imported, \"Description\"->\"b\")", //
        "SetSystemModel(SystemModel(B),Description->b)");
    checkImport("package P model V end V; end P;", "Specialization", "package");
    // an expression which is nested too deeply doesn't exhaust the stack
    checkImport("model D Real x; equation x = " + "(".repeat(20000) + "1" + ")".repeat(20000)
        + "; end D;", "Balanced", "Missing(NotAvailable)");
  }

  @Test
  public void testNoModelicaSource() {
    check("ImportString(\"\", \"MO\")", "$Failed");
    check("ImportString(\"nonsense\", \"MO\")", "$Failed");
    check("ImportString(\"model V\", \"MO\")", "$Failed");
    check("ExportString(x+y, \"MO\")", "ExportString(x+y,MO)");
  }

  @Test
  public void testInitialValueOfDerivative() {
    check("m = CreateSystemModel({x''(t)==-x(t)}, t, <|\"InitialValues\"->{x(t)->1, x'(t)->3}|>)", //
        "SystemModel(Model1)");
    check("m[\"InitialValues\"]", "{x->1,x_der->3}");
    check("Head(CreateSystemModel({x''(t)==-x(t)}, t, <|\"InitialValues\"->{x''(t)->3}|>))", //
        "CreateSystemModel");
    check("Head(CreateSystemModel({x'(t)==-k*x(t)}, t, <|\"ParameterValues\"->{k'(t)->3}|>))", //
        "CreateSystemModel");
  }

  @Test
  public void testTruthValuesHaveTheTypeBoolean() {
    check("CreateSystemModel(\"B\", {x'(t)==If(act(t),1,-1), x(0)==0, act(0)==True, "
        + "low(t)==(x(t)<1/2), same(t)==low(t), WhenEvent(x(t)>1, act(t)->False)}, t)[\"ModelicaString\"]", //
        """
            model B
              Real x(start = 0, fixed = true);
              discrete Boolean act(start = true, fixed = true);
              Boolean low;
              Boolean same;
            equation
              der(x) = if act then 1 else -1;
              low = x < 1/2;
              same = low;
              when x > 1 then
                act = false;
              end when;
            end B;
            """);
    check("SystemModelSimulate(\"B\", 2)[\"act\", {0.5, 1.5}]", "{True,False}");
    check("Head(CreateSystemModel({x'(t)==If(act(t),1,-1), act(0)==1, "
        + "WhenEvent(x(t)>1, act(t)->False)}, t))", "CreateSystemModel");
  }

  @Test
  public void testNamesOfParameters() {
    // keywords of Modelica get an underscore
    check("CreateSystemModel(\"K\", {x'(t)==-loop*x(t)+flow*Subscript(k,1)}, t, "
        + "<|\"ParameterValues\"->{loop->1, flow->2, Subscript(k,1)->1}|>)", "SystemModel(K)");
    check("SetSystemModel(\"K\", {flow->5, Subscript(k,1)->7, loop->2*flow})[\"ParameterValues\"]", //
        "{flow_->5,k_1->7,loop_->2*flow_}");
    check("SystemModel(\"K\", {flow->6})[\"ParameterValues\"]", "{flow_->6,k_1->7,loop_->2*flow_}");
    check("SystemModelSimulate(\"K\", 1, <|\"ParameterValues\"->{Subscript(k,1)->3}|>)"
        + "[\"ParameterValues\"]", "{flow_->5.0,k_1->3.0,loop_->10.0}");
    check("SetSystemModel(\"K\", {nope->5})", "SetSystemModel(K,{nope->5})");
  }

  @Test
  public void testUnequalComparesAllPairs() {
    check("CreateSystemModel({y(t)==If(Unequal(x(t),a,b),1,2), x'(t)==1}, t)[\"ModelicaString\"]"
        + " // StringContainsQ(#, \"x <> a and x <> b and a <> b\")&", "True");
  }

  @Test
  public void testSpacesInNames() {
    check("ImportString(\"model W Real y [ 2 ]; Real x(start = 1, fixed = true); equation "
        + "der( x ) = -x; y[ 1 ] = x; y [2] = 2 * y [ 1 ]; end W;\", \"MO\")", "SystemModel(W)");
    check("SystemModelSimulate(\"W\", 1)[\"y\", 0.0]", "{1.0,2.0}");
  }
}
