package org.matheclipse.graphtheory.system;

import org.junit.jupiter.api.Test;

/** Graph layouts and named graphs. */
public class GraphLayoutTest extends AbstractTestCase {

  @Test
  public void testNamedGraphLayoutOptions() {
    check("ToString(Options(CompleteGraph(4)), InputForm)", //
        "{GraphLayout->\"StarEmbedding\"}");
    check("ToString(Options(CompleteGraph(7)), InputForm)", //
        "{GraphLayout->{\"CircularEmbedding\",\"OptimalOrder\"->False}}");
    check("ToString(Options(CompleteGraph({3,1})), InputForm)", //
        "{GraphLayout->{\"MultipartiteLayout\",\"VertexPartition\"->{3,1}}}");
    check("ToString(Options(CompleteGraph(6, GraphLayout -> \"SpringEmbedding\")), InputForm)", //
        "{GraphLayout->\"SpringEmbedding\"}");
    check("ToString(Options(GridGraph({4,2})), InputForm)", //
        "{GraphLayout->{\"GridEmbedding\",\"Dimension\"->{4,2}}}");
    check("ToString(Options(TuranGraph(8, 3)), InputForm)", //
        "{GraphLayout->{\"MultipartiteLayout\",\"VertexPartition\"->{3,3,2}}}");
    check("ToString(Options(CycleGraph(6)), InputForm)", //
        "{GraphLayout->\"CircularEmbedding\"}");
    check("ToString(Options(WheelGraph(6)), InputForm)", //
        "{GraphLayout->\"StarEmbedding\"}");
  }

  @Test
  public void testGeneratorsWithoutLayout() {
    // a graph without a layout of its own carries no GraphLayout option
    check("{Options(HypercubeGraph(2)), Options(PathGraph({a, b, c})), Options(ButterflyGraph(1))}", //
        "{{},{},{}}");
    check("ToString(Options(PathGraph({a, b}, GraphLayout -> \"SpiralEmbedding\")), InputForm)", //
        "{GraphLayout->\"SpiralEmbedding\"}");
    check("GraphEmbedding(PathGraph({x, y, z, w}))", //
        "{{0.0,0.0},{1.0,0.0},{2.0,0.0},{3.0,0.0}}");
    check("GraphEmbedding(Graph({p -> q, q -> r, r -> s}))", //
        "{{0.0,0.0},{1.0,0.0},{2.0,0.0},{3.0,0.0}}");
    check("Round(GraphEmbedding(CycleGraph(6)), 0.001)", //
        "{{-0.866,0.5},{0.0,1.0},{0.866,0.5},{0.866,-0.5},{0.0,-1.0},{-0.866,-0.5}}");
    check("Round(GraphEmbedding(CompleteGraph({3, 1})), 0.001)", //
        "{{0.0,-0.359},{0.0,0.0},{0.0,0.359},{1.0,0.0}}");
  }

  @Test
  public void testKnightTourGraph() {
    check("ToString(Options(KnightTourGraph(2, 5)), InputForm)", //
        "{GraphLayout->{\"VertexLayout\"->{\"GridEmbedding\",\"Dimension\"->{5,2}},"
            + "\"PackingLayout\"->None}}");
    check("EdgeList(KnightTourGraph(2, 4))", //
        "{1<->7,2<->8,3<->5,4<->6}");
    check("{VertexCount(KnightTourGraph(4, 4)), EdgeCount(KnightTourGraph(4, 4))}", //
        "{16,24}");
    // the centre of the 3x3 board is isolated
    check("VertexDegree(KnightTourGraph(3, 3), 5)", //
        "0");
    check("GraphEmbedding(KnightTourGraph(2, 3))", //
        "{{1.0,1.0},{1.0,2.0},{1.0,3.0},{2.0,1.0},{2.0,2.0},{2.0,3.0}}");
    check("KnightTourGraph(0, 3)", //
        "KnightTourGraph(0,3)");
  }

  @Test
  public void testPetersenGraphCoordinates() {
    check("c = VertexCoordinates /. Options(PetersenGraph(4, 1)); Round(c, 0.001)", //
        "{{1.0,0.0},{0.0,-1.0},{-1.0,0.0},{0.0,1.0},{2.0,0.0},{0.0,-2.0},{-2.0,0.0},{0.0,2.0}}");
    check("Round(GraphEmbedding(PetersenGraph())[[{3, 8}]], 0.001)", //
        "{{-0.588,-0.809},{-1.176,-1.618}}");
  }

