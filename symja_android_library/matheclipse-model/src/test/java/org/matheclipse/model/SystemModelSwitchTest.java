package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/**
 * Circuits with ideal diodes and thyristors: whether a switch conducts, and the voltages and
 * currents, follow from each other at every event. The currents without an exact value were
 * calculated with OpenModelica.
 */
public class SystemModelSwitchTest extends ModelicaTestCase {

  /** The components: a switch is on the line <code>s</code>, blocking where <code>s</code> is negative. */
  private static final String PARTS = """
      package Parts
        connector Pin Real v; flow Real i; end Pin;
        partial model TwoPin
          Pin p; Pin n; Real v; Real i;
        equation
          v = p.v - n.v; i = p.i; p.i + n.i = 0;
        end TwoPin;
        model Ground Pin p; equation p.v = 0; end Ground;
        model Resistor extends TwoPin; parameter Real R = 1; equation v = R*i; end Resistor;
        model Inductor extends TwoPin; parameter Real L = 1; equation L*der(i) = v; end Inductor;
        model Capacitor extends TwoPin; parameter Real C = 1; equation C*der(v) = i; end Capacitor;
        model Sine
          extends TwoPin;
          parameter Real A = 10; parameter Real f = 1;
        equation
          v = A*sin(2*3.141592653589793*f*time);
        end Sine;
        partial model Switch
          extends TwoPin;
          parameter Real Ron = 1e-3; parameter Real Goff = 1e-3;
          Boolean off(start = true); Real s(start = 0);
        equation
          v = s*(if off then 1 else Ron);
          i = s*(if off then Goff else 1);
        end Switch;
        model Diode extends Switch; equation off = s < 0; end Diode;
        model Thyristor
          extends Switch(off(fixed = true));
          input Boolean fire;
        equation
          off = s < 0 or pre(off) and not fire;
        end Thyristor;
        model Gto extends Switch; input Boolean fire; equation off = s < 0 or not fire; end Gto;
      end Parts;
      """;

  @Test
  public void testDiodeWithResistor() {
    load(PARTS);
    load("""
        model HalfWave
          Parts.Sine u; Parts.Diode d; Parts.Resistor r(R = 5); Parts.Ground g;
        equation
          connect(u.p, d.p); connect(d.n, r.p); connect(r.n, u.n); connect(u.n, g.p);
        end HalfWave;
        """);
    // conducting with 5+1/1000, blocking with 5+1000
    checkValues("HalfWave", "r.i,d.off", "1/4", "10/(5+1/1000), False");
    checkValues("HalfWave", "r.i,d.off", "3/4", "-10/(5+1000), True");
    checkValues("HalfWave", "r.i,d.off", "9/4", "10/(5+1/1000), False");
  }

  @Test
  public void testRectifierWithCapacitor() {
    load(PARTS);
    load("""
        model Bridge
          Parts.Sine u; Parts.Resistor q(R = 0.2); Parts.Ground g;
          Parts.Diode a, b, c, d; Parts.Resistor r(R = 5);
          Parts.Capacitor k(C = 0.15, v(start = 0, fixed = true));
        equation
          connect(u.p, q.p); connect(q.n, a.p); connect(q.n, c.n);
          connect(u.n, b.p); connect(u.n, d.n);
          connect(a.n, r.p); connect(b.n, r.p); connect(k.p, r.p);
          connect(c.p, g.p); connect(d.p, g.p); connect(r.n, g.p); connect(k.n, g.p);
        end Bridge;
        """);
    checkValues("Bridge", "k.v", "7/10", "8.388832");
  }

  /** The current flows on after the voltage has changed its sign. */
  @Test
  public void testDiodeWithInductor() {
    load(PARTS);
    load("""
        model Coil
          Parts.Sine u; Parts.Diode d; Parts.Resistor r(R = 5); Parts.Ground g;
          Parts.Inductor l(L = 0.6, i(start = 0, fixed = true));
        equation
          connect(u.p, d.p); connect(d.n, r.p); connect(r.n, l.p); connect(l.n, u.n);
          connect(u.n, g.p);
        end Coil;
        """);
    checkValues("Coil", "l.i", "1/2", "0.976056");
    checkValues("Coil", "l.i", "5/2", "0.976056");
  }

