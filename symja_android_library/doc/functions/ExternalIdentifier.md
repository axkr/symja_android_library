## ExternalIdentifier

```
ExternalIdentifier("type", "id")
ExternalIdentifier("type")
```

> an identifier `"id"` in an external database of the kind `"type"`, like `"WikidataID"`. It is inert; Symja does not look the identifier up.

### Examples

```
>> ExternalIdentifier("WikidataID", "Q42")
ExternalIdentifier(WikidataID,Q42)
```

### Related terms
[EntityProperties](EntityProperties.md), [EntityStore](EntityStore.md)
