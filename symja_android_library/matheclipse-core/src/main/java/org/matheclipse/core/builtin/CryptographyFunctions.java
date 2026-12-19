package org.matheclipse.core.builtin;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.SignatureException;
import java.security.interfaces.RSAKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPrivateKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.WL;
import org.matheclipse.core.expression.data.ByteArrayExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;

/**
 * Symmetric and asymmetric encryption and digital signatures.
 *
 * <ul>
 * <li><code>GenerateSymmetricKey()</code> - a random AES-256 key;
 * <code>GenerateSymmetricKey("password")</code> - a key derived from a password with
 * PBKDF2-HMAC-SHA256 and a random salt.
 * <li><code>GenerateAsymmetricKeyPair()</code> - an RSA key pair of 2048 bits;
 * <code>GenerateAsymmetricKeyPair(Method -&gt; &lt;|"KeySize" -&gt; n|&gt;)</code> of
 * <code>n</code> bits.
 * <li><code>Encrypt(key, expr)</code>, <code>Decrypt(key, encrypted)</code> - with a symmetric
 * key, a password, or a public or private RSA key. A string is encrypted in UTF-8, a byte array as
 * it is and any other expression in its binary serialization.
 * <li><code>GenerateDigitalSignature(expr, privateKey)</code>,
 * <code>VerifyDigitalSignature({expr, signature}, publicKey)</code> - RSA signatures of the
 * SHA-256 hash.
 * </ul>
 */
public class CryptographyFunctions {

  private static final SecureRandom RANDOM = new SecureRandom();

  private static final int PBKDF2_ITERATIONS = 65536;

  private static final int DEFAULT_RSA_BITS = 2048;

  private static final String HASHING_METHOD = "SHA256";

  private static class Initializer {
    private static void init() {
      S.GenerateSymmetricKey.setEvaluator(new GenerateSymmetricKey());
      S.GenerateAsymmetricKeyPair.setEvaluator(new GenerateAsymmetricKeyPair());
      S.Encrypt.setEvaluator(new Encrypt());
      S.Decrypt.setEvaluator(new Decrypt());
      S.GenerateDigitalSignature.setEvaluator(new GenerateDigitalSignature());
      S.VerifyDigitalSignature.setEvaluator(new VerifyDigitalSignature());
    }
  }

  // ---------------------------------------------------------------------------------------------
  // the bytes of an expression

  /** The bytes of a string (UTF-8), a byte array, or the binary serialization of an expression. */
  private static byte[] toBytes(IExpr expr) {
    if (expr.isString()) {
      return expr.toString().getBytes(StandardCharsets.UTF_8);
    }
    if (expr instanceof ByteArrayExpr) {
      return ((ByteArrayExpr) expr).toData();
    }
    return WL.serialize(expr);
  }

  /** The symbol which says how the bytes of <code>expr</code> are read back. */
  private static IExpr originalForm(IExpr expr) {
    if (expr.isString()) {
      return S.String;
    }
    if (expr instanceof ByteArrayExpr) {
      return S.ByteArray;
    }
    return S.Expression;
  }

  /**
   * The expression of the bytes; {@link F#NIL} if they are no binary serialization.
   *
   * @throws CharacterCodingException if the bytes of a string are no UTF-8. A wrong key passes the
   *         check of the padding for one in 256 cipher texts, and gives random bytes then.
   */
  private static @AllowNIL IExpr fromBytes(byte[] bytes, IExpr form)
      throws CharacterCodingException {
    if (form.equals(S.String)) {
      // a new decoder reports malformed input, new String(...) would replace it
      return F.stringx(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString());
    }
    if (form.equals(S.ByteArray)) {
      return ByteArrayExpr.newInstance(bytes);
    }
    return WL.deserialize(bytes);
  }

  private static IExpr byteArray(byte[] bytes) {
    return ByteArrayExpr.newInstance(bytes);
  }

  /** The bytes of a <code>ByteArray</code>, or <code>null</code>. */
  private static byte[] bytesOf(IExpr expr) {
    return expr instanceof ByteArrayExpr ? ((ByteArrayExpr) expr).toData() : null;
  }

  /**
   * The association of an object <code>head(&lt;|...|&gt;)</code>, or <code>null</code>.
   */
  private static IAssociation dataOf(IExpr expr, IExpr head) {
    if (expr.isAST(head, 2) && expr.first().isAssociation()) {
      return (IAssociation) expr.first();
    }
    return null;
  }

