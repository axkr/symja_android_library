package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;

/** Physical connectors, the components of the library, packages and <code>if</code> equations. */
public class SystemModelLibraryTest {

  static {
    F.initSymja();
    ModelInit.init();
  }

  private final ExprEvaluator evaluator = new ExprEvaluator(true, (short) 100);

  private static final String ANALOG = "Modelica.Electrical.Analog.";
  private static final String ROTATIONAL = "Modelica.Mechanics.Rotational.";
  private static final String TRANSLATIONAL = "Modelica.Mechanics.Translational.";
  private static final String THERMAL = "Modelica.Thermal.HeatTransfer.";

  private void check(String input, String expected) {
    assertEquals(expected, evaluator.eval(input).toString());
  }

  /** Load Modelica source code in which <code>'</code> stands for <code>"</code>. */
  private IExpr load(String source) {
    return evaluator.eval(F.binaryAST2(S.ImportString,
        F.stringx(source.replace('\'', '"')), F.stringx("MO")));
  }

  /** Check the values of variables at a time in a simulation up to the time 3. */
  private void checkValues(String model, String variables, String time, String expected) {
    IExpr actual = evaluator.eval("N(SystemModelSimulate(\"" + model + "\", 3)[{\""
        + variables.replace(",", "\",\"") + "\"}, " + time + "])");
    double[] values = actual.toDoubleVector();
    assertTrue(values != null, actual.toString());
    double[] exact = evaluator.eval("N({" + expected + "})").toDoubleVector();
    assertEquals(exact.length, values.length);
    for (int i = 0; i < values.length; i++) {
      assertEquals(exact[i], values[i], 1.0e-5 * Math.max(1.0, Math.abs(exact[i])),
          variables.split(",")[i]);
    }
  }

