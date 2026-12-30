## EdgeTaggedGraphQ

```
EdgeTaggedGraphQ(g)
```

> gives `True` if `g` is a graph with an edge which carries a tag, and `False` otherwise.

### Examples

```
>> {EdgeTaggedGraphQ(EdgeTaggedGraph({1<->2})), EdgeTaggedGraphQ(Graph({DirectedEdge(1,2,a), 2->3})), EdgeTaggedGraphQ(PathGraph({1,2,3}))}
{True,True,False}
```

### Related terms
[EdgeTaggedGraph](EdgeTaggedGraph.md), [EdgeTags](EdgeTags.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EdgeTaggedGraphQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/EdgeTaggedGraphQ.java#L15)
