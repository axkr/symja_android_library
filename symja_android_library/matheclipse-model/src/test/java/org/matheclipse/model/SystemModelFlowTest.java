package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/** Flows which carry a property of the place they come from, <code>semiLinear</code>. */
public class SystemModelFlowTest extends ModelicaTestCase {

  private static final String PACKAGE = """
      package Fl
        connector Port flow Real m; Real h; flow Real H; end Port;
        model Ambient
          Port port; parameter Real T;
        equation
          port.H = semiLinear(port.m, port.h, T);
        end Ambient;
        model Pump
          Port a; Port b; Real T; Real q;
        equation
          a.m = q; a.m + b.m = 0; a.H + b.H = 0;
          a.H = semiLinear(a.m, a.h, 2*T); b.H = semiLinear(b.m, b.h, 2*T);
        end Pump;
        model Line
          Ambient left(T = 300); Ambient right(T = 350); Pump first, second;
        equation
          connect(left.port, first.a); connect(first.b, second.a); connect(second.b, right.port);
        end Line;
        model Reversing
          extends Line(first(q = if time < 1 then 0 elseif time < 2 then 1 else -1));
        end Reversing;
        model Shifted
          extends Line(first(q = max(0, 1 - time)*2));
        end Shifted;
        model Node
          Ambient a(T = 300), b(T = 320), c(T = 370);
          Pump p(q = max(0, time - 1)), q(q = 2*max(0, time - 1));
        equation
          connect(a.port, p.a); connect(b.port, q.a); connect(p.b, c.port); connect(q.b, c.port);
        end Node;
        model Pipe
          Port a, b; Real Q, T(start = 300, fixed = true);
        equation
          a.m + b.m = 0; a.H + b.H + Q = der(T);
          a.H = semiLinear(a.m, a.h, T); b.H = semiLinear(b.m, b.h, T);
        end Pipe;
        model Heated
          Ambient left(T = 300), right(T = 300); Pipe pipe;
          Real T(start = 320, fixed = true), rate(start = 0);
        equation
          connect(left.port, pipe.a); connect(pipe.b, right.port);
          pipe.a.m = if time < 1 then 0 else 1; rate = der(T); 2*rate = -2*pipe.Q;
          pipe.Q = T - pipe.T;
        end Heated;
        model Tank
          Port port; Real m(start = 2, fixed = true), T(start = 400, fixed = true), H;
        equation
          der(m) = port.m; H = m*T; der(H) = port.H; port.H = semiLinear(port.m, port.h, T);
        end Tank;
        model Filling
          Ambient left(T = 300); Pump pump; Tank tank; Integer n(start = 0, fixed = true);
        equation
          connect(left.port, pump.a); connect(pump.b, tank.port);
          pump.q = if time < 1 then 0 elseif time < 2 then -1 elseif time < 2.5 then 1 else 0;
          when der(tank.m) < 0 then n = pre(n) + 1; end when;
        end Filling;
      end Fl;
      """;

  @Test
  public void testUpstreamValues() {
    load(PACKAGE);
    String names = "first.T,second.T,first.a.h,first.b.h,second.b.h,first.a.H";
    // while nothing flows the values are the ones of a flow in the direction from left to right
    checkValues("Fl.Reversing", names, "1/2", "150, 150, 300, 300, 300, 0");
    checkValues("Fl.Reversing", names, "3/2", "150, 150, 300, 300, 300, 300");
    checkValues("Fl.Reversing", names, "5/2", "175, 175, 350, 350, 350, -350");
  }

  @Test
  public void testFlowStops() {
    load(PACKAGE);
    String names = "first.T,second.T,first.a.h,second.b.h,first.a.H";
    checkValues("Fl.Shifted", names, "1/2", "150, 150, 300, 300, 300");
    checkValues("Fl.Shifted", names, "2", "150, 150, 300, 300, 0");
  }

  /** Without a flow, a node where three flows meet has the mean value of its neighbours. */
  @Test
  public void testFlowStarts() {
    load(PACKAGE);
    checkValues("Fl.Node", "c.port.h,c.port.H", "1/2", "330, 0");
    checkValues("Fl.Node", "c.port.h,c.port.H,p.T,q.T", "2", "940/3, 940, 150, 160");
  }

  /** The start value of <code>rate</code> isn't a further condition for the temperature. */
  @Test
  public void testHeatWithoutFlow() {
    load(PACKAGE);
    String names = "pipe.T,T,left.port.h,right.port.h";
    checkValues("Fl.Heated", names, "1/2", "310-10/E, 310+10/E, 300, 310-10/E");
    checkValues("Fl.Heated", names, "2", "305.1826, 308.1932, 300, 305.1826");
  }

  /** The derivative of the mass jumps, and the event whose condition contains it happens. */
  @Test
  public void testFilling() {
    load(PACKAGE);
    checkValues("Fl.Filling", "tank.m,tank.T,tank.port.h,n", "3/2", "3/2, 400, 400, 1");
    checkValues("Fl.Filling", "tank.m,tank.T,tank.port.h,n", "9/4", "5/4, 380, 300, 1");
  }
}
