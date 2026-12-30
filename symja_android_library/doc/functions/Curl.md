## Curl

```
Curl({f1, f2}, {x1, x2})
```
> returns the curl `D(f2, x1) - D(f1, x2)`

```
Curl({f1, f2, f3}, {x1, x2, x3})
```

> returns the curl vector `{D(f3, x2) - D(f2, x3),  D(f1, x3) - D(f3, x1), D(f2, x1) - D(f1, x2)}`

```
Curl({f1, f2, f3}, {x1, x2, x3}, chart)
```

> returns the curl in the coordinates of the `chart` `"Cylindrical"` or `"Spherical"` for the components in the orthonormal basis. The `chart` `"Polar"` is for two components.
 

See:  
* [Wikipedia - Curl (mathematics)](http://en.wikipedia.org/wiki/Curl_%28mathematics%29)

### Examples

```
>> Curl({y, -x}, {x, y})
-2

>> Curl({y*z, x^2, x*y}, {x, y, z})
{x,0,2*x-z}

>> Curl({0, r, 0}, {r, t, z}, "Cylindrical")
{0,0,2}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Curl](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/VectorAnalysisFunctions.java#L80)
