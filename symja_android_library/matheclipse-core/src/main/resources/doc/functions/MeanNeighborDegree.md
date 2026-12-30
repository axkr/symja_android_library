## MeanNeighborDegree

```
MeanNeighborDegree(g)
```

> gives for each vertex of the graph `g` the mean degree of the other ends of its edges other than self-loops, `0` for a vertex without such edges. The degree counts the edges in both directions.

### Examples

```
>> MeanNeighborDegree(Graph({1<->2,2<->3,2<->4,4<->5}))
{3,4/3,3,2,2}

>> MeanNeighborDegree(Graph({1<->1,1<->2}))
{1,3}
```

### Related terms
[MeanDegreeConnectivity](MeanDegreeConnectivity.md), `VertexDegree`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MeanNeighborDegree](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/MeanNeighborDegree.java#L18)
