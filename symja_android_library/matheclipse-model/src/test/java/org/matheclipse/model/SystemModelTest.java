package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;

/** The Modelica source of models created from equations, control systems, data and components. */
public class SystemModelTest {

  static {
    F.initSymja();
  }

  private final ExprEvaluator evaluator = new ExprEvaluator(true, (short) 100);

  private IExpr eval(String input) {
    return evaluator.eval(input);
  }

  private SystemModel model(String equations, UnaryOperator<SystemModelBuilder> settings) {
    return settings.apply(new SystemModelBuilder("M", eval(equations), eval("t"))).build();
  }

  private void check(String equations, UnaryOperator<SystemModelBuilder> settings,
      String expected) {
    SystemModel model = model(equations, settings);
    assertEquals(expected, model.toModelica());
    assertEquals(Optional.of(true), model.isBalanced());
  }

  private void check(String equations, String expected) {
    check(equations, b -> b, expected);
  }

  /** Check the right-hand side of <code>y(t)==expr</code>. */
  private void checkExpr(String expr, String expected) {
    SystemModel model = model("{y(t)==(" + expr + "), x'(t)==1, z'(t)==1}", b -> b);
    assertEquals(expected, model.equations().get(0).rhs());
  }

  private void checkFails(String equations) {
    assertThrows(ArgumentTypeException.class, () -> model(equations, b -> b));
  }

  @Test
  public void testDampedPendulum() {
    check(
        "{theta'(t)==omega(t), omega'(t)==-(g/len)*Sin(theta(t))-c*omega(t), theta(0)==0.5, omega(0)==0}", //
        b -> b.parameterValues(eval("{g->9.81, len->1, c->0.2}"))
            .simulationSettings(eval("{\"StopTime\"->10, \"Tolerance\"->10^-6}")), //
        """
            model M
              parameter Real c = 0.2;
              parameter Real g = 9.81;
              parameter Real len = 1;
              Real theta(start = 0.5, fixed = true);
              Real omega(start = 0, fixed = true);
            equation
              der(theta) = omega;
              der(omega) = -c*omega - g*sin(theta)/len;
              annotation(experiment(StopTime = 10, Tolerance = 1.0E-6));
            end M;
            """);
  }

  @Test
  public void testHigherOrder() {
    check("{x'''(t)+x'(t)==Cos(t), x(0)==1, x'(0)==0, x'''(0)==2}", //
        """
            model M
              Real x(start = 1, fixed = true);
              Real x_der(start = 0, fixed = true);
              Real x_der2;
            initial equation
              der(x_der2) = 2;
            equation
              der(x) = x_der;
              der(x_der) = x_der2;
              x_der + der(x_der2) = cos(time);
            end M;
            """);
  }

  @Test
  public void testAlgebraicConstraint() {
    // the start value of a variable without a derivative isn't fixed
    check("{p'(t)==-q(t)*p(t), p(t)^2+q(t)^2==4, p(1)==1, 1.5==q(1)}", //
        """
            model M
              Real p(start = 1, fixed = true);
              Real q(start = 1.5);
            equation
              der(p) = -p*q;
              p^2 + q^2 = 4;
              annotation(experiment(StartTime = 1));
            end M;
            """);
  }

  @Test
  public void testStateEvent() {
    check(
        "{h''(t)==-g, h(0)==10, h'(0)==0, WhenEvent(h(t)<=0, h'(t)->-0.8*h'(t)), WhenEvent(t==7, \"StopIntegration\")}", //
        """
            model M
              parameter Real g;
              Real h(start = 10, fixed = true);
              Real h_der(start = 0, fixed = true);
            equation
              der(h) = h_der;
              der(h_der) = -g;
              when h <= 0 then
                reinit(h_der, -0.8*pre(h_der));
              end when;
              when time >= 7 then
                terminate("StopIntegration");
              end when;
            end M;
            """);
  }

