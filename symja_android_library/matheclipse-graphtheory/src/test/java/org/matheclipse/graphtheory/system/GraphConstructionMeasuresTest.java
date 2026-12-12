package org.matheclipse.graphtheory.system;

import org.junit.jupiter.api.Test;

/**
 * Graph predicates, graphs built from relations, matrices and points, degree measures, fundamental
 * cycles, the Tutte polynomial and graph annotations.
 */
public class GraphConstructionMeasuresTest extends AbstractTestCase {

  @Test
  public void testPredicates() {
    // directed edges in opposite directions are no multiple edges
    check("{MultigraphQ(Graph({a->b,b->a,b->c})), MultigraphQ(CycleGraph(4)), MultigraphQ(x)}", //
        "{False,False,False}");
    check("{VertexWeightedGraphQ(Graph({a<->b,b<->c},VertexWeight->{2,7,1})), "
        + "VertexWeightedGraphQ(Graph({a<->b},EdgeWeight->{3})), VertexWeightedGraphQ(x)}", //
        "{True,False,False}");
  }

  @Test
  public void testSimpleGraph() {
    // the directed edges come first
    check("EdgeList(SimpleGraph(Graph({p<->q,q<->q,q->r,r->r})))", //
        "{q->r,p<->q}");
    // the weights of the remaining edges stay
    check("AnnotationValue(SimpleGraph(Graph({1<->2,1<->1,2<->3},EdgeWeight->{8,9,10})),"
        + "EdgeWeight)", //
        "{8,10}");
    // parallel edges become one edge with the sum of their weights
    check("s=SimpleGraph(Graph({x<->y,y<->z,y<->x,z<->x,x<->z},EdgeWeight->{3,4,6,1,2}));"
        + "{EdgeList(s), AnnotationValue(s,EdgeWeight)}", //
        "{{x<->y,y<->z,z<->x},{9,4,3}}");
    check("AnnotationValue(SimpleGraph(Graph({u->v,v->u,u->v},EdgeWeight->{5,7,11})),EdgeWeight)", //
        "{16,7}");
    check("EdgeList(SimpleGraph({1->2,2->2}))", //
        "{1->2}");
    check("SimpleGraph(x)", //
        "SimpleGraph(x)");
  }

  @Test
  public void testDeBruijnGraph() {
    check("EdgeList(DeBruijnGraph(3,1))", //
        "{1->1,1->2,1->3,2->1,2->2,2->3,3->1,3->2,3->3}");
    check("{VertexCount(DeBruijnGraph(3,2)), EdgeCount(DeBruijnGraph(3,2)), "
        + "VertexOutDegree(DeBruijnGraph(3,2))}", //
        "{9,27,{3,3,3,3,3,3,3,3,3}}");
    check("DeBruijnGraph(0,2)", //
        "DeBruijnGraph(0,2)");
  }

  @Test
  public void testRelationGraph() {
    check("EdgeList(RelationGraph(Greater,{4,9,6}))", //
        "{9->4,9->6,6->4}");
    // a symmetric relation gives an undirected graph
    check("EdgeList(RelationGraph(CoprimeQ,{2,3,4,5}))", //
        "{2<->3,2<->5,3<->4,3<->5,4<->5}");
    check("EdgeList(RelationGraph(#1+#2==4&,{1,2,3}))", //
        "{1<->3,2<->2}");
    check("RelationGraph(f,x)", //
        "RelationGraph(f,x)");
  }

  @Test
  public void testNearestNeighborGraph() {
    check("EdgeList(NearestNeighborGraph({0,5,6,20}))", //
        "{0<->5,5<->6,6<->20}");
    // of the equally distant {3,5} and {0,4} the point {3,0} takes the earlier one
    check("EdgeList(NearestNeighborGraph({{0,0},{3,0},{0,4},{3,5}},2))", //
        "{{0,0}<->{3,0},{0,0}<->{0,4},{3,0}<->{0,4},{3,0}<->{3,5},{0,4}<->{3,5}}");
    check("NearestNeighborGraph({a,b})", //
        "NearestNeighborGraph({a,b})");
  }

