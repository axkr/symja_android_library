package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/**
 * Bodies which stick and slide. Whether a body sticks follows from the forces, and these depend on
 * whether it sticks. The motions between the changes have exact solutions.
 */
public class SystemModelFrictionTest extends ModelicaTestCase {

  /** Friction which grows with the speed; starting to slide needs a larger force. */
  private static final String FRICTION = """
      partial model Friction
        Real w; Real a; Real sa; Real f;
        parameter Real f0 = 1; parameter Real peak = 1.2; parameter Real visc = 0.1;
        Boolean fwd(start = false, fixed = true); Boolean bwd(start = false, fixed = true);
        Boolean locked(start = false); Integer mode(start = 3, fixed = true);
      equation
        fwd = pre(mode) == 0 and (sa > peak*f0 or pre(fwd) and sa > f0) or initial() and w > 0;
        bwd = pre(mode) == 0 and (sa < -peak*f0 or pre(bwd) and sa < -f0) or initial() and w < 0;
        locked = not (pre(mode) == 1 or fwd or pre(mode) == -1 or bwd);
        a = if locked then 0 else if fwd then sa - peak*f0 else if bwd then sa + peak*f0
          else if pre(mode) == 1 then sa - peak*f0 else sa + peak*f0;
        f = if locked then sa else if fwd then f0 + visc*w else if bwd then -f0 + visc*w
          else if pre(mode) == 1 then f0 + visc*w else -f0 + visc*w;
        mode = if (pre(mode) == 1 or fwd) and w > 0 then 1
          else if (pre(mode) == -1 or bwd) and w < 0 then -1 else 0;
      end Friction;
      """;

  @Test
  public void testStartsToSlide() {
    load(FRICTION);
    load("""
        model Block
          extends Friction;
          Real x(start = 0, fixed = true); Real v(start = 0, fixed = true); Real u;
        equation
          u = 3*sin(time); der(x) = v; der(v) = a; w = v; a = u - f;
        end Block;
        """);
    // the friction holds the block as long as 3*Sin(t) is below 6/5
    checkValues("Block", "x,v,f,locked", "2/5", "0, 0, 3*Sin(2/5), True");
    // v'(t) == 3*Sin(t)-1-v(t)/10
    String speed = "(30*(Sin(t)-10*Cos(t))/101-10+"
        + "(10-30*(2/5-10*Sqrt(21)/5)/101)*E^(-(t-ArcSin(2/5))/10))";
    checkValues("Block", "v,f,locked", "2",
        speed + "/.t->2, 1+(" + speed + ")/10/.t->2, False");
  }

  @Test
  public void testStopsAndSlidesAgain() {
    load(FRICTION);
    load("""
        model Slide
          extends Friction;
          Real x(start = 0, fixed = true); Real v(start = 2, fixed = true);
        equation
          der(x) = v; der(v) = a; w = v; a = (if time > 2 then -2 else 0) - f;
        end Slide;
        """);
    // v(t) is 12*E^(-t/10)-10 until 10*Log(6/5)
    checkValues("Slide", "x,v,locked", "1", "120*(1-E^(-1/10))-10, 12*E^(-1/10)-10, False");
    checkValues("Slide", "x,v,f,locked", "19/10", "20-100*Log(6/5), 0, 0, True");
    checkValues("Slide", "v,f,locked", "3", "-10*(1-E^(-1/10)), -1-(1-E^(-1/10)), False");
  }

  @Test
  public void testClutch() {
    load(FRICTION);
    load("""
        model Clutch
          extends Friction(visc = 0);
          Real w1(start = 3, fixed = true); Real w2(start = 0, fixed = true);
        equation
          w = w1 - w2; a = der(w); 2*der(w1) = -f; der(w2) = f;
        end Clutch;
        """);
    // the difference 3-3*t/2 of the speeds vanishes at the time 2
    checkValues("Clutch", "w1,w2,f,locked", "1", "5/2, 1, 1, False");
    checkValues("Clutch", "w1,w2,f,locked", "5/2", "2, 2, 0, True");
  }

  @Test
  public void testChangesOfConditions() {
    load("""
        model Edges
          Boolean b, c; Integer rises(start = 0, fixed = true), changes(start = 0, fixed = true);
          Real x(start = 0, fixed = true);
        equation
          b = sin(4*time) > 0; c = time > 1.7;
          when edge(b) or change(c) then rises = pre(rises) + 1; end when;
          when change(b) then changes = pre(changes) + 1; reinit(x, 0); end when;
          der(x) = if b then 1 else -1;
        end Edges;
        """);
    // Sin(4*t) changes its sign at Pi/4, Pi/2 and 3*Pi/4
    checkValues("Edges", "rises,changes,x", "1", "0, 1, Pi/4-1");
    checkValues("Edges", "rises,changes,x", "9/5", "2, 2, 9/5-Pi/2");
    checkValues("Edges", "rises,changes,x", "5/2", "2, 3, 3*Pi/4-5/2");
  }
}