  @Test
  public void testWeightedAdjacencyGraph() {
    check(
        "EdgeList(WeightedAdjacencyGraph({{Infinity, 4}, {7, Infinity}}, VertexLabels -> \"Name\"))", //
        "{1->2,2->1}");
    check(
        "g = WeightedAdjacencyGraph({p, q, r}, {{Infinity, 3, Infinity}, {3, Infinity, 1/2}, "
            + "{Infinity, 1/2, Infinity}}); {EdgeList(g), Normal(WeightedAdjacencyMatrix(g))}", //
        "{{p<->q,q<->r},{{0,3,0},{3,0,1/2},{0,1/2,0}}}");
    // zero is a weight; only Infinity means no edge
    check("EdgeList(WeightedAdjacencyGraph({{0, 6}, {6, Infinity}}))", //
        "{1<->1,1<->2}");
    check(
        "GraphDistance(WeightedAdjacencyGraph({{Infinity, 9, 1}, {9, Infinity, 1}, "
            + "{1, 1, Infinity}}), 1, 2)", //
        "2.0");
    check("EdgeList(WeightedAdjacencyGraph({{Infinity, Infinity}, {Infinity, Infinity}}))", //
        "{}");
    check("WeightedAdjacencyGraph({{1, 2, 3}})", //
        "WeightedAdjacencyGraph({{1,2,3}})");
    check("WeightedAdjacencyGraph({a}, {{Infinity, 1}, {1, Infinity}})", //
        "WeightedAdjacencyGraph({a},{{Infinity,1},{1,Infinity}})");
  }

  @Test
  public void testAnnotationValueEdgeWeight() {
    // the weights follow the order of EdgeList
    check(
        "g = WeightedAdjacencyGraph({{Infinity, 8, 0}, {8, Infinity, 5}, {0, 5, Infinity}}); "
            + "{EdgeList(g), AnnotationValue(g, EdgeWeight)}", //
        "{{1<->2,1<->3,2<->3},{8,0,5}}");
    check("AnnotationValue(Graph({u <-> v, v <-> w}, EdgeWeight -> {3/4, 11}), EdgeWeight)", //
        "{3/4,11}");
    // an undirected edge matches either way round
    check("AnnotationValue({Graph({u <-> v, v <-> w}, EdgeWeight -> {3/4, 11}), w <-> v}, "
        + "EdgeWeight)", //
        "11");
    check("AnnotationValue({Graph({u -> v}, EdgeWeight -> {6}), u -> v}, EdgeWeight)", //
        "6");
    // weights given per edge come back in edge order
    check("g = Graph({p -> q, q -> r, r -> p}, EdgeWeight -> {(r -> p) -> 4, (p -> q) -> 9, "
        + "(q -> r) -> 2}); {AnnotationValue(g, EdgeWeight), AnnotationValue({g, r -> p}, "
        + "EdgeWeight), GraphDistance(g, p, r)}", //
        "{{9,2,4},4,11.0}");
    // no such edge, no weights, or an annotation the whole graph doesn't have
    check("AnnotationValue({Graph({u <-> v}, EdgeWeight -> {2}), u <-> w}, EdgeWeight)", //
        "$Failed");
    check("AnnotationValue({Graph({u <-> v}), u <-> v}, EdgeWeight)", //
        "$Failed");
    check("AnnotationValue(Graph({u <-> v}), EdgeWeight)", //
        "Automatic");
    check("AnnotationValue(Graph({u <-> v}, VertexLabels -> {u -> \"top\"}), VertexLabels)", //
        "$Failed");
    check("AnnotationValue({Graph({u <-> v}, VertexLabels -> {u -> \"top\"}), u}, VertexLabels)", //
        "top");
  }

  @Test
  public void testAnnotationValueVertexWeight() {
    check("g = Graph({k -> m, m -> n}, VertexWeight -> {1/2, 6, 0}); "
        + "{AnnotationValue(g, VertexWeight), AnnotationValue({g, n}, VertexWeight)}", //
        "{{1/2,6,0},0}");
    check("AnnotationValue({Graph({k -> m}, VertexWeight -> {m -> 3}), m}, VertexWeight)", //
        "3");
    check("AnnotationValue({Graph({k -> m}), m}, VertexWeight)", //
        "$Failed");
    check("AnnotationValue(Graph({k -> m}), VertexWeight)", //
        "Automatic");
  }

