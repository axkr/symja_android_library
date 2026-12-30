## GraphicsArray

```
GraphicsArray({g1, g2, ...})
```

> shows the graphics `gi` in a row.

```
GraphicsArray({{g11, g12, ...}, ...})
```

> shows the graphics in a grid.

`GraphicsArray` is the older name of `GraphicsGrid`. It prints a message and gives the `GraphicsGrid`.

### Examples

```
>> GraphicsArray({Graphics(Disk()), Graphics(Circle())})
GraphicsArray: GraphicsArray is obsolete. Switching to GraphicsGrid.
GraphicsGrid({{Graphics(Disk({0,0})),Graphics(Circle({0,0}))}})
```

### Related terms
`GraphicsGrid`, `GraphicsRow`, `GraphicsColumn`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GraphicsArray](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GraphicsFunctions.java#L854)
