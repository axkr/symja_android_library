package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The one-step methods of <code>NDSolve</code> which keep a property of the solution. */
public class NDSolveOneStepMethodsTest extends ExprEvaluatorTestCase {

  private static final String PENDULUM = "{q''(t)==-4*q(t),q(0)==1,q'(0)==0}";

  /** The error of q(3), which is Cos(6). */
  private static String error(String method, String options) {
    return "Abs(NDSolveValue(" + PENDULUM + ",q(3),{t,0,3},Method->" + method + options
        + ")-Cos(6))";
  }

  @Test
  public void testSymplecticOrders() {
    // half the step size divides the error by 2^order
    for (int order : new int[] {1, 2, 4, 6}) {
      String method =
          "{\"SymplecticPartitionedRungeKutta\",\"DifferenceOrder\"->" + order + "}";
      check("Round(Log2(" + error(method, ",StartingStepSize->1/5") + "/"
          + error(method, ",StartingStepSize->1/10") + "))", //
          Integer.toString(order));
    }
  }

  @Test
  public void testAccuracyWithAutomaticSteps() {
    check("Max(" + error("\"SymplecticPartitionedRungeKutta\"", "") + "," //
        + error("\"LocallyExact\"", "") + "," //
        + error("{\"DoubleStep\",Method->\"ExplicitMidpoint\"}", "") + "," //
        + error("\"ExplicitModifiedMidpoint\"", "") + "," //
        + error("{\"Extrapolation\",Method->\"ExplicitEuler\"}", "") + ")<10^-6", //
        "True");
  }

  @Test
  public void testDoubleStepControlsItsStepSize() {
    // the given size is the one of the first step
    check(error("{\"DoubleStep\",Method->\"ExplicitMidpoint\"}", ",StartingStepSize->1/10")
        + "<10^-6", //
        "True");
    check(error("{\"FixedStep\",Method->{\"DoubleStep\",Method->\"ExplicitMidpoint\"}}",
        ",StartingStepSize->1/10") + ">10^-4", //
        "True");
  }

  @Test
  public void testLocallyExactStepsOfALinearSystem() {
    check(error("\"LocallyExact\"", ",StartingStepSize->3") + "<10^-12", //
        "True");
  }

  @Test
  public void testProjectionToAnInvariant() {
    String system = "{u'(t)==-3*v(t),v'(t)==3*u(t),u(0)==2,v(0)==0},{t,0,4}";
    String norm = "Abs((#(4)&/@NDSolveValue({u'(t)==-3*v(t),v'(t)==3*u(t),u(0)==2,v(0)==0},{u,v},"
        + "{t,0,4},Method->%s,StartingStepSize->1/50)).{1,I})-2";
    check("Abs(" + norm.formatted("\"ExplicitEuler\"") + ")>0.1", //
        "True");
    check("Abs(" + norm.formatted("{\"Projection\",Method->\"ExplicitEuler\","
        + "\"Invariants\"->{u(t)^2+v(t)^2}}") + ")<10^-12", //
        "True");
  }

  @Test
  public void testOrthogonalProjection() {
    String matrix = "NDSolveValue({r'(t)=={{0,-t},{t,0}}.r(t),r(0)==IdentityMatrix(2)},r(2),{t,0,2},"
        + "Method->%s,StartingStepSize->1/50)";
    check("(Norm(Transpose(#).#-IdentityMatrix(2),\"Frobenius\")<10^-12)&/@{"
        + matrix.formatted("\"ExplicitEuler\"") + ","
        + matrix.formatted("{\"OrthogonalProjection\",Method->\"ExplicitEuler\","
            + "\"Dimensions\"->{2,2}}")
        + "}", //
        "{False,True}");
  }

  @Test
  public void testSplitting() {
    String error = "Abs(NDSolveValue({u'(t)==-v(t),v'(t)==u(t),u(0)==1,v(0)==0},u(2),{t,0,2},"
        + "Method->{\"Splitting\",\"Equations\"->{{u'(t)==-v(t)},{v'(t)==u(t)}},"
        + "\"DifferenceOrder\"->%d},StartingStepSize->%s)-Cos(2))";
    check("Round(Log2(" + error.formatted(2, "1/10") + "/" + error.formatted(2, "1/20") + "))", //
        "2");
    check("Round(Log2(" + error.formatted(4, "1/5") + "/" + error.formatted(4, "1/10") + "))", //
        "4");
  }

  @Test
  public void testInvalidMethods() {
    check("NDSolveValue({u'(t)==-v(t),v'(t)==u(t),u(0)==1,v(0)==0},u(2),{t,0,2},"
        + "Method->\"SymplecticPartitionedRungeKutta\")//Head", //
        "NDSolveValue");
    check("NDSolveValue({u'(t)==-u(t),u(0)==1},u(2),{t,0,2},"
        + "Method->{\"Projection\",\"Invariant\"->{u(t)}})//Head", //
        "NDSolveValue");
    check("NDSolveValue({u'(t)==-u(t),u(0)==1},u(2),{t,0,2},"
        + "Method->{\"Projection\",Method->\"ExplicitEuler\"})//Head", //
        "NDSolveValue");
  }
}
