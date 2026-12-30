## PropertyList

```
PropertyList(g)
PropertyList({g, item})
```

> gives the names of the properties of the graph `g` or of its vertex or edge `item`, the same names as `AnnotationKeys`.

### Examples

```
>> PropertyList({Graph({a<->b},EdgeLabels->{(a<->b)->"e"}),a<->b})
{EdgeLabels,EdgeShapeFunction,EdgeStyle}
```

### Related terms
`PropertyValue`, [AnnotationKeys](AnnotationKeys.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PropertyList](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/AnnotationKeys.java#L20)
