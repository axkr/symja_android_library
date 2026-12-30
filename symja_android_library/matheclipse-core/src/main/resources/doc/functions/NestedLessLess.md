## NestedLessLess

```
NestedLessLess(x, y, ...)

x ⪡ y
```

> is the infix operator `⪡`, also written `\[NestedLessLess]`. It has no built-in meaning, so it stays unevaluated.

`x ⪡ y ⪡ z` is the single call `NestedLessLess(x, y, z)`.

### Examples

```
>> FullForm(a ⪡ b ⪡ c)
NestedLessLess(a, b, c)

>> NestedLessLess(a, b)
a⪡b
```
