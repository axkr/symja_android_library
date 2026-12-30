## LinearFractionalTransform

```
LinearFractionalTransform({m, v, w, b})
```

> gives the `TransformationFunction` of the projective map `x -> (m.x + v)/(w.x + b)`.

```
LinearFractionalTransform(h)
```

> gives the `TransformationFunction` with the homogeneous matrix `h`.

### Examples

```
>> LinearFractionalTransform({{{2, 1}, {0, 1}}, {1, 0}, {1, 0}, 1})[{1, 2}]
{5/2,1}

>> LinearFractionalTransform({{1, 0, 0}, {0, 1, 0}, {1, 1, 1}})[{2, 3}]
{1/3,1/2}
```

### Related terms 
`AffineTransform`, [TransformationFunction](TransformationFunction.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LinearFractionalTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L545)
