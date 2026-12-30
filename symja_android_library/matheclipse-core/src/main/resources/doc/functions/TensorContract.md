## TensorContract

```
TensorContract(t, {{s1, s2}, {s3, s4}, ...})
```

> sums the array `t` over equal indices in the slots `s1` and `s2`, in the slots `s3` and `s4` and so on.

The slots of all pairs must be different, and the two slots of a pair must have the same dimension.
For a `SparseArray` the result is a `SparseArray` too, or a number if no slot is left.

See
* [Wikipedia - Tensor contraction](https://en.wikipedia.org/wiki/Tensor_contraction)

### Examples

The contraction of a matrix is its trace:

```
>> TensorContract({{1, 2}, {3, 4}}, {{1, 2}})
5
```

The contraction of the inner slots of a product is the matrix product:

```
>> TensorContract(TensorProduct({{1, 2}, {3, 4}}, {{5, 6}, {7, 8}}), {{2, 3}})
{{19,22},{43,50}}
```

### Related terms
[Dot](Dot.md), [TensorProduct](TensorProduct.md), [Tr](Tr.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TensorContract](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TensorContract.java#L25)
