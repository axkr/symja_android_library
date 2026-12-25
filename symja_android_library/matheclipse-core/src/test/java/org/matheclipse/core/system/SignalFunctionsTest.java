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
    check("{Head(First(LowpassFilter(Range(100), 1, 99))), "
        + "Head(LowpassFilter(Table(i + j, {i, 8}, {j, 8}), 1)[[1, 1]])}", //
        "{Real,Real}");
  }

  @Test
  public void testTukeyAndGaussianWindowParameter() {
    check("TukeyWindow({-1/2, -3/8, 0, 1/4, 7/16, 1/2, 2/3}, 1/2)", //
        "{0,1/2,1,1,1/2*(1-1/Sqrt(2)),0,0}");
    check("FunctionExpand(TukeyWindow(x, 1/2))", //
        "Piecewise({{1,x>=-1/4&&x<=1/4},{1/2*(1+Cos(4*Pi*(1/4+x))),x>=-1/2&&x<-1/4},{1/2*(\n"
            + "1+Cos(4*Pi*(-1/4+x))),x>1/4&&x<=1/2}},0)");
    // a taper which reaches the centre is a cosine
    check("TukeyWindow({0, 1/4, 1/3}, 2)", //
        "{1,1/2,1/4}");
    // a window without a taper, and the default parameters
    check("{TukeyWindow(0.4, 0), TukeyWindow(2/5, 2/3) == TukeyWindow(2/5)}", //
        "{1.0,True}");
    check("{GaussianWindow(1/4, 1/2), GaussianWindow(1/4, 3/10) == GaussianWindow(1/4), GaussianWindow(3/4, 1/2)}", //
        "{1/E^(1/8),True,0}");
  }

  @Test
  public void testFrequencyFilterDefaultLength() {
    // 60 - (n - 1) sums are inside of the data: the kernels have 33, 13, 9, 7 and 45 values
    check("Table(Length(LowpassFilter(Range(1.0, 60), w, Automatic, DirichletWindow, Padding -> None)), "
        + "{w, {0.2, 0.5, 1, 2, 3}})", //
        "{28,48,52,54,16}");
    // the default length follows from the cutoff, not from the length of the data
    check("Chop(LowpassFilter(Range(20)^2, 1.0) - LowpassFilter(Range(20)^2, 1.0, 9)) == ConstantArray(0, 20)", //
        "True");
  }

  @Test
  public void testFrequencyFilterRanks() {
    // an array of rank 3 is filtered along each of its levels
    check("LowpassFilter({{{1, 2}}, {{3, 4}}}, 1/2, 2)", //
        "{{{1,3/2}},{{2,5/2}}}");
    // the shape of the sums which are inside of the data
    check("{LowpassFilter({{1, 2}, {3, 4}, {5, 6}}, 1, 3, Padding -> None), "
        + "LowpassFilter({{1, 2, 3}, {3, 4, 5}}, 1, 3, Padding -> None)}", //
        "{{{}},{}}");
  }

  @Test
  public void testFrequencyFilterMatrixLength() {
    // the kernel isn't longer than the shorter level
    check("LowpassFilter({{1., 2, 5, 3}, {4, 5, 6, 0}, {0, 3, 1, 1}}, 1) == "
        + "LowpassFilter({{1., 2, 5, 3}, {4, 5, 6, 0}, {0, 3, 1, 1}}, 1, 3)", //
        "True");
    check("LowpassFilter(Transpose({{1., 2, 5, 3}, {4, 5, 6, 0}, {0, 3, 1, 1}}), 1) == "
        + "LowpassFilter(Transpose({{1., 2, 5, 3}, {4, 5, 6, 0}, {0, 3, 1, 1}}), 1, 3)", //
        "True");
  }

  @Test
  public void testFrequencyFilterEvenKernel() {
    // halfway between the samples the response of all frequencies isn't a unit impulse
    check("HighpassFilter({2., 3, 7, 1, 4, 4}, 1, 4)", //
        "{0.838746,0.947069,2.44703,1.78807,0.873351,1.86179}");
    check("Chop(HighpassFilter({2., 3, 7, 1, 4, 4}, 1, 4) - N(HighpassFilter({2, 3, 7, 1, 4, 4}, 1, 4)))", //
        "{0,0,0,0,0,0}");
  }

  @Test
  public void testFrequencyFilterWindowAndPadding() {
    // the kernel {1/Pi, 1/2, 1/Pi} divided by its sum
    check("Simplify(LowpassFilter({4, 1, 7, 3}, Pi/2, 3, DirichletWindow, Padding -> 0)*(1/2 + 2/Pi) - "
        + "({4, 1, 7, 3}/2 + {1, 11, 4, 7}/Pi))", //
        "{0,0,0,0}");
    check("LowpassFilter({4., 1, 7, 3}, 1, 3, {1, 1, 1}) == LowpassFilter({4., 1, 7, 3}, 1, 3, DirichletWindow)", //
        "True");
    // the paddings are the values before and behind the data
    check("Table(Chop(LowpassFilter({4., 1, 7, 3}, 1, 3, Padding -> p[[1]]) - "
        + "LowpassFilter(Join({p[[2]]}, {4., 1, 7, 3}, {p[[3]]}), 1, 3)[[2;;-2]]), "
        + "{p, {{\"Fixed\", 4, 3}, {\"Periodic\", 3, 4}, {\"Reflected\", 1, 7}, {\"Reversed\", 4, 3}, {2, 2, 2}}})", //
        "{{0,0,0,0},{0,0,0,0},{0,0,0,0},{0,0,0,0},{0,0,0,0}}");
    // a list of another length is no window
    check("LowpassFilter({4., 1, 7, 3}, 1, 3, {1, 1})", //
        "LowpassFilter({4.0,1,7,3},1,3,{1,1})");
    // no sum is inside of the data
    check("LowpassFilter({4., 1, 7, 3}, 1, 5, Padding -> None)", //
        "{}");
    // the digits of the data are kept
    check("LowpassFilter({4`30, 1, 7, 3}, 1, 3)-LowpassFilter({4, 1, 7, 3}, 1, 3)//N//Abs//Max//#<10^(-28)&", //
        "True");
  }

  @Test
  public void testPeaksAtAScale() {
    check("Map(FindPeaks({0, 3, 2, 9/4, 0, 1, 0, 4, 0}, #)&, {0, 1/2, 1})", //
        "{{{2,3},{4,9/4},{6,1},{8,4}},{{2,3},{6,1},{8,4}},{{2,3},{8,4}}}");
    // the default scale is 2/3
    check("{PeakDetect({0, 3, 2, 9/4, 0, 1, 0, 4, 0}), FindPeaks({0, 3, 2, 9/4, 0, 1, 0, 4, 0})}", //
        "{{0,1,0,0,0,1,0,1,0},{{2,3},{6,1},{8,4}}}");
    // the cut-offs, at their own scales
    check("FindPeaks({0, 3, 2, 9/4, 0, 1, 0, 4, 0}, 1/2, 1, 2)", //
        "{{2,3},{8,4}}");
    check("FindPeaks({0, 3, 2, 9/4, 0, 1, 0, 4, 0}, 1, 0, {3/2, 1/2})", //
        "{{2,3},{8,4}}");
    // but not at greater scales
    check("{FindPeaks({0, 2, 0}, 1/2, {1/2, 1}), FindPeaks({0, 2, 0}, 1/2, 0, {1, 1})}", //
        "{FindPeaks({0,2,0},1/2,{1/2,1}),FindPeaks({0,2,0},1/2,0,{1,1})}");
    // the padding is one more element at each end
    check("{FindPeaks({3, 1, 4, 1, 3}, 1), FindPeaks({3, 1, 4, 1, 3}, 1, Padding -> 0)}", //
        "{{{1,3},{3,4},{5,3}},{{3,4}}}");
    // the default scale grows with the length of the list
    check("Table(Length(FindPeaks(Join({0, 2.0, 0.4, 1, 0}, ConstantArray(0, n)))), {n, {1, 95}})", //
        "{2,1}");
    check("FindPeaks({1, 2, 1}, -1)", //
        "FindPeaks({1,2,1},-1)");
    // the waves survive, not the ripples on them
    check("Length(FindPeaks(Table(Sin(x/8.0) + Mod(7*x, 5)/20, {x, 0, 150}), 4))", //
        "4");
  }

  /** The smoothed maximum between two equal peaks may lie halfway between two elements. */
  @Test
  public void testSymmetricPeaks() {
    check("Map(FindPeaks({0,0,0,0,0,0,0,1,0,0,1,0,0,0,0,0,0,0}, #)&, {1/2, 5, 100})", //
        "{{{8,1},{11,1}},{{8,1}},{{8,1}}}");
    check("PeakDetect({0,0,0,0,0,0,0,1,0,0,1,0,0,0,0,0,0,0}, 5)", //
        "{0,0,0,0,0,0,0,1,0,0,0,0,0,0,0,0,0,0}");
    // an even distance, and a list which isn't symmetric
    check("FindPeaks({0,0,0,0,0,0,0,1,0,1,0,0,0,0,0,0,0}, 5)", //
        "{{8,1}}");
    check("FindPeaks({0,0,0,0,0,0,0,1,0,0.001,1,0,0,0,0,0,0,0}, 5)", //
        "{{11,1}}");
    check("FindPeaks(Join(ConstantArray(0,40), {1,0,0,1}, ConstantArray(0,400)), 3)", //
        "{{41,1}}");
    // the outer peaks stay apart from the pair in the middle
    check("FindPeaks({0,5,0,0,0,0,5,0,0,5,0,0,0,0,5,0}, 2)", //
        "{{2,5},{7,5},{15,5}}");
    // the smoothed value between the peaks is smaller at every scale, until only rounding errors
    // are left
    check("Map(FindPeaks({1,0,0,1}, #)&, {1, 20, 1000})", //
        "{{{1,1},{4,1}},{{1,1},{4,1}},{{1,1},{4,1}}}");
  }

  @Test
  public void testRadiusOfEachLevel() {
    check("MeanFilter({{1, 2, 3}, {4, 5, 6}}, {0, 1})", //
        "{{3/2,2,5/2},{9/2,5,11/2}}");
    check("MaxFilter({{1, 2, 3}, {4, 5, 6}}, {1, 0})", //
        "{{4,5,6},{4,5,6}}");
    check("MedianFilter({4, 1, 7}, {1})", //
        "{5/2,4,4}");
    check("MinFilter({4, 1, 7}, {1, 2})", //
        "MinFilter({4,1,7},{1,2})");
    // the sign of a radius doesn't matter
    check("MaxFilter({4, 1, 7, 2}, -1)", //
        "{4,7,7,7}");
  }

  @Test
  public void testUpsampleLevels() {
    check("Upsample({{a, b}, {c, d}}, 2)", //
        "{{a,0,b,0},{0,0,0,0},{c,0,d,0},{0,0,0,0}}");
    check("Upsample({{a, b}}, {2, 3}, {2, 1}, 7)", //
        "{{7,7,7,7,7,7},{a,7,7,b,7,7}}");
    check("Upsample({{a, b}, {c, d}}, {2})", //
        "Upsample({{a,b},{c,d}},{2})");
    check("Upsample({{a, b}, {c}}, 2)", //
        "Upsample({{a,b},{c}},2)");
    check("Upsample({{a, b}}, 2, 1, x)", //
        "Upsample({{a,b}},2,1,x)");
    check("Upsample({{a, b}, {c, d}}, {2, 0})", //
        "Upsample({{a,b},{c,d}},{2,0})");
  }

  @Test
  public void testPeaksOfLongLists() {
    // two peaks in every five values, one of them above the threshold
    check("d=Table({0, 5, 0, 1, 0}[[Mod(k, 5, 1)]], {k, 15000}); "
        + "{Length(FindPeaks(d, 0)), Length(FindPeaks(d, 0, 0, 2)), Total(PeakDetect(d, 1/10, 0, 2))}", //
        "{6000,3000,3000}");
  }
}
