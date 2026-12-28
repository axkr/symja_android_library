package org.matheclipse.io.system;

import org.junit.jupiter.api.Test;

/** <code>ClusteringTree</code>, which needs the graph functions. */
public class ClusteringTreeTest extends AbstractTestCase {

  private static final String WEIGHTS = "(Options(#,VertexWeight)[[1,2]])&";

  @Test
  public void testTree() {
    // 3 and 4 are merged first, then 8, then 20
    check("t=ClusteringTree({3,4,8,20});{VertexCount(t),EdgeList(t)}", //
        "{7,{1->2,1->3,2->4,2->5,4->6,4->7}}");
    check(WEIGHTS + "[t]", //
        "{12.0,4.0,0,1.0,0,0,0}");
  }

  @Test
  public void testLinkage() {
    check("Table((Options(ClusteringTree({0,1,5},ClusterDissimilarityFunction->l),VertexWeight)"
        + "[[1,2,1]]),{l,{\"Single\",\"Complete\",\"Average\",\"Centroid\"}})", //
        "{4.0,5.0,4.5,4.5}");
  }

  @Test
  public void testCollapsed() {
    check("VertexCount(ClusteringTree({3,4,8,20},4.5))", //
        "3");
    check("VertexCount(ClusteringTree({\"pin\",\"pan\",\"wolf\"}))", //
        "5");
  }

  @Test
  public void testInvalid() {
    check("ClusteringTree({1,q})", //
        "ClusteringTree({1,q})");
  }
}
