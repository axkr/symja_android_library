## PlanarGraph

```
PlanarGraph({e1, e2, ...})
PlanarGraph({v1, v2, ...}, {e1, e2, ...})
PlanarGraph(g)
```

> gives the planar graph with these edges, drawn with straight edges which don't cross (`GraphLayout -> "TutteEmbedding"`, which replaces the layout of a graph `g`; a `GraphLayout` option given to `PlanarGraph` wins). A graph which isn't planar prints the message `PlanarGraph::nplanar` and stays unevaluated.

The layout `"TutteEmbedding"` is Tutte's barycentric embedding: the largest face of a planar embedding lies on the unit circle, its first vertex at the top and the others clockwise in the direction of the larger neighbour of the first vertex, and every other vertex sits at the barycentre of its neighbours. In a graph that isn't 3-connected two vertices can get the same position, for example two vertices joined to the same two vertices only. Of several largest faces the outer face is the one where the first vertex of the graph lies between its smallest and its largest neighbour, if there is one; it goes clockwise in the direction of the smaller one. An outer face without the first vertex goes in the direction of the smaller neighbour too, as in a wheel whose hub comes first. The layout `"PlanarEmbedding"` is the same drawing, scaled to edges of length about 1.

A graph with cut vertices is made biconnected first: the neighbours of each vertex are walked once around it, from the smallest one, and two consecutive neighbours in different blocks are joined by a chord inside the face between them. The path `1 - 2 - 3 - 4` gets the chords `1 - 3` and `2 - 4`, so all its vertices lie on the outer face `1, 3, 4, 2`. The chords are not part of the result, and every connected piece is drawn on its own.

See:
* [Wikipedia - Planar graph](https://en.wikipedia.org/wiki/Planar_graph)
* [Wikipedia - Tutte embedding](https://en.wikipedia.org/wiki/Tutte_embedding)

### Examples

```
>> p=PlanarGraph({1<->2, 2<->3, 3<->4, 4<->1, 1<->3, 4<->5});{PlanarGraphQ(p), Options(p, GraphLayout)}
{True,{GraphLayout->TutteEmbedding}}

>> GraphEmbedding(PlanarGraph({1<->2,2<->3,3<->4,4<->1,1<->3,2<->4}))
{{0.0,1.0},{0.866025,-0.5},{0.0,0.0},{-0.866025,-0.5}}

>> GraphEmbedding(PlanarGraph(PathGraph({1,2,3,4})))
{{0.0,1.0},{-1.0,0.0},{1.0,0.0},{0.0,-1.0}}

>> Head(PlanarGraph(CompleteGraph(5)))
PlanarGraph
```

### Related terms
[PlanarGraphQ](PlanarGraphQ.md), [Graph](Graph.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PlanarGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/PlanarGraph.java#L21)
