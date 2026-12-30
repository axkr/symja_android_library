## FindGeneratingFunction

```
FindGeneratingFunction({i1, i2, i3, ...}, var)
```

> searches for a unary generating function applied to the variable `var`, where the series coefficients equals `{i1, i2, i3, ...}`. 

The function finds rational generating functions and solutions of a quadratic equation with polynomial coefficients.
  

See
* [Wikipedia - Generating function](https://en.wikipedia.org/wiki/Generating_function)
* [Wikipedia - Pade approximant](https://en.wikipedia.org/wiki/Pad%C3%A9_approximant)

### Examples

```
>> FindGeneratingFunction({1, 2, 3, 4}, x)
1/(1-x)^2

>> FindGeneratingFunction({1, 1, 2, 5, 14, 42, 132, 429}, x)
2/(1+Sqrt(1-4*x))
```

The generating function of the Jacobsthal numbers, and the series which gives them back: [OEIS - A001045](https://oeis.org/A001045)

```
>> FindGeneratingFunction({0, 1, 1, 3, 5, 11, 21, 43, 85, 171}, x)
x/(1-x-2*x^2)

>> CoefficientList(Series(x/(1 - x - 2*x^2), {x, 0, 12}), x)
{0,1,1,3,5,11,21,43,85,171,341,683,1365}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FindGeneratingFunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/FindGeneratingFunction.java#L18)
