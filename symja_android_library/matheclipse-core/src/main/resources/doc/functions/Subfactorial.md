## Subfactorial

```
Subfactorial(n)
```

> returns the subfactorial number of the integer `n`

See
* [Wikipedia - Derangement](http://en.wikipedia.org/wiki/Derangement)

### Examples

```  
>> Subfactorial(12)
176214841
```

The number of permutations of `n` elements which leave no element in its place: [OEIS - A000166](https://oeis.org/A000166)

```
>> Table(Subfactorial(n), {n, 0, 14})
{1,0,1,2,9,44,265,1854,14833,133496,1334961,14684570,176214841,2290792932,
32071101049}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Subfactorial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L8920) 
