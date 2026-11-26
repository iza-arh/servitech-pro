package com.iza.servitech_pro.data.repository;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class SecurePrefs {

    private static final String KEY_ALIAS = "servitech_pro_key";
    private static final String PREFS_NAME = "secure_session";

    private static SecretKey obtenerOCrearClave() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);

        if (!keyStore.containsAlias(KEY_ALIAS)) {
            KeyGenerator generador = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generador.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build());
            generador.generateKey();
        }
        return (SecretKey) keyStore.getKey(KEY_ALIAS, null);
    }

    public static void guardarSesion(Context context, String token, String rol) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, obtenerOCrearClave());
            byte[] iv = cipher.getIV();
            byte[] tokenCifrado = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));

            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putString("token_cifrado", Base64.encodeToString(tokenCifrado, Base64.NO_WRAP))
                    .putString("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                    .putString("rol", rol)
                    .apply();
        } catch (Exception e) {
            throw new RuntimeException("No se pudo guardar la sesión", e);
        }
    }

    public static String leerToken(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String tokenB64 = prefs.getString("token_cifrado", null);
            String ivB64 = prefs.getString("iv", null);
            if (tokenB64 == null || ivB64 == null) return null;

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, obtenerOCrearClave(),
                    new GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(tokenB64, Base64.NO_WRAP)),
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null; // sesión ilegible: se trata como no autenticado
        }
    }

    public static String leerRol(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString("rol", null);
    }

    public static void cerrarSesion(Context context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply();
    }

    // ---------- Credenciales recordadas (usuario y contraseña cifrados) ----------
    // Archivo aparte: cerrar sesión borra "secure_session", pero NO estas credenciales
    private static final String PREFS_CRED = "secure_credenciales";

    private static String[] cifrar(String texto) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, obtenerOCrearClave());
        byte[] iv = cipher.getIV();
        byte[] datos = cipher.doFinal(texto.getBytes(StandardCharsets.UTF_8));
        return new String[]{Base64.encodeToString(datos, Base64.NO_WRAP),
                Base64.encodeToString(iv, Base64.NO_WRAP)};
    }

    private static String descifrar(String datosB64, String ivB64) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, obtenerOCrearClave(),
                new GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(datosB64, Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }

    public static void guardarCredenciales(Context context, String usuario, String password) {
        try {
            String[] u = cifrar(usuario);
            String[] p = cifrar(password);
            context.getSharedPreferences(PREFS_CRED, Context.MODE_PRIVATE).edit()
                    .putString("usuario", u[0]).putString("usuario_iv", u[1])
                    .putString("password", p[0]).putString("password_iv", p[1])
                    .apply();
        } catch (Exception e) {
            borrarCredenciales(context); // si no se pudo cifrar, no se guarda nada
        }
    }

    private static String leerCampo(Context context, String campo) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_CRED, Context.MODE_PRIVATE);
            String dato = prefs.getString(campo, null);
            String iv = prefs.getString(campo + "_iv", null);
            if (dato == null || iv == null) return null;
            return descifrar(dato, iv);
        } catch (Exception e) {
            return null; // clave no disponible (por ejemplo, otro teléfono): se ignora
        }
    }

    public static String leerUsuarioRecordado(Context context) {
        return leerCampo(context, "usuario");
    }

    public static String leerPasswordRecordada(Context context) {
        return leerCampo(context, "password");
    }

    public static boolean hayCredenciales(Context context) {
        return leerUsuarioRecordado(context) != null && leerPasswordRecordada(context) != null;
    }

    public static void borrarCredenciales(Context context) {
        context.getSharedPreferences(PREFS_CRED, Context.MODE_PRIVATE).edit().clear().apply();
    }

    // ---------- Cambio de contraseña pendiente (se envía cuando haya conexión) ----------
    private static final String PREFS_PEND = "secure_pendiente";

    public static void guardarPasswordPendiente(Context context, String actual, String nueva) {
        try {
            String[] a = cifrar(actual);
            String[] n = cifrar(nueva);
            context.getSharedPreferences(PREFS_PEND, Context.MODE_PRIVATE).edit()
                    .putString("actual", a[0]).putString("actual_iv", a[1])
                    .putString("nueva", n[0]).putString("nueva_iv", n[1])
                    .apply();
        } catch (Exception e) {
            borrarPasswordPendiente(context);
        }
    }

    // Devuelve {actual, nueva}, o null si no hay un cambio pendiente
    public static String[] leerPasswordPendiente(Context context) {
        try {
            SharedPreferences p = context.getSharedPreferences(PREFS_PEND, Context.MODE_PRIVATE);
            String a = p.getString("actual", null);
            String ai = p.getString("actual_iv", null);
            String n = p.getString("nueva", null);
            String ni = p.getString("nueva_iv", null);
            if (a == null || ai == null || n == null || ni == null) {
                return null;
            }
            return new String[]{descifrar(a, ai), descifrar(n, ni)};
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean hayPasswordPendiente(Context context) {
        return context.getSharedPreferences(PREFS_PEND, Context.MODE_PRIVATE).contains("nueva");
    }

    public static void borrarPasswordPendiente(Context context) {
        context.getSharedPreferences(PREFS_PEND, Context.MODE_PRIVATE).edit()
                .remove("actual").remove("actual_iv").remove("nueva").remove("nueva_iv").apply();
    }

    // Mensaje para el usuario cuando el servidor rechazó el cambio
    public static void guardarErrorPassword(Context context, String mensaje) {
        context.getSharedPreferences(PREFS_PEND, Context.MODE_PRIVATE).edit().putString("error", mensaje).apply();
    }

    public static String leerErrorPassword(Context context) {
        return context.getSharedPreferences(PREFS_PEND, Context.MODE_PRIVATE).getString("error", null);
    }

    public static void borrarErrorPassword(Context context) {
        context.getSharedPreferences(PREFS_PEND, Context.MODE_PRIVATE).edit().remove("error").apply();
    }

}