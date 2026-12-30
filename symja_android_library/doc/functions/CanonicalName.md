## CanonicalName

```
CanonicalName(expr)
```

> gives the name of an `Entity`, an `EntityProperty` or an `EntityClass`; a list gives the list of names. Any other expression gives the message `CanonicalName::noent` and stays unevaluated.

### Examples

```
>> CanonicalName({Entity("tool", "saw"), EntityProperty("tool", "teeth"), EntityClass("tool", "smooth")})
{saw,teeth,smooth}
```

### Related terms 
`Entity`, `EntityProperty`, `EntityClass`, [EntityStore](EntityStore.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CanonicalName](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EntityFunctions.java#L40)