  /**
   * At the start each value of <code>a</code> contradicts its equation, later only
   * <code>true</code> fulfils it. The value of <code>z</code> which shows this is zero at the start
   * and large just after it.
   */
  @Test
  public void testContradictionAtStart() {
    load("""
        model Late
          Real x(start = 0, fixed = true), z; Boolean a(start = false);
        equation
          der(x) = 1; a = z > 0; z = if a then 2*time - 1 else 1e10*x;
        end Late;
        model Early
          Real x(start = 0, fixed = true), z; Boolean a(start = true);
        equation
          der(x) = z; a = z > 0; z = if a then 2*time - 1 else 1e10*time;
        end Early;
        """);
    checkValues("Late", "a,z", "3/4", "True, 1/2");
    checkValues("Late", "a,z", "2", "True, 3");
    checkValues("Early", "a,z,x", "3/4", "True, 1/2, -3/16");
    checkValues("Early", "a,z,x", "2", "True, 3, 2");
  }

  /** Two thyristors take the current over from each other. */
  @Test
  public void testThyristors() {
    load(PARTS);
    load("""
        model Pair
          Parts.Sine u, w; Parts.Thyristor a, b; Parts.Resistor r(R = 5); Parts.Ground g;
          Parts.Inductor l(L = 0.4, i(start = 0, fixed = true));
        equation
          connect(u.p, a.p); connect(w.n, b.p); connect(u.n, w.p); connect(u.n, g.p);
          connect(a.n, r.p); connect(b.n, r.p); connect(r.n, l.p); connect(l.n, g.p);
          a.fire = sin(2*3.141592653589793*time - 0.8) > 0.1;
          b.fire = sin(2*3.141592653589793*time - 0.8) < -0.1;
        end Pair;
        """);
    checkValues("Pair", "l.i,a.off,b.off", "1/20", "0, True, True");
    checkValues("Pair", "l.i,a.off,b.off", "1/2", "0.793586, False, True");
    checkValues("Pair", "l.i,a.off,b.off", "1", "0.793586, True, False");
    checkValues("Pair", "l.i,a.off,b.off", "9/4", "1.398381, False, True");
  }

  @Test
  public void testChopper() {
    load(PARTS);
    load("""
        model Chopper
          Parts.Sine u(A = 10); Parts.Gto s; Parts.Diode d; Parts.Resistor r(R = 2);
          Parts.Ground g; Parts.Inductor l(L = 0.5, i(start = 0, fixed = true));
        equation
          connect(u.p, s.p); connect(s.n, l.p); connect(d.n, l.p); connect(d.p, g.p);
          connect(l.n, r.p); connect(r.n, g.p); connect(u.n, g.p);
          s.fire = sin(20*time) > -0.3;
        end Chopper;
        """);
    checkValues("Chopper", "l.i", "1/5", "1.206782");
    checkValues("Chopper", "l.i", "9/4", "1.303586");
    // fired at 2.498, and the voltage changes its sign at 2.5
    checkValues("Chopper", "l.i", "5/2", "1.507850");
  }

  /**
   * The timer starts at the same event at which the voltage gets positive. For the old start time
   * the thyristor would be fired there; it is fired a short time later.
   */
  @Test
  public void testFiredShortlyAfterAnEvent() {
    load(PARTS);
    load("""
        model Delay
          Parts.Sine u; Parts.Thyristor d; Parts.Resistor r(R = 5); Parts.Ground g;
          Real t0(start = 0, fixed = true);
        equation
          connect(u.p, d.p); connect(d.n, r.p); connect(r.n, u.n); connect(u.n, g.p);
          when u.v > 0 then
            t0 = time;
          end when;
          d.fire = (if u.v > 0 then time - t0 else 0) > 1e-5;
        end Delay;
        """);
    checkValues("Delay", "r.i,d.off,t0", "5/4", "10/(5+1/1000), False, 1");
    checkValues("Delay", "r.i,d.off,t0", "7/4", "-10/(5+1000), True, 1");
    checkValues("Delay", "r.i,d.off,t0", "9/4", "10/(5+1/1000), False, 2");
  }

  /** The events of a millionth part of a second are as far apart as the ones of a second. */
  @Test
  public void testHighFrequency() {
    load(PARTS);
    load("""
        model Fast
          Parts.Sine u(f = 1e6); Parts.Diode d; Parts.Resistor r(R = 5); Parts.Ground g;
          Parts.Inductor l(L = 0.6e-6, i(start = 0, fixed = true));
        equation
          connect(u.p, d.p); connect(d.n, r.p); connect(r.n, l.p); connect(l.n, u.n);
          connect(u.n, g.p);
        end Fast;
        """);
    checkValue("SystemModelSimulate(\"Fast\", 3*10^-6)[\"l.i\", 5/2*10^-6]", "0.976056");
  }

