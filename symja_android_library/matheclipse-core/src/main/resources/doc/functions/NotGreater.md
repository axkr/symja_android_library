## NotGreater

```
NotGreater(x, y, ...)

x ≯ y
```

> is the infix operator `≯`, also written `\[NotGreater]`. It has no built-in meaning, so it stays unevaluated.

`x ≯ y ≯ z` is the single call `NotGreater(x, y, z)`.

### Examples

```
>> FullForm(a ≯ b ≯ c)
NotGreater(a, b, c)

>> NotGreater(a, b)
a≯b
```
