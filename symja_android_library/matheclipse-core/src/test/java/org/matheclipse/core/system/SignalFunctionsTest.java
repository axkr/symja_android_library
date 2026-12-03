package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Tests for the discrete Hadamard and Hilbert transforms, the frequency and local filters and the
 * windows of <code>SignalFunctions</code>, <code>FilterFunctions</code> and
 * <code>WindowFunctions</code>.
 */
public class SignalFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testWindows() {
    check("{ExactBlackmanWindow(0), ExactBlackmanWindow(1/2), ExactBlackmanWindow(1)}", //
        "{1,8/1163,0}");
    // FunctionExpand gives one formula for each side
    check("FunctionExpand(PoissonWindow(x, 5))", //
        "Piecewise({{E^(-10*x),0<=x<=1/2},{E^(10*x),-1/2<=x&&x<0}},0)");
    check("FunctionExpand(BartlettHannWindow(x)) /. x -> -1/4", //
        "1/2");
    check("FunctionExpand(BohmanWindow(x)) /. x -> -1/4", //
        "1/Pi");
    check("{BartlettHannWindow(0), BartlettHannWindow(-1/2), BartlettHannWindow(1/3)}", //
        "{1,0,27/100}");
    check("{BohmanWindow(0), BohmanWindow(-1/4), BohmanWindow(1/2)}", //
        "{1,1/Pi,0}");
    check("{PoissonWindow(1/2), PoissonWindow(-1/8, 2), PoissonWindow(3/4)}", //
        "{1/E^3,1/Sqrt(E),0}");
    check("ExactBlackmanWindow(x)", //
        "ExactBlackmanWindow(x)");
  }

  @Test
  public void testDiscreteHadamardTransform() {
    check("DiscreteHadamardTransform({5, 1, 2, 2})", //
        "{5,1,2,2}");
    check("DiscreteHadamardTransform({3, 1, 4, 1, 5, 9, 2, 6})", //
        "{31/(2*Sqrt(2)),-13/(2*Sqrt(2)),-7/(2*Sqrt(2)),5/(2*Sqrt(2)),-1/(2*Sqrt(2)),-1/(\n2*Sqrt(2)),13/(2*Sqrt(2)),-3/(2*Sqrt(2))}");
    // the transform is its own inverse up to the order of the frequencies
    check("DiscreteHadamardTransform({u, v} /. {u -> 7, v -> 3})", //
        "{5*Sqrt(2),2*Sqrt(2)}");
    check("DiscreteHadamardTransform({x, y})", //
        "DiscreteHadamardTransform({x,y})");
    // the rows in the natural order
    check("DiscreteHadamardTransform({5, 1, 2, 2}, Method -> \"BitComplement\")", //
        "{5,2,1,2}");
  }

  @Test
  public void testDiscreteHilbertTransform() {
    // the transform of a cosine is a sine
    check("Chop(DiscreteHilbertTransform(Table(Cos(2*Pi*k/8), {k, 0, 7})) - N(Table(Sin(2*Pi*k/8), {k, 0, 7})))", //
        "{0,0,0,0,0,0,0,0}");
    check("DiscreteHilbertTransform({4, 4, 4})", //
        "{0,0,0}");
    check("DiscreteHilbertTransform({x, 1})", //
        "DiscreteHilbertTransform({x,1})");
    check("DiscreteHilbertTransform({{3, 3}, {3, 3}})", //
        "{{0,0},{0,0}}");
  }

  @Test
  public void testFrequencyFilters() {
    check("LowpassFilter({7., 7, 7, 7}, 1)", //
        "{7.0,7.0,7.0,7.0}");
    // a filter is linear
    check("Chop(BandpassFilter({2., 9, 4, 1, 7, 3}, {1/2, 2}) - 3*BandpassFilter({2., 9, 4, 1, 7, 3}/3, {1/2, 2}))", //
        "{0,0,0,0,0,0}");
    // the band stop and the band pass of the same length split the signal
    check("Chop(BandstopFilter({2., 9, 4, 1, 7}, {1/2, 2}) + BandpassFilter({2., 9, 4, 1, 7}, {1/2, 2}) - BandstopFilter({2., 9, 4, 1, 7}, {1/2, 1/2}))", //
        "{0,0,0,0,0}");
    check("HighpassFilter({1., 2, 3, 4, 5, 6}, 1, 3)", //
        "{0.611817,1.27022,1.90532,2.54043,3.17554,3.83394}");
    // exact data are filtered exactly; a matrix uses a kernel as long as its number of rows
    check("LowpassFilter({{1, 2, 3}, {4, 5, 6}}, 1)", //
        "{{1,3/2,5/2},{5/2,3,4}}");
    check("LowpassFilter({x, 1}, 1)", //
        "{x,1/2+x/2}");
    // a cutoff above Pi keeps all frequencies
    check("LowpassFilter({4, 1, 7}, 4)", //
        "{4,1,7}");
    check("LowpassFilter({4, 1, 7}, -1)", //
        "LowpassFilter({4,1,7},-1)");
    check("Chop(N(LowpassFilter({2, 9, 4, 1}, 1)) - LowpassFilter({2., 9, 4, 1}, 1))", //
        "{0,0,0,0}");
  }

  @Test
  public void testWienerFilter() {
    check("WienerFilter({2., 2., 2.}, 1)", //
        "{2.0,2.0,2.0}");
    check("WienerFilter({1., 8., 2., 9.}, 1, 0)", //
        "{1.0,8.0,2.0,9.0}");
    // a large noise power leaves the local means; the ends of the data are repeated
    check("WienerFilter({1., 8., 2., 9.}, 1, 1000)", //
        "{3.33333,3.66667,6.33333,6.66667}");
    check("WienerFilter({1., 8., 2., 9.}, 1)", //
        "{3.19048,3.66667,6.33333,6.80952}");
  }

  @Test
  public void testStandardDeviationFilter() {
    check("StandardDeviationFilter({2, 4, 8, 4}, 1)", //
        "{Sqrt(2),2*Sqrt(7/3),4/Sqrt(3),2*Sqrt(2)}");
    check("StandardDeviationFilter({6}, 2)", //
        "StandardDeviationFilter({6},2)");
  }

  @Test
  public void testGaborFilter() {
    // the response to an impulse is the matrix of the filter
    check("Chop(GaborFilter({0, 0, 1, 0, 0}, 1, {2}) - Join({0}, GaborMatrix(1, {2}), {0}))", //
        "{0,0,0,0,0}");
    // symbolic data
    check("Chop((GaborFilter({x, 1, 2}, 1, {2}) /. x -> 5) - GaborFilter({5, 1, 2}, 1, {2}))", //
        "{0,0,0}");
  }

  @Test
  public void testLongAndSmallSignals() {
    // a kernel as long as the data
    check("Length(LowpassFilter(Table(1.0, {6000}), 1))", //
        "6000");
    // the rounding threshold is relative to the data
    check("DiscreteHilbertTransform({1/10^12, 0, 0, 0}) * 10^12", //
        "{0.0,0.5,0.0,-0.5}");
    check("Chop(GaborFilter({1.0*^-17, 0, 0}, 1, {1}) * 10^17 - GaborFilter({1.0, 0, 0}, 1, {1}))", //
        "{0,0,0}");
    // a matrix with one row has neighbourhoods of 2 elements
    check("StandardDeviationFilter({{1, 2, 3}}, 1)", //
        "{{1/Sqrt(2),1,1/Sqrt(2)}}");
    check("StandardDeviationFilter({{5}}, 1)", //
        "StandardDeviationFilter({{5}},1)");
  }

  @Test
  public void testLargeOffsetsAndExactLimit() {
    // the variances of the neighbourhoods are those of the data without the offset
    check("Chop(WienerFilter({1000000001, 1000000002, 1000000009, 1000000002}, 1) - 1000000000 "
        + "- WienerFilter({1, 2, 9, 2}, 1), 1.0*^-6)", //
        "{0,0,0,0}");
    // larger exact data are filtered in machine numbers, a matrix counts both passes
    check("{Head(First(LowpassFilter(Range(100), 1))), "
        + "Head(LowpassFilter(Table(i + j, {i, 8}, {j, 8}), 1)[[1, 1]])}", //
        "{Real,Real}");
  }
}
