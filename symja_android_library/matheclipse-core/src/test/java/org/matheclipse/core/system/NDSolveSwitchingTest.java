package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * <code>NDSolve</code> for right hand sides which jump: step functions, functions which round to an
 * integer and conditions on the independent variable or the state, with solutions which cross the
 * surface of a jump, slide along it or are changed by an event. The expected values are the exact
 * solutions.
 */
public class NDSolveSwitchingTest extends ExprEvaluatorTestCase {

  /**
   * Checks that <code>value</code> differs from <code>exact</code> by less than 10^-7; a larger
   * difference is shown in the failure.
   */
  private void checkValue(String value, String exact) {
    check("Replace(Max(Abs(Flatten({" + value + "-(" + exact + ")}))),d_/;d<10^-7->True)", //
        "True");
  }

  @Test
  public void testRoundedTime() {
    checkValue("NDSolveValue({y'(t)==Floor(t)+1,y(0)==0},y(2.5),{t,0,2.5})", //
        "1+2+3/2");
    checkValue("NDSolveValue({y'(t)==Ceiling(2*t),y(0)==0},y(1.25),{t,0,1.25})", //
        "1/2+1+3/4");
    checkValue("NDSolveValue({y'(t)==Quotient(t,1/3),y(0)==0},y(1),{t,0,1})", //
        "1");
    checkValue("NDSolveValue({y'(t)==Round(t),y(0)==0},y(2),{t,0,2})", //
        "1+2/2");
    checkValue("NDSolveValue({y'(t)==FractionalPart(t),y(0)==0},y(2.5),{t,0,2.5})", //
        "1+1/8");
    checkValue("NDSolveValue({y'(t)==UnitBox(t-1),y(0)==0},y(3),{t,0,3})", //
        "1");
    checkValue("NDSolveValue({y'(t)==SquareWave(t),y(0)==0},y(1.75),{t,0,1.75})", //
        "1/4");
  }

  @Test
  public void testJumpTimesWhichDifferByRounding() {
    // the last jump is at the end of the interval
    checkValue("NDSolveValue({y'(t)==Mod(t,3/4),y(0)==0},y(3),{t,0,3})", //
        "4*9/32");
    // both terms jump at 1/3 and at 2/3
    checkValue("NDSolveValue({y'(t)==Floor(3*t)+Floor(t/(1/6))+UnitStep(t-0.1*10/3),y(0)==0},"
        + "y(1),{t,0,1})", //
        "1+5/2+2/3");
  }

  @Test
  public void testRoundedNonlinearFunctionOfTime() {
    // Floor(t^2) jumps at the square roots of the integers
    checkValue("NDSolveValue({y'(t)==Floor(t^2),y(0)==0},y(2),{t,0,2})", //
        "2*3-1-Sqrt(2)-Sqrt(3)");
  }

  @Test
  public void testRoundedState() {
    // y' == 1, 2, 3 while y grows from 0 to 1, 2, 3
    checkValue("NDSolveValue({y'(t)==1+Floor(y(t)),y(0)==0},y(1+1/2+1/6),{t,0,2})", //
        "2+1/2");
    // slides along y == 1
    checkValue("NDSolveValue({y'(t)==1/2-Floor(y(t)),y(0)==0},y(4),{t,0,4})", //
        "1");
    checkValue("NDSolveValue({y'(t)==1-Mod(y(t),1/2),y(0)==0},y(Log(2)),{t,0,2})", //
        "1/2");
  }

  @Test
  public void testConditions() {
    checkValue(
        "NDSolveValue({y'(t)==Which(y(t)<1,1,y(t)<3,2,True,-y(t)+4),y(0)==0},y(3),{t,0,3})", //
        "4-Exp(-1)");
    checkValue("NDSolveValue({y'(t)==If(y(t)>1&&t<2,3,1),y(0)==0},y(3),{t,0,3})", //
        "1+3+1");
    checkValue("NDSolveValue({y'(t)==If(t<1||y(t)>2,1,1/2),y(0)==0},y(4),{t,0,4})", //
        "1+1+1");
    checkValue("NDSolveValue({y'(t)==Boole(!(y(t)>1))+1,y(0)==0},y(2),{t,0,2})", //
        "1+3/2");
    checkValue(
        "NDSolveValue({y'(t)==Piecewise({{2,1<=y(t)<2},{5,y(t)>=2}},1),y(0)==0},y(2),{t,0,2})", //
        "2+5/2");
  }

