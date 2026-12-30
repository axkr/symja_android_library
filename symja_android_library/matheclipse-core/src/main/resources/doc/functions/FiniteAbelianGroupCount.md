## FiniteAbelianGroupCount

```
FiniteAbelianGroupCount(order)
```
 

> is the number of abelian groups of order `order`. Isomorphic groups are counted once.

See
* [Wikipedia - Finitely generated abelian group](https://en.wikipedia.org/wiki/Finitely_generated_abelian_group) 
* [OEIS - A000688](https://oeis.org/A000688)

### Examples

```
>> Table(FiniteAbelianGroupCount(n), {n, 1, 20})
{1,1,1,2,1,1,1,3,2,1,1,2,1,1,1,5,1,2,1,2}

>> FiniteAbelianGroupCount(2^10*3^4*7)
210
```

### Related terms 
[PartitionsP](PartitionsP.md), [FactorInteger](FactorInteger.md) 

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FiniteAbelianGroupCount](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerSequenceFunctions.java#L318)
