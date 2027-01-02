package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Models with constraints between states or with equations which have no closed solution. The
 * expected values come from a Runge-Kutta calculation with the constraints solved by hand.
 */
public class SystemModelImplicitTest extends ModelicaTestCase {

  @Test
  public void testPendulum() {
    load("""
        model Pendulum
          Real x(start = 1, fixed = true), y(start = 0), vx, vy(start = 0, fixed = true), f;
        equation
          der(x) = vx; der(y) = vy; der(vx) = -f*x; der(vy) = -f*y - 9.81; x^2 + y^2 = 1;
        end Pendulum;
        """);
    checkValues("Pendulum", "x,y", "3/10", "0.9053429, -0.4246814");
    checkValues("Pendulum", "x,y", "1", "-0.9862918, -0.1650109");
  }

  /** The sum of the currents of three inductors is zero. */
  @Test
  public void testStar() {
    load("""
        model Star
          Real i[3](each start = 0), vn, v[3];
        equation
          v = {sin(10*time), sin(10*time - 2), sin(10*time + 2)};
          for k in 1:3 loop 0.5*der(i[k]) = v[k] - vn - i[k]; end for;
          i[1] + i[2] + i[3] = 0;
        end Star;
        """);
    checkValues("Star", "i[1],i[2],i[3]", "3/10", "0.2845054, -0.1131131, -0.1713923");
    checkValues("Star", "i[1],i[2],i[3]", "1", "0.1571565, 0.0506299, -0.2077863");
  }

  @Test
  public void testSliderCrank() {
    load("""
        model Slider
          Real phi(start = 0, fixed = true), w(start = 5, fixed = true), psi(start = 0);
          Real x, f, v, a;
        equation
          der(phi) = w; 0.3*sin(phi) = sin(psi); x = 0.3*cos(phi) + cos(psi);
          v = der(x); a = der(v); 2*a = f; 0.1*der(w)*w = -f*v;
        end Slider;
        """);
    checkValues("Slider", "phi,w,x,psi,v", "1/5",
        "0.8135713, 3.2311577, 1.1820157, 0.2197888, -0.8532180");
    checkValues("Slider", "phi,w,x,psi,v", "7/10",
        "2.4148367, 4.1202195, 0.7557313, 0.2006789, -0.6333953");
  }

  /** The free rotation of a body, whose orientation is a quaternion of the length 1. */
  @Test
  public void testQuaternion() {
    load("""
        model Spin
          Real q[4](start = {1, 0, 0, 0}), w[3](each fixed = true, start = {0.3, 0.1, 2});
        equation
          der(w[1]) + w[2]*w[3] = 0; der(w[2]) - w[1]*w[3] = 0; 3*der(w[3]) + w[1]*w[2] = 0;
          w = 2*{q[1]*der(q[2]) - q[2]*der(q[1]) + q[3]*der(q[4]) - q[4]*der(q[3]),
            q[1]*der(q[3]) - q[3]*der(q[1]) + q[4]*der(q[2]) - q[2]*der(q[4]),
            q[1]*der(q[4]) - q[4]*der(q[1]) + q[2]*der(q[3]) - q[3]*der(q[2])};
          q*q = 1;
        end Spin;
        """);
    checkValues("Spin", "w[1],w[2],w[3]", "1", "-0.2146127, 0.2322529, 1.9963349");
    checkValues("Spin", "q[1],q[4]", "1", "0.5356429, 0.8296350");
    checkValues("Spin", "q[1],q[4]", "3", "-0.8800135, 0.1302036");
  }

  /** The start value is minus infinity: the comparison is true until the event at 0.5. */
  @Test
  public void testInfiniteStartValue() {
    load("""
        model Pause
          discrete Real t0(start = -Modelica.Constants.inf);
          Real x(start = 0, fixed = true), y(start = 1), z;
        equation
          when time > 0.5 then t0 = time; end when;
          der(x) = if time - t0 > 0.2 then 0.3 else 0; x^2 + y^2 = 1; z*y = 1;
        end Pause;
        """);
    checkValues("Pause", "x,y,z", "2/5", "3/25, Sqrt(616)/25, 25/Sqrt(616)");
    checkValues("Pause", "x,y,z", "1", "6/25, Sqrt(589)/25, 25/Sqrt(589)");
  }

