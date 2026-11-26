package com.iza.servitech_pro.ui.login;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.textfield.TextInputLayout;
import com.iza.servitech_pro.R;
import com.iza.servitech_pro.data.remote.RetrofitClient;
import com.iza.servitech_pro.data.remote.dto.LoginRequest;
import com.iza.servitech_pro.data.remote.dto.LoginResponse;
import com.iza.servitech_pro.data.remote.dto.RegisterRequest;
import com.iza.servitech_pro.data.repository.SecurePrefs;
import com.iza.servitech_pro.ui.dashboard.DashboardActivity;

import java.io.IOException;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import com.iza.servitech_pro.data.local.AppDatabase;
import com.iza.servitech_pro.data.sync.SyncManager;

public class LoginActivity extends AppCompatActivity {

    public static final String EXTRA_EXPIRADA = "sesion_expirada";
    private EditText etUsername, etPassword;
    private Button btnLogin;
    private LinearLayout layoutErrorMessage;
    private TextView tvError;
    private TextInputLayout tilConfirmPassword;
    private EditText etConfirmPassword;

    private TextView btnModoLogin, btnModoRegistro;
    private boolean modoRegistro = false;

    private TextInputLayout tilNombre;
    private EditText etNombre;

    private android.widget.CheckBox cbRecordar;



    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Si ya hay una sesión guardada, se salta el login (funciona sin conexión)
        String rolGuardado = SecurePrefs.leerRol(this);
        if (SecurePrefs.leerToken(this) != null && rolGuardado != null
                && !getIntent().getBooleanExtra(EXTRA_EXPIRADA, false)) {
            irSegunRol(rolGuardado);
            finish();
            return;
        }

        // Carga el layout correcto del login
        setContentView(R.layout.activity_login);

        // enlaces a los elementos del layout
        etUsername = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        btnLogin = findViewById(R.id.btnLogin);
        layoutErrorMessage = findViewById(R.id.layoutErrorMessage);
        tvError = findViewById(R.id.tvError);
        tilConfirmPassword = findViewById(R.id.tilConfirmPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);
        tilNombre = findViewById(R.id.tilNombre);
        etNombre = findViewById(R.id.etNombre);
        btnModoLogin = findViewById(R.id.btnModoLogin);
        btnModoRegistro = findViewById(R.id.btnModoRegistro);

        btnModoLogin.setOnClickListener(v -> cambiarModo(false));
        btnModoRegistro.setOnClickListener(v -> cambiarModo(true));
        cbRecordar = findViewById(R.id.cbRecordar);
        cambiarModo(false); // arranca en modo login

        // Si hay credenciales recordadas (cifradas con el Keystore), se rellenan los campos
        String usuarioRecordado = SecurePrefs.leerUsuarioRecordado(this);
        String passwordRecordada = SecurePrefs.leerPasswordRecordada(this);
        if (usuarioRecordado != null && passwordRecordada != null) {
            etUsername.setText(usuarioRecordado);
            etPassword.setText(passwordRecordada);
            cbRecordar.setChecked(true);
        }

        // El mismo botón ejecuta login o registro según el modo actual
        btnLogin.setOnClickListener(v -> {
            if (modoRegistro) {
                intentarRegistro();
            } else {
                intentarLogin();
            }
        });

