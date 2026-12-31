## GraphAssortativity

```
GraphAssortativity(g)
```

> gives the degree assortativity coefficient of the graph `g`, the correlation of the degrees at the two ends of the edges. For an undirected graph every edge counts in both directions; for a directed graph the out-degrees of the start and the end of the edges are correlated. A graph without edges or with equal degrees gives `0`.

See:
* [Wikipedia - Assortativity](https://en.wikipedia.org/wiki/Assortativity)

### Examples

```
>> GraphAssortativity(StarGraph(5))
-1

>> GraphAssortativity(Graph({1<->2,2<->3,3<->4,4<->1,1<->3,4<->5}))
-2/7

>> GraphAssortativity(Graph({1->2,1->3,1->4,2->3}))
1/3
```

### Related terms
`VertexDegree`, [MeanNeighborDegree](MeanNeighborDegree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GraphAssortativity](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/GraphAssortativity.java#L19)
