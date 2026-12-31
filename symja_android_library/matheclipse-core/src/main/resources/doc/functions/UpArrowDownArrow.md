## UpArrowDownArrow

```
UpArrowDownArrow(x, y, ...)

x ⇅ y
```

> is the infix operator `⇅`, also written `\[UpArrowDownArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⇅ y ⇅ z` is the single call `UpArrowDownArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⇅ b ⇅ c)
UpArrowDownArrow(a, b, c)

>> UpArrowDownArrow(a, b)
a⇅b
```
