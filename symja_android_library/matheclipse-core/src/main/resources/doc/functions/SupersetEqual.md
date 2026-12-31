## SupersetEqual

```
SupersetEqual(x, y, ...)

x ⊇ y
```

> is the infix operator `⊇`, also written `\[SupersetEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⊇ y ⊇ z` is the single call `SupersetEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⊇ b ⊇ c)
SupersetEqual(a, b, c)

>> SupersetEqual(a, b)
a⊇b
```
