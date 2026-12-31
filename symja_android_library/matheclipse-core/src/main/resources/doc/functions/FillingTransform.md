## FillingTransform

```
FillingTransform(image)
FillingTransform(image, CornerNeighbors -> True)
```

> fills the holes of every channel of `image`: a pixel gets the lowest level from which a path of pixels at most that high leads to the border, if that is above its own value. In a binary image this fills the background regions which do not touch the border. Paths go left, right, up and down, and also diagonally with `CornerNeighbors -> True`. The image keeps its type.

### Examples

```
>> ImageData(FillingTransform(Image({{0.5,0.5,0.5},{0.5,0.1,0.5},{0.5,0.5,0.5}})))
{{0.5,0.5,0.5},
 {0.5,0.5,0.5},
 {0.5,0.5,0.5}}
```

### Related terms
`MorphologicalComponents`, `Closing`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FillingTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/MorphologyFunctions.java#L269)
