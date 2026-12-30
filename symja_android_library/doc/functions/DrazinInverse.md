## DrazinInverse

```
DrazinInverse(m)
```

> gives the Drazin inverse of the square matrix `m`.

With the index `k` of `m`, the least `k` with `MatrixRank(m^k) == MatrixRank(m^(k+1))`, the Drazin inverse is `m^k . PseudoInverse(m^(2k+1)) . m^k`. For an invertible matrix it is the inverse, for a nilpotent matrix the zero matrix.

### Examples

```
>> DrazinInverse({{3, 1}, {2, 4}})
{{2/5,-1/10},
 {-1/5,3/10}}

>> DrazinInverse({{0, 2}, {0, 0}})
{{0,0},{0,0}}

>> DrazinInverse({{1, 1, 0}, {0, 0, 1}, {0, 0, 0}})
{{1,1,1},{0,0,0},{0,0,0}}

>> Module({m = {{1, 1, 0}, {0, 0, 1}, {0, 0, 0}}, d}, d = DrazinInverse(m); {d . m . d == d, m . d == d . m, MatrixPower(m, 3) . d == MatrixPower(m, 2)})
{True,True,True}
```

### Related terms 
[Inverse](Inverse.md), [PseudoInverse](PseudoInverse.md), [MatrixRank](MatrixRank.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DrazinInverse](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixDecompositionFunctions.java#L503)
