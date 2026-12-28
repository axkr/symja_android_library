package org.matheclipse.graphtheory.system;

import org.junit.jupiter.api.Test;

/** The empty cycle visits every vertex of a graph with a single vertex. */
public class SingleVertexCycleTest extends AbstractTestCase {

  @Test
  public void testHamiltonianGraphQ() {
    check("HamiltonianGraphQ(Graph({v}, {}))", //
        "True");
    check("HamiltonianGraphQ(Graph({v, w}, {}))", //
        "False");
    check("HamiltonianGraphQ(Graph({v <-> w}))", //
        "False");
  }

  @Test
  public void testFindHamiltonianCycle() {
    check("FindHamiltonianCycle(Graph({v}, {}))", //
        "{{}}");
    check("FindHamiltonianCycle(Graph({v <-> w}))", //
        "{}");
  }
}
