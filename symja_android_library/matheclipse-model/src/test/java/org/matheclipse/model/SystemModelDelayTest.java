package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/** The operator <code>delay</code>. A delayed value is the one at the start before the delay is over. */
public class SystemModelDelayTest extends ModelicaTestCase {

  @Test
  public void testOutput() {
    load("""
        model Late
          Real x(start = 1, fixed = true), y, z, r;
        equation
          der(x) = -x; y = delay(x, 0.4); z = delay(der(x) + x^2, 0.4); r = der(y);
        end Late;
        """);
    checkValues("Late", "y,z", "1/5", "1, 0");
    checkValues("Late", "y,z,r", "2", "E^(-8/5), E^(-16/5)-E^(-8/5), -E^(-8/5)");
  }

  @Test
  public void testLoop() {
    load("""
        model Loop
          Real x(start = 1, fixed = true);
        equation
          der(x) = -2*delay(x, 0.3);
        end Loop;
        """);
    checkValues("Loop", "x", "1/5", "3/5");
    checkValues("Loop", "x", "3/5", "2/5-2*(3/10-9/100)");
  }

  @Test
  public void testJumps() {
    load("""
        model Jump
          Real u, y, x(start = 0, fixed = true), v;
        equation
          u = if time < 0.7 then time else 2 - time;
          y = delay(u, 0.3) + delay(u, 0.55);
          v = if mod(time, 0.5) < 0.25 then 1 else -1;
          der(x) = delay(v, 0.1);
        end Jump;
        """);
    checkValues("Jump", "y,x", "1/2", "1/5, 1/10+1/4-3/20");
    checkValues("Jump", "y,x", "11/10", "12/10+11/20, 1/10");
    checkValues("Jump", "y,x", "2", "3/10+11/20, 1/10+1/4-3/20");
  }

  @Test
  public void testOwnDelayedValues() {
    load("""
        model Echo
          Real y;
        equation
          y = 0.5*delay(y, 0.25) + (if time > 0.1 then 1 else 0);
        end Echo;
        """);
    checkValues("Echo", "y", "1/20", "0");
    checkValues("Echo", "y", "1", "1+1/2+1/4+1/8");
  }

  @Test
  public void testVariableDelay() {
    load("""
        model Moving
          Real x(start = 0, fixed = true), y, z;
        equation
          der(x) = 1;
          y = delay(cos(4*time), 0.3 + 0.2*sin(2*time), 1);
          z = delay(x, 0.2 + 0.1*x^2, 2);
        end Moving;
        """);
    checkValues("Moving", "y,z", "2", "Cos(4*(2-3/10-Sin(4)/5)), 2-6/10");
  }

  @Test
  public void testEvents() {
    load("""
        model Count
          Boolean b; Integer n(start = 0, fixed = true); Real s, x(start = 0, fixed = true), y;
        equation
          b = sin(5*time) > 0.5; s = if b then 1 else 0;
          when delay(s, 0.4) > 0.5 then n = pre(n) + 1; end when;
          der(x) = 1; y = delay(x, 0.3);
          when y >= 0.5 then reinit(x, -0.2); end when;
        end Count;
        """);
    // Sin(5*t) becomes 1/2 at Pi/30, 13*Pi/30 and 5*Pi/6
    checkValues("Count", "n,x", "2/5", "0, 2/5");
    checkValues("Count", "n,x", "1", "1, 0");
    checkValues("Count", "n,x", "2", "2, 0");
  }

  @Test
  public void testLogicWithDelays() {
    // two gates which change at the same time, one of them after a delay
    load("""
        model Gates
          Integer a, b, c, n(start = 0, fixed = true); Real t0(start = 0, fixed = true);
        equation
          a = if time > 0.5 then 2 else 1;
          b = integer(delay(a, 0.5) + 0.5);
          c = if time >= 1 then a + b else 0;
          when time >= t0 + 1 then n = pre(n) + b; t0 = time; end when;
        end Gates;
        """);
    checkValues("Gates", "b,c,n", "3/4", "1, 0, 0");
    checkValues("Gates", "b,c", "3/2", "2, 4");
    checkValues("Gates", "b,c", "5/2", "2, 4");
  }

