## IncidenceGraph

```
IncidenceGraph(m)
IncidenceGraph({v1, v2, ...}, m)
```

> gives the graph whose incidence matrix is `m`, a row for each vertex and a column for each edge. A column with two entries `1` is an undirected edge, with `-1` and `1` an edge from the vertex of `-1` to the vertex of `1`, with a single `2` an undirected and with a single `-2` a directed self-loop. The edges are listed in column order, the directed edges first and the self-loops after the other edges of their kind.

See:
* [Wikipedia - Incidence matrix](https://en.wikipedia.org/wiki/Incidence_matrix)

### Examples

```
>> EdgeList(IncidenceGraph({{1,0,-1},{1,1,0},{0,1,1}}))
{1->3,1<->2,2<->3}
```

### Related terms
`IncidenceMatrix`, [KirchhoffGraph](KirchhoffGraph.md), [AdjacencyGraph](AdjacencyGraph.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of IncidenceGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/IncidenceGraph.java#L22)
