## AnnotationDelete

```
AnnotationDelete(g)
AnnotationDelete(g, name)
AnnotationDelete({g, item}, name)
```

> gives the graph `g` without its annotations, without the annotation `name` or a list of names, or without the values these annotations give the vertex or edge `item`. A weight given for every vertex or edge in order becomes `1` for the item.

### Examples

```
>> Options(AnnotationDelete({Graph({1->2,2->3,3->1},EdgeWeight->{4,5,6}),2->3}))
{EdgeWeight->{4,1,6}}
```

### Related terms
[AnnotationValue](AnnotationValue.md), [AnnotationKeys](AnnotationKeys.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AnnotationDelete](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/AnnotationDelete.java#L22)