  @Test
  public void testGraphEmbeddingNamedLayouts() {
    check("GraphEmbedding(GridGraph({3, 2}))", //
        "{{1.0,1.0},{1.0,2.0},{1.0,3.0},{2.0,1.0},{2.0,2.0},{2.0,3.0}}");
    check("Round(GraphEmbedding(StarGraph(4)), 0.001)", //
        "{{0.0,0.0},{0.866,-0.5},{0.0,1.0},{-0.866,-0.5}}");
    check("GraphEmbedding(Graph({1 <-> 2, 1 <-> 3}, GraphLayout -> \"StarEmbedding\"))", //
        "{{0.0,0.0},{1.0,0.0},{-1.0,0.0}}");
    check(
        "Round(GraphEmbedding(Graph({a <-> b, a <-> c, b <-> c}, "
            + "GraphLayout -> {\"StarEmbedding\", \"Center\" -> c})), 0.001)", //
        "{{1.0,0.0},{-1.0,0.0},{0.0,0.0}}");
    check("Round(GraphEmbedding(CompleteGraph({1, 2})), 0.001)", //
        "{{0.0,0.0},{1.0,-0.334},{1.0,0.334}}");
    // an odd cycle is not bipartite
    check(
        "Round(GraphEmbedding(Graph({1 <-> 2, 2 <-> 3, 3 <-> 1}, "
            + "GraphLayout -> \"BipartiteEmbedding\")), 0.001)", //
        "{{-0.866,-0.5},{0.0,1.0},{0.866,-0.5}}");
    check(
        "Round(GraphEmbedding(Graph({x <-> y, y <-> z, x <-> w}, "
            + "GraphLayout -> \"BipartiteEmbedding\")), 0.001)", //
        "{{0.0,-0.334},{1.336,-0.334},{0.0,0.334},{1.336,0.334}}");
    check(
        "Round(GraphEmbedding(Graph({1 <-> 2, 1 <-> 3, 1 <-> 4, 4 <-> 5}, "
            + "GraphLayout -> {\"RadialEmbedding\", \"RootVertex\" -> 1})), 0.001)", //
        "{{0.866,1.0},{0.0,1.5},{0.866,0.0},{1.732,1.5},{2.598,2.0}}");
    check(
        "e = GraphEmbedding(PathGraph(Range(9), GraphLayout -> \"SpiralEmbedding\")); "
            + "{e[[1, 2]], Max(Abs(Differences(e[[All, 2]], 2))) < 10^-12}", //
        "{0.0,True}");
  }

  @Test
  public void testGraphEmbeddingCircular() {
    // the first vertex at 90 degrees + 360/n, the order follows the edges: the path 3 - 1 - 2
    // goes round the circle end to end
    check(
        "Round(Mod(ArcTan @@@ GraphEmbedding(Graph({1 <-> 3, 1 <-> 2}, "
            + "GraphLayout -> \"CircularEmbedding\"))/Degree, 360))", //
        "{330,90,210}");
    check(
        "Round(Mod(ArcTan @@@ GraphEmbedding(Graph({1 <-> 3, 1 <-> 2}, "
            + "GraphLayout -> {\"CircularEmbedding\", \"OptimalOrder\" -> False}))/Degree, 360))", //
        "{210,330,90}");
    check("Round(GraphEmbedding(CompleteGraph(4)), 0.001)", //
        "{{0.0,0.0},{0.866,-0.5},{0.0,1.0},{-0.866,-0.5}}");
  }

