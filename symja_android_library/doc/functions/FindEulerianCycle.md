## FindEulerianCycle

```
 FindEulerianCycle(graph)
```

> find an eulerian cycle in the `graph` - a cycle which walks every edge exactly once. The result is a list of cycles holding the one that was found, and `{}` if the graph has none.

```
 FindEulerianCycle(graph, k)
```

> find at most `k` eulerian cycles in the `graph`.

```
 FindEulerianCycle(graph, All)
```

> find all eulerian cycles in the `graph`.

A graph has an eulerian cycle exactly when [EulerianGraphQ](EulerianGraphQ.md) is `True`. When it has none, [FindPostmanTour](FindPostmanTour.md) still gives a shortest closed walk covering every edge, by repeating some of them.

The cycles start at the first vertex of `VertexList` which has an edge. Several cycles all begin with the edge to its first neighbour, so the rotations of a cycle and, in an undirected graph, its reverse are not counted again. In a graph with directed and undirected edges the cycles begin with the first directed edge leaving the first vertex which has one.
 
See
* [Wikipedia - Eulerian path](https://en.wikipedia.org/wiki/Eulerian_path)


### Examples

```
>> FindEulerianCycle(Graph({1 -> 2, 2 -> 3, 3 -> 4, 4 -> 1}))
{{1->2,2->3,3->4,4->1}}
```

Vertex 4 can be entered but never left, so there is no cycle:

```
>> FindEulerianCycle(Graph({1 -> 2, 2 -> 3, 3 -> 4, 3 -> 1}))
{}
```

All cycles of a graph:

```
>> FindEulerianCycle(CycleGraph(3), All)
{{1<->2,2<->3,3<->1}}

>> Length(FindEulerianCycle(CompleteGraph(5), All))
132
```

### Related terms 
[FindPostmanTour](FindPostmanTour.md), [GraphCenter](GraphCenter.md), [GraphDiameter](GraphDiameter.md), [GraphPeriphery](GraphPeriphery.md), [GraphRadius](GraphRadius.md), [AdjacencyMatrix](AdjacencyMatrix.md), [EdgeList](EdgeList.md),
[EdgeQ](EdgeQ.md), [EulerianGraphQ](EulerianGraphQ.md), [FindHamiltonianCycle](FindHamiltonianCycle.md), [FindVertexCover](FindVertexCover.md), [FindShortestPath](FindShortestPath.md),[FindShortestTour](FindShortestTour.md), [FindSpanningTree](FindSpanningTree.md), [Graph](Graph.md), [GraphQ](GraphQ.md), [HamiltonianGraphQ](HamiltonianGraphQ.md), 
[VertexEccentricity](VertexEccentricity.md), [VertexList](VertexList.md), [VertexQ](VertexQ.md) 

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FindEulerianCycle](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/builtin/GraphFunctions.java#L3607)
