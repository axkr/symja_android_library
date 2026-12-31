## VerticalTilde

```
VerticalTilde(x, y, ...)

x ≀ y
```

> is the infix operator `≀`, also written `\[VerticalTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ≀ y ≀ z` is the single call `VerticalTilde(x, y, z)`.

### Examples

```
>> FullForm(a ≀ b ≀ c)
VerticalTilde(a, b, c)

>> VerticalTilde(a, b)
a≀b
```
