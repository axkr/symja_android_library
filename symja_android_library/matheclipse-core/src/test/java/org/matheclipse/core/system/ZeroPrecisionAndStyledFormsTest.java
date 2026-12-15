package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

/**
 * Numbers of precision 0, the TeX form of styled expressions and arrays of RGB channels in
 * <code>ArrayPlot</code>.
 */
public class ZeroPrecisionAndStyledFormsTest extends ExprEvaluatorTestCase {

  @Test
  public void testZeroPrecision() {
    // N(x, 0) is a zero whose accuracy is -Log10(Abs(x)), rounded once from extended digits
    check("InputForm(Accuracy(N(2/7, 0)))", //
        "0.5440680443502757`");
    check("InputForm(Accuracy(N(5/3, 0)))", //
        "-0.22184874961635637`");
    check("InputForm(Accuracy(N(Sqrt(7), 0)))", //
        "-0.4225490200071284`");
    check("Precision(N(2/7, 0))", //
        "0");
    check("N(2/7, 0) == 0", //
        "True");
    // magnitudes beyond the machine range, and complex numbers
    check("InputForm(Accuracy(N(3*10^500, 0)))", //
        "-500.47712125471963`");
    check("InputForm(Accuracy(N(4/9*10^-450, 0)))", //
        "450.35218251811136`");
    check("InputForm(Accuracy(N(3 + 4*I, 0)))", //
        "-0.6989700043360189`");
    // machine numbers keep their values, exact zeros and symbols stay
    check("N(2.25, 0)", //
        "2.25");
    check("N({0, 2.25, w}, 0)", //
        "{0,2.25,w}");
    check("Map(Precision, N({1/9, 13/2}, 0))", //
        "{0,0}");
    check("Precision(N(7/2, 0.))", //
        "0");
  }

  @Test
  public void testNegativePrecision() {
    // a negative precision is raised to the lower bound 0 with a message
    check("Precision(N(2/7, -3))", //
        "0");
    check("N(2/7, -3)", //
        "0.0");
    assertEquals("precsm", evaluator.getEvalEngine().getMessageShortcut());
    // a precision which is no real number is refused
    check("N(2/7, b)", //
        "N(2/7,b)");
    assertEquals("precbd", evaluator.getEvalEngine().getMessageShortcut());
  }

  @Test
  public void testZeroOfAccuracyInSums() {
    // a zero of a given accuracy stays next to symbolic terms as the error bound of the sum
    check("InputForm(0``2 + z)", //
        "0``2 + z");
    check("InputForm(N(Sqrt(5) + z, 0))", //
        "0``-0.349485 + z");
    check("InputForm(0``2 + z + 0``3)", //
        "0``1.95861 + z");
    check("InputForm(2.5`4 - 2.5`4 + z)", //
        "0``3.30103 + z");
    // the precision of N(x, 0) carries over to the exact numbers it is combined with
    check("InputForm(N(3/8, 0) + 2)", //
        "2`0.726999");
    check("Precision(N(3/8, 0) + 2)", //
        "0.7269987279362624");
    check("Precision(N(3/8, 1/2) + 2)", //
        "1.3016323462331665");
    check("InputForm(N(3/8, 0) * 5)", //
        "0``-0.273001");
    // coefficients which cancel to a zero of accuracy keep the term
    check("InputForm(0``2*z + 0``3*z)", //
        "0``1.95861*z");
    // a quantity absorbs a zero of accuracy as it absorbs a machine zero
    check("0``2 + Quantity(3, \"m\")", //
        "Quantity(3,\"Meters\")");
    // N(x, 0) doesn't raise the precision of the numbers beside it
    check("InputForm({N(3/8, 0), Gamma(3.5), Sin(1/5) + 0.25})", //
        "{0``0.425969,3.3233509704478426`,0.4486693307950612`}");
  }

  @Test
  public void testTeXFormStyle() {
    // a style without a color is no part of the TeX form
    check("TeXForm(Style(v, Bold)/4)", //
        "\\frac{v}{4}");
    check("TeXForm(Style(v, Italic, 18) + w)", //
        "w + v");
    // an evaluated color gives its components to \textcolor
    check("TeXForm(Style(v, Blue)/4)", //
        "\\frac{\\textcolor[rgb]{0,0,1}{v}}{4}");
    check("TeXForm(Style(v, RGBColor(1/4, 1, 0)))", //
        "\\textcolor[rgb]{0.25,1,0}{v}");
    check("TeXForm(Style(v, GrayLevel(0.75), Bold))", //
        "\\textcolor[gray]{0.75}{v}");
    // the content keeps the parentheses of its position
    check("TeXForm(w*Style(v + 1, Bold))", //
        "w \\cdot \\left( 1 + v\\right) ");
    // a color given as the FontColor option
    check("TeXForm(Style(v, FontColor -> Red))", //
        "\\textcolor[rgb]{1,0,0}{v}");
  }

  @Test
  public void testArrayPlotChannels() {
    // every channel of an {r, g, b} cell is shaded like a single value: 0 white, the largest
    // magnitude black. The raster lists the bottom row first.
    check("First(ArrayPlot({{{0, 0, 40}, {40, 40, 40}}, {{40, 0, 0}, {0, 40, 0}}}))", //
        "Raster({{{0.0,1.0,1.0},{1.0,0.0,1.0}},{{1.0,1.0,0.0},{0.0,0.0,0.0}}},{{0,0},{2,2}})");
    check("First(ArrayPlot({{{0.2, 0.4, 0.8}}}))", //
        "Raster({{{0.75,0.5,0.0}}},{{0,0},{1,1}})");
    // with a range of values the channels are positions in it, clamped to its ends
    check("First(ArrayPlot({{{0, 40, 100}}}, PlotRange -> {0, 80}))", //
        "Raster({{{1.0,0.5,0.0}}},{{0,0},{1,1}})");
  }
}
