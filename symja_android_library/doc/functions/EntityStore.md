## EntityStore

```
EntityStore("type")
EntityStore("type" -> data)
EntityStore(<|"Types" -> <|"type" -> data, ...|>|>)
```

> is a store of user defined entity types. `data` is an association with the optional keys `"Entities"` (`<|name -> <|property -> value, ...|>, ...|>`), `"Properties"` (`<|property -> <|"DefaultFunction" -> f|>, ...|>`) and `"EntityClasses"` (`<|class -> <|"Entities" -> {name, ...}|>, ...|>`). The short forms are written in the normal form with the key `"Types"`; a property some entity has a value for is added to `"Properties"` if it is not declared there.

A property without a value is computed by its `"DefaultFunction"` from the entity; otherwise it is `Missing("NotAvailable")`. The property `"EntityClasses"` of an entity lists the classes it is a member of. `EntityValue("type", "Properties")` and `EntityValue("type", "Entities")` describe the type; any other property of the type is asked of each of its entities.

### Examples

```
>> EntityStore("widget")
EntityStore(<|Types-><|widget-><||>|>|>)

>> EntityStore("widget" -> <|"Entities" -> <|"w1" -> <|"size" -> 3|>|>|>)
EntityStore(<|Types-><|widget-><|Entities-><|w1-><|size->3|>|>,Properties-><|size-><||>|>|>|>|>)

>> tools = EntityStore("tool" -> <|"Entities" -> <|"saw" -> <|"teeth" -> 24, "length" -> 50|>, "file" -> <|"teeth" -> 0|>|>, "Properties" -> <|"teeth" -> <||>, "length" -> <||>, "halfLength" -> <|"DefaultFunction" -> (EntityValue(#, "length")/2 &)|>|>, "EntityClasses" -> <|"smooth" -> <|"Entities" -> {"file"}|>|>|>);

>> EntityRegister(tools)
{tool}

>> EntityValue(Entity("tool", "file"), {"teeth", "length", "weight"})
{0,Missing(NotAvailable),Missing(UnknownProperty,{tool,weight})}

>> Entity("tool", "saw")["halfLength"]
25
```

### Related terms 
[EntityRegister](EntityRegister.md), [EntityUnregister](EntityUnregister.md), [EntityStores](EntityStores.md), `EntityValue`, `EntityList`, [EntityProperties](EntityProperties.md), [EntityClassList](EntityClassList.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EntityStore](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EntityFunctions.java#L195)
