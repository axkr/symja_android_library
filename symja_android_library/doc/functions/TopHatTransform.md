## TopHatTransform

```
TopHatTransform(image, r)
```

> gives the image less its opening with the box of the radius `r`: the details which are brighter than their surroundings.

```
TopHatTransform(image, matrix)
```

> uses the non-zero elements of `matrix` as the structuring element.

A vector or a matrix can be given in place of the image.

### Examples

```
>> TopHatTransform({1, 5, 1, 1, 1}, 1)
{0,4,0,0,0}
```

### Related terms
[BottomHatTransform](BottomHatTransform.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of TopHatTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageFilterFunctions.java#L1434)
