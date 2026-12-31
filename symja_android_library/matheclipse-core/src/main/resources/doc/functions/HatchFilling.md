## HatchFilling

```
HatchFilling()
```

> is a filling of parallel lines at 45 degrees in the current color.

```
HatchFilling(angle, thickness, spacing)
```

> draws the lines at `angle` from the vertical, `thickness` printer's points wide and `spacing` printer's points apart (defaults `1` and `6`).

Use it as a directive or in `FaceForm`; a later `FaceForm(color)` replaces it.

`HatchFilling` has no evaluation of its own.

### Examples

```
>> HatchFilling(Pi/6, 2, 5)
HatchFilling(Pi/6,2,5)
```

```
>> Graphics({Red, HatchFilling(), EdgeForm(Black), Disk()})
```

### Related terms 
[LinearGradientFilling](LinearGradientFilling.md), `FaceForm`, [Graphics](Graphics.md)
