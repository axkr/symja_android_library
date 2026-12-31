## MeanDegreeConnectivity

```
MeanDegreeConnectivity(g)
```

> gives the list `{k0, k1, ...}` where `ki` is the mean of the `MeanNeighborDegree` values of the vertices of degree `i` in the graph `g`, `0` if there is no such vertex. The list ends at the largest degree.

### Examples

```
>> MeanDegreeConnectivity(Graph({1<->2,2<->3,2<->4,4<->5}))
{0,8/3,2,4/3}
```

### Related terms
[MeanNeighborDegree](MeanNeighborDegree.md), `VertexDegree`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MeanDegreeConnectivity](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/MeanDegreeConnectivity.java#L19)
