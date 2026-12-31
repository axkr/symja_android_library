## BottomHatTransform

```
BottomHatTransform(image, r)
```

> gives the closing of the image with the box of the radius `r`, less the image: the details which are darker than their surroundings.

```
BottomHatTransform(image, matrix)
```

> uses the non-zero elements of `matrix` as the structuring element.

A vector or a matrix can be given in place of the image.

### Examples

```
>> BottomHatTransform({3, 0, 3, 3}, 1)
{0,3,0,0}
```

### Related terms
[TopHatTransform](TopHatTransform.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of BottomHatTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageFilterFunctions.java#L1434)
