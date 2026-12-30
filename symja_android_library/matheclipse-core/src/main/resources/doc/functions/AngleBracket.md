## AngleBracket

```
AngleBracket(a, b, ...)
```

> shows `〈a,b,...〉`.

It has no evaluation of its own; a definition like `AngleBracket(x) = 1` is stored as an up-value of `x`.

### Examples

```
>> AngleBracket(a, b, c)
〈a,b,c〉

>> AngleBracket(1 + 1, b) // TeXForm
\langle 2,b\rangle
```

### Related terms 
[Bra](Bra.md), [Ket](Ket.md)
