## SquareUnion

```
SquareUnion(x, y, ...)

x ⊔ y
```

> is the infix operator `⊔`, also written `\[SquareUnion]`. It has no built-in meaning, so it stays unevaluated.

`x ⊔ y ⊔ z` is the single call `SquareUnion(x, y, z)`.

### Examples

```
>> FullForm(a ⊔ b ⊔ c)
SquareUnion(a, b, c)

>> SquareUnion(a, b)
a⊔b
```
