package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Equations with several logarithms and constant coefficients. */
public class SolveLogarithmSumTest extends ExprEvaluatorTestCase {

  @Test
  public void testPrincipalValues() {
    // the value of the difference at the root of the exponentiated equation is another one
    check("Solve(Log(u)-Log(5-u)==Log(4)+I*Pi, u)", //
        "{}");
    check("Reduce(Log(u)-Log(5-u)==Log(4)+I*Pi, u)", //
        "False");
    check("Solve(Log(u)-Log(5-u)==I*Pi-Log(6), u)", //
        "{{u->-1}}");
    check("Reduce(Log(u)-Log(5-u)==I*Pi-Log(6), u)", //
        "u==-1");
    check("Solve(Log(u)-Log(5-u)==-I*Pi-Log(6), u)", //
        "{}");
  }

  @Test
  public void testReduce() {
    check("Reduce(Log(u)+Log(7-u)==Log(12), u)", //
        "u==3||u==4");
    check("Reduce(Log(u)+Log(u+3)==Log(u+8), u)", //
        "u==2");
    check("Reduce(Log(u)/2+Log(u+5)==Log(18), u)", //
        "u==4");
  }

  @Test
  public void testIdentity() {
    check("Solve(Log(u)-Log(7*u)==-Log(7), u)", //
        "{{}}");
    check("Reduce(Log(u)-Log(7*u)==-Log(7), u)", //
        "u!=0");
    check("Solve(Log(u)-Log(7*u)==Log(7), u)", //
        "{}");
  }

  @Test
  public void testSmallRoot() {
    // roots near 10^(-39) and 10^(-26) next to a pole of the logarithms
    check("Solve(Log(u)-Log(u+1)==-90, u)", //
        "{{u->1/(-1+E^90)}}");
    check("Reduce(Log(u)-Log(u+1)==-90, u)", //
        "u==1/(-1+E^90)");
    // Log(u-2) is small by a cancellation
    check("Solve(Log(u-2)-Log(u+2)==-95, u)", //
        "{{u->(2+2*E^95)/(-1+E^95)}}");
    // u==1 is a zero of both arguments
    check("Solve(Log(u^2-5*u+4)-Log(u-1)==0, u)", //
        "{{u->5}}");
  }
}
