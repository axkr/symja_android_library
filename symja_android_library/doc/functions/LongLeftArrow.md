## LongLeftArrow

```
LongLeftArrow(x, y, ...)

x ⟵ y
```

> is the infix operator `⟵`, also written `\[LongLeftArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⟵ y ⟵ z` is the single call `LongLeftArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⟵ b ⟵ c)
LongLeftArrow(a, b, c)

>> LongLeftArrow(a, b)
a⟵b
```
