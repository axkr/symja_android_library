## GreaterFullEqual

```
GreaterFullEqual(x, y, ...)

x ≧ y
```

> is the infix operator `≧`, also written `\[GreaterFullEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≧ y ≧ z` is the single call `GreaterFullEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≧ b ≧ c)
GreaterFullEqual(a, b, c)

>> GreaterFullEqual(a, b)
a≧b
```
