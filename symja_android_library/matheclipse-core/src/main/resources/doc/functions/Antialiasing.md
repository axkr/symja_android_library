## Antialiasing

```
Antialiasing -> False
```

> is a style rule which draws the edges of the primitives after it without smoothing.

Write it inside a list of primitives or in `Style`. The SVG renderer sets `shape-rendering="crispEdges"`.

`Antialiasing` has no evaluation of its own.

### Examples

```
>> Graphics({Antialiasing -> False, Red, Disk(), Antialiasing -> True, Blue, Disk({2.5, 0})})
```

### Related terms 
[Graphics](Graphics.md), `Style`
