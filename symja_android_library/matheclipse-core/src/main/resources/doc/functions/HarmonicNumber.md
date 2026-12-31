## HarmonicNumber

```
HarmonicNumber(n)
```

> returns the `n`th harmonic number.  
 
See
* [Wikipedia - Harmonic number](https://en.wikipedia.org/wiki/Harmonic_number)
 
### Examples

```
>> Table(HarmonicNumber(n), {n, 8})
{1,3/2,11/6,25/12,137/60,49/20,363/140,761/280} 
```

The numerators of the harmonic numbers: [OEIS - A001008](https://oeis.org/A001008)

```
>> Table(Numerator(HarmonicNumber(n)), {n, 1, 16})
{1,3,11,25,137,49,363,761,7129,7381,83711,86021,1145993,1171733,1195757,2436559}
```

The denominators of the harmonic numbers: [OEIS - A002805](https://oeis.org/A002805)

```
>> Table(Denominator(HarmonicNumber(n)), {n, 1, 16})
{1,2,6,12,60,20,140,280,2520,2520,27720,27720,360360,360360,360360,720720}
```

The numerators of the sums of the first `n` reciprocal squares: [OEIS - A007406](https://oeis.org/A007406)

```
>> Table(Numerator(HarmonicNumber(n, 2)), {n, 1, 12})
{1,5,49,205,5269,5369,266681,1077749,9778141,1968329,239437889,240505109}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of HarmonicNumber](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Arithmetic.java#L2488) 