  @Test
  public void testIncidenceGraph() {
    // directed edges first, self-loops after the other edges of their kind
    check("EdgeList(IncidenceGraph({{1,0,-1},{1,1,0},{0,1,1}}))", //
        "{1->3,1<->2,2<->3}");
    check("EdgeList(IncidenceGraph({u,v},{{2,1},{0,1}}))", //
        "{u<->v,u<->u}");
    check("EdgeList(IncidenceGraph({{-2,1},{0,1}}))", //
        "{1->1,1<->2}");
    check("Normal(IncidenceMatrix(IncidenceGraph({{1,1,0},{0,1,1},{1,0,1}})))", //
        "{{1,1,0},{0,1,1},{1,0,1}}");
    // a column with three entries is no edge
    check("Head(IncidenceGraph({{1,1},{1,1},{1,0}}))", //
        "IncidenceGraph");
  }

  @Test
  public void testKirchhoffGraph() {
    check("EdgeList(KirchhoffGraph({{1,-1,0,0},{-1,2,-1,0},{0,-1,2,-1},{0,0,-1,1}}))", //
        "{1<->2,2<->3,3<->4}");
    check("EdgeList(KirchhoffGraph({x,y,z},{{1,-1,0},{0,0,0},{0,-1,1}}))", //
        "{x->y,z->y}");
    check("Normal(KirchhoffMatrix(KirchhoffGraph({{2,-1,-1},{-1,2,-1},{-1,-1,2}})))", //
        "{{2,-1,-1},{-1,2,-1},{-1,-1,2}}");
    check("Head(KirchhoffGraph({{1,1},{1,1}}))", //
        "KirchhoffGraph");
  }

  @Test
  public void testTransitiveGraphs() {
    check("EdgeList(TransitiveClosureGraph(Graph({1->2,3->4,2->3})))", //
        "{1->2,1->3,1->4,2->3,2->4,3->4}");
    check("EdgeList(TransitiveClosureGraph(Graph({1,2,3,4,5},{1<->2,2<->3,4<->5})))", //
        "{1<->2,1<->3,2<->3,4<->5}");
    check("EdgeList(TransitiveClosureGraph({p->q}))", //
        "{p->q}");
    check("EdgeList(TransitiveReductionGraph(Graph({a->b,a->c,b->d,c->d,a->d})))", //
        "{a->b,a->c,b->d,c->d}");
    // the chord 1->3 of the cycle is dropped
    check("EdgeList(TransitiveReductionGraph(Graph({1->2,2->3,3->1,1->3})))", //
        "{1->2,2->3,3->1}");
    // an undirected graph gives a breadth-first spanning forest
    check("EdgeList(TransitiveReductionGraph(Graph({1<->2,2<->3,3<->1})))", //
        "{1<->2,1<->3}");
    check("TransitiveClosureGraph(x)", //
        "TransitiveClosureGraph(x)");
  }

