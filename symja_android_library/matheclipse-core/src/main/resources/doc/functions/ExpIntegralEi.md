## ExpIntegralEi

```
ExpIntegralEi(expr)
```

> returns the exponential integral `Ei(expr)` of `expr`.
  
See
* [Wikipedia - Exponential integral](https://en.wikipedia.org/wiki/Exponential_integral)

### Examples

```
>> ExpIntegralEi(0)
-Infinity
```

The decimal digits of the value at `1`: [OEIS - A091725](https://oeis.org/A091725)

```
>> First(RealDigits(ExpIntegralEi(1), 10, 30))
{1,8,9,5,1,1,7,8,1,6,3,5,5,9,3,6,7,5,5,4,6,6,5,2,0,9,3,4,3,3}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ExpIntegralEi](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HypergeometricFunctions.java#L629) 
