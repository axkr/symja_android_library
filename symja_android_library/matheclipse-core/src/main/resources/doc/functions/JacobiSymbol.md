## JacobiSymbol

```
JacobiSymbol(m, n)
```

> calculates the Jacobi symbol.

See
* [Wikipedia - Jacobi symbol](https://en.wikipedia.org/wiki/Jacobi_symbol)
* [Wikipedia - Legendre symbol](https://en.wikipedia.org/wiki/Legendre_symbol)

### Examples

```
>> JacobiSymbol(1001, 9907)
-1
```

The `JacobiSymbol(a, n)` is a generalization of the Legendre symbol that allows for a composite second (bottom) argument n, although n must still be odd and positive. 

```
>> JacobiSymbol(12345, 331)
-1
```

The symbols with the denominator `5` have the period `5`: [OEIS - A080891](https://oeis.org/A080891)

```
>> Table(JacobiSymbol(n, 5), {n, 0, 14})
{0,1,-1,-1,1,0,1,-1,-1,1,0,1,-1,-1,1}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of JacobiSymbol](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L4954) 
