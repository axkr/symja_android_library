## WeightedAdjacencyGraph

```
WeightedAdjacencyGraph(matrix)
```

> gives the graph which has an edge from vertex `i` to vertex `j` with the weight `matrix[[i, j]]` for every entry other than `Infinity`.

```
WeightedAdjacencyGraph({v1, v2, ...}, matrix)
```

> names the vertices `vi`.

A symmetric matrix gives an undirected graph, any other matrix a directed graph.

See
* [Wikipedia - Adjacency matrix](https://en.wikipedia.org/wiki/Adjacency_matrix)
* [Wikipedia - Weighted graph](https://en.wikipedia.org/wiki/Weighted_graph)

### Examples

```
>> g = WeightedAdjacencyGraph({{Infinity, 4, 7}, {4, Infinity, 1}, {7, 1, Infinity}}); EdgeList(g)
{1<->2,1<->3,2<->3}

>> AnnotationValue(g, EdgeWeight)
{4,7,1}

>> GraphDistance(g, 1, 3)
5.0

>> EdgeList(WeightedAdjacencyGraph({p, q}, {{Infinity, 3}, {Infinity, Infinity}}))
{p->q}
```

### Related terms
[WeightedAdjacencyMatrix](WeightedAdjacencyMatrix.md), [AdjacencyGraph](AdjacencyGraph.md), [Graph](Graph.md), `EdgeWeight`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of WeightedAdjacencyGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/WeightedAdjacencyGraph.java#L19)
