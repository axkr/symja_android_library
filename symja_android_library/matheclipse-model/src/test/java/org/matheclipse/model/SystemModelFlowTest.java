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
}