  @Test
  public void testDegreeMeasures() {
    check("{GraphAssortativity(StarGraph(5)), GraphAssortativity(CycleGraph(5)), "
        + "GraphAssortativity(Graph({1<->2,2<->3,3<->4,4<->1,1<->3,4<->5})), "
        + "GraphAssortativity(Graph({1,2},{}))}", //
        "{-1,0,-2/7,0}");
    // the out-degrees of the start and the end
    check("{GraphAssortativity(Graph({1->2,1->3,1->4,2->3})), "
        + "GraphAssortativity(Graph({1->2,2->3,3->1,1->3}))}", //
        "{1/3,-1/Sqrt(3)}");
    check("{GraphReciprocity(Graph({a->b,b->a,b->c,c->b,c->a})), "
        + "GraphReciprocity(Graph({1->1,1->2})), GraphReciprocity(CycleGraph(3))}", //
        "{4/5,1/2,1}");
    check("GraphReciprocity(Graph({1<->2,2->3}))", //
        "GraphReciprocity(Graph({1,2,3},{1<->2,2->3}))");
    check("{GraphLinkEfficiency(StarGraph(4)), GraphLinkEfficiency(CompleteGraph(4)), "
        + "GraphLinkEfficiency(Graph({1<->2,3<->4}))}", //
        "{1/2,5/6,-Infinity}");
    check("MeanNeighborDegree(Graph({1<->2,2<->3,2<->4,4<->5}))", //
        "{3,4/3,3,2,2}");
    // a self-loop counts in the degree but gives no neighbour
    check("MeanNeighborDegree(Graph({1<->1,1<->2}))", //
        "{1,3}");
    check("{MeanDegreeConnectivity(Graph({1<->2,2<->3,2<->4,4<->5})), "
        + "MeanDegreeConnectivity(CompleteGraph(4)), MeanDegreeConnectivity(Graph({1,2},{}))}", //
        "{{0,8/3,2,4/3},{0,0,0,3},{0}}");
    check("{RadialityCentrality(StarGraph(5)), RadialityCentrality(PathGraph({1,2,3,4,5}))}", //
        "{{1.0,0.625,0.625,0.625,0.625},{0.625,0.8125,0.875,0.8125,0.625}}");
    check("RadialityCentrality(Graph({1,2,3},{}))", //
        "{0.0,0.0,0.0}");
  }

  @Test
  public void testFindFundamentalCycles() {
    check("FindFundamentalCycles(Graph({1<->2,2<->3,3<->4,4<->1,2<->4}))", //
        "{{4<->1,1<->2,2<->3,3<->4},{4<->1,1<->2,2<->4}}");
    check("FindFundamentalCycles(CompleteGraph(4))", //
        "{{4<->1,1<->3,3<->4},{4<->1,1<->2,2<->4},{3<->1,1<->2,2<->3}}");
    check("FindFundamentalCycles(Graph({a<->b,b<->c,c<->a,d<->e}))", //
        "{{c<->a,a<->b,b<->c}}");
    check("{FindFundamentalCycles(Graph({1<->1,1<->2})), FindFundamentalCycles(PathGraph({1,2,3}))}", //
        "{{{1<->1}},{}}");
    check("Head(FindFundamentalCycles(Graph({1->2,2->1})))", //
        "FindFundamentalCycles");
  }

  @Test
  public void testTuttePolynomial() {
    check("{TuttePolynomial(CycleGraph(4),{x,y}), TuttePolynomial(StarGraph(4),{x,y}), "
        + "TuttePolynomial(Graph({1<->2,2<->3,3<->1,3<->4}),{x,y})}", //
        "{x+x^2+x^3+y,x^3,x^2+x^3+x*y}");
    check("{TuttePolynomial(CycleGraph(3)), TuttePolynomial(CycleGraph(3))[2,3]}", //
        "{Function({x,y},x+x^2+y),9}");
    // T(1,1) counts the spanning trees
    check("TuttePolynomial(PetersenGraph(),{1,1})", //
        "2000");
    // the chromatic polynomial (-1)^(n-1) z T(1-z, 0) of a connected graph
    check("Expand(z*TuttePolynomial(CycleGraph(5),{1-z,0}))-ChromaticPolynomial(CycleGraph(5),z)", //
        "0");
    check("TuttePolynomial(x,{a,b})", //
        "TuttePolynomial(x,{a,b})");
  }