  @Test
  public void testBranchWithoutValueBeyondTheSurface() {
    // (1-t/2)^2 until it reaches 0
    checkValue("NDSolveValue({y'(t)==If(y(t)>0,-Sqrt(y(t)),0),y(0)==1},y(3),{t,0,3})", //
        "0");
  }

  @Test
  public void testTwoSurfacesAtOnce() {
    // along y == 1+t/2 up to y == 2 at t == 2, where the second term keeps it
    checkValue(
        "NDSolveValue({y'(t)==-Sign(y(t)-1-t/2)+1/4-2*UnitStep(y(t)-2),y(0)==1},"
            + "{y(1),y(3)},{t,0,3})", //
        "{3/2,2}");
  }

  @Test
  public void testEventWhichResetsASwitchingState() {
    // friction 2 against gravity 10: falls with 8, rises with -12
    checkValue(
        "NDSolveValue({y''(t)==-10-2*Sign(y'(t)),y(0)==4,y'(0)==0,"
            + "WhenEvent(y(t)==0,y'(t)->-y'(t)/2)},y'(5/4),{t,0,5/4})", //
        "4-12/4");
  }

  @Test
  public void testStiffSystemWithASwitch() {
    checkValue(
        "NDSolveValue({y'(t)==-10^5*(y(t)-z(t)),z'(t)==If(z(t)<1,1,1/2),y(0)==0,z(0)==0},"
            + "z(3),{t,0,3})", //
        "2");
  }

  @Test
  public void testSwitchWhereTheStiffIntegratorTakesOver() {
    // one of these switches is in the last explicit step before the check for a stiff system
    checkValue(
        "Table(NDSolveValue({y'(t)==-10^5*(y(t)-z(t)),z'(t)==If(z(t)<c,1,1/2),y(0)==0,z(0)==0},"
            + "z(3),{t,0,3})-(3+c)/2,{c,0.0311,0.0314,0.00002})", //
        "0");
  }

  @Test
  public void testStopWhereTheStiffIntegratorTakesOver() {
    checkValue(
        "Table(NDSolveValue({y'(t)==-10^5*(y(t)-z(t)),z'(t)==1,y(0)==0,z(0)==0,"
            + "WhenEvent(z(t)>c,\"StopIntegration\")},z,{t,0,3})[\"Domain\"][[1,2]]-c,"
            + "{c,0.0311,0.0314,0.00002})", //
        "0");
  }

  @Test
  public void testVectorOfSwitches() {
    checkValue("NDSolveValue({y'(t)==-Sign(y(t)),y(0)=={1,-2}},y(1/2),{t,0,3})", //
        "{1/2,-3/2}");
    checkValue("NDSolveValue({y'(t)==-Sign(y(t)),y(0)=={1,-2}},y(3),{t,0,3})", //
        "{0,0}");
  }

  @Test
  public void testMethodsWithSwitches() {
    check("Max(Abs((NDSolveValue({y'(t)==If(y(t)<1,1,3)+Floor(t),y(0)==0},y(2),{t,0,2},"
        + "Method->#)-5)&/@{\"Adams\",\"BDF\",\"ExplicitRungeKutta\",\"Extrapolation\"}))<10^-6", //
        "True");
  }

  @Test
  public void testDiscontinuityProcessingOption() {
    checkValue("NDSolveValue({y'(t)==UnitStep(t-1),y(0)==0},y(2),{t,0,2},"
        + "Method->{\"DiscontinuityProcessing\"->True})", //
        "1");
    check("NDSolveValue({y'(t)==UnitStep(t-1),y(0)==0},y(2),{t,0,2},"
        + "Method->{\"DiscontinuityProcessing\"->7})//Head", //
        "NDSolveValue");
  }

  @Test
  public void testCrossingsAreLocatedToRoundingErrors() {
    check("Max(Abs({NDSolveValue({y'(t)==Which(y(t)<1,1,y(t)<3,2,True,5-y(t)),y(0)==0},y(3),"
        + "{t,0,3})-(5-2*Exp(-1)),"
        + "NDSolveValue({y'(t)==If(y(t)<1,1,1/4),z'(t)==UnitStep(y(t)-1),y(0)==0,z(0)==0},"
        + "z(2.5),{t,0,2.5})-3/2}))<10^-12", //
        "True");
  }

