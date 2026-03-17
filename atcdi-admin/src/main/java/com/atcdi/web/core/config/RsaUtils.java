package com.atcdi.web.core.config;

import org.apache.commons.codec.binary.Base64;

import javax.crypto.Cipher;
import java.security.*;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

/**
 * @author atcdi
 */
public class RsaUtils {

    // Rsa 私钥
//    public static String privateKey = "MIIEvAIBADANBgkqhkiG9w0BAQEFAASCBKYwggSiAgEAAoIBAQCkmfqiepM/k/uJ\n" +
//            "9EfKFl5kQC9TDm1rI7awdvlcR46NU+0FiujCMqJsiRpOLxGPM+wNeKdM3/PjzjdH\n" +
//            "ov41tlm8SUPCu4/Vb1PeJ1l70N8KmdMbyUV69KYRChoejZVomVZAGTlVqHZ3lsrM\n" +
//            "JR0kdU8bnO+u7eJQxtAK5uRcQS52HrbQnzKNx3t2kFfinuWYQ+0Zu5YJKFanOnyT\n" +
//            "GRmluxZfa1j+Pb+efX58E2kA5mw4zmF/JMweKRrx4c88MsUmOwErJKuQBBKVlk9m\n" +
//            "J5EabjT8SUHtEga8oy4RDLqj4cqk6v7h/6gNn6kc3k7gYqxACq/kIPux0Kj9cqMN\n" +
//            "dB9Jz8QfAgMBAAECggEAe7FeoHTebJunHh9dR2cR3eJB7fdckHPRGMD/WLJJVLkp\n" +
//            "181wZmcomclZ5EEIwAVzsRfnGST+oUVZU1MQF4sF2jFwY0kRqIG1k68cVqg6xDue\n" +
//            "YjYZKXHpzco6oJUjHuyD3T1XUaB8DhhaI5kMUlZ5cTW5BEqtlKgitN6X4x/0azwq\n" +
//            "/CuGYXleTO8JmJ4Snw/hP4NOZkED+jDyNfG94Mhg7mWdOHkVX9ZIiF5vlAV2WsU6\n" +
//            "jPyCsZUR3jVbeu3C3slIO5dZDNpEZtFx56ibk1NhfBBg/jlLW8dSabGRyqTWvKIX\n" +
//            "K4zRDIYQ1a7zJX4SKnnkhKzDCeuP5DKm3BviyuVP6QKBgQDOxpjeSfrK4dC0nzCq\n" +
//            "7Vzg324wCwU9QqHsvHtspsY8c31TQEx1GEwob+mNXDp6uGOpeVp51cc9vfbM6lgp\n" +
//            "0afIWEho1k+3qpA3Hy1YMnzMU2u8kZmMiVELD0VZJdqfHSHkRi+PHKoda+o3xJep\n" +
//            "B7+NBEmPB3uxTaBcVZBrF4e/9QKBgQDLyS5onYUHwE6DtSqLNggXHvEmDFyxUjtG\n" +
//            "boOqX5UGtu68jsyz4RKLxtDvTiDx4+kCdTtFpU87WVElzOF2zPeHdKMWwPxA7Ase\n" +
//            "G+Sjf4OPE4fQlKndzjxMc3yf8jD55uVIol93tfXdt9jlEyXB1Jlsqc5ZobSGVBPm\n" +
//            "0f2F80ULQwKBgBjs36iMCmtCZUIgnmE8U6HXzRSFf5Au5A4Bem9Sezr2QPk0GwNS\n" +
//            "dnu5YdHkeDgq2fin5DwjhOzwZTu2VAJWf38rBS9+BgYBzXiXjYPAMkL/G1GTy4qh\n" +
//            "Ut+ea6Gfaocbn+ZAf6MktWzugUFPtWhuwqxhA+z13fc1gEshFVOTdo2xAoGAbk8J\n" +
//            "OwHBJ8/18B9Z1x85Q+Kw4Eqixi1f/qEFzmyMy6SsGA8oSVpU4qqNIGxnMuiOkZEJ\n" +
//            "s4pnGBYh8dc0WE1c08rUGRX/tdjPr82jdskoWoNU6hf+1xyy0SNWW3ILBsrwY9/Y\n" +
//            "04EAhLLmyiESOBivr/0+wI/imy/Z0gDrPd3QCucCgYAHPSys4gS+/mbh/D9CbkH3\n" +
//            "AVSyd8FCvB3YeqArj227a8a+PFnrndCqaEK5kdPcbjEP1jwp66gb4UXi/9Dm9BXf\n" +
//            "NHysEzZqYaA/w35M70kBuNR/Ayhnb3sL4G/REgWKXcohoLrRNEN0R6PlBuEyAMKH\n" +
//            "07qL1mx3jblKdvUoGn5OTg==";
    public static String privateKey = "MIIEwAIBADANBgkqhkiG9w0BAQEFAASCBKowggSmAgEAAoIBAQCrTGtwRVMecYtf\n" +
            "Z1YVLX32UuVjzA0+eks/syN2gMDS6dCt234fP2XpJGGg0RIM5jbZ4zd9UqSjHGCG\n" +
            "eTavPz0CClTwqbojsLNfW0q2V7YXKqw+Ma1cG+PzLbuANxmJmDelX9ibZnbNIdn6\n" +
            "kKO+lqCSJMEgmlo71XsP+KzpsxYub0vybKYKLANCxnWeK2ovxOWAAAim6sqRFl29\n" +
            "LQY2AeagLczBP0pLXlJtk5CxVWGA+zC+GsIUf1rP9uQIPSJZuaXvEx4OVuBmtV1U\n" +
            "Tqf6cNZFg2ZfMIlGccxaRajJPsoQFKBOv/izpFomdf7LMYSCSEwgZfHTpzyFvHRM\n" +
            "qcvDUpGFAgMBAAECggEBAIR5PiF+S3CgyPNIHEeWffKQWzxZouhtdWJW7JcJrZWv\n" +
            "IyZBOAF8axjpfOL8rOPy6fqJgPFXh2FpYbC9bzAKTOkWCmhwKjbNwXp+RIJNxNGX\n" +
            "u8sBahtwqlH3TSkz83j4khg/zmknzbqIcmYXk7qiDJ3Y9M588EmTqG9KlpbJW98e\n" +
            "COdqM2IMgKXJvZd43/5T0hmrB4KA7idmBzyBYNkkYve65BBdiBE+UMVcv6owFfZ5\n" +
            "d4FZ34ErEwgbkniLj1DIQWUWh+ZYUEP9EX8fMEq3egGl/cLsIP4BdGR92uvcXRRl\n" +
            "ddNbTOmtdBBHc908DXGmn7n0+Bow7ZJWUd3898vr0KUCgYEA3xDAZNqVrAgWWBGR\n" +
            "63V7IzVV8tA2TFL3kEbriHb0yyBl0n6Y+zJpV0GfykKnhulVn1lkd7c6oWdZTp+z\n" +
            "KmmaY6m3aZMnQ550vGuYornh1LutyKfoBPjuuEh3lvCS/uBbXKVL+AkbRxaawVnI\n" +
            "LmAKlVGVmvRKmdahZlOomJiis8MCgYEAxJcGCD1Xe4eDAg+CVsDGSMMVr5lAmDQB\n" +
            "3gLpvk47Fg23DslNJDSb+OfJTRUSDg8r6No6D9FkpUT2aFuc/xAu2GpSZBmj0qUF\n" +
            "IBJ21d6Dx25YzcBdkyrN6DEW8Ylajby0XmciANU8GoDgAzJI0dl3Q2ji2I5jmh29\n" +
            "BN6En326ORcCgYEAnfJZmNAh7NcpIyEFxsi/8VVBz5XY7MBOpW1iN5Wrje0ZzCty\n" +
            "HWQ7rNo9z9TUlLXBt/xvJEmsjT8FwKNaFO0DshApW+sjgUDA/e3d/VNLcfuWeR9T\n" +
            "LboqJnjBnTIpk6m/Z2Fv4mhoVTTPTZtKIHRG6iYDnd3euQF99VvFZI+nnUsCgYEA\n" +
            "vSsx88XLI6QPTXFNE1umsad/e5x1isAot9CHyccPljYWW1UbNOam24l2rATFfd/d\n" +
            "edBcJJJyTZIhpePaG5of6cHNjGMbv/tpBiaeUUgv+DzXmQ0tPgrnXjG2iS+Jgm/+\n" +
            "BAUrtC98CWjPpmPBrKSc3bHU71t8vnU1SLUyWyKpinsCgYEAptiVWT7a2Vp3zOee\n" +
            "ATqVeE59DavtwhI3nkbiZUkYrnx7H3I0wYwjlbPvwc931IEbZ//UJoTVOqTb9s9v\n" +
            "tGewdLOPFgf2X6UsRVDkeUQqFuSFuPphkuWvf1VA+KQaSRRYmU1aRBRlORZ2hSXK\n" +
            "jU+VAHzrRjXvia+Kw8LYYrjpvW4=";
    /**
     * 私钥解密
     *
     * @param text 待解密的文本
     * @return 解密后的文本
     */
    public static String decryptByPrivateKey(String text) throws Exception {
        return decryptByPrivateKey(privateKey, text);
    }

