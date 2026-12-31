## ShearingMatrix

```
ShearingMatrix(theta, v, n)
```

> gives the matrix that shears by the angle `theta` in the direction `v`, normal to the vector `n`.

### Examples

```
>> ShearingMatrix(s, {1, 0}, {0, 1})
{{1,Tan(s)},{0,1}}

>> ShearingMatrix(Pi/4, {0, 1}, {1, 0})
{{1,0},{1,1}}
```

### Related terms 
[ShearingTransform](ShearingTransform.md), [ScalingMatrix](ScalingMatrix.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ShearingMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L365)
