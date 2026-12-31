## TransitiveClosureGraph

```
TransitiveClosureGraph(g)
```

> gives the graph with an edge from `u` to every other vertex `v` which can be reached from `u` in the graph `g`. The closure of an undirected graph joins the vertices of each connected component.

See:
* [Wikipedia - Transitive closure](https://en.wikipedia.org/wiki/Transitive_closure)

### Examples

```
>> EdgeList(TransitiveClosureGraph(Graph({1->2,3->4,2->3})))
{1->2,1->3,1->4,2->3,2->4,3->4}
```

### Related terms
[TransitiveReductionGraph](TransitiveReductionGraph.md), `VertexOutComponent`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TransitiveClosureGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/TransitiveClosureGraph.java#L19)
