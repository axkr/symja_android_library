## DropShadowing

```
DropShadowing()
```

> is a graphics directive which draws a blurred shadow behind the primitives after it.

```
DropShadowing({dx, dy}, r, color)
```

> moves the shadow by `{dx, dy}` printer's points (counted upwards), blurs it by `r` printer's points and draws it in `color`.

Each argument is optional, in this order. The defaults are `{-3, -3}`, `2` and `Opacity(1/3, ThemeColor("Foreground"))`; `None` as the color turns the shadow off. The SVG renderer draws the shadow with a filter.

### Examples

```
>> DropShadowing()
DropShadowing({-3,-3},2,Opacity(1/3,ThemeColor(Foreground)))
```

```
>> DropShadowing(Green)
DropShadowing({-3,-3},2,RGBColor(0,1,0))
```

```
>> Graphics({DropShadowing({4, -4}, 3), Orange, Disk()})
```

### Related terms 
[Haloing](Haloing.md), `Opacity`, [Graphics](Graphics.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DropShadowing](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GraphicsDirectiveFunctions.java#L193)
