## DoubleLongLeftArrow

```
DoubleLongLeftArrow(x, y, ...)

x ⟸ y
```

> is the infix operator `⟸`, also written `\[DoubleLongLeftArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⟸ y ⟸ z` is the single call `DoubleLongLeftArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⟸ b ⟸ c)
DoubleLongLeftArrow(a, b, c)

>> DoubleLongLeftArrow(a, b)
a⟸b
```
