## Graphics3D

``` 
Graphics3D(primitives, options)
```

> represents a three-dimensional graphic.  

The option `Lighting` chooses the lights. `Automatic` is an ambient light and three coloured lights which move with the camera, so that the faces of a white object have different colours. `"Neutral"` is white light and keeps the hue of the given colours, and `None` draws without lights. `Specularity(colour, exponent)` adds a highlight. A surface plot uses the `Automatic` lights for a surface in a colour given by `PlotStyle`, and white light for a `ColorFunction`.

The option `PlotRange -> {{xmin,xmax},{ymin,ymax},{zmin,zmax}}` chooses the part of space which is shown. Everything is cut at the sides of this box.

### Examples

```
>> Graphics3D(Polygon({{0,0,0}, {0,1,1}, {1,0,0}}))  
 -Graphics3D-
 
>> Graphics3D(Sphere())
 -Graphics3D-

>> Graphics3D({Orange, Specularity(White, 20), Sphere()}, Lighting -> "Neutral")
 -Graphics3D-

>> Graphics3D(Sphere(), PlotRange -> {{-1,1}, {-1,1}, {0,1}})
 -Graphics3D-
```
