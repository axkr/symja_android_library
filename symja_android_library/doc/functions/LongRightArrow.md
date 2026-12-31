## LongRightArrow

```
LongRightArrow(x, y, ...)

x ⟶ y
```

> is the infix operator `⟶`, also written `\[LongRightArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⟶ y ⟶ z` is the single call `LongRightArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⟶ b ⟶ c)
LongRightArrow(a, b, c)

>> LongRightArrow(a, b)
a⟶b
```
