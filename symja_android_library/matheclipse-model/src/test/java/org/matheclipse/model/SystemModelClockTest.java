package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/** Clocks, and the variables which only change at their ticks. */
public class SystemModelClockTest extends ModelicaTestCase {

  @Test
  public void testWhenClock() {
    load("""
        model Counter
          Integer n(start = 0); Real y, s;
        equation
          when Clock(1, 2) then n = previous(n) + 1; s = sample(time); end when;
          y = hold(n);
        end Counter;
        """);
    checkValues("Counter", "n,y,s", "1/4", "1, 1, 0");
    checkValues("Counter", "n,y,s", "11/4", "6, 6, 5/2");
  }

  /** The sample <code>u</code> is 0, 0.1, 0.2, ..., and <code>x</code> is the sum of the samples. */
  @Test
  public void testRates() {
    load("""
        model Rates
          Real u, x(start = 0), sub, sup, shifted, i;
        equation
          u = sample(time, Clock(0.1)); x = previous(x) + u;
          sub = subSample(x, 5); sup = superSample(sub, 5); shifted = shiftSample(sub, 1, 5);
          i = interval(sub);
        end Rates;
        """);
    checkValues("Rates", "u,x,sub,sup,shifted,i", "11/20", "1/2, 3/2, 3/2, 3/2, 0, 1/2");
    checkValues("Rates", "u,x,sub,sup,shifted,i", "13/20", "3/5, 21/10, 3/2, 3/2, 3/2, 1/2");
  }

  /** A sampled controller; the values are the ones of the exact solution between the ticks. */
  @Test
  public void testController() {
    load("""
        model Control
          Real x(start = 1, fixed = true), xs, i(start = 0), u;
        equation
          der(x) = -x + hold(u); xs = sample(x, Clock(0.1));
          i = previous(i) - 0.1*interval(xs)*xs; u = -0.5*xs + i;
        end Control;
        """);
    checkValues("Control", "x,u,i", "1/20", "0.9263564, -0.51, -0.01");
    checkValues("Control", "x,u,i", "11/20", "0.4181321, -0.2686753, -0.0420026");
    checkValues("Control", "x,u,i", "31/20", "0.0598450, -0.0954833, -0.0615789");
  }

  /** The condition gets true at (Pi/6 + 2*Pi*k)/5, the first interval is the given one. */
  @Test
  public void testEventClock() {
    load("""
        model Hits
          Integer n(start = 0); Real d;
        equation
          when Clock(sin(5*time) > 0.5, 0.25) then n = previous(n) + 1; d = interval(); end when;
        end Hits;
        """);
    checkValues("Hits", "n,d", "11/20", "1, 1/4");
    checkValues("Hits", "n,d", "31/20", "2, 2*Pi/5");
  }

  /** The counter gives the time to the next tick: the ticks are at 0, 0.2, 0.5 and 0.9. */
  @Test
  public void testVariableInterval() {
    load("""
        model Vary
          Integer k(start = 1);
        equation
          when Clock(k, 10) then k = previous(k) + 1; end when;
        end Vary;
        """);
    checkValues("Vary", "k", "1/20", "2");
    checkValues("Vary", "k", "1/4", "3");
    checkValues("Vary", "k", "17/20", "4");
  }

  @Test
  public void testDiscretized() {
    load("""
        model Euler
          Real x(start = 1, fixed = true), y;
        equation
          when Clock(Clock(1, 10), solverMethod = 'ImplicitEuler') then der(x) = -x; end when;
          y = hold(x);
        end Euler;
        """);
    checkValues("Euler", "x,y", "3/20", "10/11, 10/11");
    checkValues("Euler", "x,y", "19/20", "(10/11)^9, (10/11)^9");
  }

  /** A sample at the time of a step is the value before the step. */
  @Test
  public void testLeftLimit() {
    load("""
        model Steps
          Boolean b = time >= 0.04, x; Real r = if time >= 0.04 then 1 else 0, y;
        equation
          x = sample(b, Clock(0.02)); y = sample(r, Clock(0.02));
        end Steps;
        """);
    checkValues("Steps", "x,y", "1/20", "False, 0");
    checkValues("Steps", "x,y", "7/100", "True, 1");
  }

  @Test
  public void testProperties() {
    load("""
        model Held
          Real x(start = 1, fixed = true), u; parameter Real k = 0.5;
        equation
          der(x) = -x + hold(u); u = -k*sample(x, Clock(0.1));
        end Held;
        """);
    check("SystemModel(\"Held\")[\"SystemEquations\"]", //
        "{x'(t)==hold(u(t))-x(t),u(t)==-k*sample(x(t),clock(0.1))}");
    checkParametric("Held", "x", "1/2", "1/20", "3/2*E^(-1/20)-1/2");
    checkParametric("Held", "x", "1", "1/20", "2*E^(-1/20)-1");
  }

  /** A derivative in a sample belongs to the part without a clock. */
  @Test
  public void testSampledDerivative() {
    load("""
        model Rates
          Real x(start = 0, fixed = true), a, b, y;
        equation
          der(x) = cos(3*time); a = sample(der(x), Clock(0.1)); b = sample(2*der(x) + 1, Clock(0.1));
          y = hold(a) + hold(b);
        end Rates;
        """);
    checkValues("Rates", "a,b,y", "11/20", "Cos(3/2), 2*Cos(3/2)+1, 3*Cos(3/2)+1");
    load("""
        model Steps
          Real x(start = 0, fixed = true), a, z(start = 0), y;
        equation
          der(x) = cos(3*time); der(z) = a; y = hold(z);
          a = sample(der(x), Clock(Clock(0.1), solverMethod = "ExplicitEuler"));
        end Steps;
        """);
    checkValues("Steps", "y", "1/4", "(1+Cos(3/10))/10");
  }

  /** Functions and models may have the names of the operators and the type of clocks. */
  @Test
  public void testNamesOfClocks() {
    load("""
        package Own
          function interval
            input Real a; output Real y;
          algorithm
            y := 2*a;
          end interval;
          function hold
            input Real a; input Real b; output Real y;
          algorithm
            y := a + b;
          end hold;
          model Clock
            output Real y = time;
          end Clock;
          model Calls
            Real x(start = 0, fixed = true), z(start = 0, fixed = true); Clock c;
          equation
            der(x) = interval(3) + hold(1, 2); der(z) = c.y;
          end Calls;
        end Own;
        """);
    checkValues("Own.Calls", "x,z", "1", "9, 1/2");
    // other models still have the predefined ones
    load("""
        model Ticks
          Clock c = Clock(0.1); Real n(start = 0), y;
        equation
          when c then n = previous(n) + interval(); end when; y = hold(n);
        end Ticks;
        """);
    checkValues("Ticks", "y", "11/20", "3/5");
    check("SetSystemModel(\"Own.Clock\", {\"ModelName\"->\"Own.Timer\"})",
        "SystemModel(Own.Timer)");
    checkValues("Own.Calls", "x,z", "1", "9, 1/2");
  }

  @Test
  public void testModelNamedClock() {
    load("""
        model Clock
          output Real y = 2*time;
        end Clock;
        """);
    load("""
        model Uses
          Clock c; Real z(start = 0, fixed = true);
        equation
          der(z) = c.y;
        end Uses;
        """);
    checkValues("Uses", "z,c.y", "1/2", "1/4, 1");
  }
}
