## ImageHistogram

```
ImageHistogram(image)
ImageHistogram(image, n)
```

> gives a graphic of the counts of `ImageLevels(image)` or `ImageLevels(image, n)`, a filled curve for every colour channel: grey for one channel, red, green and blue for three.

### Examples

```
>> Head(ImageHistogram(Image({{0,0.25,0.5},{0.75,1,0.5}})))
Graphics
```

### Related terms
[ImageLevels](ImageLevels.md), [Histogram](Histogram.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ImageHistogram](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/PixelFunctions.java#L272)
