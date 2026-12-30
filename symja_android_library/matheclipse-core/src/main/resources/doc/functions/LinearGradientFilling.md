## LinearGradientFilling

```
LinearGradientFilling({c1, c2, ...})
```

> is a filling which runs from color `c1` to the last color across a filled primitive.

```
LinearGradientFilling({{p1, c1}, {p2, c2}, ...})
```

> places color `ci` at position `pi` between `0` and `1`.

```
LinearGradientFilling(colors, angle)
```

> runs the gradient in the direction of `angle` (counter clockwise from the x axis).

The arguments are completed to the form `LinearGradientFilling({p1, ...} -> {c1, ...}, angle, "Fixed")`; `LinearGradientFilling()` runs from black to white. Use it as a directive or in `FaceForm`.

### Examples

```
>> LinearGradientFilling({Red, Yellow, Blue})
LinearGradientFilling({0,1/2,1}->{RGBColor(1,0,0),RGBColor(1,1,0),RGBColor(0,0,1)},
0,Fixed)
```

```
>> Graphics({FaceForm(LinearGradientFilling({Green, Black}, Pi/2)), Disk()})
```

### Related terms 
[HatchFilling](HatchFilling.md), `FaceForm`, [Graphics](Graphics.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LinearGradientFilling](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GraphicsDirectiveFunctions.java#L233)
