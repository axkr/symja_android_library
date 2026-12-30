## TransformationMatrix

```
TransformationMatrix(TransformationFunction(m))
```

> gives the homogeneous matrix `m` of the transformation.

### Examples

```
>> TransformationMatrix(TranslationTransform({3, -1}))
{{1,0,3},{0,1,-1},{0,0,1}}

>> TransformationMatrix(ScalingTransform({2, 5}))
{{2,0,0},{0,5,0},{0,0,1}}
```

### Related terms 
[TransformationFunction](TransformationFunction.md), `AffineTransform`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TransformationMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L464)
