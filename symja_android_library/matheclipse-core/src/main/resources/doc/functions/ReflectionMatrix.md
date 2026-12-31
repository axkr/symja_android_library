## ReflectionMatrix

```
ReflectionMatrix(v)
```

> gives the matrix of the reflection in the hyperplane normal to the vector `v`.

### Examples

```
>> ReflectionMatrix({0, 1})
{{1,0},{0,-1}}

>> ReflectionMatrix({1, 2})
{{3/5,-4/5},{-4/5,-3/5}}

>> ReflectionMatrix({1, 0, 1})
{{0,0,-1},{0,1,0},{-1,0,0}}
```

### Related terms 
`ReflectionTransform`, [RotationMatrix](RotationMatrix.md), [ScalingMatrix](ScalingMatrix.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ReflectionMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L365)
