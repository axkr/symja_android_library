## LeftUpVector

```
LeftUpVector(x, y, ...)

x ↿ y
```

> is the infix operator `↿`, also written `\[LeftUpVector]`. It has no built-in meaning, so it stays unevaluated.

`x ↿ y ↿ z` is the single call `LeftUpVector(x, y, z)`.

### Examples

```
>> FullForm(a ↿ b ↿ c)
LeftUpVector(a, b, c)

>> LeftUpVector(a, b)
a↿b
```
