## MultigraphQ

```
MultigraphQ(g)
```

> gives `True` if the graph `g` has two edges between the same vertices in the same direction, and `False` otherwise. Directed edges in opposite directions are different edges. `Graph` keeps parallel edges, with or without tags or weights; `SimpleGraph` removes them.

See:
* [Wikipedia - Multigraph](https://en.wikipedia.org/wiki/Multigraph)

### Examples

```
>> MultigraphQ(Graph({a->b,b->a}))
False

>> MultigraphQ(Graph({a->b,a->b}))
True

>> MultigraphQ(EdgeTaggedGraph({a->b,a->b}))
True

>> MultigraphQ(Graph({a->b,a->b}, EdgeWeight->{2,5}))
True
```

### Related terms
[EdgeTaggedGraph](EdgeTaggedGraph.md), [SimpleGraph](SimpleGraph.md), `SimpleGraphQ`, `LoopFreeGraphQ`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MultigraphQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/MultigraphQ.java#L16)
