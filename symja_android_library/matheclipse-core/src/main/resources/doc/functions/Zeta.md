## Zeta

```
Zeta(z)
```

> returns the Riemann zeta function of `z`.
 
 
See: 
* [Wikipedia - Riemann zeta function](https://en.wikipedia.org/wiki/Riemann_zeta_function)
* [Wikipedia - Particular values of the Riemann zeta function](https://en.wikipedia.org/wiki/Particular_values_of_the_Riemann_zeta_function)
* [Fungrim - Riemann zeta function](http://fungrim.org/topic/Riemann_zeta_function/) 

### Examples

```
>> Zeta(2)    
Pi^2/6 
```

The denominators of the rational factors in the values at the even numbers: [OEIS - A002432](https://oeis.org/A002432)

```
>> Table(Denominator(Zeta(2*n)/Pi^(2*n)), {n, 1, 8})
{6,90,945,9450,93555,638512875,18243225,325641566250}
```

The decimal digits of the value at `3`: [OEIS - A002117](https://oeis.org/A002117)

```
>> First(RealDigits(Zeta(3), 10, 30))
{1,2,0,2,0,5,6,9,0,3,1,5,9,5,9,4,2,8,5,3,9,9,7,3,8,1,6,1,5,1}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Zeta](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Zeta.java#L50) 
