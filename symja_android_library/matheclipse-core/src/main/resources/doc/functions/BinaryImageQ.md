## BinaryImageQ

```
BinaryImageQ(expr)
```

> gives `True` if `expr` is a single channel image of the type `"Bit"`, and `False` otherwise.

### Examples

```
>> {BinaryImageQ(Binarize(Image({{0,0.7}}))), BinaryImageQ(Image({{0,1}}))}
{True,False}
```

### Related terms
`ImageType`, `Binarize`, `ImageQ`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BinaryImageQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-image/src/main/java/org/matheclipse/image/builtin/PixelFunctions.java#L153)
