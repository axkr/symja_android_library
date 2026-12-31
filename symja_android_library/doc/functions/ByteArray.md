## ByteArray

```
ByteArray({list-of-byte-values})
```

> converts the `list-of-byte-values` into a byte array. The argument in `ByteArray` should be a vector of unsigned byte values or a Base64-encoded string.
 
### Examples

```
>> ByteArray({1,2,3})
ByteArray[3 Bytes]

>> FullForm(ByteArray({1,2,3}))
ByteArray("AQID")
```


### Related terms 
[BinaryDeserialize](BinaryDeserialize.md), [BinarySerialize](BinarySerialize.md), [ByteArrayQ](ByteArrayQ.md), [Export](Export.md), [Import](Import.md), [Normal](Normal.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ByteArray](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/WXFFunctions.java#L114)
