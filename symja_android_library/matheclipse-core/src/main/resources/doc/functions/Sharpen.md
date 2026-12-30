## Sharpen

```
Sharpen(image)
Sharpen(image, r)
```

> sharpens `image` by unsharp masking: every colour channel plus twice its difference to its `Blur` of radius `r`, `2` by default. The image keeps its type.

### Examples

```
>> ImageData(Sharpen(Image({{0,0,0,1,1,1}}),1))
{{0.0,0.0,-0.198761,1.19876,1.0,1.0}}
```

### Related terms
[Blur](Blur.md), `GaussianFilter`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Sharpen](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageEnhanceFunctions.java#L116)
