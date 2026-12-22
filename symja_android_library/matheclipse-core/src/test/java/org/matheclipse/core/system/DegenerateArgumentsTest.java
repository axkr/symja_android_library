package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Empty, reversed and degenerate arguments. */
public class DegenerateArgumentsTest extends ExprEvaluatorTestCase {

  /** A curve or surface has the same measure if its parameters run backwards. */
  @Test
  public void testReversedParameterRange() {
    check("ArcLength({3*t,4*t},{t,2,0})", //
        "10");
    check("ArcLength({3*t,4*t},{t,2.0,0})", //
        "10.0");
    check("ArcLength({t,0},{t,2,0},\"Polar\")", //
        "2");
    check("Area({u,v,0},{u,2,0},{v,0,3})", //
        "6");
    check("Perimeter({u,v},{u,2,0},{v,0,3})", //
        "10");
    check("Volume({u,v,w},{u,2,0},{v,0,3},{w,1,0})", //
        "6");
    // the order of symbolic bounds is unknown
    check("ArcLength({t,0},{t,b,a})", //
        "a-b");
  }

  @Test
  public void testFlatTriangle() {
    check("{Area(Triangle({{0,0},{1,2},{3,6}})),Perimeter(Triangle({{0,0},{1,2},{3,6}}))}", //
        "{Undefined,Undefined}");
    check("Perimeter(Triangle({{0,0},{3,0},{0,4}}))", //
        "12");
  }

  /** The flat regions are segments: they have a length, but no area and no perimeter. */
  @Test
  public void testFlatRegions() {
    check("Map(Area,{Polygon({{0,0},{1,2},{3,6},{2,4}}),Rectangle({1,0},{1,4}),"
        + "Parallelogram({1,1},{{1,2},{-2,-4}})})", //
        "{Undefined,Undefined,Undefined}");
    check("Map(Perimeter,{Polygon({{0,0},{1,2},{3,6},{2,4}}),Rectangle({1,0},{1,4}),"
        + "Parallelogram({1,1},{{1,2},{-2,-4}})})", //
        "{Undefined,Undefined,Undefined}");
    check("Map(#(Triangle({{0,0},{3,4},{6,8}}))&,{RegionMeasure,ArcLength})", //
        "{10,10}");
    check("Map(RegionMeasure(Triangle({{0,0},{3,4},{6,8}}),#)&,{0,1,2})", //
        "{Infinity,10,0}");
    check("{Area(Rectangle({1,0},{3,4})),Perimeter(Parallelogram({1,1},{{3,0},{0,4}})),"
        + "ArcLength(Triangle({{0,0},{3,0},{0,4}}))}", //
        "{8,14,Undefined}");
    // a symbolic corner decides nothing
    check("Area(Rectangle({0,0},{a,2}))", //
        "2*Abs(a)");
  }

  @Test
  public void testEmptyList() {
    check("RootMeanSquare({})", //
        "RootMeanSquare({})");
    check("RootMeanSquare({{},{}})//InputForm", //
        "RootMeanSquare({{}, {}})");
    // Norm: The first Norm argument should be a scalar, vector or matrix.
    check("{ManhattanDistance({},{}),ChessboardDistance({},{})}", //
        "{ManhattanDistance({},{}),ChessboardDistance({},{})}");
  }

  @Test
  public void testIntegerPartOfInfinity() {
    check("{IntegerPart(ComplexInfinity),IntegerPart(-Infinity)}", //
        "{ComplexInfinity,-Infinity}");
  }
}