  @Test
  public void testGraphEmbeddingDefaultLayout() {
    check("GraphEmbedding(Graph({u -> v}))", //
        "{{1.0,0.0},{0.0,0.0}}");
    // a path on a line from the end which comes first in the vertex list
    check("GraphEmbedding(Graph({b <-> c, c <-> a, d <-> b}))", //
        "{{2.0,0.0},{1.0,0.0},{0.0,0.0},{3.0,0.0}}");
    // a tree from its centre 2, edges of mean length 1
    check("Round(GraphEmbedding(Graph({1 <-> 2, 2 <-> 3, 2 <-> 4, 4 <-> 5})), 0.001)", //
        "{{0.0,0.828},{0.828,1.657},{0.828,0.828},{1.657,0.828},{1.657,0.0}}");
    // a directed tree from the vertex no edge points to
    check("Round(GraphEmbedding(Graph({1 -> 2, 1 -> 3, 1 -> 4, 3 -> 5})), 0.001)", //
        "{{0.828,1.657},{0.0,0.828},{0.828,0.828},{1.657,0.828},{0.828,0.0}}");
    check("Round(GraphEmbedding(Graph({1 <-> 2, 2 <-> 3, 3 <-> 1})), 0.001)", //
        "{{-0.866,-0.5},{0.0,1.0},{0.866,-0.5}}");
  }

  @Test
  public void testGraphEmbeddingLayered() {
    check(
        "e = GraphEmbedding(Graph({1 <-> 2, 2 <-> 3, 2 <-> 4, 4 <-> 5, 4 <-> 6}, "
            + "GraphLayout -> {\"LayeredEmbedding\", \"RootVertex\" -> 2})); "
            + "{e[[2, 1]] == (e[[1, 1]] + e[[4, 1]])/2, e[[4, 1]] == (e[[5, 1]] + e[[6, 1]])/2}", //
        "{True,True}");
    check("GraphEmbedding(Graph({5 -> 6, 5 -> 7}, GraphLayout -> \"LayeredDigraphEmbedding\"))", //
        "{{0.0,1.0},{-0.5,0.0},{0.5,0.0}}");
    check(
        "GraphEmbedding(Graph({5 -> 6, 5 -> 7}, "
            + "GraphLayout -> {\"LayeredDigraphEmbedding\", \"Orientation\" -> Left}))", //
        "{{0.0,0.0},{1.0,0.5},{1.0,-0.5}}");
    // the layers close up to 1/GoldenRatio times the width
    check("e = GraphEmbedding(Graph({1 -> 2, 1 -> 3, 1 -> 4, 2 -> 5, 3 -> 5, 4 -> 5}, "
        + "GraphLayout -> \"LayeredDigraphEmbedding\")); "
        + "Round({Max(e[[All, 1]]) - Min(e[[All, 1]]), Max(e[[All, 2]]) - Min(e[[All, 2]])}, 0.001)", //
        "{2.0,1.236}");
  }

  /** Every component of a grid embedding gets a grid of its own, packed side by side. */
  @Test
  public void testGridEmbeddingPacksComponents() {
    check("Round(GraphEmbedding(Graph(Range(7),{1<->2,2<->3,4<->5,6<->7}, "
        + "GraphLayout->{\"GridEmbedding\",\"Dimension\"->{2,2}})),0.001)", //
        "{{0.167,-1.167},{0.167,-0.167},{1.167,-1.167},{1.5,-1.167},{1.5,-0.167},"
            + "{1.833,-1.167},{1.833,-0.167}}");
    check("Round(GraphEmbedding(Graph(Range(4),{1<->3}, "
        + "GraphLayout->{\"GridEmbedding\",\"Dimension\"->{2,2}})),0.001)", //
        "{{0.042,-1.042},{0.125,-0.042},{0.042,-0.042},{0.125,-0.583}}");
    // without packing the vertices stay on one grid
    check("GraphEmbedding(Graph(Range(4),{1<->3}, GraphLayout->{\"VertexLayout\"->"
        + "{\"GridEmbedding\",\"Dimension\"->{2,2}},\"PackingLayout\"->None}))", //
        "{{1.0,1.0},{1.0,2.0},{2.0,1.0},{2.0,2.0}}");
  }

  /**
   * The walk round the circle tries the neighbour latest in the vertex list first, follows directed
   * edges forwards and lays a path out end to end.
   */
  @Test
  public void testCircularEmbeddingWalk() {
    String order = "c = GraphEmbedding(g); n = VertexCount(g); "
        + "VertexList(g)[[Ordering(Mod(Round((ArcTan @@@ c - Pi/2)/(2*Pi/n)), n) /. 0 -> n)]]";
    check("g = Graph(Range(6), {1<->4,4<->2,2<->6,6<->1,1<->2}, "
        + "GraphLayout->\"CircularEmbedding\"); " + order, //
        "{1,6,2,4,3,5}");
    check("g = Graph(Range(5), {2<->4,4<->1,1<->3,3<->5}, GraphLayout->\"CircularEmbedding\"); "
        + order, //
        "{2,4,1,3,5}");
    check("g = Graph(Range(4), {1->3,3->2,2->4,4->1,1->2}, GraphLayout->\"CircularEmbedding\"); "
        + order, //
        "{1,3,2,4}");
  }

