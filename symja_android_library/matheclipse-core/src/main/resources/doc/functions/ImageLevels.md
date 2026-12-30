## ImageLevels

```
ImageLevels(image)
ImageLevels(image, n)
```

> gives the levels of the samples of `image` with their counts, `{{level, count}, ...}`: 256 bins of the same width in `0 ... 1`, or `n` bins, each named by its lower end; a binary image gives the levels `0` and `1`. Samples beyond `0 ... 1` count in the first and the last bin. An image of several channels gives the levels of every colour channel.

### Examples

```
>> ImageLevels(Image({{0,0.25,0.5},{0.75,1,0.5}}),4)
{{0.0,1},{0.25,1},{0.5,2},{0.75,2}}

>> ImageLevels(Image({{0,1,1}},"Bit"))
{{0,1},{1,2}}
```

### Related terms
[ImageHistogram](ImageHistogram.md), `ImageMeasurements`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ImageLevels](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/PixelFunctions.java#L234)