  /** The flow <code>q</code> has no simple closed form, and is a derivative. */
  @Test
  public void testNonlinearInUnknown() {
    load("""
        model Drain
          Real x(start = 2, fixed = true), q(start = 1);
        equation
          der(x) = -q; q + q^3 = x/2;
        end Drain;
        """);
    checkValues("Drain", "x,q", "1/2", "1.6767183, 0.6106508");
    checkValues("Drain", "x,q", "3", "0.5881149, 0.2735809");
  }

  /** The output of an amplifier with feedback stays inside of its limits. */
  @Test
  public void testLimitedFeedback() {
    load("""
        model Amplifier
          Real u = 2*sin(time), y, x(start = 0, fixed = true);
        equation
          y = max(-1, min(1, 100*(u - y))); der(x) = y;
        end Amplifier;
        """);
    checkValues("Amplifier", "y", "1/4", "200*Sin(1/4)/101");
    checkValues("Amplifier", "y,x", "3/2",
        "1, 200/101*(1-Cos(ArcSin(101/200)))+3/2-ArcSin(101/200)");
  }

  /** A bridge of diodes: the current changes from one diode to the other at zero voltage. */
  @Test
  public void testBridge() {
    load("""
        model Diode
          Real v, i, s; Boolean off(start = true);
        equation
          off = s < 0; v = s*(if off then 1 else 1e-5); i = s*(if off then 1e-5 else 1);
        end Diode;
        model Bridge
          Diode d[4]; Real u = sin(5*time), vp, vn, i(start = 0, fixed = true), vl;
        equation
          d[1].v = u - vp; d[2].v = -vp; d[3].v = vn - u; d[4].v = vn;
          d[1].i + d[2].i = i; d[3].i + d[4].i = i; vl = vp - vn; 0.1*der(i) = vl - i;
        end Bridge;
        """);
    checkValues("Bridge", "i,vl", "1/2", "0.8019140, 0.5984561");
    checkValues("Bridge", "i,vl", "2", "0.3532504, 0.5440140");
  }

  /**
   * A bridge of six diodes between three inductors and a load. When a diode starts to conduct, its
   * current may be zero up to a rounding error, and it may not block for that. The expected values
   * come from OpenModelica.
   */
  @Test
  @Tag("slow")
  public void testRectifier() {
    load("""
        model Diode
          Real v, i, s; Boolean off(start = true);
        equation
          off = s < 0; v = s*(if off then 1 else 1e-5); i = s*(if off then 1e-5 else 1);
        end Diode;
        model Rectifier
          Diode p[3], n[3]; Real e[3], j[3](each start = 0), vp, vn, i(start = 0, fixed = true);
        equation
          for k in 1:3 loop
            0.005*der(j[k]) = 100*sin(10*time + 0.3 - 2.0943951*(k - 1)) - e[k] - 0.5*j[k];
            p[k].v = e[k] - vp; n[k].v = vn - e[k]; j[k] = p[k].i - n[k].i;
          end for;
          i = p[1].i + p[2].i + p[3].i; j[1] + j[2] + j[3] = 0; 0.1*der(i) = vp - vn - 5*i;
        end Rectifier;
        """);
    checkValues("Rectifier", "i,j[1],j[2]", "1/50", "17.5491, 1.16564, -17.5531");
    checkValues("Rectifier", "i,j[1],j[2]", "1", "27.3589, -27.3623, 27.3628");
  }

  private static final String PENDULUM = """
        Real x(start = 1, fixed = true), y(start = 0), vx, vy(start = 0, fixed = true), F;
      equation
        der(x) = vx; der(y) = vy; der(vx) = -F*x; der(vy) = -F*y - 9.81; x^2 + y^2 = 1;
      """;

  /** Equations without a solution are found, although no state depends on them. */
  @Test
  public void testNoSolution() {
    load("model Singular Real a, b; " + PENDULUM + " a + b = x; a + b = 2*x; end Singular;");
    checkError("have no solution for a at the time 0.0", "Singular");
    load("model Root Real a(start = 2); " + PENDULUM + " a^2 = x; end Root;");
    check("res = SystemModelSimulate(\"Root\", 1/2); Round(1000*res({\"x\",\"a\"}, 1/2))",
        "{391,625}");
    // x becomes negative at 0.595
    checkError("have no solution for a at the time 0.59", "Root");
  }