  @Test
  public void testLayerSizeFunction() {
    // the ring of depth k lies f(k) beyond the ring before it; the edges have a root mean square
    // length of 1: the edges 2, 4 and 8 times Sqrt(3/84) long
    check("Round(GraphEmbedding(Graph({a -> b, b -> c, c -> d}, GraphLayout -> "
        + "{\"RadialEmbedding\", \"RootVertex\" -> a, \"LayerSizeFunction\" -> (2^# &)})), 0.001)", //
        "{{0.0,2.646},{0.0,2.268},{0.0,1.512},{0.0,0.0}}");
    // a value which is no number leaves the layer one unit deep
    check("Round(GraphEmbedding(Graph({a -> b, b -> c}, GraphLayout -> "
        + "{\"RadialEmbedding\", \"RootVertex\" -> a, \"LayerSizeFunction\" -> (w &)})), 0.001)", //
        "{{0.0,2.0},{0.0,1.0},{0.0,0.0}}");
    // the layered drawing of a digraph takes no layer sizes
    check("GraphEmbedding(Graph({a -> b, b -> c}, GraphLayout -> "
        + "{\"LayeredDigraphEmbedding\", \"LayerSizeFunction\" -> (3/# &)}))", //
        "GraphEmbedding(Graph({a,b,c},{a->b,b->c}))");
    check("Check(GraphEmbedding(Graph({a -> b}, GraphLayout -> "
        + "{\"LayeredDigraphEmbedding\", \"Spacing\" -> 2})), failed, Graph::moptx)", //
        "failed");
    check("GraphEmbedding(Graph({a -> b, b -> c}, GraphLayout -> "
        + "{\"LayeredDigraphEmbedding\", \"RootVertex\" -> a, \"Orientation\" -> Left}))", //
        "{{0.0,0.0},{1.0,0.0},{2.0,0.0}}");
  }

  @Test
  public void testRadialEmbeddingOfDisconnectedGraph() {
    // every connected piece is drawn on its own: no two vertices share a point
    check("g=Graph({a<->b, c<->d, d<->e, f<->h}, GraphLayout->\"RadialEmbedding\");"
        + "Length(Union(Round(1000*GraphEmbedding(g))))", //
        "7");
    check("g=Graph({a<->b, c<->d, d<->e}, GraphLayout->{\"RadialEmbedding\", "
        + "\"RootVertex\" -> e});Length(Union(Round(1000*GraphEmbedding(g))))", //
        "5");
  }

  @Test
  public void testLayeredGraphPlotEdgeLabeling() {
    // the labels of a labelled edge list are drawn, unless EdgeLabeling -> False
    check("Count(LayeredGraphPlot({{k -> m, \"rs\"}, m -> n}), \"rs\", Infinity)", //
        "1");
    check("Count(LayeredGraphPlot({{k -> m, \"rs\"}, m -> n}, EdgeLabeling -> False), " //
        + "\"rs\", Infinity)", //
        "0");
  }

  @Test
  public void testLayeredGraphPlotSourcesAboveSink() {
    // the vertices no edge points to on the top layer, their common target one layer below
    // under the right one of their two middle ones
    check("Cases(LayeredGraphPlot({a -> z, b -> z, c -> z, d -> z, e -> z, f -> z}), " //
        + "Disk(p_, ___) :> p, Infinity)", //
        "{{0.0,1.0},{3.0,0.0},{1.0,1.0},{2.0,1.0},{3.0,1.0},{4.0,1.0},{5.0,1.0}}");
    check("Cases(LayeredGraphPlot({u -> w, v -> w, x -> w, y -> w, t -> w}), " //
        + "Disk(p_, ___) :> p, Infinity)", //
        "{{0.0,1.0},{2.0,0.0},{1.0,1.0},{2.0,1.0},{3.0,1.0},{4.0,1.0}}");
    // a tree hanging from one vertex is drawn tidily from it
    check("Cases(LayeredGraphPlot({r -> s, r -> t}), Disk(p_, ___) :> p, Infinity)", //
        "{{0.5,1.0},{0.0,0.0},{1.0,0.0}}");
    check("{Head(LayeredGraphPlot({1 -> 2})), "
        + "Length(Cases(LayeredGraphPlot({1 -> 2, 2 -> 3, 1 -> 3}), _Disk, Infinity))}", //
        "{Graphics,3}");
    // explicit coordinates take the place of the layers
    check("Cases(LayeredGraphPlot({1 -> 2}, VertexCoordinates -> {{0, 0}, {3, 1}}), " //
        + "Disk(p_, ___) :> p, Infinity)", //
        "{{0.0,0.0},{3.0,1.0}}");
    check("LayeredGraphPlot(17)", //
        "LayeredGraphPlot(17)");
  }

