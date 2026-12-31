## Hypergeometric2F1

```
Hypergeometric2F1(a, b, c, z)
```

> return the `Hypergeometric2F1` function

See:
* [Wikipedia - Hypergeometric function](https://en.wikipedia.org/wiki/Hypergeometric_function)
* [Wikipedia - Generalized hypergeometric function](https://en.wikipedia.org/wiki/Generalized_hypergeometric_function)
* [Fungrim - Gauss hypergeometric function](http://fungrim.org/topic/Gauss_hypergeometric_function/)
* [K. Iwasaki - On Some Hypergeometric Summations, arXiv:1408.5658](https://arxiv.org/abs/1408.5658)

### Examples

```
>> Hypergeometric2F1(2, 3, 4, 0.5)
2.72894

>> Hypergeometric2F1(1, 1, 2, x)
-Log(1-x)/x

>> Hypergeometric2F1(1/2, 1/2, 3/2, x^2)
ArcSin(x)/x
```

`FunctionExpand` rewrites Bailey's case `Hypergeometric2F1(a, 1-a, c, 1/2)` and some families `Hypergeometric2F1(p*w+a, q*w+b, r*w, x)` with one free parameter `w` as products of `Gamma` functions:

```
>> FunctionExpand(Hypergeometric2F1(a, 1-a, c, 1/2))
(2^(1-c)*Sqrt(Pi)*Gamma(c))/(Gamma(1/2*(1-a+c))*Gamma(1/2*(a+c)))

>> FunctionExpand(Hypergeometric2F1(4*w-3, -4*w+7, 2*w, 1/2))
(2*3^(7/2-3*w)*Cos(Pi*w)*Gamma(-3/2+w)*Gamma(1/2+w))/(Gamma(-2/3+w)*Gamma(-1/3+w))
```

The central Delannoy numbers: the number of paths from a corner of a square grid to the opposite corner with steps to the right, up and along the diagonal: [OEIS - A001850](https://oeis.org/A001850)

```
>> Table(Hypergeometric2F1(-n, n + 1, 1, -1), {n, 0, 10})
{1,3,13,63,321,1683,8989,48639,265729,1462563,8097453}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Hypergeometric2F1](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HypergeometricFunctions.java#L1951)

* [Rule definitions of Hypergeometric2F1](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/rules/Hypergeometric2F1Rules.m)
