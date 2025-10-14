package com.atcdi.common.utils;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;

/**
 * ssl
 */
public class SSLUtil {

    public static SSLContext getSSLContext() throws NoSuchAlgorithmException, KeyManagementException {
        SSLContext sslContext = SSLContext.getInstance("SSL");
        // Create a trust manager that trusts all certificates
        TrustManager[] trustAllCerts = new TrustManager[]{new X509TrustManager() {
            public void checkClientTrusted(X509Certificate[] cert, String s) {
            }

            public void checkServerTrusted(X509Certificate[] cert, String s) {
            }

            public X509Certificate[] getAcceptedIssuers() {
                return null;
            }
        }};

        sslContext.init(null, trustAllCerts, new SecureRandom());
        return sslContext;
    }
}