  @Test
  public void testAnnotations() {
    String g = "g=Graph({a<->b,b<->c},VertexStyle->{a->Red},EdgeLabels->{(b<->c)->\"e\"},"
        + "VertexWeight->{1,2,3});";
    check(g + "{AnnotationKeys(g), AnnotationKeys({g,a}), AnnotationKeys({g,b}), "
        + "AnnotationKeys({g,c<->b}), PropertyList({g,a<->b})}", //
        "{{EdgeShapeFunction,EdgeStyle,GraphHighlight,GraphHighlightStyle,GraphLayout,GraphStyle,"
            + "VertexCoordinates,VertexShape,VertexShapeFunction,VertexSize,VertexStyle,"
            + "VertexWeight},"
            + "{VertexCoordinates,VertexShape,VertexShapeFunction,VertexSize,VertexStyle,VertexWeight},"
            + "{VertexCoordinates,VertexShape,VertexShapeFunction,VertexSize,VertexStyle,VertexWeight},"
            + "{EdgeLabels,EdgeShapeFunction,EdgeStyle},{EdgeShapeFunction,EdgeStyle}}");
    check("AnnotationKeys({Graph({1<->2},EdgeWeight->{5}),1<->2})", //
        "{EdgeShapeFunction,EdgeStyle,EdgeWeight}");
    check(g + "{Options(AnnotationDelete(g)), Options(AnnotationDelete(g,{VertexStyle,EdgeLabels}))}", //
        "{{},{VertexWeight->{1,2,3}}}");
    // a weight given for every vertex in order becomes 1
    check(g + "Options(AnnotationDelete({g,b},{VertexWeight,EdgeLabels}))", //
        "{EdgeLabels->{b<->c->e},VertexStyle->{a->RGBColor(1,0,0)},VertexWeight->{1,1,3}}");
    check(g + "Options(AnnotationDelete({g,c<->b},EdgeLabels))", //
        "{VertexStyle->{a->RGBColor(1,0,0)},VertexWeight->{1,2,3}}");
    check("Options(AnnotationDelete({Graph({1->2,2->3,3->1},EdgeWeight->{4,5,6}),2->3}))", //
        "{EdgeWeight->{4,1,6}}");
    check("Options(AnnotationDelete(Graph({1<->2},EdgeWeight->{5}),EdgeWeight))", //
        "{}");
    check("{AnnotationKeys(x), AnnotationDelete(x)}", //
        "{AnnotationKeys(x),AnnotationDelete(x)}");
  }

  @Test
  public void testEdgeTaggedGraph() {
    // the k-th copy of an edge without a tag is tagged k
    check("t=EdgeTaggedGraph({x->y, y->z, x->y, z->x});EdgeList(t)", //
        "{DirectedEdge(x,y,1),DirectedEdge(y,z,1),DirectedEdge(x,y,2),DirectedEdge(z,x,1)}");
    check("t=EdgeTaggedGraph({x->y, y->z, x->y, z->x});{EdgeCount(t), MultigraphQ(t), EdgeTaggedGraphQ(t), EdgeTags(t)}", //
        "{4,True,True,{1,1,2,1}}");
    // EdgeTags has no form with a second argument, not even a vertex
    check("t=EdgeTaggedGraph({p<->q, q<->r});{EdgeTags(t, r<->q)//Head, EdgeTags(t, q)//Head}", //
        "{EdgeTags,EdgeTags}");
    // the tags of a list of edges
    check("{EdgeTags({UndirectedEdge(m,n,k), n<->o}), EdgeTags({m->n}), EdgeTags({})}", //
        "{{k,Null},{},{}}");
    // a given tag stays; an undirected edge is the same edge either way round
    check("EdgeList(EdgeTaggedGraph({p<->q, UndirectedEdge(q,r,\"s\"), q<->p}))", //
        "{UndirectedEdge(p,q,1),UndirectedEdge(q,r,s),UndirectedEdge(q,p,2)}");
    // a list of tags is no argument form; a list of vertices first is
    check("EdgeTaggedGraph({5->6, 6->7}, {f1, f2})", //
        "EdgeTaggedGraph({5->6,6->7},{f1,f2})");
    check("EdgeTaggedGraph(CycleGraph(3), {k, l, m})//Head", //
        "EdgeTaggedGraph");
    check("VertexList(EdgeTaggedGraph({4, 3, 2, 1}, {1<->2}))", //
        "{4,3,2,1}");
    // Graph takes tagged edges; an edge without a tag has the tag Null
    check("u=Graph({DirectedEdge(1,2,a), DirectedEdge(1,2,b), 2->3});"
        + "{EdgeCount(u), EdgeTaggedGraphQ(u), EdgeTags(u), EdgeList(SimpleGraph(u))}", //
        "{3,True,{a,b,Null},{DirectedEdge(1,2,a),2->3}}");
    check("EdgeList(IndexGraph(EdgeTaggedGraph({c->d, c->d})))", //
        "{DirectedEdge(1,2,1),DirectedEdge(1,2,2)}");
    // an edge without a tag is no edge of an edge-tagged graph
    check("t=EdgeTaggedGraph({c->d, c->d, e<->c});{EdgeQ(t, c->d), EdgeQ(t, DirectedEdge(c,d,2)), "
        + "EdgeQ(t, DirectedEdge(c,d,3)), EdgeQ(t, UndirectedEdge(c,e,1)), VertexDegree(t)}", //
        "{False,True,False,True,{3,2,1}}");
    check("{EdgeTaggedGraphQ(PathGraph({1,2,3})), EdgeTags(PathGraph({1,2,3})), "
        + "EdgeTaggedGraphQ(z), EdgeTags(z)}", //
        "{False,{},False,EdgeTags(z)}");
    // the weights stay with their edges
    check("t=EdgeTaggedGraph(Graph({7<->8, 8<->9, 7<->8}, EdgeWeight->{1/2, 3, 4}));"
        + "{EdgeList(t), AnnotationValue(t, EdgeWeight), EdgeWeightedGraphQ(t)}", //
        "{{UndirectedEdge(7,8,1),UndirectedEdge(8,9,1),UndirectedEdge(7,8,2)},{1/2,3,4},True}");
  }