  /** The value of a string key, {@link F#NIL} if there is none. */
  private static @AllowNIL IExpr value(IAssociation association, String key) {
    return association.getValue(F.stringx(key), () -> F.NIL);
  }

  private static IExpr random(int length) {
    byte[] bytes = new byte[length];
    RANDOM.nextBytes(bytes);
    return byteArray(bytes);
  }

  // ---------------------------------------------------------------------------------------------
  // symmetric keys

  /** <code>SymmetricKey(&lt;|"Cipher" -&gt; "AES256", ...|&gt;)</code> of the key bytes. */
  private static IExpr symmetricKey(byte[] key, byte[] salt) {
    IASTAppendable rules = F.ListAlloc(5);
    rules.append(F.Rule("Cipher", F.stringx("AES" + key.length * 8)));
    rules.append(F.Rule("BlockMode", F.stringx("CBC")));
    rules.append(F.Rule("Key", byteArray(key)));
    rules.append(F.Rule("InitializationVector", S.None));
    if (salt != null) {
      rules.append(F.Rule("Salt", byteArray(salt)));
    }
    return F.unaryAST1(S.SymmetricKey, F.assoc(rules));
  }

  private static byte[] deriveKey(String password, byte[] salt) throws GeneralSecurityException {
    PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256);
    try {
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec)
          .getEncoded();
    } finally {
      spec.clearPassword();
    }
  }

  private static final class GenerateSymmetricKey extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return symmetricKey(bytesOf(random(32)), null);
      }
      if (ast.arg1().isString()) {
        byte[] salt = bytesOf(random(16));
        try {
          return symmetricKey(deriveKey(ast.arg1().toString(), salt), salt);
        } catch (GeneralSecurityException gse) {
          Errors.printMessage(S.GenerateSymmetricKey, gse, engine);
          return S.$Failed;
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return IFunctionEvaluator.ARGS_0_1;
    }
  }

  // ---------------------------------------------------------------------------------------------
  // RSA keys

  private static IExpr rsaKey(IExpr head, BigInteger modulus, BigInteger publicExponent,
      BigInteger privateExponent) {
    IASTAppendable rules = F.ListAlloc(6);
    rules.append(F.Rule("Type", F.stringx("RSA")));
    rules.append(F.Rule("Padding", F.stringx("PKCS1")));
    rules.append(F.Rule("PublicExponent", F.ZZ(publicExponent)));
    rules.append(F.Rule("PublicModulus", F.ZZ(modulus)));
    if (privateExponent != null) {
      rules.append(F.Rule("PrivateExponent", F.ZZ(privateExponent)));
    }
    return F.unaryAST1(head, F.assoc(rules));
  }

  /**
   * The Java key of a <code>PublicKey</code> or <code>PrivateKey</code>, or <code>null</code> if
   * <code>expr</code> is no RSA key.
   */
  private static Key rsaKeyOf(IExpr expr) throws GeneralSecurityException {
    boolean isPrivate = expr.isAST(S.PrivateKey, 2);
    IAssociation data = dataOf(expr, isPrivate ? S.PrivateKey : S.PublicKey);
    if (data == null || !value(data, "Type").toString().equals("RSA")) {
      return null;
    }
    IExpr modulus = value(data, "PublicModulus");
    IExpr exponent = value(data, isPrivate ? "PrivateExponent" : "PublicExponent");
    if (!modulus.isInteger() || !exponent.isInteger() || !modulus.isPositive()
        || !exponent.isPositive()) {
      return null;
    }
    BigInteger n = ((IInteger) modulus).toBigNumerator();
    BigInteger e = ((IInteger) exponent).toBigNumerator();
    KeyFactory factory = KeyFactory.getInstance("RSA");
    return isPrivate ? factory.generatePrivate(new RSAPrivateKeySpec(n, e))
        : factory.generatePublic(new RSAPublicKeySpec(n, e));
  }

  private static final class GenerateAsymmetricKeyPair extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      int bits = DEFAULT_RSA_BITS;
      if (ast.argSize() == 1) {
        IExpr arg = ast.arg1();
        if (arg.isString()) {
          if (!arg.toString().equals("RSA")) {
            return F.NIL;
          }
        } else if (arg.isRuleAST() && arg.first().equals(S.Method)
            && arg.second().isAssociation()) {
          IAssociation method = (IAssociation) arg.second();
          IExpr type = value(method, "Type");
          if (type.isPresent() && !type.toString().equals("RSA")) {
            return F.NIL;
          }
          IExpr size = value(method, "KeySize");
          if (size.isPresent()) {
            bits = size.toIntDefault();
            if (bits < 512 || bits > 16384) {
              return F.NIL;
            }
          }
        } else {
          return F.NIL;
        }
      }
      try {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(bits, RANDOM);
        KeyPair pair = generator.generateKeyPair();
        RSAPublicKey publicKey = (RSAPublicKey) pair.getPublic();
        RSAPrivateKey privateKey = (RSAPrivateKey) pair.getPrivate();
        IASTAppendable rules = F.ListAlloc(2);
        rules.append(F.Rule("PrivateKey", rsaKey(S.PrivateKey, privateKey.getModulus(),
            publicKey.getPublicExponent(), privateKey.getPrivateExponent())));
        rules.append(F.Rule("PublicKey",
            rsaKey(S.PublicKey, publicKey.getModulus(), publicKey.getPublicExponent(), null)));
        return F.assoc(rules);
      } catch (GeneralSecurityException gse) {
        Errors.printMessage(S.GenerateAsymmetricKeyPair, gse, engine);
        return S.$Failed;
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return IFunctionEvaluator.ARGS_0_1;
    }
  }

  // ---------------------------------------------------------------------------------------------
  // encryption

  /**
   * RSA with PKCS#1 padding, block by block: a block of the plain text has at most
   * <code>k - 11</code> bytes, a block of the cipher text <code>k</code> bytes, for a modulus of
   * <code>k</code> bytes.
   */
  private static byte[] rsa(Key key, byte[] input, boolean encrypt)
      throws GeneralSecurityException {
    int k = (((RSAKey) key).getModulus().bitLength() + 7) / 8;
    int blockSize = encrypt ? k - 11 : k;
    if (!encrypt && (input.length == 0 || input.length % k != 0)) {
      throw new GeneralSecurityException("the data doesn't fit the key");
    }
    Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
    cipher.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE, key);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    int start = 0;
    do {
      int end = Math.min(input.length, start + blockSize);
      out.writeBytes(cipher.doFinal(Arrays.copyOfRange(input, start, end)));
      start = end;
    } while (start < input.length);
    return out.toByteArray();
  }

  private static Cipher aes(byte[] key, byte[] iv, int mode) throws GeneralSecurityException {
    Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
    cipher.init(mode, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
    return cipher;
  }

  /** The AES key bytes of a <code>SymmetricKey</code>, or <code>null</code>. */
  private static byte[] symmetricKeyBytes(IExpr key) {
    IAssociation data = dataOf(key, S.SymmetricKey);
    if (data == null || !value(data, "BlockMode").toString().equals("CBC")) {
      return null;
    }
    byte[] bytes = bytesOf(value(data, "Key"));
    return bytes != null && (bytes.length == 16 || bytes.length == 24 || bytes.length == 32)
        ? bytes
        : null;
  }

  private static final class Encrypt extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr key = ast.arg1();
      IExpr expr = ast.arg2();
      try {
        if (key.isString()) {
          byte[] salt = bytesOf(random(16));
          byte[] iv = bytesOf(random(16));
          byte[] data = aes(deriveKey(key.toString(), salt), iv, Cipher.ENCRYPT_MODE)
              .doFinal(toBytes(expr));
          return encryptedObject(data, iv, salt, expr);
        }
        byte[] aesKey = symmetricKeyBytes(key);
        if (aesKey != null) {
          byte[] iv = bytesOf(random(16));
          return encryptedObject(aes(aesKey, iv, Cipher.ENCRYPT_MODE).doFinal(toBytes(expr)), iv,
              null, expr);
        }
        Key rsaKey = rsaKeyOf(key);
        if (rsaKey != null) {
          return encryptedObject(rsa(rsaKey, toBytes(expr), true), null, null, expr);
        }
      } catch (GeneralSecurityException | RuntimeException ex) {
        Errors.printMessage(S.Encrypt, ex, engine);
        return S.$Failed;
      }
      return F.NIL;
    }

    private static IExpr encryptedObject(byte[] data, byte[] iv, byte[] salt, IExpr expr) {
      IASTAppendable rules = F.ListAlloc(4);
      rules.append(F.Rule("Data", byteArray(data)));
      rules.append(F.Rule("InitializationVector", iv == null ? S.None : byteArray(iv)));
      rules.append(F.Rule("OriginalForm", originalForm(expr)));
      if (salt != null) {
        rules.append(F.Rule("Salt", byteArray(salt)));
      }
      return F.unaryAST1(S.EncryptedObject, F.assoc(rules));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return IFunctionEvaluator.ARGS_2_2;
    }
  }

  private static final class Decrypt extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr key = ast.arg1();
      IAssociation object = dataOf(ast.arg2(), S.EncryptedObject);
      if (object == null) {
        return F.NIL;
      }
      byte[] data = bytesOf(value(object, "Data"));
      IExpr form = value(object, "OriginalForm");
      if (data == null || form.isNIL()) {
        return F.NIL;
      }
      byte[] iv = bytesOf(value(object, "InitializationVector"));
      try {
        byte[] plain;
        if (key.isString()) {
          byte[] salt = bytesOf(value(object, "Salt"));
          if (salt == null || iv == null) {
            return S.$Failed;
          }
          plain = aes(deriveKey(key.toString(), salt), iv, Cipher.DECRYPT_MODE).doFinal(data);
        } else {
          byte[] aesKey = symmetricKeyBytes(key);
          Key rsaKey = aesKey == null ? rsaKeyOf(key) : null;
          if (aesKey != null) {
            if (iv == null) {
              return S.$Failed;
            }
            plain = aes(aesKey, iv, Cipher.DECRYPT_MODE).doFinal(data);
          } else if (rsaKey != null) {
            plain = rsa(rsaKey, data, false);
          } else {
            return F.NIL;
          }
        }
        IExpr result = fromBytes(plain, form);
        if (result.isPresent()) {
          return result;
        }
      } catch (GeneralSecurityException | CharacterCodingException | RuntimeException ex) {
        // a wrong key or changed data
      }
      // the key itself isn't printed
      Errors.printMessage(S.Decrypt, "decfail", F.CEmptyList, engine);
      return S.$Failed;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return IFunctionEvaluator.ARGS_2_2;
    }
  }

  // ---------------------------------------------------------------------------------------------
  // digital signatures

  private static final class GenerateDigitalSignature extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!ast.arg2().isAST(S.PrivateKey, 2)) {
        return F.NIL;
      }
      try {
        Key key = rsaKeyOf(ast.arg2());
        if (key == null) {
          return F.NIL;
        }
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign((java.security.PrivateKey) key);
        signature.update(toBytes(ast.arg1()));
        IASTAppendable rules = F.ListAlloc(3);
        rules.append(F.Rule("Type", F.stringx("RSA")));
        rules.append(F.Rule("HashingMethod", F.stringx(HASHING_METHOD)));
        rules.append(F.Rule("Signature", byteArray(signature.sign())));
        return F.unaryAST1(S.DigitalSignature, F.assoc(rules));
      } catch (GeneralSecurityException | RuntimeException ex) {
        Errors.printMessage(S.GenerateDigitalSignature, ex, engine);
        return S.$Failed;
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return IFunctionEvaluator.ARGS_2_2;
    }
  }

  private static final class VerifyDigitalSignature extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList2() || !ast.arg2().isAST(S.PublicKey, 2)) {
        return F.NIL;
      }
      IAssociation data = dataOf(ast.arg1().second(), S.DigitalSignature);
      if (data == null) {
        return F.NIL;
      }
      byte[] bytes = bytesOf(value(data, "Signature"));
      if (bytes == null || !value(data, "HashingMethod").toString().equals(HASHING_METHOD)) {
        return F.NIL;
      }
      try {
        Key key = rsaKeyOf(ast.arg2());
        if (key == null) {
          return F.NIL;
        }
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initVerify((java.security.PublicKey) key);
        signature.update(toBytes(ast.arg1().first()));
        return F.booleSymbol(signature.verify(bytes));
      } catch (SignatureException se) {
        // a signature of another length or encoding
        return S.False;
      } catch (GeneralSecurityException | RuntimeException ex) {
        Errors.printMessage(S.VerifyDigitalSignature, ex, engine);
        return S.$Failed;
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return IFunctionEvaluator.ARGS_2_2;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private CryptographyFunctions() {}
}