  /** The solution for a tiny value is found, and equations may be singular at the start. */
  @Test
  public void testTinySolution() {
    load("model Tiny Real g, r, q; " + PENDULUM
        + " r*(1 + x^2) = 2*10^8; r = 1/g; q*time = y; end Tiny;");
    check("res = SystemModelSimulate(\"Tiny\", 1/2); Round(10^12*res(\"g\", 0))", "10000");
    check("Round(10^4*res(\"q\", 1/2) - 2*10^4*res(\"y\", 1/2))", "0");
  }

  /** The conditions of small signals switch as the ones of large signals do. */
  @Test
  public void testSmallSignals() {
    load("""
        model Hysteresis
          parameter Real s = 1; Real x(start = 0, fixed = true);
          Boolean b(start = false, fixed = true); Integer n(start = 0, fixed = true);
        equation
          der(x) = s*cos(time); b = x > 0.5*s or pre(b) and x > -0.5*s;
          when b then n = pre(n) + 1; end when;
        end Hysteresis;
        """);
    for (String size : new String[] {"1", "10^-7", "10^-12"}) {
      check("sim = SystemModelSimulate(\"Hysteresis\", 6, <|\"ParameterValues\"->{\"s\"->" + size
          + "}|>); Map(sim({\"b\",\"n\"}, #)&, {3/10,1,3,4,5})",
          "{{False,0},{True,1},{True,1},{False,1},{False,1}}");
    }
    load("""
        model Tank
          Real q(start = 1e-7, fixed = true), f, r = 1e7*q; Boolean open(start = true, fixed = true);
        equation
          f = if open then 1e-7 else 0; der(q) = f - 2e-7*(if open then 0 else 1);
          open = q < 1.2e-7 or pre(open) and q < 2e-7;
        end Tank;
        """);
    checkValues("Tank", "r", "9/10", "19/10");
    checkValues("Tank", "r", "6/5", "8/5");
  }

  /** A square has two roots, and the values which are read later belong to the same one. */
  @Test
  public void testRootDuringSimulation() {
    load("model Roots Real x(start = 0, fixed = true), u(start = -2), y; equation "
        + "u*abs(u) + 0.1*u = y - 6; y = 2 + 0.1*x + 0.01*u^3; der(x) = 1 - 0.1*u; end Roots;");
    evaluator.eval("sol = SystemModelSimulate(\"Roots\", 3)");
    // the order in which the times are read has no influence
    for (String time : new String[] {"3", "0", "3/2", "3"}) {
      checkValue("(u*Abs(u)+0.1*u+4-0.1*x-0.01*u^3)/.{u->sol[\"u\", " + time
          + "], x->sol[\"x\", " + time + "]}", "0");
      checkValue("Boole(-3 < sol[\"u\", " + time + "] < -1)", "1");
    }
  }

  /** The start value of a variable which should be a state, but follows from another one. */
  @Test
  public void testStartOfPreferredState() {
    load("model Tank parameter StateSelect select = StateSelect.prefer; Real m, v; "
        + "Real level(start = 0.8, stateSelect = select); equation v = level + 0.1; m = 1000*v; "
        + "der(m) = -500; end Tank;");
    checkValues("Tank", "level,m", "0", "4/5, 900");
    checkValues("Tank", "level", "1", "3/10");
    checkValue("SystemModelSimulate(\"Tank\", 1, <|\"InitialValues\"->{\"m\"->600}|>)"
        + "[\"level\", 0]", "1/2");
    load("model Known extends Tank(m(start = 700, fixed = true)); end Known;");
    checkValues("Known", "level", "0", "3/5");
  }

  /** An input of a component follows from the equation for another variable of the component. */
  @Test
  public void testInputFromOtherVariable() {
    load("model Gas input Real p; input Real t; Real d; equation d = p/(287*t); end Gas;");
    load("model Vessel Gas gas(t = 300); Real m(start = 1, fixed = true); equation "
        + "m = gas.d/2; der(m) = 1; end Vessel;");
    checkValues("Vessel", "gas.d,gas.p", "1", "4, 344400");
  }

