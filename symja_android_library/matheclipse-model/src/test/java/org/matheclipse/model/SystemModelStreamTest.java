package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/** Connectors with stream variables. */
public class SystemModelStreamTest extends ModelicaTestCase {

  private static final String LIBRARY = "connector Port Real p; flow Real m; stream Real h; "
      + "end Port; "
      + "model Reservoir parameter Real h = 1; input Real p; Port port; equation port.p = p; "
      + "port.h = h; end Reservoir; "
      + "model Pump parameter Real h = 1, m = 1; Port port; equation port.m = -m; port.h = h; "
      + "end Pump; "
      + "model Pipe Port a, b; equation a.m + b.m = 0; a.p - b.p = a.m; a.h = inStream(b.h); "
      + "b.h = inStream(a.h); end Pipe; ";

  @Test
  public void testDirectionOfFlow() {
    load("package Streams " + LIBRARY
        + "model Line Reservoir left(p = 3 - 2*time, h = 5), right(p = 1, h = 7); Pipe pipe; "
        + "Real i = inStream(right.port.h), a = actualStream(right.port.h), "
        + "b = actualStream(left.port.h); "
        + "equation connect(left.port, pipe.a); connect(pipe.b, right.port); end Line; "
        + "end Streams;");
    checkValues("Streams.Line", "right.port.m,i,a,b", "0.5", "1, 5, 5, 5");
    checkValues("Streams.Line", "right.port.m,i,a,b", "2", "-2, 5, 7, 7");
  }

  @Test
  public void testMixing() {
    load("package Mixing " + LIBRARY
        + "model Three Pump a(m = 1, h = 10), b(m = 3, h = 20); Reservoir c(p = 2, h = 0); "
        + "Real i = inStream(c.port.h), h = actualStream(c.port.h); "
        + "equation connect(a.port, b.port); connect(b.port, c.port); end Three; "
        + "model Alone Reservoir a(p = 1, h = 10); Real i = inStream(a.port.h); end Alone; "
        + "end Mixing;");
    checkValues("Mixing.Three", "c.port.m,i,h", "1", "4, 35/2, 35/2");
    // nothing flows into a connector without a connection
    checkValues("Mixing.Alone", "a.port.m,i", "1", "0, 10");
  }

  @Test
  public void testStreamWithoutFlow() {
    load("package NoFlow connector C Real p; stream Real h; end C; "
        + "model M C a, b; equation connect(a, b); a.p = 1; a.h = 1; b.h = 2; end M; end NoFlow;");
    checkError("flow", "NoFlow.M");
  }

  /** Nothing comes from a connector whose flow is never negative, such as the one of a sensor. */
  @Test
  public void testFlowOnlyInto() {
    load("package Sensed " + LIBRARY
        + "model Sensor Port port(m(min = 0)); equation port.m = 0; port.h = 99; end Sensor; "
        + "model Tee parameter Real m = 0; Pump a(m = m, h = 10), b(m = m, h = 20); "
        + "Reservoir c(p = 2, h = 0); Sensor s; Real i = inStream(c.port.h), "
        + "j = inStream(s.port.h), k = inStream(a.port.h); equation connect(a.port, b.port); "
        + "connect(b.port, c.port); connect(c.port, s.port); end Tee; "
        + "model Pair Reservoir c(p = 2, h = 5); Sensor s; Real i = inStream(c.port.h), "
        + "j = inStream(s.port.h); equation connect(c.port, s.port); end Pair; end Sensed;");
    // without a flow the values are the mean ones
    checkValues("Sensed.Tee", "i,j,k", "1", "15, 10, 10");
    checkValues("Sensed.Pair", "i,j", "1", "99, 5");
  }

  /** The limit of a flow is only a hint, on whose parameters the equations don't depend. */
  @Test
  public void testParameterInLimit() {
    load("package Limited " + LIBRARY
        + "connector Pin Real v; flow Real i; end Pin; "
        + "model Load parameter Real k = 2; Pin p(i(min = -k, max = k)); "
        + "equation p.v = k*p.i; end Load; "
        + "model Cap Pin p; Real v(start = 1, fixed = true); equation p.v = v; der(v) = p.i; "
        + "end Cap; model Net parameter Real k = 2; Load a(k = k); Cap c; "
        + "equation connect(a.p, c.p); end Net; "
        + "model Drain parameter Real least = 0; Port port(m(min = least)); "
        + "equation port.m = -1; port.h = 99; end Drain; "
        + "model Tee parameter Real k = 0; Pump a(m = 1, h = 10); Drain d(least = k); "
        + "Reservoir c(p = 2, h = 0); Real i = inStream(c.port.h); equation "
        + "connect(a.port, c.port); connect(c.port, d.port); end Tee; end Limited;");
    checkParametric("Limited.Net", "c.v", "3", "1", "Exp(-1/3)");
    checkParametric("Limited.Net", "c.v", "2", "1", "Exp(-1/2)");
    // both flows count for a limit which may change
    checkParametric("Limited.Tee", "i", "-5", "1", "109/2");
  }
}
