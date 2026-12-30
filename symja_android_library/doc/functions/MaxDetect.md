## MaxDetect

```
MaxDetect(array)
```

> gives an array of the same shape with `1` on the regional maxima of the real numbers in `array` and `0` elsewhere.

A regional maximum is a connected set of equal elements - diagonal neighbors count - without a larger neighbor.

### Examples

```
>> MaxDetect({1, 3, 2, 2, 5, 5, 4})
{0,1,0,0,1,1,0}

>> MaxDetect({{1, 2, 1}, {2, 9, 2}, {1, 2, 8}})
{{0,0,0},{0,1,0},{0,0,0}}
```

### Related terms 
[MinDetect](MinDetect.md), `PeakDetect`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MaxDetect](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ArrayFilterFunctions.java#L572)
