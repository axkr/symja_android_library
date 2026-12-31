## VertexWeightedGraphQ

```
VertexWeightedGraphQ(g)
```

> gives `True` if the graph `g` has the option `VertexWeight`, and `False` otherwise.

### Examples

```
>> VertexWeightedGraphQ(Graph({a<->b,b<->c},VertexWeight->{2,7,1}))
True
```

### Related terms
`EdgeWeightedGraphQ`, `VertexWeight`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of VertexWeightedGraphQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/VertexWeightedGraphQ.java#L16)
