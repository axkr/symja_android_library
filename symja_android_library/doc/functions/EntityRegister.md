## EntityRegister

```
EntityRegister(store)
```

> makes the types of the `EntityStore` `store` known to `EntityValue`, `EntityList`, `EntityProperties` and `EntityClassList` for this session and returns the names of the types. A type registered again replaces its earlier registration, and a registered type hides a built-in type of the same name.

### Examples

```
>> EntityRegister(EntityStore("fruit" -> <|"Entities" -> <|"lime" -> <|"color" -> "green"|>|>|>))
{fruit}

>> EntityList("fruit")
{Entity(fruit,lime)}
```

### Related terms 
[EntityStore](EntityStore.md), [EntityUnregister](EntityUnregister.md), [EntityStores](EntityStores.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EntityRegister](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EntityFunctions.java#L172)
