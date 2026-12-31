## BellB

```
BellB(n)
```

>  the Bell number function counts the number of different ways to partition a set that has exactly `n` elements
 
See:  
* [Wikipedia - Bell number](https://en.wikipedia.org/wiki/Bell_number)
* [Fungrim - Bell numbers](http://fungrim.org/topic/Bell_numbers/)


## Examples

```
>> BellB(15)
1382958545

>> BellB(5, x)
x+15*x^2+25*x^3+10*x^4+x^5
```

The number of ways to divide a set of `n` elements into nonempty subsets: [OEIS - A000110](https://oeis.org/A000110)

```
>> Table(BellB(n), {n, 0, 14})
{1,1,2,5,15,52,203,877,4140,21147,115975,678570,4213597,27644437,190899322}
```

The values of the Bell polynomials at `2`: [OEIS - A001861](https://oeis.org/A001861)

```
>> Table(BellB(n, 2), {n, 0, 12})
{1,2,6,22,94,454,2430,14214,89918,610182,4412798,33827974,273646526}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of BellB](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L173) 
