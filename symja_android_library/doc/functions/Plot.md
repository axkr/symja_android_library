## Plot

```
Plot(function, {x, xMin, xMax}, PlotRange->{yMin,yMax})  
```

> generate a JavaScript control for the expression `function` in the `x` range `{x, xMin, xMax}` and `{yMin, yMax}` in the `y` range.
	 
**Note**: This feature is available in the console app and in the web interface.

### Examples

In the console apps, this command shows an HTML page with a JavaScript plot control.
 
```
>> Plot(Sin(x)*Cos(1 + x), {x, 0, 2*Pi}) 
```

With `JSForm` you can display the generated JavaScript form of the `Manipulate` function

```
>> Plot(Sin(x)*Cos(1 + x), {x, 0, 2*Pi}) // JSForm
```

A bound of the range can be infinite. The axis then squeezes the range into a finite length and is labelled with the coordinates:

```
>> Plot(Sin(x)/(1+x), {x, 0, Infinity}) 
```

Options such as `Ticks`, `Exclusions`, `Epilog` or `PlotRange` take the coordinates, too:

```
>> Plot(ArcTan(x), {x, -Infinity, Infinity}, Epilog -> {Red, PointSize(0.02), Point({10, ArcTan(10)})}) 
```

### Related terms 
[JSForm](JSForm.md) [Manipulate](Manipulate.md) [ParametricPlot](ParametricPlot.md) [Plot3D](Plot3D.md)






### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Plot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/Plot.java#L28) 
