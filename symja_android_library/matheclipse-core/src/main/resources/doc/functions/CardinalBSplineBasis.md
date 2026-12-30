## CardinalBSplineBasis

```
CardinalBSplineBasis(d, x)
```

> gives the centered cardinal B-spline of degree `d`, which is `0` outside of `-(d+1)/2 < x < (d+1)/2`.

### Examples

```
>> CardinalBSplineBasis(3, 1/2)
23/48

>> CardinalBSplineBasis(2, 7)
0
```

### Related terms 
`BSplineBasis`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CardinalBSplineBasis](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L527)
