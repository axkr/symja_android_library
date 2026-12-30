## CaputoD

```
CaputoD(f, {x, a})
```

> gives the Caputo fractional derivative of order `a > 0` of `f`.

Powers `x^p` give `Gamma(p+1)/Gamma(p+1-a) x^(p-a)`, except that a power with a nonnegative integer exponent below `Ceiling(a)` gives `0`. An integer order is the ordinary derivative.

### Examples

```
>> CaputoD(x^2, {x, 1/2})
8/3*x^(3/2)/Sqrt(Pi)

>> CaputoD(5, {x, 1/2})
0

>> CaputoD(Exp(2*x), {x, 1/2})
Sqrt(2)*E^(2*x)*(1-Erfc(Sqrt(2)*Sqrt(x)))
```

### Related terms 
[FractionalD](FractionalD.md), [D](D.md), [MittagLefflerE](MittagLefflerE.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CaputoD](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegralTransformFunctions.java#L1288)
