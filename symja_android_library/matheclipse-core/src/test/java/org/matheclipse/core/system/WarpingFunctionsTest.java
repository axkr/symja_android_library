package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Tests for <code>WarpingDistance</code>, <code>WarpingCorrespondence</code> and
 * <code>ClusteringComponents</code>.
 */
public class WarpingFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testWarpingDistance() {
    check("{WarpingDistance({2, 5, 9}, {2, 2, 6, 9}), WarpingCorrespondence({2, 5, 9}, {2, 2, 6, 9})}", //
        "{1.0,{{1,1,2,3},{1,2,3,4}}}");
    check("WarpingDistance({{0, 0}, {3, 4}}, {{0, 0}, {6, 8}})", //
        "5.0");
    // a band of radius 0 matches equal positions only
    check("{WarpingDistance({1, 2, 9}, {1, 9, 9}), WarpingDistance({1, 2, 9}, {1, 9, 9}, 0), WarpingDistance({1, 2, 9}, {1, 9, 9}, {\"SakoeChiba\", 1})}", //
        "{1.0,7.0,1.0}");
    check("WarpingDistance({1, 5}, {2, 4}, DistanceFunction -> (Abs(#1 - #2)^2 &))", //
        "2.0");
    check("WarpingDistance({1, 2}, {x, 3})", //
        "WarpingDistance({1,2},{x,3})");
    // True and False count as 1 and 0
    check("WarpingDistance({True, False, True}, {False, True})", //
        "1.0");
  }

  @Test
  public void testClusteringComponents() {
    check("ClusteringComponents({100, 3, 101, 4, 200}, 3)", //
        "{1,2,1,2,3}");
    check("ClusteringComponents({{1, 50}, {2, 51}}, 2)", //
        "{{1,2},{1,2}}");
    // the rows are the items at level 1
    check("ClusteringComponents({{0, 0}, {9, 9}, {0, 1}}, 2, 1)", //
        "{1,2,1}");
    check("ClusteringComponents({4, 5, 6}, 1)", //
        "{1,1,1}");
    check("ClusteringComponents(x)", //
        "ClusteringComponents(x)");
  }

  @Test
  public void testRadiusZero() {
    // the band stays connected if the second sequence is shorter or a little longer
    check("{WarpingDistance({1, 2, 3, 4, 5}, {1, 2, 3}, 0), "
        + "WarpingDistance({1, 2, 3}, {1, 2, 3, 4, 5}, 0)}", //
        "{4.0,4.0}");
    check("WarpingCorrespondence({1, 2, 3, 4, 5, 6}, {1, 2, 3, 4, 5, 6, 7}, 0)", //
        "{{1,2,3,4,4,5,6},{1,2,3,4,5,6,7}}");
  }
}
