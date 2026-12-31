## Sphere

```
Sphere({x, y, z})
```

> is the sphere with the radius `1` around the point `{x, y, z}`.

```
Sphere({x, y, z}, r)
```

> is the sphere with the radius `r` around the point `{x, y, z}`.

```
Sphere({{x1, y1, z1}, {x2, y2, z2}, ... }, r)
```

> draws one sphere with the radius `r` for each of the points in the list.
 
### Examples

```
>> Graphics3D(Sphere({0, 0, 0}, 1))
 -Graphics3D-
 
>> Graphics3D({Yellow, Sphere({{-1, 0, 0}, {1, 0, 0}, {0, 0, Sqrt(3.)}}, 1]})
 -Graphics3D-
```






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Sphere](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GraphicsFunctions.java#L1632) 
