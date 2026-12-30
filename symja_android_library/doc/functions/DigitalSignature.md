## DigitalSignature

```
DigitalSignature(<|"Type" -> "RSA", "HashingMethod" -> "SHA256", "Signature" -> ByteArray(...)|>)
```

> represents a signature made by `GenerateDigitalSignature` and checked by `VerifyDigitalSignature`.

`DigitalSignature` has no evaluation of its own.

### Examples

```
>> p = GenerateAsymmetricKeyPair(Method -> <|"KeySize" -> 1024|>);

>> Head(GenerateDigitalSignature("text", p["PrivateKey"]))
DigitalSignature
```

### Related terms
[GenerateDigitalSignature](GenerateDigitalSignature.md), [VerifyDigitalSignature](VerifyDigitalSignature.md)

### Github

* [Implementation of DigitalSignature](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/CryptographyFunctions.java)
