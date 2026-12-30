## LightDarkSwitched

```
LightDarkSwitched(light, dark)
```

> is a color which is `light` on a light background and `dark` on a dark one.

```
LightDarkSwitched(light)
```

> derives the dark variant: hue and saturation are kept and the lightness is turned over.

```
LightDarkSwitched(Automatic, dark)
```

> derives the light variant from `dark`.

Symja's renderers draw static pictures on a white background, so they use the light variant.

`LightDarkSwitched` has no evaluation of its own.

### Examples

```
>> LightDarkSwitched(Red, Blue)
LightDarkSwitched(RGBColor(1,0,0),RGBColor(0,0,1))
```

```
>> Graphics({LightDarkSwitched(Automatic, RGBColor(0, 0, 0.5)), Disk()})
```

### Related terms 
[ThemeColor](ThemeColor.md), [SystemColor](SystemColor.md), [ColorQ](ColorQ.md)