  @Test
  public void testGraphParallelEdges() {
    // a graph keeps parallel edges without tags
    check("{EdgeCount(#), MultigraphQ(#), EdgeList(#), VertexDegree(#)} &[Graph({7->8, 8->9, 7->8})]", //
        "{3,True,{7->8,8->9,7->8},{2,3,1}}");
    check("Normal(AdjacencyMatrix(Graph({u<->w, w<->u, w<->v})))", //
        "{{0,2,0},{2,0,1},{0,1,0}}");
    check("EdgeList(SimpleGraph(Graph({7->8, 8->9, 7->8})))", //
        "{7->8,8->9}");
    check("EdgeList(IndexGraph(Graph({s->t, s->t})))", //
        "{1->2,1->2}");
    // weighted parallel edges stay too; their weights add up in the weighted adjacency matrix
    check("g=Graph({s->t, t->s, s->t}, EdgeWeight->{3, 4, 6});"
        + "{EdgeCount(g), MultigraphQ(g), AnnotationValue(g, EdgeWeight), "
        + "Normal(AdjacencyMatrix(g)), Normal(WeightedAdjacencyMatrix(g))}", //
        "{3,True,{3,4,6},{{0,2},{1,0}},{{0,9},{4,0}}}");
    check("AnnotationValue(IndexGraph(Graph({s<->t, s<->t}, EdgeWeight->{2, 7})), EdgeWeight)", //
        "{2,7}");
    check("EdgeList(Graph({DirectedEdge(p,q,x), DirectedEdge(p,q,y)}, EdgeWeight->{2, 7}))", //
        "{DirectedEdge(p,q,x),DirectedEdge(p,q,y)}");
  }

