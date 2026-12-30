## NotGreaterFullEqual

```
NotGreaterFullEqual(x, y, ...)

x ≩ y
```

> is the infix operator `≩`, also written `\[NotGreaterFullEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≩ y ≩ z` is the single call `NotGreaterFullEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≩ b ≩ c)
NotGreaterFullEqual(a, b, c)

>> NotGreaterFullEqual(a, b)
a≩b
```
