## DoubleLongLeftRightArrow

```
DoubleLongLeftRightArrow(x, y, ...)

x ⟺ y
```

> is the infix operator `⟺`, also written `\[DoubleLongLeftRightArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⟺ y ⟺ z` is the single call `DoubleLongLeftRightArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⟺ b ⟺ c)
DoubleLongLeftRightArrow(a, b, c)

>> DoubleLongLeftRightArrow(a, b)
a⟺b
```
