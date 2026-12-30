## AnnotationKeys

```
AnnotationKeys(g)
AnnotationKeys({g, item})
```

> gives the names of the annotations of the graph `g`: the display annotations every graph has and the annotations set for the whole graph, not by rules for single vertices or edges. For a vertex or an edge `item` it gives the display annotations of vertices or edges and the names of the annotations which give `item` a value.

### Examples

```
>> AnnotationKeys(Graph({a<->b},VertexLabels->{a->"x"},EdgeWeight->{2}))
{EdgeShapeFunction,EdgeStyle,EdgeWeight,GraphHighlight,GraphHighlightStyle,GraphLayout,GraphStyle,VertexCoordinates,VertexShape,VertexShapeFunction,VertexSize,VertexStyle}

>> AnnotationKeys({Graph({a<->b},VertexLabels->{a->"x"},EdgeWeight->{2}),a})
{VertexCoordinates,VertexLabels,VertexShape,VertexShapeFunction,VertexSize,VertexStyle}
```

### Related terms
[AnnotationValue](AnnotationValue.md), [AnnotationDelete](AnnotationDelete.md), [PropertyList](PropertyList.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AnnotationKeys](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/AnnotationKeys.java#L20)
