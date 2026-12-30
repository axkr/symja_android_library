## SquareIntersection

```
SquareIntersection(x, y, ...)

x ⊓ y
```

> is the infix operator `⊓`, also written `\[SquareIntersection]`. It has no built-in meaning, so it stays unevaluated.

`x ⊓ y ⊓ z` is the single call `SquareIntersection(x, y, z)`.

### Examples

```
>> FullForm(a ⊓ b ⊓ c)
SquareIntersection(a, b, c)

>> SquareIntersection(a, b)
a⊓b
```
