## NotLessGreater

```
NotLessGreater(x, y, ...)

x ≸ y
```

> is the infix operator `≸`, also written `\[NotLessGreater]`. It has no built-in meaning, so it stays unevaluated.

`x ≸ y ≸ z` is the single call `NotLessGreater(x, y, z)`.

### Examples

```
>> FullForm(a ≸ b ≸ c)
NotLessGreater(a, b, c)

>> NotLessGreater(a, b)
a≸b
```
