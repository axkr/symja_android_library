## Haloing

```
Haloing()
```

> is a graphics directive which draws a white outline (a halo) around the primitives after it, so they stay readable on any background.

```
Haloing(color)
```

> draws the halo in `color`.

```
Haloing(color, r)
```

> draws a halo about `r` printer's points wide (default `2`).

`Haloing(None)` turns the halo off. The SVG renderer draws the halo with a filter which spreads the shape's outline.

`Haloing` has no evaluation of its own.

### Examples

```
>> Haloing(Blue)
Haloing(RGBColor(0,0,1))
```

```
>> Graphics({Haloing(Yellow, 3), Thick, Blue, Line({{0, 0}, {2, 1}})}, Background -> LightGray)
```

### Related terms 
[DropShadowing](DropShadowing.md), [Graphics](Graphics.md), `Text`
