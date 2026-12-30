## EdgeTags

```
EdgeTags(g)
```

> gives the tags of the edges of the graph `g` in edge order. In a graph with tagged edges an edge without a tag gives `Null`; a graph without tags gives `{}`, and so does the empty list `EdgeTags({})`.

```
EdgeTags({e1, e2, ...})
```

> gives the tags of the graph with these edges.

`EdgeTags(g, x)` prints the message `EdgeTags::inv` and stays unevaluated, whether `x` is a vertex, an edge or something else.

### Examples

```
>> EdgeTags(EdgeTaggedGraph({x->y, y->z, x->y, z->x}))
{1,1,2,1}

>> EdgeTags(Graph({DirectedEdge(1,2,a), DirectedEdge(1,2,b), 2->3}))
{a,b,Null}

>> EdgeTags(PathGraph({1,2,3}))
{}

>> EdgeTags({UndirectedEdge(m,n,k), n<->o})
{k,Null}
```

### Related terms
[EdgeTaggedGraph](EdgeTaggedGraph.md), [EdgeTaggedGraphQ](EdgeTaggedGraphQ.md), [EdgeList](EdgeList.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EdgeTags](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/EdgeTags.java#L28)
