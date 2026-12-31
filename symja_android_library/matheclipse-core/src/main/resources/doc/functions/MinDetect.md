## MinDetect

```
MinDetect(array)
```

> gives an array of the same shape with `1` on the regional minima of the real numbers in `array` and `0` elsewhere.

A regional minimum is a connected set of equal elements - diagonal neighbors count - without a smaller neighbor.

### Examples

```
>> MinDetect({4, 1, 1, 6, 2, 7})
{0,1,1,0,1,0}

>> MinDetect({{5, 5, 5}, {5, 2, 5}, {5, 5, 1}})
{{0,0,0},{0,0,0},{0,0,1}}
```

### Related terms 
[MaxDetect](MaxDetect.md), `PeakDetect`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MinDetect](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ArrayFilterFunctions.java#L572)