    /**
     * 公钥解密
     *
     * @param publicKeyString 公钥
     * @param text            待解密的信息
     * @return 解密后的文本
     */
    public static String decryptByPublicKey(String publicKeyString, String text) throws Exception {
        X509EncodedKeySpec x509EncodedKeySpec = new X509EncodedKeySpec(Base64.decodeBase64(publicKeyString));
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        PublicKey publicKey = keyFactory.generatePublic(x509EncodedKeySpec);
        Cipher cipher = Cipher.getInstance("RSA");
        cipher.init(Cipher.DECRYPT_MODE, publicKey);
        byte[] result = cipher.doFinal(Base64.decodeBase64(text));
        return new String(result);
    }

    /**
     * 私钥加密
     *
     * @param privateKeyString 私钥
     * @param text             待加密的信息
     * @return 加密后的文本
     */
    public static String encryptByPrivateKey(String privateKeyString, String text) throws Exception {
        PKCS8EncodedKeySpec pkcs8EncodedKeySpec = new PKCS8EncodedKeySpec(Base64.decodeBase64(privateKeyString));
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        PrivateKey privateKey = keyFactory.generatePrivate(pkcs8EncodedKeySpec);
        Cipher cipher = Cipher.getInstance("RSA");
        cipher.init(Cipher.ENCRYPT_MODE, privateKey);
        byte[] result = cipher.doFinal(text.getBytes());
        return Base64.encodeBase64String(result);
    }

