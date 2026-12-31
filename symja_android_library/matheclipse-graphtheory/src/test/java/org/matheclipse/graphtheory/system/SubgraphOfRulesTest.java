package org.matheclipse.graphtheory.system;

import org.junit.jupiter.api.Test;

/** Subgraph of a graph given by rules. */
public class SubgraphOfRulesTest extends AbstractTestCase {

  @Test
  public void testSubgraphOfRules() {
    check("VertexList(Subgraph({a -> b, b -> c, c -> d, d -> a}, {b, c, d}))", //
        "{b,c,d}");
    check("EdgeList(Subgraph({a -> b, b -> c, c -> d, d -> a}, {b, c, d}))", //
        "{b->c,c->d}");
  }

  @Test
  public void testSubgraphOptions() {
    check("g=Subgraph(Graph({a -> b, b -> c, c -> a}), {b, c}, VertexSize->Large); "
        + "{EdgeList(g), Options(g)}", //
        "{{b->c},{VertexSize->{Large}}}");
    check("Subgraph(Graph({a -> b, b -> c}), {b, c}, 5)", //
        "Subgraph(Graph({a,b,c},{a->b,b->c}),{b,c},5)");
  }

  @Test
  public void testOptionsOfTheGraph() {
    check("g=Graph({a -> b, b -> c, c -> a}, VertexSize->{a->Large, c->Small}); "
        + "{Options(Subgraph(g, {a, b})), Options(Subgraph(g, {a, b}, VertexSize->Small))}", //
        "{{VertexSize->{a->Large}},{VertexSize->{Small}}}");
    check("g=Graph({a -> b, b -> c, c -> a}, VertexCoordinates->{{0,0},{2,0},{1,1}}); "
        + "Options(Subgraph(g, {b, c}))", //
        "{VertexCoordinates->{{2,0},{1,1}}}");
  }

  @Test
  public void testEdgeCountOfRules() {
    check("EdgeCount({a -> b, a -> b, b -> c, c -> a})", //
        "4");
  }

  @Test
  public void testValuesOfTheVerticesInAnotherOrder() {
    check("g=Graph({a -> b, b -> c, c -> d}, VertexCoordinates->{{0,0},{3,0},{1,2},{5,5}}); "
        + "h=Subgraph(g, {d, b}); {VertexList(h), Options(h)}", //
        "{{d,b},{VertexCoordinates->{{5,5},{3,0}}}}");
    check("g=Graph({a -> b, b -> c, c -> d}, VertexWeight->{2,4,6,8}); "
        + "Options(Subgraph(g, {c, a}))", //
        "{VertexWeight->{6,2}}");
  }
}
