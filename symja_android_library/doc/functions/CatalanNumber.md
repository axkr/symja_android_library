## CatalanNumber

```
CatalanNumber(n)
```

> returns the catalan number for the argument `n`.
 
See:  
* [Wikipedia - Catalan number](http://en.wikipedia.org/wiki/Catalan_number)

### Examples

```
>> CatalanNumber(4)
14
```

The Catalan numbers for `n = 0, 1, 2, ...`: [OEIS - A000108](https://oeis.org/A000108)

```
>> Table(CatalanNumber(n), {n, 0, 16})
{1,1,2,5,14,42,132,429,1430,4862,16796,58786,208012,742900,2674440,9694845,
35357670}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CatalanNumber](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L892) 
