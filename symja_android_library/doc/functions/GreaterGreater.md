## GreaterGreater

```
GreaterGreater(x, y, ...)

x ≫ y
```

> is the infix operator `≫`, also written `\[GreaterGreater]`. It has no built-in meaning, so it stays unevaluated.

`x ≫ y ≫ z` is the single call `GreaterGreater(x, y, z)`.

### Examples

```
>> FullForm(a ≫ b ≫ c)
GreaterGreater(a, b, c)

>> GreaterGreater(a, b)
a≫b
```
