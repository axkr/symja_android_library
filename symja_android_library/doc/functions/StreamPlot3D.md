## StreamPlot3D

```
StreamPlot3D({vx, vy, vz}, {x, xmin, xmax}, {y, ymin, ymax}, {z, zmin, zmax})
```

> draws streamlines of the vector field `{vx, vy, vz}` in space.

The lines follow the field and are colored by its strength. The option `StreamPoints -> n` asks for `n` lines, the default is `64`. `StreamColorFunction -> None` turns the coloring off.

See
* [Wikipedia - Streamlines, streaklines, and pathlines](https://en.wikipedia.org/wiki/Streamlines,_streaklines,_and_pathlines)
* [Wikipedia - Vector field](https://en.wikipedia.org/wiki/Vector_field)

### Examples

```
>> StreamPlot3D({-y, x, 1}, {x, -1, 1}, {y, -1, 1}, {z, -1, 1}, StreamPoints -> 8)

>> Length(Cases(StreamPlot3D({-y, x, 1}, {x, -1, 1}, {y, -1, 1}, {z, -1, 1}, StreamPoints -> 8), _Line, Infinity))
8
```

### Related terms
`StreamPlot`, [VectorPlot3D](VectorPlot3D.md), `StreamPoints`

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of StreamPlot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/StreamPlot3D.java#L37)