  @Test
  public void testDiscreteVariables() {
    // events which set the same variable share one when equation
    check(
        "{x'(t)==a(t), x(0)==0, a(0)==1, n(0)==0, WhenEvent(Mod(t,2)==0, {a(t)->-a(t), n(t)->n(t)+1}), WhenEvent(x(t)>k, a(t)->0)}", //
        b -> b.types(eval("{n∈Integers}")), //
        """
            model M
              parameter Real k;
              Real x(start = 0, fixed = true);
              discrete Real a(start = 1, fixed = true);
              discrete Integer n(start = 0, fixed = true);
            equation
              der(x) = a;
              when sample(2, 2) then
                a = -pre(a);
                n = pre(n) + 1;
              elsewhen x > k then
                a = 0;
                n = pre(n);
              end when;
            end M;
            """);
  }

  @Test
  public void testDiscreteVariableByName() {
    check("{x'(t)==1, x(3)==2*c, d(3)==1, WhenEvent(Mod(t,2)==0, d->d+1)}", //
        """
            model M
              parameter Real c;
              Real x(start = 2*c, fixed = true);
              discrete Real d(start = 1, fixed = true);
            equation
              der(x) = 1;
              when sample(2*(1 + floor(3/2)), 2) then
                d = pre(d) + 1;
              end when;
              annotation(experiment(StartTime = 3));
            end M;
            """);
  }

  @Test
  public void testTypesAndInitialValues() {
    check("{y(t)==k*u(t)+x(t), x'(t)==u(t)}", //
        b -> b
            .types(F.List( //
                F.Element(eval("u"), F.stringx("Modelica.Blocks.Interfaces.RealInput")), //
                F.Element(eval("y"), F.stringx("Modelica.Blocks.Interfaces.RealOutput")), //
                F.Element(eval("k"), F.stringx("Modelica.Units.SI.Time"))))
            .initialValues(eval("<|x->3|>")), //
        """
            model M
              parameter Modelica.Units.SI.Time k;
              Modelica.Blocks.Interfaces.RealOutput y;
              Modelica.Blocks.Interfaces.RealInput u;
              Real x(start = 3);
            equation
              y = k*u + x;
              der(x) = u;
            end M;
            """);
  }

  @Test
  public void testNames() {
    // identifiers of Modelica are plain ASCII and no keywords, and stay distinct
    check("{Subscript(y,1)'(t)==θ*loop, z'(t)==algorithm(t), algorithm(t)==1}", //
        """
            model M
              parameter Real loop_;
              parameter Real theta;
              Real y_1;
              Real z;
              Real algorithm_;
            equation
              der(y_1) = loop_*theta;
              der(z) = algorithm_;
              algorithm_ = 1;
            end M;
            """);
    ModelicaNames names = new ModelicaNames();
    assertEquals("der_", names.unique("der"));
    assertEquals("x", names.unique("x"));
    assertEquals("x_2", names.unique("x"));
    assertEquals("Omega_1", ModelicaNames.toIdentifier("Ω$1"));
    assertEquals("lambda", ModelicaNames.toIdentifier("λ"));
  }

  @Test
  public void testExpressions() {
    checkExpr("-x(t)/(2*z(t))", "-x/(2*z)");
    checkExpr("2/3*x(t)", "2*x/3");
    checkExpr("Sqrt(x(t))+1/Sqrt(z(t))", "sqrt(x) + 1/sqrt(z)");
    checkExpr("(x(t)^a)^b", "(x^a)^b");
    checkExpr("a^(-x(t))", "a^(-x)");
    checkExpr("a^b^x(t)", "a^(b^x)");
    checkExpr("Exp(-x(t))", "exp(-x)");
    checkExpr("x(t)*(1-z(t))-(a+b)*x(t)", "-(a + b)*x + x*(1 - z)");
    checkExpr("ArcTan(x(t),z(t))", "atan2(z, x)");
    checkExpr("Max(x(t),z(t),3)", "max(3, max(x, z))");
    checkExpr("Pi*x(t)+10^12", "1000000000000.0 + Modelica.Constants.pi*x");
    checkExpr("Cot(x(t))", "1/tan(x)");
    checkExpr("Quotient(x(t),z(t))", "floor(x/z)");
  }

  @Test
  public void testConditionalExpressions() {
    checkExpr("Piecewise({{x(t),x(t)<0},{1,z(t)>1&&x(t)>2}},a)", //
        "if x < 0 then x elseif z > 1 and x > 2 then 1 else a");
    checkExpr("1+If(x(t)>0||z(t)>0,1,0)", //
        "1 + (if x > 0 or z > 0 then 1 else 0)");
    checkExpr("UnitStep(x(t)-a)", //
        "if -a + x >= 0 then 1 else 0");
  }

