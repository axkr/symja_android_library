package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * The discrete Gaussian kernel, the filters of a matrix and a <code>Part</code> span which runs
 * past the end of an expression.
 */
public class FilterAndPartSpanTest extends ExprEvaluatorTestCase {

  @Test
  public void testRangeFilter() {
    check("RangeFilter({1, 5, 2, 8, 3}, 1)", //
        "{4,4,6,6,5}");
    check("RangeFilter({{1, 5, 2}, {8, 3, 0}, {4, 4, 9}}, {0, 1})", //
        "{{4,4,3},{5,8,3},{0,5,5}}");
    check("RangeFilter({1, 2}, x)", //
        "RangeFilter({1,2},x)");
  }

  @Test
  public void testEntropyFilter() {
    check("EntropyFilter({4, 4, 7, 7}, 1)", //
        "{0,2/3*Log(3/2)+Log(3)/3,2/3*Log(3/2)+Log(3)/3,0}");
  }

  @Test
  public void testBilateralFilter() {
    // the step is high against the spread 0.1 of the values and stays
    check("BilateralFilter({1, 1, 1, 9, 9, 9}, 2, 0.1)", //
        "{1.0,1.0,1.0,9.0,9.0,9.0}");
    // both weights, by hand: distance 1, difference 1
    check("w = Exp(-1/8)*Exp(-1/2); Max(Abs(BilateralFilter({2, 3}, 2, 1) "
        + "- {(2 + 3*w)/(1 + w), (3 + 2*w)/(1 + w)})) < 10^-12", //
        "True");
    // two rows: the distance on the diagonal is Sqrt(2)
    check("w = Exp(-1/2); Abs(BilateralFilter({{8, 0}, {0, 0}}, 1, Infinity)[[2, 2]] "
        + "- 8*w^2/(1 + 2*w + w^2)) < 10^-12", //
        "True");
    check("{BilateralFilter({1, 2}, 0, 1), BilateralFilter({1, x}, 1, 1)}", //
        "{BilateralFilter({1,2},0,1),BilateralFilter({1,x},1,1)}");
  }

  @Test
  public void testMeanShiftFilter() {
    check("MeanShiftFilter({1, 2, 9, 10, 11}, 1, 2)", //
        "{1.5,1.5,9.5,10.0,10.5}");
    // 0.3-0.2 counts as 0.1
    check("MeanShiftFilter({0.2, 0.3}, 1, 0.1)", //
        "{0.25,0.25}");
    check("MeanShiftFilter({{1, 2}, {9, 10}}, 1, 2)", //
        "{{1.5,1.5},\n" + " {9.5,9.5}}");
    check("MeanShiftFilter({1, 2, 3}, 2, Infinity)", //
        "{2.0,2.0,2.0}");
  }

  @Test
  public void testLaplacianGaussianFilter() {
    // the second derivative of a parabola, away from the border
    check("LaplacianGaussianFilter({0, 1, 4, 9, 16, 25, 36}, 1)[[2 ;; 6]]", //
        "{2.0,2.0,2.0,2.0,2.0}");
    // the answer to a unit impulse is the kernel
    check("m = Normal(SparseArray({5, 5} -> 1, {9, 9})); "
        + "Max(Abs(LaplacianGaussianFilter(m, {3, 1.3})[[2 ;; 8, 2 ;; 8]] "
        + "- GaussianMatrix({3, 1.3}, {2, 0}) - GaussianMatrix({3, 1.3}, {0, 2}))) < 10^-10", //
        "True");
    check("Max(Abs(LaplacianGaussianFilter(ConstantArray(5, {4, 4}), 2))) < 10^-10", //
        "True");
    // message: 0 is not a valid neighborhood range specification.
    check("LaplacianGaussianFilter({1, 2}, 0)", //
        "LaplacianGaussianFilter({1,2},0)");
  }

  @Test
  public void testGradientOrientationFilter() {
    check("GradientOrientationFilter({{0, 1, 2}, {0, 1, 2}}, 1)", //
        "{{0.0,0.0,0.0},\n" + " {0.0,0.0,0.0}}");
    check("GradientOrientationFilter({{0, 0}, {1, 1}}, 1)", //
        "{{1.5708,1.5708},\n" + " {1.5708,1.5708}}");
    // brighter to the right and to the top, and to the left and to the top
    check("{GradientOrientationFilter({{1, 2, 3}, {0, 1, 2}, {-1, 0, 1}}, 1)[[2, 2]], "
        + "GradientOrientationFilter({{3, 2, 1}, {2, 1, 0}, {1, 0, -1}}, 1)[[2, 2]]}", //
        "{0.785398,-0.785398}");
    check("GradientOrientationFilter({{0.1, 0.1}, {0.1, 0.1}}, 1)", //
        "{{0.0,0.0},\n" + " {0.0,0.0}}");
  }

