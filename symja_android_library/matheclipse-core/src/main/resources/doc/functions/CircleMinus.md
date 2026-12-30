## CircleMinus

```
CircleMinus(x, y, ...)

x ⊖ y
```

> is the infix operator `⊖`, also written `\[CircleMinus]`. It has no built-in meaning, so it stays unevaluated.

`x ⊖ y ⊖ z` groups to the left: `CircleMinus(CircleMinus(x, y), z)`.

### Examples

```
>> FullForm(a ⊖ b ⊖ c)
CircleMinus(CircleMinus(a, b), c)

>> CircleMinus(a, b)
a⊖b
```
