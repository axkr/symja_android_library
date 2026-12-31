## ColorBalance

```
ColorBalance(image)
ColorBalance(image, ref)
ColorBalance(image, ref -> target)
```

> adapts the colours of `image` by the Bradford chromatic adaptation of their linear sRGB values: so that the colour `ref` becomes `target`, so that `ref` becomes the grey of its luminance, or so that the mean colour of the pixels becomes the grey of its luminance. The result is a colour image of the type of `image`.

### Examples

```
>> ImageData(ColorBalance(Image({{{0.2,0.4,0.6},{0.4,0.8,0.4}}})))
{{{0.372278,0.358153,0.647189},{0.71967,0.729314,0.447027}}}
```

### Related terms
`ImageAdjust`, [DominantColors](DominantColors.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ColorBalance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageEnhanceFunctions.java#L224)
