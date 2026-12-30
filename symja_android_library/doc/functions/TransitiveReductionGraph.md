## TransitiveReductionGraph

```
TransitiveReductionGraph(g)
```

> gives a graph with the vertices and the reachability of the graph `g` and as few of its edges as possible. In `EdgeList` order an edge is dropped when its end can still be reached from its start without it; self-loops are dropped. The reduction of an acyclic graph is unique. An undirected graph gives a breadth-first spanning forest.

See:
* [Wikipedia - Transitive reduction](https://en.wikipedia.org/wiki/Transitive_reduction)

### Examples

```
>> EdgeList(TransitiveReductionGraph(Graph({a->b,a->c,b->d,c->d,a->d})))
{a->b,a->c,b->d,c->d}

>> EdgeList(TransitiveReductionGraph(Graph({1<->2,2<->3,3<->1})))
{1<->2,1<->3}
```

### Related terms
[TransitiveClosureGraph](TransitiveClosureGraph.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TransitiveReductionGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/TransitiveReductionGraph.java#L21)
