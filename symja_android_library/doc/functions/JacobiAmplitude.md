## JacobiAmplitude

```
JacobiAmplitude(x, m)
```

> returns the amplitude `am(x, m)` for Jacobian elliptic function. 

For a real parameter `m > 1` the amplitude of a real `x` is the angle `ArcSin(JacobiSN(Abs(x), m))` taken in `[0, 2*Pi)`, plus `2*Pi` for every full real period `4*EllipticK(1/m)/Sqrt(m)` of `JacobiSN`, odd in `x`.

A non-real parameter keeps the branch of the nearby real parameter. For a non-real parameter or argument `Sin` and `Cos` of the amplitude are `JacobiSN` and `JacobiCN`. For `m <= 1` the real part of the amplitude is the one nearest to `Pi*a`, where `u = a*2*K + b*2*I*K'` with real `a`, `b` in the period lattice of `JacobiSN`, `K = EllipticK(m)` and `I*K' = I*EllipticK(1-m)`; for a real `m < 0` it is `I*K' = K + I*EllipticK(1/(1-m))/Sqrt(1-m)`, so the amplitude moves by `-2*Pi` with every imaginary period.

### Examples

```
>> JacobiAmplitude(4.0, 2/3)
3.0837

>> JacobiAmplitude(5.0, 1.7)
5.53311
```

See
* [Wikipedia - Jacobi elliptic functions](https://en.wikipedia.org/wiki/Jacobi_elliptic_functions)
* [NIST - Jacobi’s Amplitude (am) Function](https://dlmf.nist.gov/22.16)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of JacobiAmplitude](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EllipticIntegrals.java#L2213)
