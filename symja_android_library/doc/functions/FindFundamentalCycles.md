## FindFundamentalCycles

```
FindFundamentalCycles(g)
```

> gives the fundamental cycles of the undirected graph `g` for a breadth-first spanning forest: one cycle for each edge outside the forest, as a list of edges. The forest grows from the vertices in `VertexList` order and takes the neighbours in `EdgeList` order; the cycles are listed in the reverse order in which the search meets their closing edges.

See:
* [Wikipedia - Cycle basis](https://en.wikipedia.org/wiki/Cycle_basis)

### Examples

```
>> FindFundamentalCycles(Graph({1<->2,2<->3,3<->4,4<->1,2<->4}))
{{4<->1,1<->2,2<->3,3<->4},{4<->1,1<->2,2<->4}}
```

### Related terms
[FindCycle](FindCycle.md), [FindSpanningTree](FindSpanningTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FindFundamentalCycles](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/FindFundamentalCycles.java#L26)
