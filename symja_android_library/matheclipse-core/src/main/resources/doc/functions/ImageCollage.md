## ImageCollage

```
ImageCollage({image1, image2, ...})
ImageCollage({w1 -> image1, w2 -> image2, ...})
```

> arranges the images in rows without gaps: `Ceiling(Sqrt(n))` images in a row, scaled to the height of the highest image, and every row scaled to the width of the widest one. Weights scale the area of each image in proportion to the weight before.

### Examples

```
>> ImageDimensions(ImageCollage({Image(ConstantArray(0.5,{4,4})),Image(ConstantArray(0.2,{4,4}))}))
{8,4}
```

### Related terms
`ImageAssemble`, `ImageCompose`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ImageCollage](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageEnhanceFunctions.java#L395)
