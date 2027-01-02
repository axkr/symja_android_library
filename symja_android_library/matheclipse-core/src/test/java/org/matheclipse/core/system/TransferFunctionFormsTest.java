package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Tests for <code>TransferFunctionExpand</code>, <code>TransferFunctionFactor</code>,
 * <code>TransferFunctionCancel</code> and <code>SingularValuePlot</code>.
 */
public class TransferFunctionFormsTest extends ExprEvaluatorTestCase {

  @Test
  public void testExpandAndFactor() {
    check("TransferFunctionExpand(TransferFunctionModel((s+2)*(s+5)/(s*(s+3)),s))", //
        "TransferFunctionModel({{{10+7*s+s^2}},3*s+s^2},s)");
    check("TransferFunctionFactor(TransferFunctionModel((s^2+7*s+10)/(s^2+3*s),s))", //
        "TransferFunctionModel({{{(2+s)*(5+s)}},s*(3+s)},s)");
    check("TransferFunctionFactor(7)", "TransferFunctionFactor(7)");
  }

  @Test
  public void testCancel() {
    check("TransferFunctionCancel(TransferFunctionModel({{{(s+2)*(s+5)}},{{(s+2)*(s+3)}}},s))", //
        "TransferFunctionModel({{{5+s}},3+s},s)");
    check("TransferFunctionCancel(TransferFunctionModel({{{(s+a)*(s-2)}},{{(s+a)*(s+b)}}},s))", //
        "TransferFunctionModel({{{-2+s}},b+s},s)");
    // only the poles in the left half-plane
    check("TransferFunctionCancel(TransferFunctionModel({{{(s+2)*(s-1)}},{{(s+2)*(s-1)*(s+3)}}},s),"
        + "Re(#)<0&)", //
        "TransferFunctionModel({{{-1+s}},-3+2*s+s^2},s)");
  }

  @Test
  public void testCancelWithTolerance() {
    String sys = "TransferFunctionModel({{{s+2.001}},{{(s+2)*(s+3)}}},s)";
    check("TransferFunctionCancel(" + sys + ",Tolerance->0.01)", //
        "TransferFunctionModel({{{1}},3+s},s)");
    check("TransferFunctionCancel(" + sys + ")", //
        "TransferFunctionModel({{{2.001+s}},(2+s)*(3+s)},s)");
  }

  @Test
  public void testSingularValuePlot() {
    check("Head(SingularValuePlot(TransferFunctionModel({{1/s,1/(s+1)},{2,1/s}},s)))", "Graphics");
    check("Head(SingularValuePlot(StateSpaceModel({{{-1}},{{1}},{{1}}}),{0.1,10}))", "Graphics");
    check("Head(SingularValuePlot(1/(1+I*w),{w,0.1,10},"
        + "ScalingFunctions->{\"Linear\",\"Absolute\"}))", //
        "Graphics");
    // the values of a diagonal matrix are 3 and 2 in the order of their size
    check("Union(Round(Cases(SingularValuePlot(TransferFunctionModel({{2,0},{0,3}},s),{1,2},"
        + "ScalingFunctions->\"Absolute\"),Line(x_)->x[[1,2]],Infinity)))", //
        "{2,3}");
    check("Head(SingularValuePlot(TransferFunctionModel(1/(s+a),s)))", "SingularValuePlot");
  }

  @Test
  public void testCancelKeepsSmallCoefficients() {
    check("TransferFunctionCancel(TransferFunctionModel({{{1.0*10^-11*(s+1)}},{{(s+1)*(s+2)}}},s))", //
        "TransferFunctionModel({{{1.*10^-11}},2+s},s)");
    check("TransferFunctionCancel(TransferFunctionModel({{{s+1}},{{(s+1)*(1.0*10^-12*s+1)}}},s))", //
        "TransferFunctionModel({{{1}},1.0+1.*10^-12*s},s)");
    // a pole near 0 doesn't become an integrator
    check("TransferFunctionCancel(TransferFunctionModel({{{s+1}},{{(s+1)*(s+1.0*10^-12)}}},s))", //
        "TransferFunctionModel({{{1}},1.*10^-12+s},s)");
    check("TransferFunctionCancel(TransferFunctionModel({{{s^2+2.0*s+5.0}},"
        + "{{(s^2+2.0*s+5.0)*(s+3)}}},s))", //
        "TransferFunctionModel({{{1}},3.0+s},s)");
  }
}