  /** The equations have only a solution for a flow to the left, and no slope without a flow. */
  @Test
  public void testDirectionAtStart() {
    load("""
        function loss
          input Real m, c;
          output Real y;
        algorithm
          y := 0;
          for i in 1:2 loop y := y + c*m^2/2; end for;
        end loss;
        model Kinetic
          Real m(start = 0), a(start = 5), b(start = 5);
        equation
          a = 1 - (if m > 0 then loss(m, 1) else -loss(m, 2)); b = 2 + loss(m, 0.5); a = b;
        end Kinetic;
        """);
    checkValues("Kinetic", "m,a", "1", "-Sqrt(2/3), 7/3");
  }

  /** The results belong to the solution which the simulation follows, for each time. */
  @Test
  public void testTwoSolutions() {
    load("""
        model Roots
          Real m(start = -1), x(start = 0, fixed = true);
        equation
          m^2 + exp(m)/10 = 1 + 0.5*sin(5*time); der(x) = m;
          when sample(0.1, 0.1) then reinit(x, 0); end when;
        end Roots;
        """);
    checkValues("Roots", "m", "3/10", "-1.212018104");
    checkValues("Roots", "m", "1", "-0.685684575");
    checkValues("Roots", "m", "5/2", "-0.963685963");
  }

  @Test
  public void testConditionOfUnknownBeforeStart() {
    load("""
        model Before
          Real x, y(start = 1, fixed = true);
        initial equation
          pre(x) = 3;
        equation
          x = 2*y; der(y) = -y;
        end Before;
        """);
    checkValues("Before", "x", "1", "2/E");
  }

  @Test
  public void testWithoutStates() {
    load("""
        function cube
          input Real x;
          output Real y;
        algorithm
          y := 1;
          for i in 1:3 loop y := y*x; end for;
        end cube;
        model Static
          Real y(start = 1);
        equation
          cube(y) + sinh(y)/10 = 2 + time;
        end Static;
        """);
    checkValues("Static", "y", "1", "1.410677269");
  }

  /** A function of a matrix, which has no value for a step that is too large. */
  @Test
  public void testStepWithoutValue() {
    load("""
        function power
          input Real u;
          output Real y;
        protected
          Real m[2, 2], s;
        algorithm
          s := 1;
          while s < abs(u) loop s := 2*s; end while;
          m := {{u, 0}, {0, u}};
          m := m^3;
          y := u + m[1, 1] + 0*s;
        end power;
        model Ends
          Real x(start = 0.3, fixed = true), z(start = 1);
        equation
          power(z) = 5 + sqrt(x);
          der(x) = if x > 0.02 then -0.2 + 1e-6*z else 0;
        end Ends;
        """);
    checkValues("Ends", "x,z", "1/2", "0.2000008, 1.5708717");
    checkValues("Ends", "x,z", "5/2", "0.02, 1.5337121");
  }

  /** There is no slope at the start values of a derivative and of another variable. */
  @Test
  public void testStartOfDerivative() {
    load("""
        model Product
          Real x(start = 1, fixed = true), v(start = 0), w(start = 0);
          parameter Real k = 1;
        equation
          der(x) = v; v^2 + w^2 = k + x; v*w = 0.5*x;
        end Product;
        model Root
          Real x(start = 4, fixed = true), v(start = 1);
        equation
          der(x) = v; v^2 = x;
        end Root;
        """);
    checkValues("Product", "v,w", "0", "(1+Sqrt(3))/2, (Sqrt(3)-1)/2");
    checkParametric("Product", "x", "1", "0", "1");
    checkValues("Root", "x,v", "1", "25/4, 5/2");
  }

