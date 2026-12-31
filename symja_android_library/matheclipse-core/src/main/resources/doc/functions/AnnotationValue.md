## AnnotationValue

```
AnnotationValue({graph, item}, name)
```

> gives the annotation `name` of the vertex or edge `item`, or `$Failed` if there is none.

```
AnnotationValue(graph, EdgeWeight)
```

> gives the weights of all edges in the order of `EdgeList(graph)`, or `Automatic` for a graph without weights. `VertexWeight` works in the same way.

### Examples

```
>> AnnotationValue(Graph({a -> b, b -> c}, EdgeWeight -> {2, 5}), EdgeWeight)
{2,5}

>> AnnotationValue({Graph({a -> b, b -> c}, EdgeWeight -> {2, 5}), b -> c}, EdgeWeight)
5

>> AnnotationValue(Graph({a -> b, b -> c}), VertexWeight)
Automatic
```

### Related terms
[Graph](Graph.md), [EdgeList](EdgeList.md), `EdgeWeight`, `VertexWeight`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AnnotationValue](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/builtin/GraphFunctions.java#L1572)
