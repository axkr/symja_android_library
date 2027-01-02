package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;

/**
 * <code>InterpolatingFunctionCoordinates</code>, <code>InterpolatingFunctionGrid</code>,
 * <code>InterpolatingFunctionValuesOnGrid</code> and <code>RunThrough</code>.
 */
@Isolated("changes a size limit of the JVM")
public class InterpolatingFunctionGridTest extends ExprEvaluatorTestCase {

  private static final String ACCESSORS = "{InterpolatingFunctionCoordinates(ipf), "
      + "InterpolatingFunctionGrid(ipf), InterpolatingFunctionValuesOnGrid(ipf)}";

  @Test
  public void testOneVariable() {
    check("ipf = Interpolation({2, 7, 1, 8}); " + ACCESSORS, //
        "{{{1,2,3,4}},{{1},{2},{3},{4}},{2,7,1,8}}");
    // the points in ascending order of their abscissas
    check("ipf = Interpolation({{5, 1}, {2, 6}, {3, 3}}, InterpolationOrder -> 1); " + ACCESSORS, //
        "{{{2,3,5}},{{2},{3},{5}},{6,3,1}}");
    // one machine number makes all the points machine numbers
    check("ipf = Interpolation({{0.5, 2}, {1.5, 4}, {2, 3}}); " + ACCESSORS, //
        "{{{0.5,1.5,2.0}},{{0.5},{1.5},{2.0}},{2.0,4.0,3.0}}");
  }

  @Test
  public void testTwoVariables() {
    check("ipf = Interpolation({{{0, 0}, 2}, {{0, 1}, 4}, {{1, 0}, 7}, {{1, 1}, 6}}, "
        + "InterpolationOrder -> 1); " + ACCESSORS, //
        "{{{0,1},{0,1}},{{{0,0},{0,1}},{{1,0},{1,1}}},{{2,4},{7,6}}}");
    // exact values keep the grid exact
    check("ipf = ListInterpolation({{2, 4}, {7, 6}}); " + ACCESSORS, //
        "{{{1,2},{1,2}},{{{1,1},{1,2}},{{2,1},{2,2}}},{{2,4},{7,6}}}");
    // the default order 3 is too high for two points along an axis: ListInterpolation::inhr
    check("{Check(ListInterpolation({{2, 4}, {7, 6}}), failed), "
        + "Check(ListInterpolation({{2, 4}, {7, 6}}, InterpolationOrder -> 1), failed) // Head}", //
        "{failed,InterpolatingFunction}");
    check("ipf = ListInterpolation({{2, 4, 5}, {7, 6, 1}}, {{0, 1}, {0, 1}}); "
        + "{InterpolatingFunctionCoordinates(ipf), ipf(1/2, 1/4)}", //
        "{{{0,1},{0,1/2,1}},81/16}");
    check("ipf = ListInterpolation({{2, 4.5}, {7, 6}}); " + ACCESSORS, //
        "{{{1.0,2.0},{1.0,2.0}},{{{1.0,1.0},{1.0,2.0}},{{2.0,1.0},{2.0,2.0}}},{{2.0,4.5},{7.0,6.0}}}");
  }

  @Test
  public void testPointsNearestToTheInterval() {
    // the cubic between 7 and 8 goes through 6,7,8,9 and not through the point at 0
    check("f=Interpolation({{0,3},{6,1},{7,5},{8,2},{9,4},{20,0}});"
        + "{f(15/2),InterpolatingPolynomial({{6,1},{7,5},{8,2},{9,4}},15/2),f(7.5),f'(15/2),f'(7.5)}", //
        "{29/8,29/8,3.625,-7/2,-3.5}");
    // the same function in the other forms of the data
    check("d={{0,3},{6,1},{7,5},{8,2},{9,4},{20,0}};"
        + "{Interpolation({{#1},#2}&@@@d)[13/2],Interpolation(d)[13/2],"
        + "ListInterpolation(Last/@d,{First/@d})[13/2],Interpolation({#1,{#2,2*#2}}&@@@d)[6.5]}", //
        "{37/8,37/8,37/8,{4.625,9.25}}");
    // points at the same distance: the side with fewer points, the right one first
    check("Interpolation({{0,1},{1,4},{2,0},{3,3},{4,1},{5,6}},InterpolationOrder->2)[5/2]-"
        + "InterpolatingPolynomial({{2,0},{3,3},{4,1}},5/2)", //
        "0");
    check("Interpolation({{0,3},{6,1},{7,5},{8,2},{9,4},{20,0}},InterpolationOrder->4)[15/2]-"
        + "InterpolatingPolynomial({{0,3},{6,1},{7,5},{8,2},{9,4}},15/2)", //
        "0");
  }

  @Test
  public void testMatrixOfValues() {
    // the same local polynomials as for the points of the grid
    check("m=Table(Mod(2*i^2+j^3,5),{i,5},{j,6});"
        + "{ListInterpolation(m)[7/2,9/4]==Interpolation(Flatten(Table({{i,j},Part(m,i,j)},{i,5},{j,6}),1))[7/2,9/4],"
        + "ListInterpolation(Table(i^3-j^2,{i,4},{j,4}))[3/2,5/2]}", //
        "{True,-23/8}");
  }

