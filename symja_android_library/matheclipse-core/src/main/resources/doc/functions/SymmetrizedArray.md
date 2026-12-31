## SymmetrizedArray

```
SymmetrizedArray({pos1 -> v1, ...}, dims, sym)
```

> gives the array of dimensions `dims` whose entries follow from the given ones by the symmetry `sym`.

`sym` is `Symmetric({slots})` or `Antisymmetric({slots})`, with `All` for all slots: every permutation of the indices in the slots gives the same entry, times the sign of the permutation for `Antisymmetric`. Symja has no structured arrays; the result is the dense matrix.

### Examples

```
>> SymmetrizedArray({{1, 1} -> 5, {1, 2} -> 7, {2, 2} -> 9}, {2, 2}, Symmetric({1, 2}))
{{5,7},{7,9}}

>> SymmetrizedArray({{1, 2} -> a, {2, 3} -> b}, {3, 3}, Antisymmetric({1, 2}))
{{0,a,0},{-a,0,b},{0,-b,0}}

>> SymmetrizedArray({{1, 2, 3} -> 1}, {3, 3, 3}, Antisymmetric(All))
{{{0,0,0},{0,0,1},{0,-1,0}},{{0,0,-1},{0,0,0},{1,0,0}},{{0,1,0},{-1,0,0},{0,0,0}}}
```

### Related terms 
`Symmetrize`, [SparseArray](SparseArray.md), [LeviCivitaTensor](LeviCivitaTensor.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SymmetrizedArray](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L244)
