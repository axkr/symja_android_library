## KirchhoffGraph

```
KirchhoffGraph(k)
KirchhoffGraph({v1, v2, ...}, k)
```

> gives the graph whose Kirchhoff matrix is `k`. A negative entry outside the diagonal is an edge. A symmetric matrix gives an undirected graph, any other a directed one with an edge from the vertex of the row to the vertex of the column. `Graph` keeps each edge once, so an entry `-2` gives one edge.

See:
* [Wikipedia - Laplacian matrix](https://en.wikipedia.org/wiki/Laplacian_matrix)

### Examples

```
>> EdgeList(KirchhoffGraph({{1,-1,0,0},{-1,2,-1,0},{0,-1,2,-1},{0,0,-1,1}}))
{1<->2,2<->3,3<->4}
```

### Related terms
`KirchhoffMatrix`, [IncidenceGraph](IncidenceGraph.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of KirchhoffGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/KirchhoffGraph.java#L18)
