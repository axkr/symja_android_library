## NearestNeighborGraph

```
NearestNeighborGraph({p1, p2, ...})
NearestNeighborGraph({p1, p2, ...}, k)
```

> gives the undirected graph which joins every point to its nearest other point, or to its `k` nearest ones. The points are numbers or vectors of numbers and the distance is Euclidean; of equally distant points the earlier ones are taken.

See:
* [Wikipedia - Nearest neighbor graph](https://en.wikipedia.org/wiki/Nearest_neighbor_graph)

### Examples

```
>> EdgeList(NearestNeighborGraph({0,5,6,20}))
{0<->5,5<->6,6<->20}
```

### Related terms
[Nearest](Nearest.md), [Graph](Graph.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of NearestNeighborGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/NearestNeighborGraph.java#L21)
