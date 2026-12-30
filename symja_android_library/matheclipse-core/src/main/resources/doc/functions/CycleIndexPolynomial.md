## CycleIndexPolynomial

```
CycleIndexPolynomial(group, {x1, x2, ..., xn})
```

> gives the cycle index polynomial of the permutation group `group`, the average over its elements of the products `x1^c1*x2^c2*...` where `ck` is the number of cycles of length `k`. A cycle length without a variable in the list counts as `1`.

See:
* [Wikipedia - Cycle index](https://en.wikipedia.org/wiki/Cycle_index)

### Examples

```
>> CycleIndexPolynomial(SymmetricGroup(4), {x1, x2, x3, x4})
x1^4/24+1/4*x1^2*x2+x2^2/8+1/3*x1*x3+x4/4

>> CycleIndexPolynomial(CyclicGroup(6), {a, b, c, d, e, f})
a^6/6+b^3/6+c^2/3+f/3

>> CycleIndexPolynomial(SymmetricGroup(3), {u, v})
1/3+u^3/6+1/2*u*v
```

The number of necklaces with `n` beads in two colors: every variable of the cycle index of the cyclic group is replaced by `2`: [OEIS - A000031](https://oeis.org/A000031)

```
>> Table(CycleIndexPolynomial(CyclicGroup(n), ConstantArray(2, n)), {n, 1, 11})
{2,3,4,6,8,14,20,36,60,108,188}
```

### Related terms
`GroupElements`, `SymmetricGroup`, `PermutationGroup`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of CycleIndexPolynomial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PermutationGroupFunctions.java#L75)