  @Test
  public void testPlanarGraph() {
    check("p=PlanarGraph({1<->2, 2<->3, 3<->4, 4<->1, 1<->3, 4<->5});"
        + "{EdgeCount(p), PlanarGraphQ(p), Options(p, GraphLayout)}", //
        "{6,True,{GraphLayout->TutteEmbedding}}");
    // the planar layout replaces the layout of the graph, an explicit option wins
    check("Options(PlanarGraph(StarGraph(4)), GraphLayout)", //
        "{GraphLayout->TutteEmbedding}");
    check("Options(PlanarGraph(CycleGraph(5), GraphLayout->\"CircularEmbedding\"), GraphLayout)", //
        "{GraphLayout->CircularEmbedding}");
    // the outer face on the unit circle, its first vertex at the top, the others clockwise; the
    // inner vertex at the barycentre of its neighbours
    // all faces are triangles: the outer face holds vertex 1 between its smallest and largest
    // neighbour and goes towards the smaller one
    check("GraphEmbedding(PlanarGraph({1<->2,2<->3,3<->4,4<->1,1<->3,2<->4}))", //
        "{{0.0,1.0},{0.866025,-0.5},{0.0,0.0},{-0.866025,-0.5}}");
    // one largest face: clockwise from its first vertex towards the larger neighbour
    check("GraphEmbedding(PlanarGraph({p<->q,q<->r,r<->s,s<->t,t<->u,u<->p,q<->t}))", //
        "{{0.0,1.0},{-0.866025,0.5},{-0.866025,-0.5},{0.0,-1.0},{0.866025,-0.5},{0.866025,0.5}}");
    // a cube: the outer face 1, 2, 6, 5, the inner face at a third of the radius
    check("GraphEmbedding(PlanarGraph({1<->2,2<->3,3<->4,4<->1,5<->6,6<->7,7<->8,8<->5,"
        + "1<->5,2<->6,3<->7,4<->8}))", //
        "{{0.0,1.0},{1.0,0.0},{0.333333,0.0},{0.0,0.333333},{-1.0,0.0},{0.0,-1.0},"
            + "{0.0,-0.333333},{-0.333333,0.0}}");
    // an outer face without the first vertex goes towards the smaller neighbour
    check("GraphEmbedding(PlanarGraph({h<->a,h<->b,h<->c,h<->d,a<->b,b<->c,c<->d,d<->a}))", //
        "{{0.0,0.0},{0.0,1.0},{1.0,0.0},{0.0,-1.0},{-1.0,0.0}}");
    // a path gets the chords 1-3, 2-4, 3-5, 4-6: the outer face 1, 3, 5, 6, 4, 2
    check("GraphEmbedding(PlanarGraph(PathGraph({1,2,3,4,5,6})))", //
        "{{0.0,1.0},{-0.866025,0.5},{0.866025,0.5},{-0.866025,-0.5},{0.866025,-0.5},{0.0,-1.0}}");
    // a triangle with a tail: the cut vertex a is walked from b, so the chords are c-d and a-e
    check("GraphEmbedding(PlanarGraph({a<->b,b<->c,c<->a,a<->d,d<->e}))", //
        "{{0.0,1.0},{-0.951057,0.309017},{-0.587785,-0.809017},{0.587785,-0.809017},"
            + "{0.951057,0.309017}}");
    // a star with a tail: the chords 2-3, 3-4, 4-5 and 1-6, every vertex on the outer face
    check("GraphEmbedding(PlanarGraph({1<->2,1<->3,1<->4,1<->5,5<->6}))", //
        "{{0.0,1.0},{-0.866025,0.5},{-0.866025,-0.5},{0.0,-1.0},{0.866025,-0.5},{0.866025,0.5}}");
    // inner vertices joined to the same two vertices only get the same position
    check("Length(Union(GraphEmbedding(PlanarGraph({a<->b,b<->c,c<->d,d<->a,b<->e,e<->d,"
        + "b<->f,f<->d,b<->h,h<->d}))))", //
        "5");
    check("Length(GraphEmbedding(Graph({1<->2,2<->3,3<->4,4<->1,1<->3,2<->4}), \"PlanarEmbedding\"))", //
        "4");
    // a graph which isn't planar
    check("Head(PlanarGraph(CompleteGraph(5)))", //
        "PlanarGraph");
    check("PlanarGraph(x)", //
        "PlanarGraph(x)");
  }

}