  @Test
  public void testInputChangesWhenTheTimeIsOver() {
    // at the time 1 the input changes, so that the waiting time starts anew
    load("""
        model Inertial
          Integer x; Integer y(start = 0, fixed = true), n(start = 0, fixed = true);
          Real next(start = 1, fixed = true);
        equation
          x = if time >= 2.5 then 9 elseif time >= 2.4 then 7 elseif time >= 1 then 4 else 3;
          when change(x) then
            next = time + 1; n = pre(n) + x;
          elsewhen time >= pre(next) then
            y = x;
          end when;
        end Inertial;
        """);
    checkValues("Inertial", "x,y,n", "3/2", "4, 0, 4");
    checkValues("Inertial", "x,y,n", "11/5", "4, 4, 4");
    checkValues("Inertial", "x,y,n", "3", "9, 4, 20");
  }

  @Test
  public void testLine() {
    // a wave which is reflected at both ends of a line
    load("""
        model Line
          Real v1, i1, v2, i2, e1, e2; parameter Real z = 50, T = 0.2;
        equation
          v1 - z*i1 = e1; v2 - z*i2 = e2;
          e1 = delay(2*v2 - e2, T); e2 = delay(2*v1 - e1, T);
          v1 = (if time > 0.1 then 1 else 0) - 25*i1; v2 = -150*i2;
        end Line;
        """);
    // the factors are 1/2 at the end and -1/3 at the start
    checkValues("Line", "v1,v2", "2/10", "2/3, 0");
    checkValues("Line", "v1,v2", "4/10", "2/3, 2/3*3/2");
    checkValues("Line", "v1,v2", "6/10", "2/3*(1+1/2-1/6), 2/3*3/2");
    checkValues("Line", "v1,v2", "8/10", "2/3*(1+1/2-1/6), 2/3*3/2*(1-1/6)");
  }

  @Test
  public void testErrors() {
    load("model Back Real x = delay(time, -1); end Back;");
    checkError("the time of a delay in Back is negative: -1", "Back");
    load("model None Real x = delay(time, 0); end None;");
    checkValues("None", "x", "2", "2");
    // the delay is negative after the time 1
    load("model Turning Real x = delay(sin(time), 1 - time, 1); end Turning;");
    checkMessage("SystemModelSimulate(\"Turning\", 2)", "step size is effectively zero");
  }

  @Test
  public void testTruthValues() {
    load("""
        model Truth
          Boolean a = time > 0.5, b = delay(a, 0.25);
          discrete Boolean d(start = false, fixed = true);
          Real x(start = 0, fixed = true), y = if b or time < 0.1 then 2 else 1;
        equation
          when time > 0.3 then d = not pre(d); end when;
          der(x) = if delay(d and time < 2, 0.2) then 1 else 0;
        end Truth;
        """);
    checkValues("Truth", "a,b,y,x", "7/10", "True, False, 1, 1/5");
    checkValues("Truth", "a,b,y,x", "4/5", "True, True, 2, 3/10");
    checkValues("Truth", "x", "5/2", "17/10");
    load("""
        model LateEvent
          Real x(start = 1, fixed = true);
        equation
          der(x) = -1; when delay(x < 0.5, 0.25) then reinit(x, 2); end when;
        end LateEvent;
        """);
    checkValues("LateEvent", "x", "7/10", "3/10");
    checkValues("LateEvent", "x", "1", "7/4");
  }

  @Test
  public void testInitial() {
    load("""
        model AtStart
          Real x(start = 1, fixed = true), y;
        equation
          der(x) = -x; y = delay(if initial() then 5 else x, 0.5);
        end AtStart;
        """);
    checkValues("AtStart", "y", "1/4", "1");
    checkValues("AtStart", "y", "2", "E^(-3/2)");
  }

  @Test
  public void testShortDelays() {
    load("""
        model Short
          Real x(start = 1, fixed = true);
        equation
          der(x) = -delay(x, 1e-6);
        end Short;
        """);
    checkValues("Short", "x", "1", "E^(-1)");
    checkValues("Short", "x", "3", "E^(-3)");
    // the delay is 0 at the time 1, where another branch begins
    load("""
        model Vanishing
          Real x(start = 0, fixed = true), y, T;
        equation
          der(x) = 1; T = if x < 1 then 1 - x else x - 1; y = delay(x, T, 2);
        end Vanishing;
        """);
    checkValues("Vanishing", "y", "4/5", "3/5");
    checkValues("Vanishing", "y", "1", "1");
    checkValues("Vanishing", "y", "2", "1");
  }
}
