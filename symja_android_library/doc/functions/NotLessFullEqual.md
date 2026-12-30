## NotLessFullEqual

```
NotLessFullEqual(x, y, ...)

x ≨ y
```

> is the infix operator `≨`, also written `\[NotLessFullEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≨ y ≨ z` is the single call `NotLessFullEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≨ b ≨ c)
NotLessFullEqual(a, b, c)

>> NotLessFullEqual(a, b)
a≨b
```
