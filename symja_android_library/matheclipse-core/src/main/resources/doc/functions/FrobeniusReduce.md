## FrobeniusReduce

```
FrobeniusReduce(m)
```

> gives the rational canonical form of the exact square matrix `m`.

For symbolic entries the result is the generic form, which assumes that no leading coefficient of the elimination vanishes; matrices with symbolic entries up to dimension 4 are reduced.

The diagonal blocks are the companion matrices of the non-constant invariant factors `d1 | d2 | ...` of `x*IdentityMatrix(n) - m`. The companion matrix of `x^k + c(k-1)*x^(k-1) + ... + c0` has ones below the diagonal and `-c0, ..., -c(k-1)` in the last column.

### Examples

```
>> FrobeniusReduce({{a,1,0},{0,a,0},{0,0,b}})
{{0,0,a^2*b},{1,0,-a^2-2*a*b},{0,1,2*a+b}}

>> FrobeniusReduce({{4, 0}, {0, 7}})
{{0,-28},{1,11}}

>> FrobeniusReduce({{2, 0, 0}, {0, 2, 0}, {0, 0, 5}})
{{2,0,0},{0,0,-10},{0,1,7}}

>> FrobeniusReduce({{1, 2, 0}, {0, 1, 0}, {1, 0, 3}})
{{0,0,3},{1,0,-7},{0,1,5}}
```

### Related terms 
[JordanReduce](JordanReduce.md), [CharacteristicPolynomial](CharacteristicPolynomial.md), `SmithDecomposition`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FrobeniusReduce](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixDecompositionFunctions.java#L455)
