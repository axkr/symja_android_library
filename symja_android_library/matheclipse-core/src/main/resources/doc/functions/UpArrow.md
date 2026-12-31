## UpArrow

```
UpArrow(x, y, ...)

x ↑ y
```

> is the infix operator `↑`, also written `\[UpArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ↑ y ↑ z` is the single call `UpArrow(x, y, z)`.

### Examples

```
>> FullForm(a ↑ b ↑ c)
UpArrow(a, b, c)

>> UpArrow(a, b)
a↑b
```
