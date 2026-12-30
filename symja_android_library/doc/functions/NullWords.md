## NullWords

```
NullWords -> bool
```

> is an option of `Read` and `ReadList`, which says whether words of no characters between two separators are read as empty strings. By default they are skipped.

`NullWords` has no evaluation of its own.

### Examples

```
>> ReadList(StringToStream("1,,3"), Word, WordSeparators -> ",") // InputForm
{"1","3"}

>> ReadList(StringToStream("1,,3"), Word, WordSeparators -> ",", NullWords -> True) // InputForm
{"1","","3"}
```

### Related terms
[NullRecords](NullRecords.md), [ReadList](ReadList.md), [Read](Read.md), `WordSeparators`
