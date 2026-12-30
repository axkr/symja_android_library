## NullRecords

```
NullRecords -> bool
```

> is an option of `Read` and `ReadList`, which says whether empty records are read as empty strings. By default they are skipped.

`NullRecords` has no evaluation of its own.

### Examples

```
>> ReadList(StringToStream("a\n\nb"), Record) // InputForm
{"a","b"}

>> ReadList(StringToStream("a\n\nb"), Record, NullRecords -> True) // InputForm
{"a","","b"}
```

### Related terms
[NullWords](NullWords.md), [ReadList](ReadList.md), [Read](Read.md)
