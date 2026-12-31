## LayeredGraphPlot

```
LayeredGraphPlot(g)
```

> draws the graph `g` with its vertices in layers along the direction of the edges.

```
LayeredGraphPlot({v1 -> w1, v2 -> w2, ...})
```

> draws the graph with the given edges.

A vertex to which no edge points is at the top, and every other vertex is one layer below the longest chain of edges leading to it. The options are the ones of `GraphPlot`.

See
* [Wikipedia - Layered graph drawing](https://en.wikipedia.org/wiki/Layered_graph_drawing)

### Examples

```
>> LayeredGraphPlot({a -> b, a -> c, b -> d, c -> d})

>> Head(LayeredGraphPlot({a -> b, a -> c, b -> d, c -> d}))
```

### Related terms
`GraphPlot`, [TreePlot](TreePlot.md), [Graph](Graph.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LayeredGraphPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/LayeredGraphPlot.java#L25)
