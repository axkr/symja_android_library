## Cross

```
Cross(a, b)
```

> multiplies two vectors with three elements each. The result is a vector which is perpendicular to both.

See:
* [Wikipedia: Cross product](https://en.wikipedia.org/wiki/Cross_product)

### Examples

```
>> Cross({x1, y1, z1}, {x2, y2, z2})
{-y2*z1+y1*z2,x2*z1-x1*z2,-x2*y1+x1*y2}
 
>> Cross({x, y})
{-y,x}
```

`n-1` vectors of length `n` give a vector which is orthogonal to each of them.

```
>> Cross({1,2,0,1}, {0,1,3,-1}, {2,0,1,1})
{-9,-2,5,13}
```

The arguments are expected to be vectors of equal length, and the number of arguments are expected to be 1 less than their length.

```
>> Cross({1, 2}, {3, 4, 5})
Cross: The arguments are expected to be vectors of equal length, and the number of arguments is expected to be 1 less than their length.
{1,2}⨯{3,4,5}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Cross](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LinearAlgebra.java#L1264)
