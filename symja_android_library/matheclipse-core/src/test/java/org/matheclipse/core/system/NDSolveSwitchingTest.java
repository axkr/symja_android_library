package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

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
  public void testManyPieces() {
    // y == n after the sum of 1/k up to n, until it stays at 40
    checkValue(
        "NDSolveValue({y'(t)==Piecewise(Table({k+1,k<=y(t)<k+1},{k,0,39})),y(0)==0},"
            + "{y(HarmonicNumber(10)),y(5)},{t,0,5})", //
        "{10,40}");
    checkValue(
        "NDSolveValue({y'(t)==Piecewise(Table({k,y(t)<k},{k,1,40})),y(0)==0},"
            + "{y(HarmonicNumber(10)),y(5)},{t,0,5})", //
        "{10,40}");
    checkValue(
        "NDSolveValue({y'(t)==Piecewise(Table({k,y(t)>=k-1},{k,40,1,-1})),y(0)==0},"
            + "y(HarmonicNumber(10)),{t,0,3})", //
        "10");
    // slides along y == 11 between two of the pieces
    checkValue(
        "NDSolveValue({y'(t)==Piecewise(Table({If(k<12,1,-1),y(t)<k},{k,1,30})),y(0)==0},"
            + "{y(5),y(20)},{t,0,20})", //
        "{5,11}");
  }

  @Test
  public void testPiecesOfDiscreteVariables() {
    checkValue(
        "NDSolveValue({y'(t)==Piecewise({{1,d(t)==0},{3,d(t)==1}},7),y(0)==0,d(0)==0,"
            + "WhenEvent(t==1,d(t)->1)},y(2),{t,0,2},DiscreteVariables->{d})", //
        "1+3");
    // slides along y == 5 from t == 5/2 to the event
    checkValue(
        "NDSolveValue({y'(t)==Piecewise({{2,d(t)==1&&y(t)<5},{-1,d(t)==1},{1,y(t)<9}}),"
            + "y(0)==0,d(0)==1,WhenEvent(t==3,d(t)->0)},{y(1),y(3),y(4),y(8)},{t,0,8},"
            + "DiscreteVariables->{d})", //
        "{2,5,6,9}");
  }

  @Test
  public void testConditionalInsideOfASwitchingFunction() {
    checkValue(
        "NDSolveValue({y'(t)==1+UnitStep(If(y(t)>1,y(t)-2,-1)),y(0)==0},{y(1),y(3)},{t,0,3})", //
        "{1,4}");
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
  public void testDiscreteVariableSetToTheThreshold() {
    // b keeps its value between the events, so no flow tells the side of b == 0
    checkValue(
        "NDSolveValue({x'(t)==If(b(t)>0,1,-1),x(0)==0,b(0)==1,WhenEvent(x(t)>1,b(t)->0)},"
            + "x(5/2),{t,0,3},DiscreteVariables->{b})", //
        "1-3/2");
    checkValue(
        "NDSolveValue({x'(t)==If(b(t)>=0,1,-1),x(0)==0,b(0)==1,WhenEvent(x(t)>1,b(t)->0)},"
            + "x(5/2),{t,0,3},DiscreteVariables->{b})", //
        "5/2");
    checkValue(
        "NDSolveValue({x'(t)==Sign(b(t)),x(0)==0,b(0)==1,WhenEvent(x(t)>1,b(t)->0)},"
            + "x(5/2),{t,0,3},DiscreteVariables->{b})", //
        "1");
    checkValue(
        "NDSolveValue({x'(t)==Floor(b(t)),x(0)==0,b(0)==17/10,WhenEvent(x(t)>1,b(t)->2)},"
            + "x(5/2),{t,0,3},DiscreteVariables->{b})", //
        "1+3");
    checkValue(
        "NDSolveValue({x'(t)==If(b(t)>0&&x(t)<3,1,-1),x(0)==0,b(0)==1,"
            + "WhenEvent(x(t)>1,b(t)->0)},x(5/2),{t,0,3},DiscreteVariables->{b})", //
        "1-3/2");
  }

  /** The bound of the inner branch is a distance <code>Abs(v(t))</code>. */
  @Test
  public void testConditionWithAbs() {
    checkValue("NDSolveValue({v'(t)==1-If(Abs(v(t))>=1/10,Sign(v(t))/2,0),v(0)==0},v(1),{t,0,3})", //
        "11/20");
    checkValue(
        "NDSolveValue({v'(t)==1-If(Abs(v(t))>=1/10,Sign(v(t))/2,5*v(t)),v(0)==0},v(1),{t,0,3})", //
        "1/10+(1-Log(2)/5)/2");
  }

  @Test
  public void testEventWhichSetsOffAnother() {
    // n counts the seconds; nothing passes a zero when it becomes 3
    checkValue(
        "NDSolveValue({x'(t)==1+m(t),x(0)==0,n(0)==0,m(0)==0,WhenEvent(Mod(t,1)==0,n(t)->n(t)+1),"
            + "WhenEvent(n(t)>=3,m(t)->1)},x(4),{t,0,4},DiscreteVariables->{n,m})", //
        "3+2");
    checkValue(
        "NDSolveValue({x'(t)==1+m(t),x(0)==0,n(0)==0,m(0)==0,WhenEvent(Mod(t,1)==0,n(t)->n(t)+1),"
            + "WhenEvent(n(t)==2,m(t)->1),WhenEvent(m(t)>1/2,n(t)->10)},"
            + "{x(4),n(7/2)},{t,0,4},DiscreteVariables->{n,m})", //
        "{2+4,11}");
    // the jump of x to 0 makes the second condition true
    checkValue(
        "NDSolveValue({x'(t)==1,x(0)==1/2,n(0)==0,WhenEvent(x(t)>1,x(t)->0),"
            + "WhenEvent(x(t)<1/4,n(t)->n(t)+1)},n(2),{t,0,2},DiscreteVariables->{n})", //
        "2");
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

  @Test
  public void testChainedComparisonOfDiscreteVariable() {
    // b stays exactly on the bound
    checkValue(
        "NDSolveValue({y'(t)==If(0<=b(t)<y(t)+1,1,-1),y(0)==5,b(0)==0,WhenEvent(t==3,b(t)->1)},"
            + "y(2),{t,0,4},DiscreteVariables->{b})", //
        "5+2");
    checkValue(
        "NDSolveValue({y'(t)==If(y(t)+1>b(t)>2,1,-1),y(0)==5,b(0)==2,WhenEvent(t==3,b(t)->1)},"
            + "y(2),{t,0,4},DiscreteVariables->{b})", //
        "5-2");
    checkValue(
        "NDSolveValue({y'(t)==If(3>=b(t)>-y(t),1,-1),y(0)==5,b(0)==3,WhenEvent(t==3,b(t)->4)},"
            + "y(4),{t,0,4},DiscreteVariables->{b})", //
        "5+3-1");
  }

  /** The function of the event stays near its zero, or is exactly zero for some time. */
  @Test
  @Timeout(30)
  public void testEventOnASurfaceWhichIsNotLeft() {
    // slides along x(t) == 1 from t == 2/3 on; the crossing is found once at least
    checkValue("NDSolveValue({x'(t)==If(x(t)>=1,-1,1)+0.5,x(0)==0,n(0)==0,"
        + "WhenEvent(x(t)>1,n(t)->1)},x(0.5),{t,0,2},DiscreteVariables->{n})", //
        "0.75");
    checkValue("NDSolveValue({x'(t)==If(x(t)<1,1,0),x(0)==0,n(0)==0,WhenEvent(x(t)>1,"
        + "n(t)->n(t)+1)},x(3),{t,0,3},DiscreteVariables->{n})", //
        "1");
    checkValue("NDSolveValue({x'(t)==If(t<1,1,If(t<2,0,1)),x(0)==0,n(0)==0,WhenEvent(x(t)>1,"
        + "n(t)->n(t)+1)},{x(3),n(2.5)},{t,0,3},DiscreteVariables->{n})", //
        "{2,1}");
  }

  /** The number of the events before the times 1/2, 3/2, 5/2, 7/2. */
  private void checkEvents(String condition, String numbers) {
    check("NDSolveValue({x'(t)==1, x(0)==0, n(0)==0, WhenEvent(" + condition
        + ", n(t)->n(t)+1)}, {n(1/2), n(3/2), n(5/2), n(7/2)}, {t, 0, 4}, "
        + "DiscreteVariables->{n})", numbers);
  }

  /** The function of the event stays at zero until it jumps, or it jumps to zero. */
  @Test
  public void testEventFunctionStaysAtZero() {
    checkEvents("If(t>1,1,0)>0", "{0.0,1.0,1.0,1.0}");
    checkEvents("If(t>1,-1,0)<0", "{0.0,1.0,1.0,1.0}");
    checkEvents("If(t>1,1.0,0.0)*0.3>0", "{0.0,1.0,1.0,1.0}");
    checkEvents("If(Mod(t,1)>0.4,1,0)>0", "{1.0,2.0,3.0,4.0}");
    checkEvents("If(t<1,-1,If(t<2,0,1))>0", "{0.0,0.0,1.0,1.0}");
    checkEvents("x(t)>0&&UnitStep(x(t)-1)>0", "{0.0,1.0,1.0,1.0}");
    checkEvents("Max(x(t)-2,0)>0", "{0.0,0.0,1.0,1.0}");
    // the condition holds where the function is zero
    checkEvents("If(t<1,-1,If(t<2,0,1))>=0", "{0.0,1.0,1.0,1.0}");
    checkEvents("If(t>1,1,0)>=0", "{0.0,0.0,0.0,0.0}");
    checkEvents("If(t>1,0,1)>=0", "{0.0,0.0,0.0,0.0}");
  }

  /** An equation becomes true where its difference jumps to zero, not where it leaves zero. */
  @Test
  public void testEquationStaysTrue() {
    checkEvents("If(t>1,0,1)==0", "{0.0,1.0,1.0,1.0}");
    checkEvents("If(t>1,1,0)==1", "{0.0,1.0,1.0,1.0}");
    checkEvents("If(t>1,1,0)==0", "{0.0,0.0,0.0,0.0}");
    checkEvents("UnitStep(t-1)*UnitStep(2-t)==0", "{0.0,0.0,1.0,1.0}");
    checkEvents("UnitStep(t-1)*UnitStep(3-t)==1", "{0.0,1.0,1.0,1.0}");
    checkEvents("Max(1-x(t),0)==0", "{0.0,1.0,1.0,1.0}");
    checkEvents("x(t)*(x(t)-3)==-2", "{0.0,1.0,2.0,2.0}");
  }

  @Test
  public void testEventFunctionStaysAtZeroBackward() {
    check("NDSolveValue({x'(t)==1, x(4)==4, n(4)==0, WhenEvent(If(t>1,0,1)>0, n(t)->n(t)+1)}, "
        + "{n(1/2), n(3/2)}, {t, 4, 0}, DiscreteVariables->{n})", "{1.0,0.0}");
  }

  /** A condition which holds from the start has no event there. */
  @Test
  public void testConditionHoldsAtStart() {
    check("NDSolveValue({x''(t)==-x(t), x(0)==1, x'(0)==0, n(0)==0, "
        + "WhenEvent(x(t)<=1, n(t)->n(t)+1)}, n(2), {t, 0, 2}, DiscreteVariables->{n})", "0.0");
  }

  @Test
  public void testEventLocatorStaysAtZero() {
    check("Reap(NDSolve({x'(t)==1, x(0)==0}, x, {t, 0, 3}, Method->{\"EventLocator\", "
        + "\"Event\"->If(t>1,1,0)>0, \"EventAction\":>Sow(t)}))[[2]]", "{{1.0}}");
  }

  /** Interpolation finds the place of such a jump only slowly. */
  @Test
  public void testConditionWhichJumps() {
    checkValue("Table(NDSolveValue({x'(t)==1,x(0)==0,n(0)==0,"
        + "WhenEvent(If(x(t)<c,-3/1000,1/2)>0,n(t)->x(t))},n(10),{t,0,10},"
        + "DiscreteVariables->{n}),{c,{1.234,3.007,5.5555,7.1,8.91}})", //
        "{1.234,3.007,5.5555,7.1,8.91}");
  }

  /** What counts as the same time depends on the length of the integration. */
  @Test
  public void testEventsCloseTogetherInAShortRange() {
    check("NDSolveValue({x'(t)==1,x(0)==0,n(0)==0,"
        + "WhenEvent(x(t)>10^-7+n(t)*2*10^-11&&n(t)<20,n(t)->n(t)+1)},n(10^-6),{t,0,10^-6},"
        + "DiscreteVariables->{n})", //
        "20.0");
  }

  /**
   * At <code>t=1</code> the condition holds for the old value of <code>s</code>, which the first
   * event changes. It becomes true again shortly after.
   */
  @Test
  public void testConditionWhichAnEventMakesFalse() {
    checkValue("NDSolveValue({x'(t)==1,x(0)==0,s(0)==0,n(0)==0,"
        + "WhenEvent(x(t)>1,s(t)->x(t),\"Alternative\"->{1,0,0,{}}),"
        + "WhenEvent(x(t)>1&&x(t)-s(t)>10^-5&&n(t)<1/2,n(t)->x(t),\"Alternative\"->{2,0,1,{}})},"
        + "n(3),{t,0,3},DiscreteVariables->{s,n})", //
        "1+10^-5");
  }

  @Test
  public void testConditionWhichHoldsForAShortTime() {
    check("NDSolveValue({x'(t)==1,x(0)==0,n(0)==0,"
        + "WhenEvent(x(t)>1.0001&&x(t)<1.001&&n(t)<5,n(t)->n(t)+1)},n(3),{t,0,3},"
        + "DiscreteVariables->{n})", //
        "1.0");
  }

  @Test
  public void testStiffSystemWithAlgebraicEquation() {
    // x(t) is Cos(t)
    check("With({v=NDSolveValue({x'(t)==-10^6*(x(t)-Cos(t))-Sin(t),0==y(t)^3+y(t)-x(t),x(0)==1,"
        + "y(0)==0.6},{x(1.0),y(1.0),x(2.0),y(2.0)},{t,0,2})},"
        + "Max(Abs({v[[1]]-Cos(1.0),v[[2]]^3+v[[2]]-v[[1]],v[[3]]-Cos(2.0),"
        + "v[[4]]^3+v[[4]]-v[[3]]}))<10^-6)", //
        "True");
    check("With({v=NDSolveValue({x'(t)==-10^6*(x(t)-Cos(t))-Sin(t),0==y(t)+Abs(y(t))*y(t)^3-x(t),"
        + "x(0)==1,y(0)==0.6},{x(2.0),y(2.0)},{t,0,2})},"
        + "Max(Abs({v[[1]]-Cos(2.0),v[[2]]+Abs(v[[2]])*v[[2]]^3-v[[1]]}))<10^-6)", //
        "True");
  }

  @Test
  public void testAlgebraicEquationWithEvent() {
    // y(t) follows the jump of n(t)
    checkValue("NDSolveValue({x'(t)==1,x(0)==0,0==y(t)+y(t)^3-n(t)*x(t),y(0)==0,n(0)==0,"
        + "WhenEvent(x(t)>1,n(t)->1)},{y(1/2),y(2)},{t,0,3},DiscreteVariables->{n})", //
        "{0,1}");
    // the event depends on the algebraic function: y(t)==1 at t==2
    checkValue("NDSolveValue({x'(t)==1,x(0)==0,0==y(t)+y(t)^3-x(t),y(0)==0,n(0)==0,"
        + "WhenEvent(y(t)>1,n(t)->x(t))},n(3),{t,0,3},DiscreteVariables->{n})", //
        "2");
  }

  /** An algebraic function jumps at a fixed time and sets off an event which stops there. */
  @Test
  public void testStopWhereAnAlgebraicFunctionJumps() {
    check("f = NDSolveValue({x'(t)==1,x(0)==0,y(t)+y(t)^3/100==x(t)/5+If(t<1/2,0,3),y(0)==0,"
        + "n(0)==0,WhenEvent(y(t)>1&&n(t)<1/2,{n(t)->n(t)+1,\"StopIntegration\"},"
        + "\"Alternative\"->{1,0,1})},{x,y,n},{t,0,2},DiscreteVariables->{n}); "
        + "{f[[1]](\"Domain\"),f[[1]](0.5),f[[2]](0.5),f[[3]](0.5),f[[3]](0.4)}", //
        "{{{0.0,0.5}},0.5,2.86487,1.0,0.0}");
    // the event stops the integration before the first step
    check("f = NDSolveValue({x'(t)==1,x(0)==0,y(t)+y(t)^3/100==x(t)/5+3,y(0)==3,n(0)==0,"
        + "WhenEvent(x(t)<1&&n(t)<1/2,{n(t)->n(t)+1,\"StopIntegration\"},"
        + "\"Alternative\"->{1,0,1})},{x,y,n},{t,0,2},DiscreteVariables->{n}); "
        + "{f[[1]](\"Domain\"),f[[1]](0),f[[2]](0),f[[3]](0)}", //
        "{{{0.0,0.0}},0.0,2.78418,1.0}");
  }

  /** An action sees the values of integer functions after the jump which triggers it. */
  @Test
  public void testIntegerFunctionInAction() {
    checkValue("NDSolveValue({x'(t)==1,x(0)==0,n(0)==5,WhenEvent(Mod(Floor(t),2)>1/2,"
        + "n(t)->Floor(t)),WhenEvent(Mod(Floor(t),2)<1/2,n(t)->Floor(t))},"
        + "{n(1/2),n(3/2),n(5/2),n(7/2)},{t,0,4},DiscreteVariables->{n})", //
        "{5,1,2,3}");
    checkValue("NDSolveValue({x'(t)==2,x(0)==0,n(0)==0,WhenEvent(Ceiling(x(t))>3/2,"
        + "n(t)->Ceiling(x(t))+10*Round(x(t)))},{n(1/4),n(1)},{t,0,3},DiscreteVariables->{n})", //
        "{0,12}");
  }

  /** An integer function which isn't a part of the condition has its value at the event. */
  @Test
  public void testOtherIntegerFunctionInAction() {
    checkValue("NDSolveValue({x'(t)==1,x(0)==0,y'(t)==-1,y(0)==3,n(0)==0,"
        + "WhenEvent(x(t)>1,n(t)->Floor(y(t)))},{n(1/2),n(2)},{t,0,3},DiscreteVariables->{n})", //
        "{0,2}");
    checkValue("NDSolveValue({x'(t)==1,x(0)==0,n(0)==0,"
        + "WhenEvent(x(t)>1,n(t)->Floor(2*t)+10*Ceiling(3*t)+100*IntegerPart(-t))},"
        + "{n(1/2),n(2)},{t,0,3},DiscreteVariables->{n})", //
        "{0,-68}");
  }

  /** A zero of a derivative is one event, also if another event comes after it. */
  @Test
  public void testDerivativeInConditionHappensOnce() {
    checkValue("NDSolveValue({x'(t)==Cos(3*t),x(0)==0,n(0)==0,h(0)==0,"
        + "WhenEvent(Mod(t,1/10)==0,h(t)->h(t)+1),WhenEvent(x'(t)<0,n(t)->n(t)+1)},"
        + "{n(0.5),n(0.53),n(0.7),n(0.95),h(0.95)},{t,0,1},DiscreteVariables->{n,h})", //
        "{0,1,1,1,9}");
    checkValue("NDSolveValue({x''(t)==-x(t),x(0)==0,x'(0)==1,n(0)==0,"
        + "WhenEvent(x''(t)>0,n(t)->n(t)+1)},{n(3),n(4),n(10),n(16)},{t,0,20},"
        + "DiscreteVariables->{n},PrecisionGoal->4,AccuracyGoal->4)", //
        "{0,1,2,3}");
    checkValue("NDSolveValue({x''(t)==-x(t),x(0)==0,x'(0)==1,n(0)==0,"
        + "WhenEvent(x''(t)>0,n(t)->n(t)+1)},{n(3),n(4),n(10),n(16)},{t,0,20},"
        + "DiscreteVariables->{n},Method->\"BDF\")", //
        "{0,1,2,3}");
  }

  /** An event where a right hand side jumps happens once, and a removed one stays removed. */
  @Test
  public void testEventAtJumpHappensOnce() {
    checkValue("NDSolveValue({x'(t)==If(t<1,1,-1),x(0)==0,n(0)==0,h(0)==0,"
        + "WhenEvent(Mod(t,1/4)==0,h(t)->h(t)+1),WhenEvent(t>1,n(t)->n(t)+1)},"
        + "{n(0.9),n(1.1),n(2.1),h(1.1),h(2.1)},{t,0,3},DiscreteVariables->{n,h})", //
        "{0,1,1,4,8}");
    checkValue("NDSolveValue({x'(t)==If(t<1,1,-1),x(0)==0,h(0)==0,"
        + "WhenEvent(Mod(t,1/4)==0,{h(t)->h(t)+1,\"RemoveEvent\"})},"
        + "{h(0.3),h(1.1),h(2.9)},{t,0,3},DiscreteVariables->{h})", //
        "{1,1,1}");
  }

  /** While the solution slides along a jump, its slope is the one of the surface. */
  @Test
  public void testDerivativeWhileSliding() {
    checkValue("NDSolveValue({x'(t)==-Sign(x(t)-Sin(t)),x(0)==1/2,n(0)==0,m(0)==0,h(0)==0,"
        + "WhenEvent(Mod(t,1/10)==0,h(t)->h(t)+1),WhenEvent(x'(t)<0,m(t)->m(t)+1),"
        + "WhenEvent(x'(t)>0,n(t)->n(t)+1)},{m(1.5),m(1.65),m(4.5),n(1.65),n(4.65),n(4.95)},"
        + "{t,0,5},DiscreteVariables->{n,m,h})", //
        "{0,1,1,0,0,1}");
  }

  /** Late events with <code>a || b</code> in their condition act together with the other ones. */
  @Test
  public void testLateEventsTogether() {
    String events = "WhenEvent(t>1, {a(t)->1}, \"Alternative\"->{0,0}), "
        + "WhenEvent(a(t)>1/2&&b(t)>1/2, {b(t)->0}, \"Alternative\"->{1,0,1}), "
        + "WhenEvent((a(t)>1/2&&b(t)>1/2||d(t)>3/2)&&d(t)<=1/2, {d(t)->1}, "
        + "\"Alternative\"->{2,0,1})";
    check("Through(NDSolveValue({a(0)==0, b(0)==1, d(0)==0, c'(t)==1, c(0)==0, " + events
        + "}, {a, b, d}, {t, 0, 2}, DiscreteVariables->{a, b, d})[1.5])", //
        "{1.0,0.0,1.0}");
  }

  /** The output of a limiter with a large gain, which is flat on both sides, is reversed. */
  @Test
  public void testAlgebraicLimiter() {
    checkValue("Through(NDSolveValue({0==x(t)+(-5+1000*x(t)+u(t)"
        + "-Min(15,Max(-15,-15000*(-5+1000*x(t)+u(t)))))/2000,x(0)==0,u'(t)==0,u(0)==0,"
        + "WhenEvent(t>=1/10,u(t)->10),WhenEvent(t>=1/5,u(t)->0)},{x,u},{t,0,0.3})[0.15])", //
        "{-15001/2000*5/(1+15001/2),10}");
    checkValue("NDSolveValue({0==x(t)+(-5+1000*x(t)+u(t)"
        + "-Min(15,Max(-15,-15000*(-5+1000*x(t)+u(t)))))/2000,x(0)==0,u'(t)==0,u(0)==0,"
        + "WhenEvent(t>=1/10,u(t)->10),WhenEvent(t>=1/5,u(t)->0)},x(0.25),{t,0,0.3})", //
        "15001/2000*5/(1+15001/2)");
  }

  /** The rounding errors of large terms keep the value of a small one moving. */
  @Test
  public void testAlgebraicValueOfSmallTerm() {
    check("Round(100*NDSolveValue({0==7*(p(t)+1.0*10^-6*(z(t)+Tanh(z(t))))-q(t),p'(t)==-p(t),"
        + "q'(t)==-q(t)+1.0*10^-4,p(0)==300,q(0)==2100,z(0)==0},{z(1),z(5)},{t,0,5}))", //
        "{803,1319}");
    // p(t) and q(t) are known: z+Tanh(z)==100/7*(1-E^(-t))
    check("Round(100*(z/.FindRoot(z+Tanh(z)==100/7*(1-E^(-{1,5}[[#]])),{z,10})))&/@{1,2}", //
        "{803,1319}");
  }

  /** A derivative in a condition is replaced by its right side, so that the condition changes. */
  @Test
  public void testConditionOfDerivative() {
    checkValue("NDSolveValue({x'(t)==-x(t),y'(t)==If(x'(t)>-1/2,1,0),x(0)==1,y(0)==0},"
        + "{y(1/5),y(1),y(2)},{t,0,2})", //
        "{0,1-Log(2),2-Log(2)}");
    checkValue("NDSolveValue({y'(t)==Piecewise({{1,x''(t)>-1/2}},0),2*x''(t)+2*x(t)==0,x(0)==1,"
        + "x'(0)==0,y(0)==0},y(2),{t,0,2})", //
        "2-Pi/3");
    checkValue("NDSolveValue({w'(t)==-w(t),x'(t)==If(w'(t)<-1/2,1,0),y'(t)==If(x'(t)>1/2,0,1),"
        + "w(0)==1,x(0)==0,y(0)==0},{x(2),y(2)},{t,0,2})", //
        "{Log(2),2-Log(2)}");
  }

  /** Neither branch of the condition agrees with the derivative in it. */
  @Test
  public void testContradictingConditionOfDerivative() {
    check("Quiet(Head(NDSolve({x'(t)+y'(t)==-x(t),y'(t)==If(x'(t)>-1/2,1,0),x(0)==0,y(0)==0},"
        + "{x,y},{t,0,1})))", //
        "NDSolve");
  }
}
