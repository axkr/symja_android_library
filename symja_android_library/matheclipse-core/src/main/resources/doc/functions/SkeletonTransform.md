## SkeletonTransform

```
SkeletonTransform(image)
```

> gives an image in which the pixels of the skeleton of the foreground have their distance to the background, and every other pixel has `0`.

```
SkeletonTransform(image, t)
```

> takes the pixels greater than `t` as the foreground, `0` by default.

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SkeletonTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/ImageFilterFunctions.java#L2894)
