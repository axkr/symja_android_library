## SimpleGraph

```
SimpleGraph(g)
```

> gives the graph `g` without its self-loops and with each of its multiple edges once. Directed edges in opposite directions stay; the vertices and the options stay. Parallel edges become one edge whose weight is the sum of their weights. The directed edges come before the undirected ones.

See:
* [Wikipedia - Graph (discrete mathematics) - Simple graph](https://en.wikipedia.org/wiki/Graph_(discrete_mathematics)#Simple_graph)

### Examples

```
>> EdgeList(SimpleGraph(Graph({p<->q,q<->q,q->r,r->r})))
{q->r,p<->q}
```

### Related terms
`SimpleGraphQ`, [MultigraphQ](MultigraphQ.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SimpleGraph](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/SimpleGraph.java#L22)
