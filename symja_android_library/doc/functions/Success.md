## Success

```
Success("tag", <|key1 -> value1, ...|>)
```

> is an object which stands for a successful operation.

```
obj("key")
```

> gives the value of a key; `"Tag"` gives the tag and `"Message"` the text of the message.

The text of the message comes from `"MessageTemplate"`, in which `` `1` `` stands for the first element of the list `"MessageParameters"`.

### Examples

```
>> s = Success("Saved", <|"MessageTemplate" -> "Wrote `1` lines", "MessageParameters" -> {12}|>)
Success(Saved,<|MessageTemplate->Wrote `1` lines,MessageParameters->{12}|>)

>> s("Message")
Wrote 12 lines

>> s("Tag")
Saved

>> FailureQ(s)
False
```

### Related terms
`Failure`, `FailureQ`, [Confirm](Confirm.md), [Enclose](Enclose.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Success](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConfirmFunctions.java#L636)
