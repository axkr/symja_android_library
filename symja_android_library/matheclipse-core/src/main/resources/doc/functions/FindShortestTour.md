## FindShortestTour

```
 FindShortestTour({{p11, p12}, {p21, p22}, {p31, p32}, ...})
```

> find a shortest tour through the points with minimum `EuclideanDistance`.

```
 FindShortestTour(graph)
```

> find a shortest tour along the edges of an undirected `graph`, weighted by `EdgeWeight` or `1`. The tour lists the positions of the vertices in `VertexList(graph)`; `{}` is returned if there is no tour through all vertices.
 
See  
* [Wikipedia - Travelling salesman problem](https://en.wikipedia.org/wiki/Travelling_salesman_problem)

### Examples

```
>> FindShortestTour({{1,2},{2,3},{3,1}}) 
{Sqrt(2)+2*Sqrt(5),{1,3,2,1}}
```

```
>> FindShortestTour(Graph({20 <-> 30, 30 <-> 10, 10 <-> 40, 40 <-> 20}, EdgeWeight -> {2, 3, 4, 5}))
{14,{1,4,3,2,1}}
```

### Option

```
FindShortestTour(..., Method -> "ORTools")
```

> searches the tour with the routing library of OR-Tools; the tour is short but for many points not necessarily the shortest. It needs the module `matheclipse-or-tools`; without it the default method is used.

### Related terms 
[GraphCenter](GraphCenter.md), [GraphDiameter](GraphDiameter.md), [GraphPeriphery](GraphPeriphery.md), [GraphRadius](GraphRadius.md), [AdjacencyMatrix](AdjacencyMatrix.md), [EdgeList](EdgeList.md),
[EdgeQ](EdgeQ.md), [EulerianGraphQ](EulerianGraphQ.md), [FindEulerianCycle](FindEulerianCycle.md), [FindHamiltonianCycle](FindHamiltonianCycle.md), [FindVertexCover](FindVertexCover.md), [FindShortestPath](FindShortestPath.md), [FindSpanningTree](FindSpanningTree.md), [Graph](Graph.md), [GraphQ](GraphQ.md), [HamiltonianGraphQ](HamiltonianGraphQ.md), 
[VertexEccentricity](VertexEccentricity.md), [VertexList](VertexList.md), [VertexQ](VertexQ.md) 

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FindShortestTour](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/builtin/GraphFunctions.java#L2266)
