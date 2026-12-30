## MorphologicalPerimeter

```
MorphologicalPerimeter(image)
MorphologicalPerimeter(image, t)
```

> gives a binary image, or for a matrix a matrix of `0` and `1`, of the pixels of the components which border on the background: the pixels greater than `t` (`0` by default) with a pixel not greater than `t`, or the outside of the image, among their 8 neighbours.

### Examples

```
>> MorphologicalPerimeter({{1,1,1},{1,1,1},{1,1,1}})
{{1,1,1},
 {1,0,1},
 {1,1,1}}
```

### Related terms
`MorphologicalComponents`, `Erosion`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MorphologicalPerimeter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/MorphologyFunctions.java#L98)
