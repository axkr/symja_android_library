## ColorQ

```
ColorQ(expr)
```

> gives `True` if `expr` is a color directive with numeric channels in one of the color spaces `RGBColor`, `Hue`, `GrayLevel`, `CMYKColor`, `XYZColor`, `LABColor`, `LCHColor` or `LUVColor`, and `False` otherwise.

Named colors evaluate to `RGBColor` or `GrayLevel`, so they are colors too; `Transparent` is one as well. The colors which depend on the background a picture is shown on (`LightDarkSwitched`, `ThemeColor`, `SystemColor`) and `Opacity(o, color)` are no colors of their own.

### Examples

```
>> ColorQ(RGBColor(0.2, 0.7, 0.1))
True
```

```
>> ColorQ(Blue)
True
```

```
>> ColorQ(RGBColor(u, 0, 1))
False
```

```
>> ColorQ(ThemeColor("Accent3"))
False
```

### Related terms 
`RGBColor`, `Hue`, `GrayLevel`, `CMYKColor`, `LABColor`, [ThemeColor](ThemeColor.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ColorQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/expression/BuiltInSymbol.java#L139)