        if (getIntent().getBooleanExtra(EXTRA_EXPIRADA, false)) {
            mostrarError(getString(R.string.login_sesion_expirada));
        }
    }

    private void intentarLogin() {
    // Oculta el error de un intento anterior
        layoutErrorMessage.setVisibility(View.GONE);
        LoginRequest request = new LoginRequest();


        request.setUsername(etUsername.getText().toString().trim());
        request.setPassword(etPassword.getText().toString());
        RetrofitClient.getAuthApi().login(request).enqueue(new Callback<LoginResponse>() {
            @Override
            public void onResponse(Call<LoginResponse> call, Response<LoginResponse> response) {
                if (response.isSuccessful() && response.body() != null) {
                    String rol = response.body().getRol();
                    String nombre = response.body().getNombre();
                    // Guarda el token cifrado con el Keystore de Android
                    SecurePrefs.guardarSesion(LoginActivity.this, response.body().getToken(), rol);
                    if (cbRecordar.isChecked()) {
                        SecurePrefs.guardarCredenciales(LoginActivity.this,
                                request.getUsername(), request.getPassword());
                    } else {
                        SecurePrefs.borrarCredenciales(LoginActivity.this);
                    }
                    abrirSesion(request.getUsername(), nombre, rol);
                } else if (response.code() == 401) {
                    // Si la contraseña recordada ya no es válida (se cambió en otro lado), se olvida
                    if (request.getPassword().equals(SecurePrefs.leerPasswordRecordada(LoginActivity.this))) {
                        SecurePrefs.borrarCredenciales(LoginActivity.this);
                        etPassword.setText("");
                        cbRecordar.setChecked(false);
                    }
                    mostrarError(getString(R.string.login_error_credenciales));
                } else {
                  mostrarError("Error del servidor (" + response.code() + ")");
                }
            }

            @Override
            public void onFailure(Call<LoginResponse> call, Throwable t) {
                Log.e("LOGIN", "Fallo la peticion de login", t);
                mostrarError("Error de conexión");
            }
        });
    }


    // Muestra el mensaje de error debajo del campo de contraseña
    private void mostrarError(String mensaje) {
        tvError.setText(mensaje);
        layoutErrorMessage.setVisibility(View.VISIBLE);
    }

    private void irSegunRol(String rol) {
        Intent intent;
        switch (rol) {
            case "ADMIN":
            case "TECNICO":
            case "CLIENTE":
            default:
                intent = new Intent(this, DashboardActivity.class); // por ahora todos van al mismo destino
                break;
        }
        startActivity(intent);
        finish();
    }

    // Cambia entre modo login y modo registro sin abrir otra pantalla
    private void cambiarModo(boolean registro) {
        boolean cambio = (registro != modoRegistro);

        modoRegistro = registro;
        // Marca el segmento activo (el fondo blanco depende del estado "selected")
        btnModoLogin.setSelected(!registro);
        btnModoRegistro.setSelected(registro);

        layoutErrorMessage.setVisibility(View.GONE);
        tilConfirmPassword.setVisibility(registro ? View.VISIBLE : View.GONE);
        tilNombre.setVisibility(registro ? View.VISIBLE : View.GONE);
        cbRecordar.setVisibility(registro ? View.GONE : View.VISIBLE);
        btnLogin.setText(registro ? R.string.login_boton_registro : R.string.login_boton);

        if (cambio) {
            if (registro) {
                // El registro empieza con los campos vacíos (no se mezcla con lo recordado)
                etNombre.setText("");
                etUsername.setText("");
                etPassword.setText("");
                etConfirmPassword.setText("");
            } else {
                String u = SecurePrefs.leerUsuarioRecordado(this);
                String p = SecurePrefs.leerPasswordRecordada(this);
                boolean hay = u != null && p != null;
                etUsername.setText(hay ? u : "");
                etPassword.setText(hay ? p : "");
                cbRecordar.setChecked(hay);
            }
        }
    }

    private void intentarRegistro() {
        layoutErrorMessage.setVisibility(View.GONE);

        String nombre = etNombre.getText().toString().trim();
        String usuario = etUsername.getText().toString().trim();
        String password = etPassword.getText().toString();
        String confirmacion = etConfirmPassword.getText().toString();

        // Validaciones locales antes de llamar al servidor
        if (nombre.length() < 2) {
            mostrarError("Ingresa tu nombre completo");
            return;
        }
        if (!usuario.matches("[A-Za-z0-9._-]{3,30}")) {
            mostrarError("Usuario: 3 a 30 caracteres, sin espacios (letras, números, punto o guion)");
            return;
        }
        if (password.length() < 8) {
            mostrarError("La contraseña debe tener al menos 8 caracteres");
            return;
        }
        if (!password.equals(confirmacion)) {
            mostrarError("Las contraseñas no coinciden");
            return;
        }

        RegisterRequest request = new RegisterRequest();
        request.setNombre(nombre);
        request.setUsername(usuario);
        request.setPassword(password);

        RetrofitClient.getAuthApi().register(request).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) { // 201
                    Toast.makeText(LoginActivity.this,
                            "Cuenta creada. Inicia sesión", Toast.LENGTH_SHORT).show();
                    cambiarModo(false); // vuelve al modo login
                    etUsername.setText(usuario); // deja listo el usuario recién creado
                    etPassword.setText("");
                    cbRecordar.setChecked(false);
                } else if (response.code() == 409) {
                    mostrarError("Ese usuario ya está registrado");
                } else if (response.code() == 400) {
                    String detalle = "Datos inválidos";
                    try {
                        if (response.errorBody() != null) {
                            detalle = response.errorBody().string();
                        }
                    } catch (IOException ignorada) {
                    }
                    mostrarError(detalle);
                } else {
                    mostrarError("Error del servidor (" + response.code() + ")");
                }
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                Log.e("REGISTER", "Fallo la peticion de registro", t);
                mostrarError("Error de conexión");
            }
        });
    }

    // Si entra otro usuario distinto al anterior, se borran los datos locales del anterior
    private void abrirSesion(String usuario, String nombre, String rol) {
        final android.content.SharedPreferences estado = getSharedPreferences("app_estado", MODE_PRIVATE);
        final String anterior = estado.getString("ultimo_usuario", null);
        final boolean cambio = anterior != null && !anterior.equals(usuario);

        android.content.SharedPreferences.Editor ed = estado.edit();
        ed.putString("ultimo_usuario", usuario);
        if (nombre != null && !nombre.trim().isEmpty()){
            ed.putString("nombre_usuario", nombre.trim());
        }else {
            ed.remove("nombre_usuario");
        }
        ed.apply();
        AppDatabase.databaseWriteExecutor.execute(() -> {
            if (cambio) {
                AppDatabase.getInstance(getApplicationContext()).clearAllTables();
                SecurePrefs.borrarPasswordPendiente(getApplicationContext());
                SecurePrefs.borrarErrorPassword(getApplicationContext());
            }
            runOnUiThread(() -> {
                SyncManager.getInstance(this).reiniciar();
                irSegunRol(rol);
            });
        });
    }
}