## TensorExpand

```
TensorExpand(texpr)
```

> expands the tensor products, dot products and wedge products in `texpr` over sums.

Numbers in the arguments of `TensorProduct`, `Dot` and `TensorWedge` are moved in front of the product. `TensorContract` and `TensorTranspose` are distributed over sums in their first argument. Products are also distributed over sums: `TensorExpand((a + b)*c)` is `a*c+b*c`.

### Examples

```
>> TensorExpand(TensorProduct(a + b, c + d))
ac+ad+bc+bd

>> TensorExpand(Dot(2*a, b + 3*c))
2*a.b+6*a.c

>> TensorExpand(TensorWedge(a + b, c))
TensorWedge(a,c)+TensorWedge(b,c)

>> TensorExpand(x*TensorProduct(a, b + c) + y)
y+x*ab+x*ac
```

### Related terms 
[TensorProduct](TensorProduct.md), `TensorWedge`, [Dot](Dot.md), [Expand](Expand.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TensorExpand](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AlgebraLogicFunctions.java#L667)