  /**
   * Linear equations give the derivative <code>r</code>, whose start value isn't needed. They are
   * integrated with more digits than equations which are solved for numbers.
   */
  @Test
  public void testStartOfLinearDerivative() {
    load("""
        model Linear
          Real x(start = 1, fixed = true), y(start = 0, fixed = true), r(start = 0);
        equation
          r = der(x); 0.5*r = -2*y; der(y) - x = 0;
        end Linear;
        """);
    checkValues("Linear", "x,r", "1", "Cos(2), -2*Sin(2)");
    double x = evaluator.eval("SystemModelSimulate(\"Linear\", 3)[\"x\", 3]").evalf();
    assertEquals(Math.cos(6.0), x, 1.0e-11);
  }

  /** The value at the start is the solution on the side of the start value. */
  @Test
  public void testSignOfStartValue() {
    load("""
        function square
          input Real u;
          output Real y;
        protected
          Real s;
        algorithm
          s := 1;
          while s < abs(u) loop s := 2*s; end while;
          y := u*u + 0*s;
        end square;
        model Side
          Real x, v(start = -0.4), w(start = 1);
        initial equation
          w = 1;
        equation
          der(x) = -0.1; square(v) = 4 + 0.1*x; w + 0.01*w^3 = x;
        end Side;
        """);
    checkValues("Side", "v", "0", "-Sqrt(4.101)");
  }

  /** The goals of the user count, also if only one of them is given. */
  @Test
  public void testGivenPrecisionGoal() {
    load("""
        function cubic
          input Real u;
          output Real y;
        protected
          Real s;
        algorithm
          s := 1;
          while s < abs(u) loop s := 2*s; end while;
          y := u + u^3 + 0*s;
        end cubic;
        model Decay
          Real x(start = 1, fixed = true), z(start = 1);
        equation
          cubic(z) = 5 + log(x); der(x) = -z*x*(1 + sin(9*time));
        end Decay;
        """);
    double exact = valueWithGoals(",PrecisionGoal->10,AccuracyGoal->10");
    assertEquals(exact, valueWithGoals(""), 1.0e-10);
    assertEquals(exact, valueWithGoals(",PrecisionGoal->10"), 1.0e-8);
    double error = Math.abs(valueWithGoals(",PrecisionGoal->3") - exact);
    assertTrue(error > 1.0e-7 && error < 1.0e-4, "error " + error);
  }

  private double valueWithGoals(String goals) {
    return evaluator.eval(
        "SystemModelSimulate(\"Decay\", 3, Method->{\"NDSolve\"" + goals + "})[\"x\", 1]").evalf();
  }

  /** Parameters which an initial equation determines are parameters of the result. */
  @Test
  public void testParametersFromInitialEquations() {
    load("""
        model Solved
          parameter Real a(fixed = false, start = 1);
          Real y = a*time;
        initial equation
          a*a = 2;
        end Solved;
        model SolvedRate
          parameter Real a(fixed = false, start = 1);
          parameter Real b = 2*a;
          Real x(start = 0, fixed = true);
        initial equation
          a*a = 2;
        equation
          der(x) = b;
        end SolvedRate;
        """);
    checkValues("Solved", "y,a", "1/2", "Sqrt(2)/2, Sqrt(2)");
    checkValues("SolvedRate", "x,a,b", "1/2", "Sqrt(2), Sqrt(2), 2*Sqrt(2)");
    check("$q=SystemModelSimulate(\"SolvedRate\", {\"x\"}, 1);", "Null");
    check("{$q(\"VariableNames\"), $q(\"ParameterNames\")}", "{{x},{a,b}}");
    check("Abs($q(\"a\") - Sqrt(2)) < 10^(-6)", "True");
  }

  /** The tolerance of a model can't be reached with the steps of a stiff system. */
  @Test
  public void testStiffWithSmallTolerance() {
    load("""
        model Stiff
          Real x(start = 0, fixed = true), y(start = 0, fixed = true);
        equation
          der(x) = -1e5*(x - sin(50*time)); der(y) = 100*(x - y);
          annotation(experiment(StopTime = 4, Tolerance = 1e-12));
        end Stiff;
        """);
    check("$q=SystemModelSimulate(\"Stiff\");", "Null");
    // the solution after the transients is the imaginary part of c*E^(50*I*t)
    check("Max(Abs($q({\"x\", \"y\"}, 4) - Im({1, 1/(1 + 50*I/100)}"
        + "*E^(200*I)/(1 + 50*I/10^5)))) < 10^(-6)", "True");
  }
}
