## ChineseRemainder

```
ChineseRemainder({a1, a2, a3,...}, {n1, n2, n3,...})
```

> gives the smallest non-negative integer `x` with `Mod(x, ni) == Mod(ai, ni)` for every `i`. The moduli need not be coprime; if the congruences contradict each other the call stays unevaluated.

```
ChineseRemainder({a1, a2, a3,...}, {n1, n2, n3,...}, d)
```

> gives the smallest such integer which is not less than `d`.

See:  
* [Wikipedia - Chinese_remainder_theorem](https://en.wikipedia.org/wiki/Chinese_remainder_theorem)
* [Rosetta Code - Chinese remainder theorem](https://rosettacode.org/wiki/Chinese_remainder_theorem)

## Examples

```
>> ChineseRemainder({0,3,4},{3,4,5})
39  

>> ChineseRemainder({1,-15}, {284407855036305,47})
8532235651089151

>> ChineseRemainder({-2,-17}, {284407855036305,47})
9669867071234368

>> ChineseRemainder({5, 11}, {12, 18})
29

>> ChineseRemainder({2, 4}, {7, 9}, 100)
121
```

The smallest number which has the remainder `i` for the `i`-th prime, for all `i` from `1` to `n`: [OEIS - A053664](https://oeis.org/A053664)

```
>> Table(ChineseRemainder(Range(n), Prime(Range(n))), {n, 1, 8})
{1,5,23,53,1523,29243,299513,4383593}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ChineseRemainder](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L981)