  @Test
  public void testLayeredGraphPlotPieces() {
    // twenty sources pointing at five targets, five pieces of four sources each
    check("pts = Cases(LayeredGraphPlot(Table(k -> t(Mod(k, 5)), {k, 0, 19})), " //
        + "Disk(p_, ___) :> p, Infinity); " //
        + "vs = DeleteDuplicates(Flatten(Table({k, t(Mod(k, 5))}, {k, 0, 19}))); " //
        + "pos = AssociationThread(vs, pts);", //
        "");
    // every target one layer below each of its sources
    check("Union(Table(pos(k)[[2]] - pos(t(Mod(k, 5)))[[2]], {k, 0, 19}))", //
        "{1.0}");
    // the pieces don't overlap, and they make a block about as high as it is wide
    check("boxes = Table(CoordinateBounds(pos /@ Append(Select(Range(0, 19), " //
        + "Mod(#, 5) == j &), t(j))), {j, 0, 4}); " //
        + "overlap({{a1_, a2_}, {b1_, b2_}}, {{c1_, c2_}, {d1_, d2_}}) := " //
        + "a1 <= c2 && c1 <= a2 && b1 <= d2 && d1 <= b2; " //
        + "Or @@ Flatten(Table(overlap(boxes[[i]], boxes[[j]]), {i, 5}, {j, i + 1, 5}))", //
        "False");
    check("w = Max(pts[[All, 1]]) - Min(pts[[All, 1]]); " //
        + "h = Max(pts[[All, 2]]) - Min(pts[[All, 2]]); 1/2 < w/h < 2", //
        "True");
    // two separate edges side by side
    check("Cases(LayeredGraphPlot({p -> q, r -> s}), Disk(p_, ___) :> p, Infinity)", //
        "{{0.0,1.0},{0.0,0.0},{1.0,1.0},{1.0,0.0}}");
  }

  @Test
  public void testVertexShapeFunctionAndCoordinateRules() {
    // a function draws each vertex, at the position the rules give
    check("g=Graph({x->y,y->z},VertexCoordinates->{z->{2,1},x->{-1,0},y->{0,3}},"
        + "VertexShapeFunction->(Text(#2,#1)&));Cases(Show(g),Text(__),Infinity)", //
        "{Text(x,{-1.0,0.0}),Text(y,{0.0,3.0}),Text(z,{2.0,1.0})}");
    // its third argument is the size of the vertex
    check("g=Graph({x->y},VertexShapeFunction->(Rectangle(#1-#3/2,#1+#3/2)&));"
        + "Length(Cases(Show(g),_Rectangle,Infinity))", //
        "2");
    // the style of a vertex colours what the function draws for it
    check("g=Graph({x->y},VertexStyle->{x->Orange},VertexShapeFunction->(Disk(#1,0.1)&));"
        + "Length(Cases(Show(g),{Orange,_Disk},Infinity))", //
        "1");
    // a rule for a vertex the graph doesn't have doesn't hide another vertex
    check("g=Graph({4->5,5->6},VertexCoordinates->{4->{0,0},6->{1,1},8->{3,3}},"
        + "VertexShapeFunction->(Point(#1)&));Length(Cases(Show(g),_Point,Infinity))", //
        "3");
    // the vertices a partial list of rules leaves out are where GraphEmbedding puts them
    check("g=Graph({4->5,5->6,6->7},VertexCoordinates->{7->{3,-1},4->{0,2}},"
        + "VertexShapeFunction->(Point(#1)&));"
        + "Cases(Show(g),Point(p_):>p,Infinity)==N(GraphEmbedding(g))", //
        "True");
  }
}