  @Test
  public void testGaussianMatrix() {
    // Default kernel Exp(-s^2)*BesselI(k, s^2) with s == r/2, scaled to the sum 1: the
    // centre of GaussianFilter(delta, 1) is 0.6419840455055237 (a Real32 sample), and not the
    // 0.619 of the sampled Gaussian
    check("Max(Abs(GaussianMatrix(1) - {{0.00987648032605648, 0.07962752133607864, "
        + "0.00987648032605648}, {0.07962752133607864, 0.6419840455055237, 0.07962752133607864}, "
        + "{0.00987648032605648, 0.07962752133607864, 0.00987648032605648}})) < 10^-7", //
        "True");
    check("{Dimensions(GaussianMatrix(2)), Abs(Total(GaussianMatrix(2), 2) - 1) < 10^-12}", //
        "{{5,5},True}");
    check("Abs(Total(GaussianMatrix({3, 1.5}), 2) - 1) < 10^-12", //
        "True");
    // sigma^2 == 900: Exp(-900) underflows and BesselI(k, 900.0) overflows, but the weights keep
    // the ratios BesselI(k, 900)/BesselI(0, 900)
    check("m = GaussianMatrix({20, 30}); {Abs(Total(m, 2) - 1) < 10^-12, "
        + "Abs(m[[21, 22]]/m[[21, 21]] - N(BesselI(1, 900)/BesselI(0, 900), 30)) < 10^-12, "
        + "Abs(m[[21, 41]]/m[[21, 21]] - N(BesselI(20, 900)/BesselI(0, 900), 30)) < 10^-12}", //
        "{True,True,True}");
  }

  @Test
  public void testGaussianFilterOfLists() {
    check("GaussianFilter({0., 0., 1., 0., 0.}, 1)", //
        "{0.0,0.0993805,0.801239,0.0993805,0.0}");
    check("GaussianFilter({{0., 0., 0.}, {0., 1., 0.}, {0., 0., 0.}}, 1) == GaussianMatrix(1)", //
        "True");
    // the values beyond the border are those of the border, so a constant stays constant
    check("Max(Abs(GaussianFilter({3., 3., 3., 3.}, 2) - 3.)) < 10^-12", //
        "True");
  }

  @Test
  public void testFiltersOfAMatrix() {
    check("MeanFilter({{1, 2}, {3, 4}}, 1)", //
        "{{5/2,5/2},{5/2,5/2}}");
    check("MaxFilter({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, 1)", //
        "{{5,6,6},{8,9,9},{8,9,9}}");
    check("MinFilter({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, 1)", //
        "{{1,1,2},{1,1,2},{4,4,5}}");
    check("MedianFilter({{1, 2, 9}, {3, 4, 5}, {6, 7, 8}}, 1)[[2, 2]]", //
        "5");
    // the list filters are unchanged
    check("MeanFilter({0., 0., 1., 0., 0.}, 1)", //
        "{0.0,0.333333,0.333333,0.333333,0.0}");
  }

  @Test
  public void testPartSpanPastTheEnd() {
    // Part::take: Cannot take positions 11 through 17 in f[a,b]. - an
    // IndexOutOfBoundsException was thrown here
    check("f(a, b)[[11 ;; 17, 2 ;; 3]]", //
        "f(a,b)[[11;;17,2;;3]]", //
        "Part: Cannot take positions 11 through 17 in f(a,b).");
    check("{{1,2,3},{4,5,6}}[[1 ;; 4, 2 ;; 3]]", //
        "{{1,2,3},{4,5,6}}[[1;;4,2;;3]]", //
        "Part: Cannot take positions 1 through 4 in {{1,2,3},{4,5,6}}.");
    check("{{1,2,3},{4,5,6}}[[1 ;; 2, 2 ;; 3]]", //
        "{{2,3},{5,6}}");
    // the same for an assignment to the parts
    check("data = f(a, b); data[[22 ;; 30, 1 ;; 9]] = 1.; data", //
        "f(a,b)", //
        "Part: Cannot take positions 22 through 30 in f(a,b).");
    check("m = {{1,2,3},{4,5,6}}; m[[1 ;; 2, 2 ;; 3]] = 0; m", //
        "{{1,0,0},{4,0,0}}");
  }
}
