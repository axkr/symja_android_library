## EdgeTaggedGraph

```
EdgeTaggedGraph({e1, e2, ...})
EdgeTaggedGraph({v1, v2, ...}, {e1, e2, ...})
```

> gives the graph whose edges all carry a tag, `DirectedEdge(u, v, tag)` or `UndirectedEdge(u, v, tag)`. An edge written with a tag keeps it; the `k`-th copy of an edge without a tag is tagged `k`, so parallel edges stay apart.

```
EdgeTaggedGraph(g)
```

> tags the edges of the graph `g`.

`Graph` takes tagged edges too. An undirected edge `u <-> v` is the same edge as `v <-> u`. A list of tags after the edges or the graph is no argument form. The edge weights of a weighted graph stay with their edges.

See:
* [Wikipedia - Multigraph](https://en.wikipedia.org/wiki/Multigraph)

### Examples

```
>> EdgeList(EdgeTaggedGraph({x->y, y->z, x->y}))
{DirectedEdge(x,y,1),DirectedEdge(y,z,1),DirectedEdge(x,y,2)}

>> EdgeList(EdgeTaggedGraph({4, 3, 2, 1}, {1<->2}))
{UndirectedEdge(1,2,1)}

>> MultigraphQ(EdgeTaggedGraph({x->y, x->y}))
True
```

### Related terms
[EdgeTaggedGraphQ](EdgeTaggedGraphQ.md), [EdgeTags](EdgeTags.md), [Graph](Graph.md), [MultigraphQ](MultigraphQ.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EdgeTaggedGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/EdgeTaggedGraph.java#L30)
