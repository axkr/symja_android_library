## AlternatingHarmonicNumber

```
AlternatingHarmonicNumber(n)
```

> gives `1 - 1/2 + 1/3 - ... ± 1/n`.

```
AlternatingHarmonicNumber(n, r)
```

> gives `1 - 1/2^r + 1/3^r - ... ± 1/n^r`.

### Examples

```
>> AlternatingHarmonicNumber(5)
47/60

>> AlternatingHarmonicNumber(Infinity)
Log(2)

>> AlternatingHarmonicNumber(Infinity, 3)
3/4*Zeta(3)
```

The numerators of the alternating harmonic numbers: [OEIS - A058313](https://oeis.org/A058313)

```
>> Numerator(Table(AlternatingHarmonicNumber(n), {n, 1, 11}))
{1,1,5,7,47,37,319,533,1879,1627,20417}
```

### Related terms 
[HarmonicNumber](HarmonicNumber.md), [DirichletEta](DirichletEta.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AlternatingHarmonicNumber](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberSequenceFunctions.java#L91)
