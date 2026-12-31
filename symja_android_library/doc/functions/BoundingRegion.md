## BoundingRegion

```
BoundingRegion({{x1,y1},...})

BoundingRegion({{x1,y1,z1},...})
```

> calculate the bounding region of the points `{{x1,y1},...}` or `{{x1,y1,z1},...}`: the smallest `Rectangle` or `Cuboid` with sides parallel to the axes.

```
BoundingRegion(points, form)
```

> calculate the bounding region of the given form. `"MinRectangle"` and `"MinCuboid"` give the smallest box with sides parallel to the axes, `"MinDisk"` and `"MinBall"` the smallest disk or ball.

### Examples

```
>> BoundingRegion({{1,5},{4,2},{3,3}})
Rectangle({1,2},{4,5})

>> BoundingRegion({{1,5},{4,2},{3,3}}, "MinRectangle")
Rectangle({1,2},{4,5})

>> BoundingRegion({{-3,0},{3,0},{0,1}}, "MinDisk")
Disk({0,0},3)
```

### Related terms
[Cuboid](Cuboid.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BoundingRegion](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/BoundingRegion.java#L39)
