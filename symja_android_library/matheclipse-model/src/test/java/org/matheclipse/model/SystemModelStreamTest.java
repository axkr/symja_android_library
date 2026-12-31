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
}
