## EncryptedObject

```
EncryptedObject(<|"Data" -> ByteArray(...), "InitializationVector" -> ..., "OriginalForm" -> form, ...|>)
```

> represents data encrypted by `Encrypt`. `OriginalForm` is `String`, `ByteArray` or `Expression` and says what `Decrypt` gives back.

`EncryptedObject` has no evaluation of its own.

### Examples

```
>> k = GenerateSymmetricKey();

>> Head(Encrypt(k, "text"))
EncryptedObject
```

### Related terms
[Encrypt](Encrypt.md), [Decrypt](Decrypt.md)

### Github

* [Implementation of EncryptedObject](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/CryptographyFunctions.java)
