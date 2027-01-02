## Plot3D

```
Plot3D(function, {x, xMin, xMax}, {y,yMin,yMax})  
```

> generate a JavaScript control for the expression `function` in the `x` range `{x, xMin, xMax}` and `{yMin, yMax}` in the `y` range.

```
Plot3D(function, {x, xMin, xMax}, {y,yMin,yMax}, ColorFunction->"color-map")  
```

> set the `color map` as: `CherryTones, Rainbow, RustTones, SunsetColors, TemperatureMap, ThermometerColors, WatermelonColors`

					
**Note**: This function is available in the console app and in the web interface.

### Examples

In the console apps, this command shows an HTML page with a JavaScript of a 3D surface plot control:

```
>> Plot3D(Sin(x*y), {x, -1.5, 1.5}, {y, -1.5, 1.5}) 
```

With `JSForm` you can display the generated JavaScript form of the `Manipulate` function

```
>> Plot3D(Sin(x*y), {x, -1.5, 1.5}, {y, -1.5, 1.5}) // JSForm
```

The surface is left open where the function jumps. `ExclusionsStyle->{None, style}` draws the edges of the cut in `style`, and `Exclusions->None` draws the surface in one piece:

```
>> Plot3D(Floor(x+y/2), {x, 0, 2}, {y, 0, 2}, ExclusionsStyle->{None, Red}) 
```

The same options work in `SphericalPlot3D`, `RevolutionPlot3D` and `ParametricPlot3D`.

`Exclusions->{x==0, y==0}` opens the surface along the curves given by equations, or by expressions which are zero on the curve.

At a pole only the heights near most of the values are shown. The surface is cut where it leaves this range, and the openings are covered by flat grey caps. `ClippingStyle` gives the style of the caps, or a list with the styles at the bottom and at the top; `ClippingStyle->None` leaves the surface open. `PlotRange->{zmin, zmax}` sets the heights, and `PlotRange->All` shows everything:

```
>> Plot3D(1/(x*y), {x, -2, 2}, {y, -2, 2}, Exclusions->{x==0, y==0}) 
```

```
>> Plot3D(1/(x^2+y^2), {x, -2, 2}, {y, -2, 2}, PlotRange->{0, 3}, ClippingStyle->Red) 
```

These three functions double the samples in each direction up to two times while the surface is visibly curved between them. `MaxRecursion->n` sets the number of doublings, and with `MaxRecursion->0` the surface is drawn with the `PlotPoints` as given:

```
>> SphericalPlot3D(1+Sin(4*p)*Sin(6*t)/8, {t, 0, Pi}, {p, 0, 2*Pi}, PlotPoints->20, Mesh->None, ColorFunction->Function({x,y,z,t,p,r}, Hue(r))) 
```

A bound of a range can be infinite. The axis then squeezes the range into a finite length and is labelled with the coordinates; options such as `Ticks`, `RegionFunction` or `PlotRange` take the coordinates, too:

```
>> Plot3D(x/(1+x^2+y^2), {x, -Infinity, Infinity}, {y, -Infinity, Infinity}) 
```

`Element({x, y}, region)` takes the place of the two ranges. The surface is drawn over the region, and ends at its edge. This also works in `ParametricPlot3D`, `ParametricPlot`, `DensityPlot` and `ContourPlot`:

```
>> Plot3D(x^2-y, Element({x, y}, Disk({0, 0}, 2))) 
```

### Related terms 
[JSForm](JSForm.md) [Manipulate](Manipulate.md) [ParametricPlot](ParametricPlot.md) [Plot](Plot.md)






### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of Plot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/Plot3D.java#L36) 
