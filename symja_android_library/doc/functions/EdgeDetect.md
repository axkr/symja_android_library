## EdgeDetect

```
EdgeDetect(image)
EdgeDetect(image, r)
EdgeDetect(image, r, t)
```

> gives a binary image of the edges of `image`, found by the Canny method in the brightness of its pixels: Gaussian smoothing of radius `r` (`2` by default), the gradient, its local maxima across the edge, and hysteresis between the threshold `t` and `t/2`. By default `t` is Otsu's threshold of the edge strengths.

### Examples

```
>> ImageData(EdgeDetect(Image(Table(If(j>4,1,0),{k,3},{j,8}))))
{{0,0,0,0,1,0,0,0},{0,0,0,0,1,0,0,0},{0,0,0,0,1,0,0,0}}
```

### Related terms
`GradientFilter`, `CrossingDetect`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of EdgeDetect](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageEnhanceFunctions.java#L158)
