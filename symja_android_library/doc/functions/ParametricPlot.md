## ParametricPlot

```
ParametricPlot({function1, function2}, {t, tMin, tMax})  
```

> generate a JavaScript control for the parametric expressions `function1`, `function2` in the `t` range `{t, tMin, tMax}`.
	 
**Note**: This feature is available in the console app and in the web interface.

### Examples

In the console apps, this command shows an HTML page with a JavaScript parametric plot control.
 
```
>> ParametricPlot({Sin(t), Cos(t^2)}, {t, 0, 2*Pi}) 
```

With `JSForm` you can display the generated JavaScript form of the `ParametricPlot` function

```
>> ParametricPlot({Sin(t), Cos(t^2)}, {t, 0, 2*Pi}) // JSForm
```

A bound of the range can be infinite. A curve which goes on turning forever is drawn up to where the sampled points can't follow it any more:

```
>> ParametricPlot({Cos(t), Sin(t)}/(1+t/3), {t, 0, Infinity}) 
```

With two parameters the plot fills a part of the plane. The parameters have two ranges, or are the points of a region:

```
>> ParametricPlot({u+v, u*v}, Element({u, v}, Disk())) 
```

### Related terms 
[JSForm](JSForm.md), [Manipulate](Manipulate.md), [Plot](Plot.md), [PolarPlot](PolarPlot.md), 
 [Plot3D](Plot3D.md)






### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of ParametricPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ParametricPlot.java#L26) 