  /** The switch closes at a fixed time and sets off the end of the simulation there. */
  @Test
  public void testTerminateWhereASwitchCloses() {
    load("""
        model Closes
          Real x(start = 0, fixed = true); Real s(start = -1);
          discrete Integer n(start = 0, fixed = true);
        equation
          der(x) = 1;
          (if time < 0.5 then -1 else 2) = s*(if s < 0 then 1 else 0.1);
          when s > 0.5 then
            n = pre(n) + 1;
            terminate("closed");
          end when;
        end Closes;
        """);
    check("d = SystemModelSimulate(\"Closes\", 2); {d(\"SimulationInterval\"), "
        + "d({\"x\",\"n\",\"s\"}, 0.5), d({\"n\",\"s\"}, 0.4)}", //
        "{{0.0,0.5},{0.5,1,20.0},{0,-1.0}}");
  }

  /** A diode, and a pendulum whose equations are solved numerically. */
  private static final String NUMERIC = """
      partial model DiodeAndPendulum
        Real s, u, i, x(start = 0, fixed = true);
        Real p(start = 1, fixed = true), q(start = 0), v(start = 0, fixed = true), l, w;
      equation
        u = s*(if s < 0 then 1 else 1e-5);
        i = s*(if s < 0 then 1e-5 else 1);
        der(x) = i;
        der(p) = v;
        der(v) = -l*p;
        der(q) = w;
        p^2 + q^2 = 1;
        der(w) = -l*q - 1;
      end DiodeAndPendulum;
      """;

  /** The sample at the start changes a comparison, before the diode gets its state. */
  @Test
  public void testComparisonAfterASampleAtTheStart() {
    load(NUMERIC);
    load("""
        model Sampled
          extends DiodeAndPendulum;
          Real y(start = 0, fixed = true), z;
        equation
          when {initial(), sample(1, 1)} then
            y = 0.5 + 0.25*time;
          end when;
          z = mod(time, 1);
          u + 2*i + x = if y > z then 3 else -3;
        end Sampled;
        """);
    checkValue("SystemModelSimulate(\"Sampled\", 1)[\"x\", 2/5]", "3*(1-Exp(-0.4/2.00001))");
  }

  /** The condition of a value which nothing else needs is no event, though it changes often. */
  @Test
  public void testAngleOfRoundingErrors() {
    load(NUMERIC);
    load("""
        model Angles
          extends DiodeAndPendulum;
          Real re[3], im[3], a[3];
        equation
          u + 2*i + x = 3*sin(6*time);
          for k in 1:3 loop
            re[k] = (u + 2*i)*cos(k) - (3*sin(6*time) - x)*cos(k);
            im[k] = (u + 2*i)*sin(k) - (3*sin(6*time) - x)*sin(k);
            a[k] = if re[k] == 0 and im[k] == 0 then 0 else 1 + atan2(im[k], re[k]);
          end for;
        end Angles;
        """);
    check("d = SystemModelSimulate(\"Angles\", 3); d(\"SimulationInterval\")", "{0.0,3.0}");
  }

  /** Nothing else needs <code>y</code>, but its sign decides about its own value. */
  @Test
  public void testResultDecidesAboutItself() {
    load(NUMERIC);
    load("""
        model Itself
          extends DiodeAndPendulum;
          Real y(start = -1);
        equation
          u + 2*i + x = 3;
          y = 2*sin(time) - 1 + (if y > 0 then 1 else 0);
        end Itself;
        """);
    checkValue("SystemModelSimulate(\"Itself\", 1)[\"y\", 1/5]", "2*Sin(0.2)-1");
    checkValue("SystemModelSimulate(\"Itself\", 1)[\"y\", 3/5]", "2*Sin(0.6)");
  }

  /** The name of a variable doesn't matter: a condition which holds at the start is no event. */
  @Test
  public void testVariableNamedMode() {
    load("""
        model Named
          Real x(start = 1, fixed = true);
          Integer mode(start = 0, fixed = true), other(start = 0, fixed = true);
        equation
          der(x) = -x;
          when x > 0.5 then
            mode = pre(mode) + 1;
          end when;
          when x > 0.5 then
            other = pre(other) + 1;
          end when;
        end Named;
        """);
    checkValues("Named", "mode,other", "1/2", "0, 0");
  }
}