  @Test
  public void testSurfaceReachedWithoutSlope() {
    // rounding errors of 10^-16 in the cube move its zero by 10^-5
    check("Max(Abs({NDSolveValue({y'(t)==If((t-1)^3>0,5,1),y(0)==0},y(2),{t,0,2})-6,"
        + "NDSolveValue({y'(t)==3*(t-1)^2,z'(t)==If(y(t)>=0,3,-1),y(0)==-1,z(0)==0},z(3),"
        + "{t,0,3})-5}))<10^-4", //
        "True");
  }

  /**
   * Checks that <code>value</code> has 30 digits and differs from <code>exact</code> by less than
   * 10^-28.
   */
  private void checkDigits(String value, String exact) {
    check("({Precision(#),Abs(#-(" + exact + "))<10^-28})&[" + value + "]", //
        "{30,True}");
  }

  @Test
  public void testWorkingPrecisionWithJumpsInTime() {
    checkDigits("NDSolveValue({y'(t)==Floor(-t)-y(t),y(0)==0},y(3),{t,0,3},WorkingPrecision->30)", //
        "-3+Exp(-1)+Exp(-2)+Exp(-3)");
    checkDigits("NDSolveValue({y'(t)==Floor(t^2),y(0)==0},y(2),{t,0,2},WorkingPrecision->30)", //
        "5-Sqrt(2)-Sqrt(3)");
    // backwards
    checkDigits("NDSolveValue({y'(t)==UnitStep(t+1/3),y(0)==1},y(-1),{t,-1,1},"
        + "WorkingPrecision->30)", //
        "2/3");
  }

  @Test
  public void testWorkingPrecisionWithJumpsInTheState() {
    checkDigits("NDSolveValue({y'(t)==y(t)+UnitStep(y(t)-2),y(0)==1},y(1),{t,0,1},"
        + "WorkingPrecision->30)", //
        "3*Exp(1-Log(2))-1");
    // slides along y == 0 from t == 2/3 until t == 2, where the force gets larger than the friction
    checkDigits("NDSolveValue({y'(t)==-2*Sign(y(t))+t,y(0)==1},y(3),{t,0,3},"
        + "WorkingPrecision->30)", //
        "1/2");
    checkDigits("NDSolveValue({x''(t)==-x(t)-Sign(x'(t))/10,x(0)==1,x'(0)==0},x(Pi),{t,0,4},"
        + "WorkingPrecision->30)", //
        "-4/5");
  }

  @Test
  public void testWorkingPrecisionWhereASurfaceIsTouched() {
    // y(t) == (1-t/2)^2 until it reaches zero, and zero from there
    checkValue("NDSolveValue({y'(t)==If(y(t)>0,-Sqrt(y(t)),0),y(0)==1},y(3),{t,0,3},"
        + "WorkingPrecision->30)", //
        "0");
    // y(t) == (t-1)^2 doesn't get negative
    checkValue("NDSolveValue({y'(t)==2*(t-1),z'(t)==If(y(t)>=0,3,-1),y(0)==1,z(0)==0},z(3),"
        + "{t,0,3},WorkingPrecision->30)", //
        "9");
  }

  @Test
  public void testOutputDimensions() {
    check("(#(\"OutputDimensions\")&)/@NDSolveValue({m'(t)=={{0,2},{0,0}}.m(t),v'(t)=={1,2},"
        + "y'(t)==1,m(0)=={{1,0,3},{0,1,1}},v(0)=={0,0},y(0)==0},{m,v,y},{t,0,2})", //
        "{{2,3},{2},{}}");
  }

  @Test
  public void testMatrixUnknown() {
    checkValue("NDSolveValue({m'(t)=={{0,2},{0,0}}.m(t),m(0)=={{1,0,3},{0,1,1}}},m(2),{t,0,2})", //
        "{{1,4,7},{0,1,1}}");
    checkValue("NDSolveValue({m''(t)==-m(t),m(0)=={{1,2}},m'(0)=={{0,1}}},m'(1.0),{t,0,2})", //
        "{{-Sin(1.0),Cos(1.0)-2*Sin(1.0)}}");
  }
}