  @Test
  public void testUnsupportedInput() {
    // unknown function, special function, delayed argument, complex number
    checkFails("{x'(t)==f(x(t))}");
    checkFails("{x'(t)==BesselJ(0,x(t))}");
    checkFails("{x'(t)==x(t-1)}");
    checkFails("{x'(t)==I*x(t)}");
    // no equation, two start times, an action without a Modelica form
    checkFails("{x'(t)}");
    checkFails("{x'(t)==1, y'(t)==1, x(0)==1, y(2)==1}");
    checkFails("{x'(t)==1, WhenEvent(x(t)>1, Print(t))}");
    checkFails("{x'(t)==1, WhenEvent(x(t)>1, x'(t)->2)}");
    // the direction of the crossing isn't known
    checkFails("{x'(t)==1, WhenEvent(x(t)==1, x(t)->2)}");
    checkFails("{x'(t)==1, WhenEvent(x(t)==1&&t>1, x(t)->2)}");
    assertThrows(ArgumentTypeException.class,
        () -> new SystemModelBuilder("a b", eval("x(t)==1"), eval("t")));
  }

  @Test
  public void testUnbalanced() {
    assertEquals(Optional.of(false), model("{x'(t)==y(t)}", b -> b).isBalanced());
    assertEquals(Optional.of(false), model("{x(t)==1, x(t)==t}", b -> b).isBalanced());
  }

  private void checkControlSystem(String system, String values, String expected) {
    SystemModel model = SystemModelFactory.fromControlSystem("Lib.Sys", eval(system),
        EvalEngine.get()).parameterValues(eval(values)).build();
    assertEquals(expected, model.toModelica());
    assertEquals(Optional.of(true), model.isBalanced());
  }

  @Test
  public void testControlSystem() {
    checkControlSystem("TransferFunctionModel({{(3+s)/(s^2+a*s+5)}}, s)", "{a->2}", //
        """
            within Lib;
            model Sys
              parameter Real a = 2;
              Real x_1(start = 0, fixed = true);
              Real x_2(start = 0, fixed = true);
              Modelica.Blocks.Interfaces.RealInput u;
              Modelica.Blocks.Interfaces.RealOutput y;
            equation
              der(x_1) = x_2;
              der(x_2) = u - 5*x_1 - a*x_2;
              y = 3*x_1 + x_2;
            end Sys;
            """);
    // a parameter which has the name of the inputs
    checkControlSystem("StateSpaceModel({{{u}},{{1,2}},{{1},{4}},{{0,0},{0,k}}})", "{}", //
        """
            within Lib;
            model Sys
              parameter Real u;
              parameter Real k;
              Real x_1(start = 0, fixed = true);
              Modelica.Blocks.Interfaces.RealInput u_1;
              Modelica.Blocks.Interfaces.RealInput u_2;
              Modelica.Blocks.Interfaces.RealOutput y_1;
              Modelica.Blocks.Interfaces.RealOutput y_2;
            equation
              der(x_1) = u_1 + 2*u_2 + u*x_1;
              y_1 = x_1;
              y_2 = k*u_2 + 4*x_1;
            end Sys;
            """);
    checkControlSystem("StateSpaceModel({{{-1,0},{0,1}},{{1},{1}},{{1,1}},{{0}},{{1,0},{0,0}}})",
        "{}", //
        """
            within Lib;
            model Sys
              Real x_1(start = 0);
              Modelica.Blocks.Interfaces.RealInput u;
              Real x_2(start = 0);
              Modelica.Blocks.Interfaces.RealOutput y;
            equation
              der(x_1) = u - x_1;
              0 = u + x_2;
              y = x_1 + x_2;
            end Sys;
            """);
    assertThrows(ArgumentTypeException.class,
        () -> SystemModelFactory.fromControlSystem("Sys",
            eval("StateSpaceModel({{{1}},{{1}},{{1}},{{0}}}, SamplingPeriod->1)"),
            EvalEngine.get()));
  }
}
