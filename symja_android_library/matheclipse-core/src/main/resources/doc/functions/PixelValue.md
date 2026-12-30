## PixelValue

```
PixelValue(image, {x, y})
PixelValue(image, {{x1, y1}, {x2, y2}, ...})
PixelValue(image, pos, "type")
```

> gives the sample of the pixel in column `x` and row `y` of `image`, counted from `1` at the bottom left, or the samples of several pixels. With `"type"` the samples are given as an image of that type stores them. A pixel outside of the image is `0`.

### Examples

```
>> img1=Image({{0,0.25,0.5},{0.75,1,0.5}}); PixelValue(img1,{1,1})
0.75

>> PixelValue(img1,{2,1},"Byte")
255
```

### Related terms
`ImageValue`, [PixelValuePositions](PixelValuePositions.md), `ImageData`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PixelValue](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/PixelFunctions.java#L44)
