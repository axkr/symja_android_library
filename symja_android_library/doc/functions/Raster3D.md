## Raster3D

```
Raster3D(array)
```

> is a 3D raster (voxel) graphics primitive. The colored cells of `array` fill the unit cube.

```
Raster3D(array, {{xmin, ymin, zmin}, {xmax, ymax, zmax}})
```

> spreads the cells over the box.

```
Raster3D(array, box, {amin, amax})
```

> scales the values from `amin ... amax` to `0 ... 1`.

`array` holds layers (z, from the bottom), each a list of rows (y), each a list of cells (x). A cell is a gray level, or `{r, g, b}` or `{r, g, b, a}`. `ColorFunction` colors the values. The renderers draw the cells as cuboids; a cell surrounded by opaque cells is left out, and a large array is averaged over blocks.

`Raster3D` has no evaluation of its own.

### Examples

```
>> Raster3D({{{0.5}}})
Raster3D({{{0.5}}})
```

```
>> Graphics3D(Raster3D({{{0, 1}, {1, 0}}, {{1, 0}, {0, 1}}}))
```

### Related terms 
`Raster`, [Graphics3D](Graphics3D.md), [Cuboid](Cuboid.md)
