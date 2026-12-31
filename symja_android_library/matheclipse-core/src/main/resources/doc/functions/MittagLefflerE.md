## MittagLefflerE

```
MittagLefflerE(a, z)
```

> gives the Mittag-Leffler function `Sum(z^k/Gamma(a k + 1), {k, 0, Infinity})`.

```
MittagLefflerE(a, b, z)
```

> gives the generalized Mittag-Leffler function `Sum(z^k/Gamma(a k + b), {k, 0, Infinity})`.

Numbers with `Re(a) > 0` are summed as a power series, with as many extra digits as the series cancels.

### Examples

```
>> MittagLefflerE(2, z)
Cosh(Sqrt(z))

>> MittagLefflerE(3, z)
1/3*(E^z^(1/3)+(2*Cos(1/2*Sqrt(3)*z^(1/3)))/E^(z^(1/3)/2))

>> MittagLefflerE(1, 2, z)
(-1+E^z)/z

>> MittagLefflerE(2.5, -3.0)
0.170395

>> N(MittagLefflerE(3/2, 1), 30)
1.93948726143374896654090184586
```

### Related terms 
[Exp](Exp.md), [Erfc](Erfc.md), [Gamma](Gamma.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MittagLefflerE](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L75)
