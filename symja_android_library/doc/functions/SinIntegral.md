## SinIntegral

```
SinIntegral(expr)
```

> returns the sine integral of `expr`.
  
See
* [Wikipedia - Trigonometric integral](https://en.wikipedia.org/wiki/Trigonometric_integral)

### Examples

```
>> SinIntegral(0)
0 
```

The decimal digits of the value at `Pi`, the first maximum of the function: [OEIS - A036792](https://oeis.org/A036792)

```
>> First(RealDigits(SinIntegral(Pi), 10, 30))
{1,8,5,1,9,3,7,0,5,1,9,8,2,4,6,6,1,7,0,3,6,1,0,5,3,3,7,0,1,5}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SinIntegral](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HypergeometricFunctions.java#L3804) 
