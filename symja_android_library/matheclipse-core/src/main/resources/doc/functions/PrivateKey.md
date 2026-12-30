## PrivateKey

```
PrivateKey(<|"Type" -> "RSA", "PublicExponent" -> e, "PublicModulus" -> n, "PrivateExponent" -> d, ...|>)
```

> represents the private key of an RSA key pair made by `GenerateAsymmetricKeyPair`. It decrypts what its public key encrypted and signs with `GenerateDigitalSignature`.

`PrivateKey` has no evaluation of its own.

### Examples

```
>> Head(GenerateAsymmetricKeyPair(Method -> <|"KeySize" -> 1024|>)["PrivateKey"])
PrivateKey
```

### Related terms
[PublicKey](PublicKey.md), [GenerateAsymmetricKeyPair](GenerateAsymmetricKeyPair.md), [GenerateDigitalSignature](GenerateDigitalSignature.md), [Decrypt](Decrypt.md)

### Github

* [Implementation of PrivateKey](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/CryptographyFunctions.java)
