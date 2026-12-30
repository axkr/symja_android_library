## SymmetricKey

```
SymmetricKey(<|"Cipher" -> "AES256", "BlockMode" -> "CBC", "Key" -> ByteArray(...), ...|>)
```

> represents a symmetric AES key, made by `GenerateSymmetricKey`, which `Encrypt` and `Decrypt` use.

`SymmetricKey` has no evaluation of its own.

### Examples

```
>> Head(GenerateSymmetricKey())
SymmetricKey
```

### Related terms
[GenerateSymmetricKey](GenerateSymmetricKey.md), [Encrypt](Encrypt.md), [Decrypt](Decrypt.md)

### Github

* [Implementation of SymmetricKey](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/CryptographyFunctions.java)
