## PublicKey

```
PublicKey(<|"Type" -> "RSA", "PublicExponent" -> e, "PublicModulus" -> n, ...|>)
```

> represents the public key of an RSA key pair made by `GenerateAsymmetricKeyPair`. It encrypts for the holder of the private key and checks signatures with `VerifyDigitalSignature`.

`PublicKey` has no evaluation of its own.

### Examples

```
>> Head(GenerateAsymmetricKeyPair(Method -> <|"KeySize" -> 1024|>)["PublicKey"])
PublicKey
```

### Related terms
[PrivateKey](PrivateKey.md), [GenerateAsymmetricKeyPair](GenerateAsymmetricKeyPair.md), [VerifyDigitalSignature](VerifyDigitalSignature.md), [Encrypt](Encrypt.md)

### Github

* [Implementation of PublicKey](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/CryptographyFunctions.java)