    /**
     * 私钥解密
     *
     * @param privateKeyString 私钥
     * @param text             待解密的文本
     * @return 解密后的文本
     */
    public static String decryptByPrivateKey(String privateKeyString, String text) throws Exception {
        PKCS8EncodedKeySpec pkcs8EncodedKeySpec5 = new PKCS8EncodedKeySpec(Base64.decodeBase64(privateKeyString));
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        PrivateKey privateKey = keyFactory.generatePrivate(pkcs8EncodedKeySpec5);
        Cipher cipher = Cipher.getInstance("RSA");
        cipher.init(Cipher.DECRYPT_MODE, privateKey);
        byte[] result = cipher.doFinal(Base64.decodeBase64(text));
        return new String(result);
    }

    /**
     * 公钥加密
     *
     * @param publicKeyString 公钥
     * @param text            待加密的文本
     * @return 加密后的文本
     */
    public static String encryptByPublicKey(String publicKeyString, String text) throws Exception {
        X509EncodedKeySpec x509EncodedKeySpec2 = new X509EncodedKeySpec(Base64.decodeBase64(publicKeyString));
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        PublicKey publicKey = keyFactory.generatePublic(x509EncodedKeySpec2);
        Cipher cipher = Cipher.getInstance("RSA");
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        byte[] result = cipher.doFinal(text.getBytes());
        return Base64.encodeBase64String(result);
    }

    /**
     * 构建RSA密钥对
     *
     * @return 生成后的公私钥信息
     */
    public static RsaKeyPair generateKeyPair() throws NoSuchAlgorithmException {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
        keyPairGenerator.initialize(1024);
        KeyPair keyPair = keyPairGenerator.generateKeyPair();
        RSAPublicKey rsaPublicKey = (RSAPublicKey) keyPair.getPublic();
        RSAPrivateKey rsaPrivateKey = (RSAPrivateKey) keyPair.getPrivate();
        String publicKeyString = Base64.encodeBase64String(rsaPublicKey.getEncoded());
        String privateKeyString = Base64.encodeBase64String(rsaPrivateKey.getEncoded());
        return new RsaKeyPair(publicKeyString, privateKeyString);
    }

    /**
     * RSA密钥对对象
     */
    public static class RsaKeyPair {
        private final String publicKey;
        private final String privateKey;

        public RsaKeyPair(String publicKey, String privateKey) {
            this.publicKey = publicKey;
            this.privateKey = privateKey;
        }

        public String getPublicKey() {
            return publicKey;
        }

        public String getPrivateKey() {
            return privateKey;
        }
    }
}
