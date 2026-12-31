## RealSign

```
RealSign(x)
```

> returns the sign assuming real input: `1` for a positive number, `-1` for a negative one and `0` for zero. With a complex number it stays unevaluated.
 
See
* [Wikipedia - Sign function](https://en.wikipedia.org/wiki/Sign_function)

### Examples

```
>> RealSign(-2.5)
-1

>> RealSign(-Infinity)
-1
```






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RealSign](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PiecewiseFunctions.java#L1010) 
