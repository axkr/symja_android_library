## RightVectorBar

```
RightVectorBar(x, y, ...)

x ⥓ y
```

> is the infix operator `⥓`, also written `\[RightVectorBar]`. It has no built-in meaning, so it stays unevaluated.

`x ⥓ y ⥓ z` is the single call `RightVectorBar(x, y, z)`.

### Examples

```
>> FullForm(a ⥓ b ⥓ c)
RightVectorBar(a, b, c)

>> RightVectorBar(a, b)
a⥓b
```
