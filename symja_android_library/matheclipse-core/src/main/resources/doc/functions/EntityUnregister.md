## EntityUnregister

```
EntityUnregister("type")
EntityUnregister({"type1", "type2", ...})
EntityUnregister(store)
```

> removes types from the registered entity stores. A type which is not registered is ignored.

### Examples

```
>> EntityRegister(EntityStore("fruit"))
{fruit}

>> EntityUnregister("fruit")

>> EntityStores()
{}
```

### Related terms 
[EntityStore](EntityStore.md), [EntityRegister](EntityRegister.md), [EntityStores](EntityStores.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EntityUnregister](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EntityFunctions.java#L229)
