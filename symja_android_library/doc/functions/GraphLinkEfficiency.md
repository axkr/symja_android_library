## GraphLinkEfficiency

```
GraphLinkEfficiency(g)
```

> gives `1 - MeanGraphDistance(g)/EdgeCount(g)`, how well the edges of the graph `g` shorten its paths. A disconnected graph gives `-Infinity`.

### Examples

```
>> GraphLinkEfficiency(StarGraph(4))
1/2
```

### Related terms
`MeanGraphDistance`, [EdgeCount](EdgeCount.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GraphLinkEfficiency](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/GraphLinkEfficiency.java#L17)
