## FractionalD

```
FractionalD(f, {x, a})
```

> gives the Riemann-Liouville fractional derivative of order `a` of `f`; a negative order is a fractional integral.

Powers `x^p` give `Gamma(p+1)/Gamma(p+1-a) x^(p-a)`. An integer order is the ordinary derivative.

### Examples

```
>> FractionalD(x^2, {x, 1/2})
8/3*x^(3/2)/Sqrt(Pi)

>> FractionalD(1, {x, 1/2})
1/(Sqrt(Pi)*Sqrt(x))

>> FractionalD(x, {x, -1})
x^2/2
```

### Related terms 
[CaputoD](CaputoD.md), [D](D.md), [Integrate](Integrate.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FractionalD](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegralTransformFunctions.java#L1288)
