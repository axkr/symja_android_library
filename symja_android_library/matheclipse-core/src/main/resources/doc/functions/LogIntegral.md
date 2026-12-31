## LogIntegral

```
LogIntegral(expr)
```

> returns the integral logarithm of `expr`.
  
See
* [Wikipedia - Logarithmic integral function](https://en.wikipedia.org/wiki/Logarithmic_integral_function)

### Examples

```
>> LogIntegral(0)
0
```

The decimal digits of the value at `2`: [OEIS - A069284](https://oeis.org/A069284)

```
>> First(RealDigits(LogIntegral(2), 10, 30))
{1,0,4,5,1,6,3,7,8,0,1,1,7,4,9,2,7,8,4,8,4,4,5,8,8,8,8,9,1,9}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LogIntegral](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HypergeometricFunctions.java#L3748) 