  @Test
  public void testScatteredPoints() {
    // rows {x, y, f} which are no complete grid: linear on the Delaunay triangles
    check("ipf = Interpolation({{0, 2, 1}, {1, 4, 0}, {2, 3, -1}}); "
        + "{ipf(1, 3), ipf(3/2, 13/4), ipf(\"Domain\")}", //
        "{0.0,-0.5,{{0.0,2.0},{2.0,4.0}}}");
    check("ipf = Interpolation({{0, 2, 1}, {1, 4, 0}, {2, 3, -1}}); "
        + "{InterpolatingFunctionGrid(ipf), InterpolatingFunctionValuesOnGrid(ipf)}", //
        "{{{0.0,2.0},{1.0,4.0},{2.0,3.0}},{1.0,0.0,-1.0}}");
    check("ipf = Interpolation({{0., 0., 1.}, {2., 0., 3.}, {0., 2., 5.}, {2., 3., 0.}, "
        + "{1., 1., 2.}}, InterpolationOrder -> 1); "
        + "{ipf(1, 1), ipf(1/2, 1/2), ipf(1/2, 0), InterpolatingFunctionCoordinates(ipf)}", //
        "{2.0,1.5,1.5,InterpolatingFunctionCoordinates(InterpolatingFunction({{0.0,2.0},{0.0,3.0}},<>))}");
    // outside the triangles the nearest one continues linearly, also beyond the bounding box, with
    // the message InterpolatingFunction::femdmval
    check("ipf = Interpolation({{0., 0., 1.}, {2., 0., 3.}, {0., 2., 5.}, {2., 3., 0.}, "
        + "{1., 1., 2.}}, InterpolationOrder -> 1); "
        + "{ipf(0.5, 2.9), ipf(3, 1), ipf(-1, -1), Check(ipf(-1, -1), failed), "
        + "Check(ipf(1, 1), failed)}", //
        "{3.96667,2.0,0.0,failed,2.0}");
    // a complete grid of rows {x, y, f}
    check("ipf = Interpolation({{0, 0, 2}, {0, 1, 4}, {1, 0, 7}, {1, 1, 6}}, "
        + "InterpolationOrder -> 1); {ipf(1/2, 1/2), InterpolatingFunctionCoordinates(ipf)}", //
        "{19/4,{{0,1},{0,1}}}");
    // the points {x, y} on a line have no triangles (Interpolation::umesh), and a point given twice
    // no value (Interpolation::indp)
    check("Interpolation({{0, 0, 1}, {1, 1, 2}, {2, 2, 0}}, InterpolationOrder -> 1) // Head", //
        "Interpolation");
    check("Interpolation({{0, 0, 1}, {1, 0, 2}, {0, 1, 0}, {1, 0, 3}}, InterpolationOrder -> 1) // Head", //
        "Interpolation");
    check("Check(Interpolation({{0, 0, 1}, {1, 1, 2}, {2, 2, 0}}, InterpolationOrder -> 1), "
        + "failed)", //
        "failed");
    check("Check(Interpolation({{0, 0, 1}, {1, 0, 2}, {0, 1, 0}, {1, 0, 3}}, "
        + "InterpolationOrder -> 1), failed)", //
        "failed");
    // order 3 is reduced to 1, and exact data are taken as machine numbers
    check("Check(Interpolation({{0, 2, 1}, {1, 4, 0}, {2, 3, -1}}), failed)", //
        "failed");
    check("Check(Interpolation({{0., 2., 1.}, {1., 4., 0.}, {2., 3., -1.}}, "
        + "InterpolationOrder -> All), failed) // Head", //
        "InterpolatingFunction");
  }

  @Test
  public void testDifferentialEquation() {
    check("ipf = NDSolveValue({y'(t) == 2*y(t), y(0) == 3}, y, {t, 0, 1/2}); "
        + "{c = First(InterpolatingFunctionCoordinates(ipf)); First(c), Last(c), "
        + "Length(InterpolatingFunctionGrid(ipf)) == Length(c), "
        + "First(InterpolatingFunctionValuesOnGrid(ipf))}", //
        "{0.0,0.5,True,3.0}");
  }

  @Test
  public void testNoGrid() {
    check("InterpolatingFunctionGrid(ipf)", //
        "InterpolatingFunctionGrid(ipf)");
  }

  @Test
  @DisabledOnOs(OS.WINDOWS)
  @Tag(TestTags.SLOW)
  public void testRunThrough() {
    boolean osAccess = Config.OS_ACCESS_ENABLED;
    int maxAstSize = Config.MAX_AST_SIZE;
    Config.OS_ACCESS_ENABLED = true;
    try {
      // cat gives its input back, which is read as an expression
      check("RunThrough(\"cat\", 1 + 2*u)", //
          "1+2*u");
      check("RunThrough(\"cat\", {\"ab\", 7})", //
          "{ab,7}");
      // an echoed input larger than a pipe buffer must not stop the command; the test limit on
      // the size of an expression would refuse the string
      Config.MAX_AST_SIZE = 200000;
      check("StringLength(RunThrough(\"cat\", StringRepeat(\"ab\", 60000)))", //
          "120000");
      // a large error output next to the standard output must not stop the command either
      check("r = RunProcess({\"sh\", \"-c\", \"head -c 100000 /dev/zero | tr '\\\\0' e >&2; echo ok\"});"
          + "{r(\"ExitCode\"), StringLength(r(\"StandardError\")), r(\"StandardOutput\")}", //
          "{0,100000,ok\n}");
      // a child left running holds the pipes open; its output is read only for a short time
      long start = System.currentTimeMillis();
      check("RunProcess({\"sh\", \"-c\", \"sleep 8 & echo started\"}, \"StandardOutput\")", //
          "started\n");
      org.junit.jupiter.api.Assertions.assertTrue(System.currentTimeMillis() - start < 6000);
    } finally {
      Config.OS_ACCESS_ENABLED = osAccess;
      Config.MAX_AST_SIZE = maxAstSize;
    }
    // without OS access: RunThrough::sandbox and $Failed
    check("RunThrough(\"cat\", 1 + 2*u)", //
        "$Failed");
  }
}
