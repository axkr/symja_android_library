## Convergents

```
Convergents({n1, n2, ...})
```

> return the list of convergents which represents the continued fraction list `{n1, n2, ...}`.
  
See:  
* [Wikipedia - Continued fraction](https://en.wikipedia.org/wiki/Continued_fraction)

### Examples

```
>> Convergents({2,3,4,5})
{2,7/3,30/13,157/68}

>> Convergents(Sqrt(7))
{2,3,5/2,8/3,Sqrt(7)}

>> Convergents({a,b,c})
{a,(1+a*b)/b,(a+(1+a*b)*c)/(1+b*c)}

>> Convergents({2,0,5,1})
{2,ComplexInfinity,7,8}

```

The denominators of the convergents of `Sqrt(2)` are the Pell numbers, which start here with `1`: [OEIS - A000129](https://oeis.org/A000129)

```
>> Denominator(Convergents(Sqrt(2), 11))
{1,2,5,12,29,70,169,408,985,2378,5741}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Convergents](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L1116)
