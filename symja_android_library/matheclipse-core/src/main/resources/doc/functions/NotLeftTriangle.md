## NotLeftTriangle

```
NotLeftTriangle(x, y, ...)

x ⋪ y
```

> is the infix operator `⋪`, also written `\[NotLeftTriangle]`. It has no built-in meaning, so it stays unevaluated.

`x ⋪ y ⋪ z` is the single call `NotLeftTriangle(x, y, z)`.

### Examples

```
>> FullForm(a ⋪ b ⋪ c)
NotLeftTriangle(a, b, c)

>> NotLeftTriangle(a, b)
a⋪b
```
