## Blur

```
Blur(image)
Blur(image, r)
```

> gives `image` with every colour channel smoothed by the Gaussian kernel of radius `r` (`2` by default) and standard deviation `r/2`, as `GaussianFilter` does. The pixels at the border are repeated beyond the image; the image keeps its type.

### Examples

```
>> ImageData(Blur(Image({{0,0,0,1,1,1}}),1))
{{0.0,0.0,0.0993805,0.90062,1.0,1.0}}
```

### Related terms
`GaussianFilter`, [MeanFilter](MeanFilter.md), [Sharpen](Sharpen.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Blur](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageEnhanceFunctions.java#L84)
