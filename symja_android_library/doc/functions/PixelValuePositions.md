## PixelValuePositions

```
PixelValuePositions(image, val)
PixelValuePositions(image, val, d)
```

> gives the pixel positions `{x, y}` of the pixels of `image` with the value `val`, or within the distance `d` of it. The columns count from `1` at the left, the rows from `1` at the bottom.

### Examples

```
>> PixelValuePositions(Image({{0,0.25,0.5},{0.75,1,0.5}}),0.5)
{{3,2},{3,1}}
```

### Related terms
[PixelValue](PixelValue.md), `ImageValuePositions`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PixelValuePositions](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/PixelFunctions.java#L115)
