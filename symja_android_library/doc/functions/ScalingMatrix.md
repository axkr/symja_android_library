## ScalingMatrix

```
ScalingMatrix({s1, s2, ...})
```

> gives the diagonal matrix that scales the coordinates by `s1, s2, ...`.

```
ScalingMatrix(s, v)
```

> gives the matrix that scales by `s` along the vector `v`.

### Examples

```
>> ScalingMatrix({4, 5})
{{4,0},
 {0,5}}

>> ScalingMatrix(2, {1, 1})
{{3/2,1/2},{1/2,3/2}}
```

### Related terms 
[ScalingTransform](ScalingTransform.md), [ShearingMatrix](ShearingMatrix.md), [ReflectionMatrix](ReflectionMatrix.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ScalingMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L396)
