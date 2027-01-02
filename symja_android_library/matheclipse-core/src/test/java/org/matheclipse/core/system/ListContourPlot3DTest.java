package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** ListContourPlot3D draws level surfaces of a three dimensional array. */
public class ListContourPlot3DTest extends ExprEvaluatorTestCase {

  @Test
  public void testListContourPlot3DLevels() {
    // array[[i, j, k]] sits at {k - 1, j - 1, i - 1}: i + 2 j == 5 is z + 2 y == 2
    check(
        "g = ListContourPlot3D(Table(i + 2*j, {i, 3}, {j, 3}, {k, 2}), Contours -> {5}); "
            + "{Head(g), Union(Flatten(Cases(g, GraphicsComplex(p_, ___) :> "
            + "Round(p[[All, 3]] + 2*p[[All, 2]], 0.001), Infinity)))}", //
        "{Graphics3D,{2.0}}");
    // DataRange spreads the samples over the box
    check(
        "g = ListContourPlot3D(Table(k, {i, 2}, {j, 2}, {k, 5}), Contours -> {2, 4}, "
            + "DataRange -> {{0, 8}, {0, 1}, {0, 1}}); "
            + "Cases(g, GraphicsComplex(p_, ___) :> Union(Round(p[[All, 1]], 0.001)), Infinity)", //
        "{{2.0},{6.0}}");
    // no three dimensional array
    check("ListContourPlot3D({1, 2, 3})", //
        "ListContourPlot3D({1,2,3})");
  }

  /** The coordinates of the vertices of all surfaces of <code>g</code>, in one list. */
  private static final String POINTS = "p = Join@@Cases(g, GraphicsComplex(v_, ___) :> v, Infinity);";

  /** The points <code>{x, y, z, f}</code> of a grid give the surfaces of an array. */
  @Test
  public void testPointsOfAGrid() {
    // in any order, and without an even distance
    check("g = ListContourPlot3D(Reverse(Flatten(Table({x, y, z, x + 2*y - z}, "
        + "{x, {0, 1, 4}}, {y, {-1, 0, 3, 5}}, {z, {2, 3}}), 2)), Contours -> {1, 3}); " + POINTS
        + "{Length(Cases(g, _GraphicsComplex, Infinity)), Length(p) > 10, "
        + "Union(Round(p.{1, 2, -1}, 0.0001)), "
        + "Options(g, PlotRange)}", //
        "{2,True,{1.0,3.0},{PlotRange->{{0.0,4.0},{-1.0,5.0},{2.0,3.0}}}}");
    // the normals of a plane, also where the distances change
    check("n = Join@@Cases(g, (VertexNormals -> v_) :> v, Infinity); "
        + "Union(Round(Abs(n.{1, 2, -1})/Sqrt(6), 0.0001))", //
        "{1.0}");
  }

  /** Between scattered points the function is linear on the tetrahedra which join them. */
  @Test
  public void testScatteredPoints() {
    check("SeedRandom(11); d = RandomReal({-1, 1}, {300, 3}); "
        + "g = ListContourPlot3D(Map(Append(#, #.{1, 2, -1}) &, d), Contours -> {0, 1/2}); "
        + POINTS + "{Length(Cases(g, _GraphicsComplex, Infinity)), Length(p) > 100, "
        + "Union(Round(p.{1, 2, -1}, 0.0001))}", //
        "{2,True,{0.0,0.5}}");
    // a sphere is closed: it has no rim, and its Euler characteristic is 2
    check("g = ListContourPlot3D(Map(Append(#, #.#) &, d), Contours -> {0.3}, Mesh -> None); "
        + POINTS + "{FreeQ(g, _Line), Max(Map(Abs(Norm(#) - Sqrt(0.3)) &, p)) < 0.15, "
        + "f = Cases(g, Polygon(v_) :> v, Infinity)[[1]]; Length(p) + Length(f) - Length(Union(Map("
        + "Sort, Flatten(Map(Partition(Append(#, First(#)), 2, 1) &, f), 1))))}", //
        "{True,True,2}");
  }

  /** No thin sheets between distant points at the rim of a cloud. */
  @Test
  public void testRimOfScatteredPoints() {
    check("SeedRandom(5); g = ListContourPlot3D(Map(Append(#, Sin(#[[1]]*#[[2]]) - #[[3]]) &, "
        + "RandomReal({-2, 2}, {1000, 3})), Contours -> {0}); " + POINTS
        + "f = Cases(g, Polygon(v_) :> v, Infinity)[[1]]; {Length(f) > 1000, "
        + "Max(Map(Norm(p[[#[[1]]]] - p[[#[[2]]]]) &, "
        + "Flatten(Map(Partition(Append(#, First(#)), 2, 1) &, f), 1))) < 1.5}", //
        "{True,True}");
  }

  /** A lattice without its corners has many points on one sphere and in one plane. */
  @Test
  public void testPointsOfALattice() {
    check("d = Select(Flatten(Table({x, y, z}, {x, -3, 3}, {y, -3, 3}, {z, -3, 3}), 2), "
        + "#.# <= 12 &); g = ListContourPlot3D(Map(Append(#, First(#)) &, d), "
        + "Contours -> {1/2}, Mesh -> None, BoundaryStyle -> None); " + POINTS
        + "{Union(Round(p[[All, 1]], 0.0001)), "
        + "f = Cases(g, Polygon(v_) :> v, Infinity)[[1]]; "
        + "Round(Total(Map(Norm(Cross(p[[#[[2]]]] - p[[#[[1]]]], p[[#[[3]]]] - p[[#[[1]]]]))/2 &, "
        + "Flatten(Map(Table({#[[1]], #[[k]], #[[k + 1]]}, {k, 2, Length(#) - 1}) &, f), 1))), "
        + "0.001)}", //
        "{{0.5},28.0}");
  }

  @Test
  public void testPointsWhichSpanNoVolume() {
    check("ListContourPlot3D({{0, 0, 0, 1}, {1, 0, 0, 2}, {0, 1, 0, 3}, {1, 1, 0, 4}, {2, 1, 0, 5}})", //
        "ListContourPlot3D({{0,0,0,1},{1,0,0,2},{0,1,0,3},{1,1,0,4},{2,1,0,5}})");
  }
}
