## LongLeftRightArrow

```
LongLeftRightArrow(x, y, ...)

x ⟷ y
```

> is the infix operator `⟷`, also written `\[LongLeftRightArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⟷ y ⟷ z` is the single call `LongLeftRightArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⟷ b ⟷ c)
LongLeftRightArrow(a, b, c)

>> LongLeftRightArrow(a, b)
a⟷b
```