  /** Check a part of the message for a model which can't be simulated. */
  private void checkError(String expected, String model) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    evaluator.getEvalEngine().setErrorPrintStream(new PrintStream(out, true));
    check("SystemModelSimulate(\"" + model + "\", 1)", "SystemModelSimulate(" + model + ",1)");
    assertTrue(out.toString().contains(expected), out.toString());
  }

  @Test
  public void testAllLibraryModelsAreRead() {
    for (SystemModel model : LibraryModels.models()) {
      assertTrue(model.isParsed(), model.name());
      assertEquals(LibraryModels.get(model.name()), model);
    }
    assertNull(LibraryModels.get("Modelica.Electrical.Analog.Basic.Unknown"));
    assertNull(LibraryModels.get("Resistor"));
    check("MemberQ(SystemModels(\"Modelica.*\"), SystemModel(\"" + ANALOG + "Basic.Resistor\"))",
        "True");
    // the models of the library aren't loaded ones
    check("SystemModels(\"*Resistor\")", "{}");
  }

  @Test
  public void testCircuit() {
    check("ConnectSystemModelComponents(\"RC\", {\"r\" \\[Element] \"" + ANALOG
        + "Basic.Resistor\", \"c\" \\[Element] \"" + ANALOG + "Basic.Capacitor\", "
        + "\"s\" \\[Element] \"" + ANALOG + "Sources.ConstantVoltage\", \"g\" \\[Element] \""
        + ANALOG + "Basic.Ground\"}, {\"s.p\"->\"r.p\", \"r.n\"->\"c.p\", \"c.n\"->\"s.n\", "
        + "\"s.n\"->\"g.p\"}, <|\"ParameterValues\"->{\"r.R\"->2,\"c.C\"->1/2,\"s.V\"->5}|>)",
        "SystemModel(RC)");
    checkValues("RC", "c.v,r.i,s.p.i,g.p.i", "2",
        "5*(1-Exp(-2)), 5/2*Exp(-2), -5/2*Exp(-2), 0");
  }

  @Test
  public void testCoupledAlgebraicEquations() {
    // a bridge has no series or parallel resistors
    load("model Bridge import B = " + ANALOG + "Basic; B.Resistor a(R=1), b(R=2), c(R=3), d(R=4), "
        + "e(R=5); " + ANALOG + "Sources.ConstantVoltage s(V=10); B.Ground g; "
        + "equation connect(s.p,a.p); connect(s.p,b.p); connect(a.n,c.p); connect(b.n,c.n); "
        + "connect(a.n,d.p); connect(b.n,e.p); connect(d.n,g.p); connect(e.n,g.p); "
        + "connect(s.n,g.p); end Bridge;");
    // (x-10)/1+x/4+(x-y)/3==0, (y-10)/2+y/5+(y-x)/3==0
    checkValues("Bridge", "a.n.v,b.n.v",
        "1", "480/61, 450/61");
  }

  @Test
  public void testConstraintBetweenStates() {
    load("model Parallel import B = " + ANALOG + "Basic; B.Capacitor a(C=1, v(start=1)), b(C=2); "
        + "B.Resistor r(R=3); B.Ground g; equation connect(a.p,b.p); connect(a.p,r.p); "
        + "connect(a.n,g.p); connect(b.n,g.p); connect(r.n,g.p); end Parallel;");
    checkValues("Parallel", "a.v,b.v,b.i", "2", "Exp(-2/9), Exp(-2/9), -2/9*Exp(-2/9)");

    load("model Gear import R = " + ROTATIONAL + "Components; R.Inertia a(J=1), "
        + "b(J=2, w(start=1, fixed=true), phi(fixed=true)); R.IdealGear g(ratio=3); " + ROTATIONAL
        + "Sources.ConstantTorque t(tau_constant=4); equation connect(t.flange,a.flange_a); "
        + "connect(a.flange_b,g.flange_a); connect(g.flange_b,b.flange_a); end Gear;");
    // (3*J1*3+J2)*b.a == 3*tau
    checkValues("Gear", "b.w,b.phi,a.w,a.a,g.flange_a.tau", "2",
        "1+24/11, 2+24/11, 3+72/11, 36/11, 4-36/11");
  }

  @Test
  public void testMotor() {
    load("model Motor import " + ANALOG.substring(0, ANALOG.length() - 1) + "; "
        + "Analog.Sources.ConstantVoltage u(V=10); Analog.Basic.Resistor r(R=2); "
        + "Analog.Basic.RotationalEMF e(k=0.5); Analog.Basic.Ground g; " + ROTATIONAL
        + "Components.Inertia j(J=0.25, w(start=0, fixed=true)); equation connect(u.p,r.p); "
        + "connect(r.n,e.p); connect(e.n,u.n); connect(g.p,u.n); connect(e.flange,j.flange_a); "
        + "end Motor;");
    checkValues("Motor", "j.w,r.i,e.tau", "2",
        "20*(1-Exp(-1)), 5*Exp(-1), -5/2*Exp(-1)");
  }

  @Test
  public void testMassSpringDamper() {
    load("model Osc import " + TRANSLATIONAL + "Components; Components.Mass m(m=2, L=0.5, "
        + "s(start=1, fixed=true), v(fixed=true)); Components.Spring c(c=8, s_rel0=0.25); "
        + "Components.Damper d(d=4); Components.Fixed f(s0=-0.5); equation "
        + "connect(f.flange,c.flange_a); connect(c.flange_b,m.flange_a); "
        + "connect(f.flange,d.flange_a); connect(d.flange_b,m.flange_a); end Osc;");
    // the equilibrium is at 0
    checkValues("Osc", "m.s,c.f", "1",
        "Exp(-1)*(Cos(Sqrt(3))+Sin(Sqrt(3))/Sqrt(3)), "
            + "8*Exp(-1)*(Cos(Sqrt(3))+Sin(Sqrt(3))/Sqrt(3))");
  }

  @Test
  public void testHeatTransfer() {
    load("model Heat import H = " + THERMAL + "Components; H.HeatCapacitor a(C=2, "
        + "T(start=400, fixed=true)), b(C=2, T(start=300, fixed=true)); H.ThermalConductor k(G=3); "
        + "equation connect(a.port,k.port_a); connect(k.port_b,b.port); end Heat;");
    checkValues("Heat", "a.T,b.T,k.Q_flow", "1/2",
        "350+50*Exp(-3/2), 350-50*Exp(-3/2), 300*Exp(-3/2)");
  }

  @Test
  public void testSignals() {
    load("model Signals import Modelica.Blocks; Blocks.Sources.Ramp r(height=4, duration=2, "
        + "startTime=0.5); Blocks.Math.Gain g(k=2); Blocks.Math.Add sum(k2=-1); "
        + "Blocks.Nonlinear.Limiter lim(uMax=3); Blocks.Continuous.Integrator int(y_start=1); "
        + "equation connect(r.y,g.u); connect(g.y,sum.u1); connect(r.y,sum.u2); "
        + "connect(sum.y,lim.u); connect(r.y,int.u); end Signals;");
    checkValues("Signals", "r.y,sum.y,lim.y,int.y", "1.5", "2, 2, 2, 2");
    checkValues("Signals", "r.y,sum.y,lim.y,int.y", "2.5", "4, 4, 3, 5");
  }

  @Test
  public void testConnectorsOfNestedModels() {
    // the connector of a model is connected on both sides, or not at all
    String source = "connector C Real e; flow Real f; end C; "
        + "partial model TwoC C a; C b; equation a.f + b.f = 0; end TwoC; "
        + "model Res extends TwoC; parameter Real r = 1; equation a.e - b.e = r*a.f; end Res; "
        + "model Pair C a, b, open; Res x, y(r=3); equation connect(a,x.a); connect(x.b,y.a); "
        + "connect(x.b,open); connect(b,y.b); end Pair; "
        + "model Fix C a; parameter Real e = 0; equation a.e = e; end Fix; "
        + "model Nest Pair p, q; Fix s(e=8), g; equation connect(s.a,p.a); connect(p.b,q.a); "
        + "connect(q.b,g.a); end Nest;";
    assertEquals(6, load(source).argSize());
    checkValues("Nest", "p.b.e,p.a.f,p.b.f,q.open.e,g.a.f,p.open.f", "1", "4, 1, -1, 3, 1, 0");
  }

  @Test
  public void testMessages() {
    String basic = ANALOG + "Basic.";
    load("model NoGround " + basic + "Capacitor c; " + basic + "Resistor r; equation "
        + "connect(c.p,r.p); connect(c.n,r.n); end NoGround;");
    checkError("follows from the other ones", "NoGround");
    load("model Mixed " + basic + "Resistor r; " + ROTATIONAL
        + "Components.Inertia j; equation connect(r.p,j.flange_a); end Mixed;");
    checkError("the connectors have different variables", "Mixed");
    load("model Part " + ANALOG + "Interfaces.OnePort p; end Part;");
    checkError("partial model", "Part");
    load("model Fin final parameter Real a=1; Real x=a; end Fin; model Fin2 Fin f(a=2); end Fin2;");
    checkError("the value of f.a can't be changed", "Fin2");
    load("model Missing " + basic + "Unknown p; end Missing;");
    checkError("isn't a loaded model", "Missing");
  }

  @Test
  public void testPackage() {
    load("package Plants type Level = Real(unit='m', start=0.5); partial model Base "
        + "parameter Real k = 1; Level h(fixed=true); protected Real inflow; "
        + "equation der(h) = -k*h + inflow; end Base; "
        + "model Tank extends Base(h(start=2)); parameter Real q = 0; Real out = k*h; "
        + "equation inflow = q; end Tank; "
        + "model Pair Tank a(k=2), b(q=1); Real total = a.h + b.h; end Pair; end Plants;");
    checkValues("Plants.Pair", "a.h,b.h,total,a.out,b.inflow", "1",
        "2*Exp(-2), 1+Exp(-1), 1+Exp(-1)+2*Exp(-2), 4*Exp(-2), 1");
    // a changed class is also changed in the source code of the package
    check("SetSystemModel(\"Plants.Tank\", {\"q\"->3})", "SystemModel(Plants.Tank)");
    checkValues("Plants.Pair", "b.h", "1", "1+Exp(-1)");
    check("StringContainsQ(SystemModel(\"Plants\")[\"ModelicaString\"], \"parameter Real q = 3\")",
        "True");
  }

  @Test
  public void testIfEquations() {
    load("model Branches Real x(start=1, fixed=true), y, z; parameter Real a = 2; equation "
        + "if time < 1 then der(x) = -1; y = a; elseif time < 2 then y = 3; der(x) = 1; "
        + "else der(x) = 0; y = x; end if; "
        + "if time > 1 then 2*z = 4; else z + x = 0; end if; end Branches;");
    checkValues("Branches", "x,y,z", "0.5", "0.5, 2, -0.5");
    checkValues("Branches", "x,y,z", "1.5", "0.5, 3, 2");
    checkValues("Branches", "x,y,z", "2.5", "1, 1, 2");
    // the branches need the same number of equations
    load("model Unequal Real x; equation if time > 1 then x = 1; end if; end Unequal;");
    checkError("can't be simulated", "Unequal");
  }

  @Test
  public void testSourceCode() {
    load("""
        within Some.Package;
        partial model M "text"
          import SI = Modelica.Units.SI;
          final parameter SI.Mass m(min = 0) = 2;
          parameter Real k = 1;
          Real sum = m*h;
        protected
          Real h(start = 1, fixed = true);
        equation
          der(h) = -k*h;
        end M;
        """);
    // the source code is written again because of the new value
    check("SetSystemModel(\"Some.Package.M\", {\"k\"->3})", "SystemModel(Some.Package.M)");
    check("SystemModel(\"Some.Package.M\")[\"ModelicaString\"]", """
        within Some.Package;
        partial model M "text"
          final parameter Modelica.Units.SI.Mass m(min = 0) = 2;
          parameter Real k = 3;
          Real sum = m*h;
        protected
          Real h(start = 1, fixed = true);
        equation
          der(h) = -k*h;
        end M;
        """);
    assertFalse(ModelicaParser.parseModels("function f input Real x; algorithm x := 1; end f;")
        .get(0).isParsed());
  }

  @Test
  public void testOtherFunctions() {
    load("model Lin Modelica.Blocks.Interfaces.RealInput u; Modelica.Blocks.Interfaces.RealOutput y;"
        + " import T = " + TRANSLATIONAL.substring(0, TRANSLATIONAL.length() - 1) + "; "
        + "T.Components.Mass m(m=2); T.Components.SpringDamper k(c=4,d=1); T.Components.Fixed f; "
        + "T.Sources.Force e; T.Sensors.PositionSensor p; equation connect(f.flange,k.flange_a); "
        + "connect(k.flange_b,m.flange_a); connect(e.flange,m.flange_b); connect(u,e.f); "
        + "connect(p.flange,m.flange_b); connect(p.s,y); end Lin;");
    check("Simplify(TransferFunctionModel(SystemModelLinearize(\"Lin\"))[s]-1/(2*s^2+s+4))",
        "{{0}}");
    check("FindSystemModelEquilibrium(\"Lin\", {\"u\"->8})[[3,1,2]]", "2.0");
  }

  /** A model which decreases with the rate <code>a</code>. */
  private static String decay(String name, String a) {
    return "model " + name + " parameter Real a = " + a
        + "; Real x(start=1, fixed=true); equation der(x) = -a*x; end " + name + "; ";
  }

  private String source(String model) {
    return evaluator.eval("SystemModel(\"" + model + "\")[\"ModelicaString\"]").toString();
  }

  private void checkSource(String model, String part, boolean isContained) {
    assertEquals(isContained, source(model).contains(part), source(model));
  }

  @Test
  public void testEventOfDerivative() {
    // y is replaced by 2*x, also in the condition and in the new values
    String states = "Real x(start=1, fixed=true), y, z; discrete Real n(start=0, fixed=true); "
        + "equation der(x) = -x; y = 2*x; z = der(y); ";
    load("model Slope1 " + states + "when z > -1 then n = pre(n) + 1; end when; end Slope1;");
    checkValues("Slope1", "n,z", "0.5", "0, -2*Exp(-1/2)");
    checkValues("Slope1", "n,z", "1.5", "1, -2*Exp(-3/2)");
    load("model Slope2 " + states + "when time > 1 then n = der(y); end when; end Slope2;");
    checkValues("Slope2", "n", "1.5", "-2*Exp(-1)");
  }

  @Test
  public void testDeleteNestedClasses() {
    load("package Del " + decay("S", "1") + "end Del;");
    load("package Zoo package Del " + decay("S", "2") + "end Del; end Zoo;");
    check("DeleteObject(SystemModel(\"Del.S\"))", "True");
    checkSource("Del", "model S", false);
    check("DeleteObject(SystemModel(\"Del\"))", "True");
    check("SystemModels(\"*Del*\")", "{SystemModel(Zoo.Del),SystemModel(Zoo.Del.S)}");
  }

  @Test
  public void testCopyWithNestedClasses() {
    load("model Outer parameter Real k = 1; " + decay("Sub", "1") + "Sub s; end Outer;");
    check("SetSystemModel(\"Outer.Sub\", {\"a\"->2})", "SystemModel(Outer.Sub)");
    check("SystemModel(SystemModel(\"Outer\"), {\"ModelName\"->\"Copy\", \"k\"->7})",
        "SystemModel(Copy)");
    // each of the two models has its own class
    check("SetSystemModel(\"Copy.Sub\", {\"a\"->3})", "SystemModel(Copy.Sub)");
    checkValues("Outer", "s.x", "1", "Exp(-2)");
    checkValues("Copy", "s.x", "1", "Exp(-3)");
    check("DeleteObject(SystemModel(\"Copy\"))", "True");
    check("SystemModels(\"Copy*\")", "{}");
    checkValues("Outer", "s.x", "1", "Exp(-2)");
  }

  @Test
  public void testRenameWithNestedClasses() {
    load("model First " + decay("Part", "1") + "Part s; end First;");
    load("model Second " + decay("Part", "2") + "Part s; end Second;");
    check("SetSystemModel(\"First\", {\"ModelName\"->\"Third\"})", "SystemModel(Third)");
    checkValues("Third", "s.x", "1", "Exp(-1)");
    check("SystemModels(\"*.Part\")", "{SystemModel(Second.Part),SystemModel(Third.Part)}");
    // the model around a class uses its new name
    check("SetSystemModel(\"Third.Part\", {\"ModelName\"->\"Third.Piece\", \"a\"->3})",
        "SystemModel(Third.Piece)");
    checkValues("Third", "s.x", "1", "Exp(-3)");
    checkSource("Third", "model Piece", true);
    checkSource("Third", "  Piece s;", true);
    checkSource("Third", "Part", false);
    assertEquals(2, ModelicaParser.parseModels(source("Third")).get(0).classes().size()
        + ModelicaParser.parseModels(source("Second")).get(0).classes().size());
    // a class which isn't inside of the model any more
    check("SetSystemModel(\"Third.Piece\", {\"ModelName\"->\"Alone\"})", "SystemModel(Alone)");
    checkSource("Third", "Piece", false);
    checkSource("Third", "  Alone s;", true);
    checkValues("Third", "s.x", "1", "Exp(-3)");
    checkValues("Alone", "x", "1", "Exp(-3)");
  }

  @Test
  public void testCopyOutOfPackage() {
    load("package Shop constant Real c = 2; type Level = Real(start=1, fixed=true); "
        + "partial model Base Level h; end Base; "
        + "model Tank extends Base; equation der(h) = -c*h; end Tank; end Shop;");
    check("SystemModel(\"Shop.Tank\", {\"ModelName\"->\"Single\"})", "SystemModel(Single)");
    checkSource("Single", "extends Shop.Base;", true);
    checkSource("Single", "-Shop.c*h", true);
    checkValues("Single", "h", "1", "Exp(-2)");
    // names inside of a copied package stay relative
    check("SystemModel(\"Shop\", {\"ModelName\"->\"Store\"})", "SystemModel(Store)");
    check("DeleteObject(SystemModel(\"Shop\"))", "True");
    checkSource("Store", "Shop", false);
    checkValues("Store.Tank", "h", "1", "Exp(-2)");
  }

  @Test
  public void testChangedLibraryComponents() {
    String resistor = ANALOG + "Basic.Resistor";
    String circuit = " r; " + ANALOG + "Basic.Capacitor c(C=1, v(start=1, fixed=true)); " + ANALOG
        + "Basic.Ground g; equation connect(r.p,c.p); connect(r.n,c.n); connect(c.n,g.p); ";
    load("model Built " + resistor + circuit + "end Built;");
    load("model Own MyR" + circuit + "end Own;");
    checkValues("Built", "c.v", "1", "Exp(-1)");
    check("SystemModel(\"" + resistor + "\", {\"ModelName\"->\"MyR\", \"R\"->5})",
        "SystemModel(MyR)");
    checkValues("Own", "c.v", "1", "Exp(-1/5)");
    check("DeleteObject(SystemModel(\"MyR\"))", "True");
    // another name for a component of the library doesn't change the library
    check("SetSystemModel(\"" + resistor + "\", {\"ModelName\"->\"MyR\", \"R\"->2})",
        "SystemModel(MyR)");
    checkValues("Own", "c.v", "1", "Exp(-1/2)");
    checkValues("Built", "c.v", "1", "Exp(-1)");
    check("DeleteObject(SystemModel(\"MyR\"))", "True");
    checkValues("Built", "c.v", "1", "Exp(-1)");
  }

  @Test
  public void testLibraryFiles() {
    // files of the library use SI, which a package around them imports
    load("within " + ANALOG + "Interfaces; partial model OnePort 'part' SI.Voltage v; "
        + "SI.Current i; PositivePin p; NegativePin n; equation v = p.v - n.v; 0 = p.i + n.i; "
        + "i = p.i; end OnePort;");
    load("model AfterLoad " + ANALOG + "Basic.Resistor r(R=2); " + ANALOG
        + "Sources.ConstantVoltage s(V=6); " + ANALOG + "Basic.Ground g; equation "
        + "connect(s.p,r.p); connect(s.n,r.n); connect(s.n,g.p); end AfterLoad;");
    checkValues("AfterLoad", "r.i", "1", "3");
    // a loaded component is in the list only once
    load("within Modelica.Blocks; package Math block Gain parameter Real k = 1; input Real u; "
        + "output Real y; equation y = k*u; end Gain; end Math;");
    check("SystemModels(\"Modelica.Blocks.Math.Gain\")",
        "{SystemModel(Modelica.Blocks.Math.Gain)}");
  }

  @Test
  public void testImportInPackage() {
    load("package Imp import Modelica.Units.SI; model A SI.Voltage v; equation v = 3*time; end A; "
        + "model B 'text' extends A; SI.Voltage w = 2*v; end B; end Imp;");
    checkValues("Imp.B", "v,w", "1", "3, 6");
    // a class of the package is a model of its own, without the import
    checkSource("Imp.A", "Modelica.Units.SI.Voltage v;", true);
    checkSource("Imp", "model A SI.Voltage v;", true);
    check("SetSystemModel(\"Imp\", {\"Description\"->\"new\"})", "SystemModel(Imp)");
    checkSource("Imp", " SI.Voltage", false);
  }

  @Test
  public void testConstantsOfPackages() {
    load("package Con constant Real c = 2*d; constant Real d = 1; package In constant Real e = c; "
        + "model M parameter Real c = 10; Real x = c + e + Con.d + In.e; end M; end In; "
        + "model A Real x(start=e, fixed=true); constant Real e = Con.In.e; equation "
        + "der(x) = -c*x; end A; end Con;");
    checkValues("Con.In.M", "x", "1", "15");
    checkValues("Con.A", "x", "1", "2*Exp(-2)");
    load("package Loop constant Real a = b; constant Real b = a; model M Real x = b; end M; "
        + "end Loop;");
    checkError("depends on itself", "Loop.M");
    load("package Par parameter Real a = 1; model M Real x = a; end M; end Par;");
    checkError("has no variable a", "Par.M");
  }

  @Test
  public void testVariablesOfLoadedTypes() {
    load("model Typed type Volt = Real(unit='V', start=1); Volt v(fixed=true); Volt w = 3*v; "
        + "equation der(v) = -v; end Typed;");
    checkValues("Typed", "v,w", "1", "Exp(-1), 3*Exp(-1)");
    check("SystemModel(\"Typed\")[\"SystemVariables\"]", "{v,w}");
    check("SystemModel(\"Typed\")[\"Components\"]", "{}");
    check("SystemModel(\"Typed\")[\"Balanced\"]", "True");
    check("SystemModel(\"Typed\")[\"InitialValues\"]", "{v->1,w->1}");
    check("SetSystemModel(\"Typed\", {\"v\"->3})", "SystemModel(Typed)");
    checkValues("Typed", "v", "1", "3*Exp(-1)");
    checkSource("Typed", "Volt v(fixed = true, start = 3);", true);
    // the long form of the definition of a type
    load("model Typed3 type Volt extends Real(unit='V', start=2); end Volt; "
        + "Volt v(fixed=true); equation der(v) = -v; end Typed3;");
    checkValues("Typed3", "v", "1", "2*Exp(-1)");
    load("model Typed2 extends Typed; end Typed2;");
    check("SetSystemModel(\"Typed2\", {\"v\"->5})", "SystemModel(Typed2)");
    checkValues("Typed2", "v", "1", "5*Exp(-1)");
    load("model NoValue " + decay("S", "1") + "S s = 3; end NoValue;");
    checkError("the component s can't have a value", "NoValue");
  }

  @Test
  public void testPackageWithUnreadElements() {
    load("""
        package Mix "text"
          import Modelica.Math.*;
          model A
            parameter Real k = 1;
            Real x(start = 1, fixed = true);
          equation
            der(x) = -k*x;
          end A;
          // a comment
          function f
            input Real x;
          algorithm
            x := 1;
          end f;
          replaceable model R = A(k = 3) constrainedby A;
          model B
            A a;
          end B;
          constant Real c[2] = {1, 2};
        end Mix;
        """);
    checkValues("Mix.B", "a.x", "1", "Exp(-1)");
    check("SystemModels(\"Mix.*\")",
        "{SystemModel(Mix.A),SystemModel(Mix.f),SystemModel(Mix.R),SystemModel(Mix.B)}");
    check("SetSystemModel(\"Mix.A\", {\"k\"->2})", "SystemModel(Mix.A)");
    checkValues("Mix.B", "a.x", "1", "Exp(-2)");
    // only the definition of the model is another one
    checkSource("Mix", """
          import Modelica.Math.*;
          model A
            parameter Real k = 2;
            Real x(start = 1, fixed = true);
          equation
            der(x) = -k*x;
          end A;
          // a comment
          function f
        """, true);
    check("DeleteObject(SystemModel(\"Mix.B\"))", "True");
    checkSource("Mix", "constrainedby A;\n  constant", true);
    // the elements which can't be read may use the name
    check("SetSystemModel(\"Mix.A\", {\"ModelName\"->\"Mix.C\"})",
        "SetSystemModel(Mix.A,{ModelName->Mix.C})");
    checkSource("Mix", "model A", true);
  }

  @Test
  public void testImportAgain() {
    load("package Again " + decay("A", "1") + decay("B", "1") + "end Again;");
    load("package Again " + decay("A", "1") + "model C A a; end C; end Again;");
    check("SystemModels(\"Again*\")",
        "{SystemModel(Again),SystemModel(Again.A),SystemModel(Again.C)}");
    // a file with comments around its class
    load("// one; two\nwithin /* of */ Again;\n" + decay("A", "2") + "// end");
    checkValues("Again.C", "a.x", "1", "Exp(-2)");
    checkSource("Again", "within", false);
    SystemModel changed = ModelicaParser.parseModels(source("Again")).get(0);
    assertTrue(changed.isParsed());
    assertEquals(2, changed.classes().size());
    // a source code which isn't closed
    assertTrue(ModelicaParser.parseModels("model A ".repeat(200)).isEmpty());
  }

  @Test
  public void testReliabilityInPackage() {
    String lifetime = "annotation(__Symja(reliability = 'ExponentialDistribution[2]')); end S; ";
    load("package Rel1 model S Real x = 1; " + lifetime + "model T S s, u; "
        + "annotation(__Symja(reliability = 's && u')); end T; end Rel1;");
    load("package Rel2 model S Real x = 1; " + lifetime + "end Rel2;");
    check("Mean(SystemModelReliability(\"Rel1.T\"))", "1/4");
  }
}
